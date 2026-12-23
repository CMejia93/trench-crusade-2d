// BUILD-21: the relay, run by `wrangler dev` on this machine and talked to over real WebSockets. `npm test`; needs no Cloudflare account.
import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { setTimeout as sleep } from "node:timers/promises";
import { fileURLToPath } from "node:url";
import { unstable_startWorker } from "wrangler";

// wrangler otherwise fetches facts about the caller from Cloudflare, which a test has no use for.
process.env.CLOUDFLARE_CF_FETCH_ENABLED = "false";

const TTL = 1500;
let worker;
let base;

before(async () => {
  worker = await unstable_startWorker({
    config: fileURLToPath(new URL("../wrangler.jsonc", import.meta.url)),
    bindings: { ROOM_TTL_MS: { type: "plain_text", value: String(TTL) } },
    dev: { server: { hostname: "127.0.0.1", port: 0 }, inspector: false, persist: false, watch: false, logLevel: "error" },
  });
  base = await worker.url;
});
after(async () => { await worker.dispose(); });

async function newRoom() {
  const res = await fetch(new URL("/room", base), { method: "POST" });
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("access-control-allow-origin"), "*");
  return (await res.json()).code;
}

/** A player: what arrives is kept in order, text as objects, binary as Buffers. */
async function open(code, token) {
  const url = new URL(`/room/${code}${token ? `?token=${token}` : ""}`, base);
  url.protocol = "ws:";
  const ws = new WebSocket(url);
  ws.binaryType = "arraybuffer";
  const got = [];
  const waiting = [];
  const push = (m) => (waiting.length ? waiting.shift()(m) : got.push(m));
  ws.onmessage = (e) => push(typeof e.data === "string" ? JSON.parse(e.data) : Buffer.from(e.data));
  const closed = new Promise((done) => { ws.onclose = (e) => done({ code: e.code, reason: e.reason }); });
  await new Promise((done, fail) => { ws.onopen = done; ws.onerror = () => fail(new Error("no connection")); });
  const next = () => (got.length ? Promise.resolve(got.shift()) : new Promise((done, fail) => {
    const timer = setTimeout(() => fail(new Error("nothing arrived")), 5000);
    waiting.push((m) => { clearTimeout(timer); done(m); });
  }));
  return { ws, got, next, closed, send: (bytes) => ws.send(bytes) };
}

async function pair() {
  const code = await newRoom();
  const host = await open(code);
  const seat = await host.next();
  assert.deepEqual(await host.next(), { type: "peer", here: false });
  const guest = await open(code);
  const guestSeat = await guest.next();
  assert.deepEqual(await guest.next(), { type: "peer", here: true });
  assert.deepEqual(await host.next(), { type: "peer", here: true });
  return { code, host, guest, seat, guestSeat };
}

const done = (...players) => Promise.all(players.map((p) => { p.ws.close(); return p.closed; }));

test("a code is six characters without 0, O, 1 or I", async () => {
  for (let i = 0; i < 20; i++) assert.match(await newRoom(), /^[A-HJ-NP-Z2-9]{6}$/);
});

test("frames go both ways, unread and in order", async () => {
  const { code, host, guest, seat, guestSeat } = await pair();
  assert.equal(seat.seat, "host");
  assert.equal(seat.code, code);
  assert.equal(guestSeat.seat, "guest");
  assert.match(seat.token, /^[0-9a-f]{32}$/);
  assert.notEqual(seat.token, guestSeat.token);
  for (let i = 0; i < 50; i++) host.send(Uint8Array.of(i, 0, 255));
  guest.send(Uint8Array.of(7));
  for (let i = 0; i < 50; i++) assert.deepEqual(await guest.next(), Buffer.of(i, 0, 255));
  assert.deepEqual(await host.next(), Buffer.of(7));
  await done(host, guest);
});

test("a code in small letters finds the room", async () => {
  const code = await newRoom();
  const host = await open(code.toLowerCase());
  assert.equal((await host.next()).code, code);
  await done(host);
});

