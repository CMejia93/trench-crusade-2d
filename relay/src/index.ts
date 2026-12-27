/**
 * BUILD-21: the relay of hosted matches (docs/plans/2026-12-18-app-105-hosted-network-match.md). It pairs the two WebSockets of a room and forwards
 * the game's binary frames between them without reading them. Text messages are the relay's own; of the players only the host sends some (APP-247).
 */
import { DurableObject } from "cloudflare:workers";

export interface Env {
  ROOMS: DurableObjectNamespace<Room>;
  OPEN: DurableObjectNamespace<Directory>;
  /** How long a room outlives its last socket. */
  ROOM_TTL_MS: string;
  /** How long a room stays in the list of open rooms without its host renewing it. */
  OPEN_TTL_MS: string;
}

/** No 0/O or 1/I: the players read the code to each other. 32 characters, so a random byte picks one evenly. */
const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const CODE = new RegExp(`^[${ALPHABET}]{6}$`);
const MAX_BYTES = 256 * 1024;
const BURST = 300;
const PER_SECOND = 60;
const MAX_TEXT_BYTES = 2048;
const MAX_ENTRIES = 500;
const MAX_LISTED = 50;

type Role = "host" | "guest";
/** Kept on each socket, so it survives hibernation. [gone]: the relay has let this socket go and takes nothing more from it. */
interface Seat { role: Role; gone?: boolean }
/** What strangers see of an open room. */
interface Card { name: string; scenario: string; table: string; format: number; protocol: number; rules: string }
/** [open]: anyone may join. [listed]: the directory was last told to show the room. [seq]: grows with every call to the directory. */
interface State { code: string; host?: string; guest?: string; open?: Card; listed?: boolean; seq?: number }
type Words = { type: "open"; card: Card } | { type: "close" } | { type: "free" };

const random = (n: number) => crypto.getRandomValues(new Uint8Array(n));
const newCode = () => Array.from(random(6), (b) => ALPHABET[b % 32]).join("");
const directory = (env: Env) => env.OPEN.get(env.OPEN.idFromName("open"));
const newToken = () => Array.from(random(16), (b) => b.toString(16).padStart(2, "0")).join("");

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    // The web page lives on another origin and asks for a room with fetch.
    const cors = { "Access-Control-Allow-Origin": "*" };
    if (url.pathname === "/room") {
      if (request.method !== "POST") return new Response("POST only", { status: 405, headers: cors });
      for (let attempt = 0; attempt < 5; attempt++) {
        const code = newCode();
        if (await env.ROOMS.get(env.ROOMS.idFromName(code)).create(code)) return Response.json({ code }, { headers: cors });
      }
      return new Response("no free code", { status: 503, headers: cors });
    }
    if (url.pathname === "/open") {
      if (request.method !== "GET") return new Response("GET only", { status: 405, headers: cors });
      return Response.json({ rooms: await directory(env).list() }, { headers: { ...cors, "Cache-Control": "no-store" } });
    }
    const code = /^\/room\/([^/]+)$/.exec(url.pathname)?.[1]?.toUpperCase();
    if (code === undefined) return new Response("not found", { status: 404 });
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return new Response("WebSocket only", { status: 426 });
    // A code that cannot exist is answered here, without waking an object for it.
    if (!CODE.test(code)) return refuse("no_room");
    return env.ROOMS.get(env.ROOMS.idFromName(code)).fetch(request);
  },
} satisfies ExportedHandler<Env>;

/** The host's text, or null when it is not one of the three messages. */
function readWords(text: string): Words | null {
  if (text.length > MAX_TEXT_BYTES || new TextEncoder().encode(text).length > MAX_TEXT_BYTES) return null;
  let words: any;
  try { words = JSON.parse(text); } catch { return null; }
  if (words?.type === "close" || words?.type === "free") return { type: words.type };
  if (words?.type !== "open") return null;
  const c = words.card;
  if (![c?.name, c?.scenario, c?.table, c?.rules].every((s) => typeof s === "string")) return null;
  if (![c.format, c.protocol].every(Number.isSafeInteger)) return null;
  return {
    type: "open",
    card: { name: cut(c.name, 24), scenario: cut(c.scenario, 40), table: cut(c.table, 40), format: c.format, protocol: c.protocol, rules: cut(c.rules, 20) },
  };
}

/** Without control characters, half characters and the marks that turn the direction of the text around them. */
const cut = (s: string, max: number) =>
  Array.from(s.replace(/[\p{Cc}\p{Cs}\u2028-\u202E\u2066-\u2069]/gu, "").trim()).slice(0, max).join("");

