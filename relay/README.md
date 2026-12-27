# tc-relay: the room server of hosted matches

BUILD-21 (`docs/plans/2026-12-18-app-105-hosted-network-match.md`). A Cloudflare Worker with one Durable Object per room. It pairs the two WebSockets of a room and
forwards the game's frames between them without reading them. It knows no rules and keeps no game data: only a room's code, its two seat tokens and,
while the room is open to anyone, its card in the list of open rooms (APP-247): the host's name, scenario, table, format and version.

## Run and test
Needs Node 22 or later; no Cloudflare account.

```
cd relay
npm ci
npm run check    # types
npm test         # the tests, against a local Worker
npm run dev      # a relay on http://127.0.0.1:8787; add -- --ip 0.0.0.0 to reach it from a phone on the same network
```

## What a client does
1. To host, `POST /room` answers `{"code":"ABC234"}`: six characters, no 0, O, 1 or I.
2. Each player opens a WebSocket on `/room/<code>` (either case). The first is the host, the second the guest.
3. To take a seat back after the line broke or the app closed, open `/room/<code>?token=<token>`. Keep the token and the code with the match: without it the room is full.

**Binary messages** are frames of the game, forwarded as they are and in order. A frame for a player who is away is thrown away.

**Text messages** are the relay's own words. Of the players only the host sends some (next section).

| Message | When |
|---|---|
| `{"type":"seat","seat":"host" or "guest","code":"...","token":"..."}` | first, on every connection |
| `{"type":"peer","here":true or false}` | second, and whenever the other player arrives or leaves |
| `{"type":"refused","reason":"no_room", "full" or "bad_token"}` | the only message; the socket then closes with 4001 |
| `{"type":"refused","reason":"removed"}` | the host removed this guest; the socket then closes with 4001 |

**The relay closes a socket** with a code and a reason: 1003 `binary_only` (a text message from the guest) or `bad_text`
(one from the host that is not in the table below), 1009 `too_big` (over 256 KB), 4000 `replaced` (the token was used on a
newer socket), 4002 `too_fast` (more than 300 at once, or more than 60 a second for long). It never drops a frame and goes on.

## Open rooms (APP-247)
A room is private until its host opens it. The host sends JSON text of at most 2 KB; each message counts as a frame.

| Message | What it does |
|---|---|
| `{"type":"open","card":{"name","scenario","table","format","protocol","rules"}}` | anyone may join; sent again, it renews the entry |
| `{"type":"close"}` | only the code lets a player in; both seats stay with their tokens |
| `{"type":"free"}` | removes the guest, whose token no longer counts; in any room |

In a card `name` holds up to 24 characters, `scenario` and `table` 40, `rules` 20, without control characters; `format` and `protocol` are whole numbers. Nothing
else is kept.

`GET /open` answers `{"rooms":[{"code", ...card}]}`, the newest first, at most 50. A room is there only while it is open, its host is connected and nobody has the
second seat. The host renews it: after 150 seconds without (`OPEN_TTL_MS` in `wrangler.jsonc`) it is not listed. The list holds at most 500 rooms.

In an open room a guest who leaves gives up the seat, and an old token is a new guest: seated when the seat is free, `full` when it is not. So the host sends `close`
when the match starts: from then on each seat waits for its owner.

A room is forgotten 30 minutes after its last socket closes (`ROOM_TTL_MS` in `wrangler.jsonc`).

## Deploy
A push to `main` that changes `relay/` runs `.github/workflows/relay.yml`: the tests, then `wrangler deploy` with the GitHub secrets `CLOUDFLARE_API_TOKEN` and
`CLOUDFLARE_ACCOUNT_ID`. Without them it says so and stays green. The token never goes into a chat, a file or a commit. The address is
`https://tc-relay.trench2d.workers.dev` (`relayUrl` in `gradle.properties`).
