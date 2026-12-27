# APP-247: a list of open rooms, so a match needs no code (plan)

Written against bc1102a (planning conversation). No code changed or run. Christian, 2026-12-27: "Open lobby list", chosen over an invite link and quick match.

**Lane, model, size:** [THREAD] [Opus], 60-90 min Active, two parts, a pull request each, no gate. Compare BUILD-21 (18 min), APP-108 (87 min) and APP-109 (57 min).
**Waits:** none. Part 1 is merged and deployed before part 2 is merged: today's relay closes a socket that sends it text. No `PROTOCOL` change: no frame of the game changes.
**Collisions checked (bc1102a):** open PRs 291 (SCENARIOS-29), 287 (SCENARIOS-35), 279 (SCENARIOS-25), 147 (APP-167): `en.json` and `es.json`, other keys, ordered. PRs 293 (MOVE-24), 264 (APP-242), 146 (APP-164): docs only. Every other item of 03 and every finding: no `Online*.kt` or `relay/` file. No unmerged branch on GitHub has a commit of its own on those files since 2026-12-23. Work not pushed from the PC cannot be seen from here.

## Decided
1. **The host chooses who can join:** "Only with the code" or "Anyone". The choice is remembered; the first time it is "Only with the code", since "Anyone" shows the host's name to strangers. It can be changed in the room until the match starts. An open room keeps its code, Share and QR.
2. **A room is in the list only while** it is open, its host is connected, nobody has the second seat and the match has not started.
3. **Join shows the list above the code field.** A row: host's name, scenario, table, format. A tap picks the room and sets the format, so the warband picker offers lists that may play it; "Join the room" enters. The code field stays for private rooms.
4. **The host can remove the other player** before the start, in any room, also one who has not sent a list yet.
5. **In an open room a guest who leaves gives up the seat** and the room is listed again. In a private room the seat stays theirs, as today.
6. **Not here:** accounts, chat, blocking (a removed player can join again; the host then turns "Anyone" off), quick match, a limit on rooms made per address.

## Part 1: the relay (`relay/`; needs only Node, so it can run in the cloud)
1. **Text from the host** in `Room.webSocketMessage`, JSON of at most 2 KB, counted by `spend` like a frame. Text from a guest, larger, unreadable or of another type closes the socket with 1003, as now.

| Message | What it does |
|---|---|
| `{"type":"open","card":{"name","scenario","table","format","protocol","rules"}}` | opens the room to all, or renews its entry |
| `{"type":"close"}` | takes it out of the list; both seats stay with their tokens |
| `{"type":"free"}` | the guest gets `{"type":"refused","reason":"removed"}` and is closed with 4001; its token no longer counts |

   Card: `name` up to 24 characters, `scenario` 40, `table` 40, `rules` 20, control characters removed; `format` and `protocol` whole numbers. Only these fields are kept.
2. **`State.open`** (the card) in the room's storage. While it is set: a guest's socket that goes frees `State.guest`; a token that is no longer a seat's is a new guest when the seat is free, and `full` when it is not (not `bad_token`).
3. **`class Directory`**, one Durable Object (`idFromName("open")`), an entry per room in its storage. In `wrangler.jsonc`: the binding `OPEN` and a new migration `{"tag":"v2","new_sqlite_classes":["Directory"]}`; `v1` is not touched.
   - `Room` calls it after every change that can alter decision 2 (open, close, free, a seat taken, a socket gone), only when the answer changed or the host renews.
   - Each call carries the room's own growing number, kept in its storage, and the directory ignores one lower than it has seen: calls to another object can overtake each other. A removal is therefore kept as an entry without a card.
   - An entry not renewed for 150 s (`OPEN_TTL_MS`) is not listed, and is deleted at the next write. At most 500 entries; past that a new one is not listed.
4. **`GET /open`**: `{"rooms":[{"code", ...card}]}`, newest first, at most 50, with the CORS header and `Cache-Control: no-store`.
5. `relay/README.md`: the messages, the list and its limits. "Keeps no game data" there becomes what a card holds.

**Tests, failing first** (`relay.test.mjs`, with a short `OPEN_TTL_MS`): a room is not listed until opened, then with its card; gone when a guest sits down, back when the guest leaves; gone when the host's line breaks or it closes; not listed after the time without renewal; the guest removed gets `removed`, its old token does not displace the next guest, and the host hears `peer` false; an open room's stale token gets the free seat, or `full`; in a closed room a guest's token still takes the seat back; long and extra fields cut; text from a guest, or text that is not one of the three, closes with 1003; open and close sent back to back end unlisted.

Commit: `APP: APP-247 part 1, the relay lists open rooms`. After the merge: the deploy is green and `GET https://tc-relay.trench2d.workers.dev/open` answers.