/** Refused after the upgrade: a browser cannot read why an upgrade failed. */
function refuse(reason: "no_room" | "full" | "bad_token"): Response {
  const [client, server] = Object.values(new WebSocketPair());
  server.accept();
  server.send(JSON.stringify({ type: "refused", reason }));
  server.close(4001, reason);
  return new Response(null, { status: 101, webSocket: client });
}

export class Room extends DurableObject<Env> {
  /** Frames each socket may still send. In memory only: a room sleeps only after a silence long enough to fill every bucket again. */
  private buckets = new Map<WebSocket, { tokens: number; at: number }>();

  /** Opens the room; false when the code is taken. */
  async create(code: string): Promise<boolean> {
    if (await this.ctx.storage.get("room")) return false;
    await this.ctx.storage.put<State>("room", { code });
    await this.expireLater();
    return true;
  }

  /** `GET /room/<code>`, with `?token=` to take a seat back. */
  override async fetch(request: Request): Promise<Response> {
    const state = await this.ctx.storage.get<State>("room");
    if (!state) return refuse("no_room");
    const token = new URL(request.url).searchParams.get("token");
    let role: Role;
    if (token !== null && token === state.host) role = "host";
    else if (token !== null && token === state.guest) role = "guest";
    // An open room gives a seat away when its guest leaves: whoever left is then a new guest like any other.
    else if (token !== null && !state.open) return refuse("bad_token");
    else if (!state.host) role = "host";
    else if (!state.guest) role = "guest";
    else return refuse("full");
    const mine = (state[role] ??= newToken());
    await this.ctx.storage.put("room", state);
    await this.ctx.storage.deleteAlarm();

    // A socket still in the seat is a line its owner has given up, often one the network has not yet seen break.
    for (const old of this.seated(role)) this.drop(old, 4000, "replaced", false);
    const [client, server] = Object.values(new WebSocketPair());
    this.ctx.acceptWebSocket(server, [role]);
    server.serializeAttachment({ role } satisfies Seat);
    const others = this.seated(other(role));
    this.tell(server, { type: "seat", seat: role, code: state.code, token: mine });
    this.tell(server, { type: "peer", here: others.length > 0 });
    for (const peer of others) this.tell(peer, { type: "peer", here: true });
    await this.publish(state);
    return new Response(null, { status: 101, webSocket: client });
  }

  override async webSocketMessage(ws: WebSocket, message: ArrayBuffer | string): Promise<void> {
    const seat = ws.deserializeAttachment() as Seat;
    if (seat.gone) return;
    // Never drop a frame and go on: the game counts on every one arriving in order. A socket that breaks a limit is closed.
    if (typeof message === "string") {
      if (seat.role !== "host") return this.leave(ws, 1003, "binary_only");
      if (!this.spend(ws)) return this.leave(ws, 4002, "too_fast");
      const words = readWords(message);
      return words ? this.hear(words) : this.leave(ws, 1003, "bad_text");
    }
    if (message.byteLength > MAX_BYTES) return this.leave(ws, 1009, "too_big");
    if (!this.spend(ws)) return this.leave(ws, 4002, "too_fast");
    // With the other player away the frame is thrown away: the host sends the table again when they come back.
    for (const peer of this.seated(other(seat.role))) {
      try { peer.send(message); } catch { /* closing; its close event follows */ }
    }
  }

  override async webSocketClose(ws: WebSocket): Promise<void> {
    await this.leave(ws, 1000, "");
  }

  override async webSocketError(ws: WebSocket): Promise<void> {
    await this.leave(ws, 1000, "");
  }

  /** The room has had no socket for its whole time to live. */
  override async alarm(): Promise<void> {
    if (this.seated("host").length + this.seated("guest").length === 0) await this.ctx.storage.deleteAll();
  }

  /** What the host asks of the room. */
  private async hear(words: Words): Promise<void> {
    const state = await this.ctx.storage.get<State>("room");
    if (!state) return;
    if (words.type === "open") {
      state.open = words.card;
      if (this.seated("guest").length === 0) delete state.guest;
    } else if (words.type === "close") {
      delete state.open;
    } else {
      delete state.guest;
      for (const guest of this.seated("guest")) {
        this.tell(guest, { type: "refused", reason: "removed" });
        this.drop(guest, 4001, "removed", true);
      }
    }
    await this.ctx.storage.put("room", state);
    await this.publish(state, words.type === "open");
  }

