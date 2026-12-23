/**
 * BUILD-21: the relay of hosted matches (docs/plans/2026-12-18-app-105-hosted-network-match.md). It pairs the two WebSockets of a room and forwards
 * the game's binary frames between them without reading them. Text messages are the relay's own, and only it sends them.
 */
import { DurableObject } from "cloudflare:workers";

export interface Env {
  ROOMS: DurableObjectNamespace<Room>;
  /** How long a room outlives its last socket. */
  ROOM_TTL_MS: string;
}

/** No 0/O or 1/I: the players read the code to each other. 32 characters, so a random byte picks one evenly. */
const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const CODE = new RegExp(`^[${ALPHABET}]{6}$`);
const MAX_BYTES = 256 * 1024;
const BURST = 300;
const PER_SECOND = 60;

type Role = "host" | "guest";
/** Kept on each socket, so it survives hibernation. [gone]: the relay has let this socket go and takes nothing more from it. */
interface Seat { role: Role; gone?: boolean }
interface State { code: string; host?: string; guest?: string }

const random = (n: number) => crypto.getRandomValues(new Uint8Array(n));
const newCode = () => Array.from(random(6), (b) => ALPHABET[b % 32]).join("");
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
    const code = /^\/room\/([^/]+)$/.exec(url.pathname)?.[1]?.toUpperCase();
    if (code === undefined) return new Response("not found", { status: 404 });
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return new Response("WebSocket only", { status: 426 });
    // A code that cannot exist is answered here, without waking an object for it.
    if (!CODE.test(code)) return refuse("no_room");
    return env.ROOMS.get(env.ROOMS.idFromName(code)).fetch(request);
  },
} satisfies ExportedHandler<Env>;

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
    if (token !== null) {
      if (token === state.host) role = "host";
      else if (token === state.guest) role = "guest";
      else return refuse("bad_token");
    } else if (!state.host) role = "host";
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
    return new Response(null, { status: 101, webSocket: client });
  }

  override async webSocketMessage(ws: WebSocket, message: ArrayBuffer | string): Promise<void> {
    const seat = ws.deserializeAttachment() as Seat;
    if (seat.gone) return;
    // Never drop a frame and go on: the game counts on every one arriving in order. A socket that breaks a limit is closed.
    if (typeof message === "string") return this.kick(ws, 1003, "binary_only");
    if (message.byteLength > MAX_BYTES) return this.kick(ws, 1009, "too_big");
    if (!this.spend(ws)) return this.kick(ws, 4002, "too_fast");
    // With the other player away the frame is thrown away: the host sends the table again when they come back.
    for (const peer of this.seated(other(seat.role))) {
      try { peer.send(message); } catch { /* closing; its close event follows */ }
    }
  }

  override async webSocketClose(ws: WebSocket): Promise<void> {
    await this.left(ws);
  }

  override async webSocketError(ws: WebSocket): Promise<void> {
    await this.left(ws);
  }

  /** The room has had no socket for its whole time to live. */
  override async alarm(): Promise<void> {
    if (this.seated("host").length + this.seated("guest").length === 0) await this.ctx.storage.deleteAll();
  }

  private async left(ws: WebSocket): Promise<void> {
    this.buckets.delete(ws);
    const seat = ws.deserializeAttachment() as Seat;
    if (seat.gone) return;
    this.drop(ws, 1000, "", true);
    if (this.seated("host").length + this.seated("guest").length === 0) await this.expireLater();
  }

  private async kick(ws: WebSocket, code: number, reason: string): Promise<void> {
    this.drop(ws, code, reason, true);
    if (this.seated("host").length + this.seated("guest").length === 0) await this.expireLater();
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

const other = (role: Role): Role => (role === "host" ? "guest" : "host");