## Part 2: the app (Android and web together, all in `commonMain` but the sockets)
1. **`OnlineLine.kt`:** `Socket.say(words)` for text; `RelayLine` passes it on; `Relay.openRooms(done: (List<OpenRoom>?) -> Unit)`, null when it cannot be reached. `OpenRoom` and its reader live here: a room with an unknown scenario or format is left out, and names are cut and cleaned again. The two platforms: `OnlineRelay.android.kt` (OkHttp), `OnlineRelay.web.kt` (fetch, WebSocket).
2. **`OnlineHost`:** `HostPlan.open`, and `open` as state with a setter. It sends `open` on every new line while there is no match, on a change, and every 60 s from the once-a-second loop (it renews the entry). `start()` sends `close` **before** `table.begin`, and a new line with a match under way sends it again when the room was open: else a guest whose line breaks in the match would lose the seat. `remove()` sends `free`.
3. **`OnlinePlay.refused`:** `removed` has its own text, and forgets the kept seat (`OnlineStore.saveSeat` with null).
4. **`OnlineScreen.kt`, hosting:** two buttons under the table and edge, tags `online.private` and `online.public`, with one line saying that others see your name; the same two in `HostRoom` until the start. "Remove" (`online.remove`) when `room.peer`, with or without a list.
5. **`OnlineScreen.kt`, joining:** the list (`online.rooms`, rows `online.room.<code>`), asked for on opening, then every 10 s while Join is shown and the app is in front, and by a refresh button. Four states: loading, rooms, none open, not reachable (the code field works in all of them). Rooms of another `PROTOCOL` or `rulesVersion` are not shown, only counted. A tap sets `code` and `st.ducats`; a picked room that leaves the list is let go, with a line saying so. A `full` answer returns to the list.
6. `OnlineStore`: the last choice of who can join.
7. **Texts**, in `en.json` and `es.json`, under `ui.online.`:

| Key | English | Spanish |
|---|---|---|
| `who` | Who can join | Quién puede unirse |
| `who.code` | Only with the code | Solo con el código |
| `who.anyone` | Anyone | Cualquiera |
| `who.note` | Everyone sees your name and this match in the list of open rooms. | Todos ven tu nombre y esta partida en la lista de salas abiertas. |
| `remove` | Remove this player | Expulsar a este jugador |
| `removed` | The host removed you from the room. | El anfitrión te expulsó de la sala. |
| `rooms` | Open rooms | Salas abiertas |
| `rooms.none` | No open rooms right now. Host one, or join with a code. | No hay salas abiertas ahora. Crea una o únete con un código. |
| `rooms.failed` | The list cannot be loaded. You can still join with a code. | No se puede cargar la lista. Aún puedes unirte con un código. |
| `rooms.other` | {n} more with another version of the app | {n} más con otra versión de la app |
| `rooms.gone` | That room is no longer open. | Esa sala ya no está abierta. |
| `rooms.refresh` | Refresh | Actualizar |

   Changed: `note` to "Host a match or join one" / "Crea una partida o únete a una"; `needCode` to "Pick a room or type its code" / "Elige una sala o escribe su código".

**Tests, failing first** (the fake relay learns the three messages and the list):
- `OnlineLineTest`: text goes out in order with the frames; the reader of the list with an unknown scenario, an unknown format, long names and broken JSON.
- `OnlineRoomTest`: an open room is listed, joined without typing a code and played; it leaves the list at the start, and a guest whose line breaks in the match comes back to its seat; a guest who leaves before the start makes room for another, who can play; a removed guest reads why, and the host can take another; a private room is never listed; changing it in the room lists and unlists it.
- The screen in Spanish, upright and sideways, with no rooms, three, and fifty of the longest names: nothing cut, "Join the room" reachable, a tap sets the format, a room that goes lets the pick go, the code field works with the list not reachable.

Commit: `APP: APP-247 part 2, open rooms in Play online`.

## Tests to run
Part 1: `npm run check`, `npm test`, CI (`relay.yml`). Part 2: `python tools/quicktest.py --run` (the catalogs), `:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. No slow classes: nothing in the rules changes. In the final report: Join with three rooms at 360 x 640 and 1280 x 800.

**Cost on Cloudflare's free plan** (100,000 requests a day, the plan of APP-105): a player looking at the list asks 360 times an hour, a waiting host renews 60 times an hour. Write in the Outcome if the dashboard shows otherwise.

**Phone test:** none of its own; one step added to 07 "APP-109": the browser hosts with "Anyone", the phone finds the room in the list and joins it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-27T08:09:40-05:00 | 2026-12-27T08:28:21-05:00 | 19m | PR 303, PR 304 | done; stale check: small drift (no online or relay file) |

Started 2026-12-27T08:09:40-05:00 · Resolved 2026-12-27T08:28:21-05:00 · Elapsed 19m · Active 19m

## Outcome (2026-12-27)

**Intent.** Two players who do not know each other can meet: the host opens the room to anyone, and the other picks it from a list instead of typing a code.

**Applied solution.** Part 1 (PR 303, deployed before part 2): the relay's `open`, `close` and `free`, the `Directory` object and `GET /open`; 12 new relay tests. Part 2 (PR 304): `OpenRoom`, `Relay.openRooms`, `OnlineHost.admit` and `remove`, the list and the choice in `OnlineScreen`; tests in `OnlineLineTest` and `OnlineRoomTest` (`ONLINE_PNG=<folder>` keeps pictures of the screens). Differences from the plan:
- The host tells the relay how the room stands on every new line, `close` for a private room or a match under way included, not only when the room was open: a choice changed while the line was down, or a match resumed after the app closed, needs no memory of what was sent.
- Opening a private room whose guest is away frees that guest's seat, or the room could never be listed.
- Bad text from the host closes the socket with 1003 `bad_text`; text from a guest stays `binary_only`.
- After `full` or `removed` the reason is shown first; Close goes back to Join and its list.
- Any refusal but `full` forgets the kept seat, not only `removed`: a stale token was refused again on every try.

**Changed after the merge (Christian, 2026-12-27).** Rooms of another version of the game (`PROTOCOL` or rules) are not even counted: the line `rooms.other` is gone.

**Known limit.** A guest who left an open room that the host then made private is told once that there is no such room; the second try with the code works.

**Left out.** Nothing of the plan. Cloudflare's use has not been read in the dashboard. **Phone test:** APP-109, step 5.