test("a third player, a wrong token and an unknown code are refused", async () => {
  const { code, host, guest } = await pair();
  for (const [at, token, reason] of [[code, undefined, "full"], [code, "0".repeat(32), "bad_token"], ["ZZZZZZ", undefined, "no_room"], ["nope", undefined, "no_room"]]) {
    const p = await open(at, token);
    assert.deepEqual(await p.next(), { type: "refused", reason });
    assert.deepEqual(await p.closed, { code: 4001, reason });
  }
  host.send(Uint8Array.of(1));
  assert.deepEqual(await guest.next(), Buffer.of(1));
  await done(host, guest);
});

test("a player who comes back with the token takes the seat again", async () => {
  const { code, host, guest, guestSeat } = await pair();
  await done(guest);
  assert.deepEqual(await host.next(), { type: "peer", here: false });
  host.send(Uint8Array.of(1)); // the guest is away: thrown away
  const stranger = await open(code);
  assert.deepEqual(await stranger.next(), { type: "refused", reason: "full" });
  const back = await open(code, guestSeat.token);
  assert.deepEqual(await back.next(), guestSeat);
  assert.deepEqual(await back.next(), { type: "peer", here: true });
  assert.deepEqual(await host.next(), { type: "peer", here: true });
  host.send(Uint8Array.of(2));
  assert.deepEqual(await back.next(), Buffer.of(2));
  await done(host, back);
});

test("the token replaces a socket that still looks open", async () => {
  const { code, host, guest, seat } = await pair();
  const back = await open(code, seat.token);
  assert.deepEqual(await host.closed, { code: 4000, reason: "replaced" });
  assert.deepEqual(await back.next(), seat);
  assert.deepEqual(await back.next(), { type: "peer", here: true });
  // the guest hears of a new line, never of an absence
  assert.deepEqual(await guest.next(), { type: "peer", here: true });
  guest.send(Uint8Array.of(3));
  assert.deepEqual(await back.next(), Buffer.of(3));
  await done(back, guest);
});

test("a frame of 256 KB passes and a larger one closes the socket", async () => {
  const { host, guest } = await pair();
  host.send(new Uint8Array(256 * 1024));
  assert.equal((await guest.next()).length, 256 * 1024);
  host.send(new Uint8Array(256 * 1024 + 1));
  assert.deepEqual(await host.closed, { code: 1009, reason: "too_big" });
  assert.deepEqual(await guest.next(), { type: "peer", here: false });
  await done(guest);
});

test("a burst of 300 frames passes and a flood closes the socket", async () => {
  const { host, guest } = await pair();
  for (let i = 0; i < 300; i++) host.send(Uint8Array.of(1));
  for (let i = 0; i < 300; i++) assert.ok(Buffer.isBuffer(await guest.next()));
  for (let i = 0; i < 600; i++) host.send(Uint8Array.of(1));
  assert.deepEqual(await host.closed, { code: 4002, reason: "too_fast" });
  // what passed before the close arrived, then the absence, and nothing after it
  let m = await guest.next();
  while (Buffer.isBuffer(m)) m = await guest.next();
  assert.deepEqual(m, { type: "peer", here: false });
  await sleep(200);
  assert.equal(guest.got.length, 0);
  await done(guest);
});

test("a text message closes the socket", async () => {
  const { host, guest } = await pair();
  guest.ws.send("{}");
  assert.deepEqual(await guest.closed, { code: 1003, reason: "binary_only" });
  assert.deepEqual(await host.next(), { type: "peer", here: false });
  await done(host);
});

test("an empty room lives for its time to live, and an occupied one longer", async () => {
  const { code, host, guest, seat } = await pair();
  await done(guest);
  await sleep(TTL * 2); // the host is still here
  await done(host);
  const back = await open(code, seat.token); // within the time to live
  assert.equal((await back.next()).seat, "host");
  await done(back);
  await sleep(TTL * 2);
  const late = await open(code, seat.token);
  assert.deepEqual(await late.next(), { type: "refused", reason: "no_room" });
});
