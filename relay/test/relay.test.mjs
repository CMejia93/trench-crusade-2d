// BUILD-21: the relay, run by `wrangler dev` on this machine and talked to over real WebSockets. `npm test`; needs no Cloudflare account.
import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { setTimeout as sleep } from "node:timers/promises";
import { fileURLToPath } from "node:url";
import { unstable_startWorker } from "wrangler";

// wrangler otherwise fetches facts about the caller from Cloudflare, which a test has no use for.
process.env.CLOUDFLARE_CF_FETCH_ENABLED = "false";

const TTL = 1500;
const OPEN_TTL = 2500;
let worker;
let base;

before(async () => {
  worker = await unstable_startWorker({
    config: fileURLToPath(new URL("../wrangler.jsonc", import.meta.url)),
    bindings: { ROOM_TTL_MS: { type: "plain_text", value: String(TTL) }, OPEN_TTL_MS: { type: "plain_text", value: String(OPEN_TTL) } },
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

test("a text message from the guest closes the socket", async () => {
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

// APP-247: the list of open rooms.
const CARD = { name: "Ana", scenario: "claim-no-mans-land", table: "trenches", format: 700, protocol: 3, rules: "1.1" };
const say = (player, words) => player.ws.send(JSON.stringify(words));

async function rooms() {
  const res = await fetch(new URL("/open", base));
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("access-control-allow-origin"), "*");
  assert.equal(res.headers.get("cache-control"), "no-store");
  return (await res.json()).rooms;
}
const entry = async (code) => (await rooms()).find((r) => r.code === code);

/** The list hears of a change a moment after the players do. */
async function until(code, listed) {
  for (let i = 0; i < 50; i++) {
    const e = await entry(code);
    if (Boolean(e) === listed) return e;
    await sleep(20);
  }
  assert.fail(`${code} is ${listed ? "not in" : "still in"} the list`);
}

async function openRoom(card = CARD) {
  const code = await newRoom();
  const host = await open(code);
  const seat = await host.next();
  await host.next();
  say(host, { type: "open", card });
  return { code, host, seat, listed: await until(code, true) };
}

async function sit(code, host, token) {
  const guest = await open(code, token);
  const seat = await guest.next();
  assert.equal(seat.seat, "guest");
  await guest.next();
  assert.deepEqual(await host.next(), { type: "peer", here: true });
  return { guest, seat };
}

test("a room is listed once its host opens it, with its card, and gone when closed", async () => {
  const code = await newRoom();
  const host = await open(code);
  await sleep(200);
  assert.equal(await entry(code), undefined);
  say(host, { type: "open", card: CARD });
  assert.deepEqual(await until(code, true), { code, ...CARD });
  say(host, { type: "open", card: { ...CARD, table: "ruins" } });
  for (let i = 0; i < 50 && (await entry(code)).table !== "ruins"; i++) await sleep(20);
  assert.equal((await entry(code)).table, "ruins");
  say(host, { type: "close" });
  await until(code, false);
  await done(host);
});

test("the newest room comes first, and a renewal does not move it", async () => {
  const a = await openRoom();
  await sleep(20);
  const b = await openRoom();
  say(a.host, { type: "open", card: CARD });
  await sleep(200);
  const order = (await rooms()).map((r) => r.code).filter((c) => c === a.code || c === b.code);
  assert.deepEqual(order, [b.code, a.code]);
  await done(a.host, b.host);
});

test("a listed room is gone when a guest sits down and back when the guest leaves", async () => {
  const { code, host } = await openRoom();
  const { guest, seat } = await sit(code, host);
  await until(code, false);
  await done(guest);
  assert.deepEqual(await host.next(), { type: "peer", here: false });
  await until(code, true);
  // the seat went with the guest: another player has it, and the first one's token does not push them out
  const { guest: second, seat: secondSeat } = await sit(code, host);
  assert.notEqual(secondSeat.token, seat.token);
  const late = await open(code, seat.token);
  assert.deepEqual(await late.next(), { type: "refused", reason: "full" });
  await done(second);
  await host.next();
  // with the seat free again the old token is simply a new guest
  const { guest: again } = await sit(code, host, seat.token);
  await done(again, host);
});

test("a listed room is gone when the host's line breaks, and back with the host", async () => {
  const { code, host, seat } = await openRoom();
  await done(host);
  await until(code, false);
  const back = await open(code, seat.token);
  await until(code, true);
  await done(back);
});

test("a room whose host stops renewing leaves the list, and a renewal keeps it there", async () => {
  const a = await openRoom();
  const b = await openRoom();
  for (let i = 0; i < 4; i++) {
    await sleep(OPEN_TTL / 3);
    say(a.host, { type: "open", card: CARD });
  }
  await sleep(100);
  assert.ok(await entry(a.code));
  assert.equal(await entry(b.code), undefined);
  say(b.host, { type: "open", card: CARD });
  await until(b.code, true);
  await done(a.host, b.host);
});

test("the host removes the guest, in an open room and in a private one", async () => {
  // side by side: the local runtime takes ten seconds to finish a close that another player's message began
  await Promise.all([true, false].map(async (listed) => {
    const code = await newRoom();
    const host = await open(code);
    await host.next(); await host.next();
    if (listed) say(host, { type: "open", card: CARD });
    const { guest, seat } = await sit(code, host);
    say(host, { type: "free" });
    assert.deepEqual(await guest.next(), { type: "refused", reason: "removed" });
    assert.deepEqual(await host.next(), { type: "peer", here: false });
    if (listed) await until(code, true);
    const { guest: second } = await sit(code, host);
    const late = await open(code, seat.token);
    assert.deepEqual(await late.next(), { type: "refused", reason: listed ? "full" : "bad_token" });
    host.send(Uint8Array.of(5));
    assert.deepEqual(await second.next(), Buffer.of(5));
    assert.deepEqual(await guest.closed, { code: 4001, reason: "removed" });
    await done(second, host);
  }));
});

test("once closed, a room keeps the guest's seat through a broken line", async () => {
  const { code, host } = await openRoom();
  const { guest, seat } = await sit(code, host);
  say(host, { type: "close" });
  host.send(Uint8Array.of(1)); // after the close, so it has been read when this arrives
  assert.deepEqual(await guest.next(), Buffer.of(1));
  await done(guest);
  assert.deepEqual(await host.next(), { type: "peer", here: false });
  const { guest: back, seat: same } = await sit(code, host, seat.token);
  assert.deepEqual(same, seat);
  assert.equal(await entry(code), undefined);
  await done(back, host);
});

test("a private room whose guest is away can be opened, and the seat is free", async () => {
  const { code, host, guest } = await pair();
  await done(guest);
  await host.next();
  say(host, { type: "open", card: CARD });
  await until(code, true);
  const { guest: second } = await sit(code, host);
  await done(second, host);
});

test("a card is cut to size and keeps only its own fields", async () => {
  const long = "\u{1F480}".repeat(60);
  const { code, host, listed } = await openRoom({ ...CARD, name: `A\n\u0000\u202E${long}`, scenario: "s".repeat(90), table: "t".repeat(90), rules: "r".repeat(90), extra: "x" });
  assert.deepEqual(listed, {
    code, name: `A${"\u{1F480}".repeat(23)}`, scenario: "s".repeat(40), table: "t".repeat(40), format: 700, protocol: 3, rules: "r".repeat(20),
  });
  await done(host);
});

test("text from the host that is not one of the three closes the socket", async () => {
  const { name, ...nameless } = CARD;
  const bad = [
    "", "{", "null", "[]", '"open"', '{"type":"seat"}', '{"type":"open"}',
    JSON.stringify({ type: "open", card: nameless }), JSON.stringify({ type: "open", card: { ...CARD, format: 1.5 } }),
    JSON.stringify({ type: "open", card: { ...CARD, name: "\u00e9".repeat(1100) } }),
  ];
  for (const text of bad) {
    const code = await newRoom();
    const host = await open(code);
    host.ws.send(text);
    assert.deepEqual(await host.closed, { code: 1003, reason: "bad_text" }, text.slice(0, 60));
    assert.equal(await entry(code), undefined);
  }
});

test("text counts as a frame against the flood", async () => {
  const code = await newRoom();
  const host = await open(code);
  for (let i = 0; i < 600; i++) say(host, { type: "close" });
  assert.deepEqual(await host.closed, { code: 4002, reason: "too_fast" });
});

test("open and close sent back to back end unlisted", async () => {
  const code = await newRoom();
  const host = await open(code);
  for (let i = 0; i < 20; i++) {
    say(host, { type: "open", card: CARD });
    say(host, { type: "close" });
  }
  await sleep(500);
  assert.equal(await entry(code), undefined);
  await done(host);
});