  /** A socket is gone, or is closed here with [code] and [reason]. */
  private async leave(ws: WebSocket, code: number, reason: string): Promise<void> {
    this.buckets.delete(ws);
    if ((ws.deserializeAttachment() as Seat).gone) return;
    this.drop(ws, code, reason, true);
    if (this.seated("host").length + this.seated("guest").length === 0) await this.expireLater();
    const state = await this.ctx.storage.get<State>("room");
    if (!state?.open) return;
    if (state.guest && this.seated("guest").length === 0) {
      delete state.guest;
      await this.ctx.storage.put("room", state);
    }
    await this.publish(state);
  }

  /** Tells the directory when the room enters or leaves the list, and on every renewal. The players do not wait for it. */
  private async publish(state: State, renew = false): Promise<void> {
    const card = state.open && !state.guest && this.seated("host").length > 0 ? state.open : null;
    if (card ? state.listed && !renew : !state.listed) return;
    state.listed = card !== null;
    state.seq = (state.seq ?? 0) + 1;
    await this.ctx.storage.put("room", state);
    // A call that fails is made good by the host's next renewal, or by the entry's time to live.
    this.ctx.waitUntil(directory(this.env).set(state.code, state.seq, card).catch(() => {}));
  }

  /** Lets a socket go; [tellPeer] unless another socket takes its seat at once. */
  private drop(ws: WebSocket, code: number, reason: string, tellPeer: boolean): void {
    const seat = ws.deserializeAttachment() as Seat;
    ws.serializeAttachment({ ...seat, gone: true } satisfies Seat);
    this.buckets.delete(ws);
    try { ws.close(code, reason); } catch { /* already closed */ }
    if (tellPeer) for (const peer of this.seated(other(seat.role))) this.tell(peer, { type: "peer", here: false });
  }

  private seated(role: Role): WebSocket[] {
    return this.ctx.getWebSockets(role).filter((s) => s.readyState === WebSocket.OPEN && !(s.deserializeAttachment() as Seat).gone);
  }

  private spend(ws: WebSocket): boolean {
    const now = Date.now();
    const b = this.buckets.get(ws) ?? { tokens: BURST, at: now };
    b.tokens = Math.min(BURST, b.tokens + ((now - b.at) * PER_SECOND) / 1000) - 1;
    b.at = now;
    this.buckets.set(ws, b);
    return b.tokens >= 0;
  }

  private tell(ws: WebSocket, words: object): void {
    try { ws.send(JSON.stringify(words)); } catch { /* closing */ }
  }

  private expireLater(): Promise<void> {
    return this.ctx.storage.setAlarm(Date.now() + Number(this.env.ROOM_TTL_MS));
  }
}

/** [at]: the last renewal. [since]: when the room entered the list. Without a [card] the entry only remembers that the room left it. */
interface Entry { seq: number; at: number; since: number; card?: Card }

/** APP-247: the one list of open rooms. */
export class Directory extends DurableObject<Env> {
  private entries = new Map<string, Entry>();

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    void ctx.blockConcurrencyWhile(async () => { this.entries = await ctx.storage.list<Entry>(); });
  }

  /** Shows the room with [card], or takes it out with null. A call older than the last one heard ([seq]) came late and says nothing. */
  async set(code: string, seq: number, card: Card | null): Promise<void> {
    const now = Date.now();
    for (const [key, e] of this.entries) {
      if (this.fresh(e, now)) continue;
      this.entries.delete(key);
      void this.ctx.storage.delete(key);
    }
    const old = this.entries.get(code);
    if (old ? seq <= old.seq : this.entries.size >= MAX_ENTRIES) return;
    const entry: Entry = { seq, at: now, since: old?.card ? old.since : now, ...(card && { card }) };
    this.entries.set(code, entry);
    await this.ctx.storage.put(code, entry);
  }

  /** The newest first. */
  async list(): Promise<({ code: string } & Card)[]> {
    const now = Date.now();
    return [...this.entries]
      .filter(([, e]) => e.card && this.fresh(e, now))
      .sort(([, a], [, b]) => b.since - a.since)
      .slice(0, MAX_LISTED)
      .map(([code, e]) => ({ code, ...e.card! }));
  }

  private fresh(e: Entry, now: number): boolean {
    return now - e.at < Number(this.env.OPEN_TTL_MS);
  }
}

const other = (role: Role): Role => (role === "host" ? "guest" : "host");
