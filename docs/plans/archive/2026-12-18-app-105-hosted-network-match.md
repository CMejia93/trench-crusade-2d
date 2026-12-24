# APP-105 to APP-109, BUILD-21: hosted matches over the network (plan)

Written against commit 48b0027 (2026-12-18, planning conversation in the Claude Code project). No code changed.

**Asked (Christian, 2026-12-18):** a new backlog plan for a hosted match over the network: one player hosts, another joins, and they play a match against each other.

**Items, lanes, models and sizes** (one ID per item so the queue can order them; each runs in its own thread):

| ID | Lane | Model | Size | What |
|---|---|---|---|---|
| APP-105 | [THREAD] | [Opus] | 4-6 h | Two seats in `InteractiveSession`: both sides answered by people, views per side (local pass-and-play as a by-product) |
| APP-106 | [THREAD] | [Opus] | 5-7 h | Wire protocol in `:engine`: serializable prompts, answers, views and events; host and client over a `Transport`; in-memory transport tests |
| APP-107 | [THREAD] | [Opus] | 4-6 h | Sync, reconnect, host resume, verifiable dice, timeouts, remote previews |
| BUILD-21 | [THREAD] | [Sonnet] | 2-3 h + gate | The relay: a tiny WebSocket room server (no game rules), deployed |
| APP-108 | [THREAD] | [Opus] | 5-7 h | Android: Play online (Host / Join with a room code), lobby, the match screen on a remote session, phone check on two phones |
| APP-109 | [THREAD] | [Opus] | 8-12 h, gated | Web joiner (also how iOS players join, in Safari): a browser page that draws the 2D map from the protocol and answers prompts |

Estimates compare with Active times of multi-phase engine items (APP-64's phases, APP-13's phases). The model tag of each item is also the tag of each of its steps unless a step says otherwise.

## Today (48b0027)
- `play/InteractiveSession.kt` runs one game on its own `game` thread. The rules (`Game(state, players).play(rng)`) call a `Player` for every choice; the session's inner `Human` player turns each call into a `Prompt` (about 50 kinds, lines 338-497), `publish`es it with a `ViewState` snapshot and blocks in `ask(p, valid)` until the UI calls one of the answer functions (`act`, `chooseModel`, `deploy`, `evade`, `spendOnAttack`, ... lines 650-734), which only `offer` an `Any` to a queue. `ask` drops any answer its `valid` check refuses. **This is already a host-authoritative loop**: the rules and the dice stay on the game thread and every answer is checked by the engine.
- **One human seat only.** `players = Array(2) { if (it == humanSide) Human() else HeuristicAi(aiStyle) }` (line 595); `state.multiStepSide = humanSide`; `Deployment.run(..., humanSide, ..., choiceSide = humanSide)`. `snapshotNow()` (1085-1115) builds the view for `humanSide` (`mine`, `vpMine`, `objectiveOwners` 0/1, hidden charges shown only to `humanSide`, SIM-12).
- **Answers are untyped** (`Any`: `ModelState`, `Action`, `Pos`, `Int`, `Boolean`, `Pair`, `SinPayment`, ...). `Step` / `toStep` / `fromStep` (1153-1165) already turn the model objects into ids for the undo record, and **`undone()` replays a game from its seed and the list of `Step`s** (1173-1190): the engine is deterministic from (warbands, scenario, seed, answers). That record is the basis for resync, host resume and dice verification below.
- **Synchronous queries** the screen makes while you aim or drag: `dragTo`, `routeFor`, `routeTests`, `routeNotes`, `preview`, `previewPoint`, `pointWeapons`, `coverFrom`, `deploySnap`. They read the live `GameState`.
- **Animation pacing:** `fxListener` / `endListener` / `diceListener` make the game thread wait for the screen (`skipFx`, `skipPause`, `skipDice`).
- `:engine` already depends on `kotlinx-serialization-json` 1.7.3 (`MapIo.kt` has `@Serializable` map DTOs, so the table can be sent as it is). The app has the INTERNET permission; there is no networking code. The app makes sessions in `Setup.kt:99` and `QuickMatchUi.kt:62`.
- There is no iOS app. `web/engine.js` is an odds-only JS port for the calculator, not the simulator.

## Decisions taken (recommended; Christian may change any of them, each is noted where it bites)
1. **The host's device runs the game.** The joiner's device is a thin client: it gets views and prompts, sends answers, and never holds the `GameState`, the seed or the dice. This is what "one player hosts" asks for, needs no game server, and reuses `InteractiveSession` as it is. (Alternative for later: run the same `:engine` on a JVM server so neither player hosts; the protocol below works unchanged for that.)
2. **Transport: WebSocket through a small relay**, with rooms joined by a 6-character code. Phones behind mobile networks and browsers cannot accept incoming connections, so a direct host socket only works on the same Wi-Fi, and a web page served over https cannot open a plain `ws://` to a phone on the LAN. A relay works for Android, iOS (through the web joiner) and web alike, over `wss://`. The relay only forwards frames between the two sockets of a room; it knows no rules. Recommended host: Cloudflare Workers with one Durable Object per room and WebSocket Hibernation (the free plan covers SQLite-backed Durable Objects and 100,000 requests a day, checked 2026-12-18 on developers.cloudflare.com; re-check before BUILD-21). Fallback: the same relay as a small Ktor app on any JVM host. **Gate on BUILD-21:** Christian creates the Cloudflare account and the Worker's name; agents never create accounts or hold keys.
3. **Platforms, in order:** Android hosts and joins (APP-108); then a web joiner page, which is also the iOS answer (APP-109, gated: Christian confirms after two Android phones have played). Hosting from web or iOS would need the engine there (Kotlin Multiplatform JS/Wasm build of `:engine`, or decision 1's server); not planned here.
4. **Undo is off in network matches** (it rewinds both players). Restart becomes "offer a rematch", which the other player accepts.
5. **Anti-cheat, basic and honest about its limit:** the joiner cannot cheat (every answer goes through the host's `ask(valid)`; the joiner never sees the seed or hidden state; the host checks the joiner's warband with `Rosters.validate`). The host could cheat (it runs the game), so the dice are made verifiable: commit-reveal of the seed (APP-107 step 3), and after the match the joiner's app replays the record and checks it. A modified host app is not stopped by this, only detected after the game for the dice; full protection needs decision 1's server and is out of scope.
6. **Hidden information:** Trench Crusade lists and the table are open; the hidden parts are the dice to come (the seed), SIM-12 hidden charges, and anything a future rule marks secret. Each view is built for one side on the host; nothing for the other side's eyes is ever serialized to the joiner.
7. **No accounts, no matchmaking, no chat:** a room code shared by the players themselves (share sheet / QR on Android). A display name typed in the lobby.

## APP-105 [THREAD] [Opus], 4-6 h: two seats in the session
Goal: the session can have both sides answered by people, each side with its own prompts and views, with no networking yet.
1. `Seat` per side: `InteractiveSession(..., seats = Seats(human = setOf(0)))` keeps today's behaviour (one human, one AI); `setOf(0, 1)` makes both human. `players` becomes `Human(side)` per human seat; `HeuristicAi` for the rest. Keep the old constructor shape working (defaults) so `Setup.kt`, `QuickMatchUi.kt` and every test compile unchanged.
2. Every `Prompt` gets the side it is addressed to (`Prompt.seat`, from the `Player` call's model or side; `Watching` for the other seat). `ask` accepts answers only for the open prompt's seat: answer functions take a `seat` (default `humanSide`). Both seats can never have a prompt open at once (the rules ask one thing at a time); the other seat sees `Prompt.Watching`.
3. Views per side: `snapshotFor(side)` replaces `snapshotNow()`'s use of `humanSide` (`mine`, VP, objective owners, hidden charges, the Black Heart flag, `coverMarks` only for the asker's active model). `view` stays the human seat's for the one-seat case; add `viewFor(side)`.
4. `multiStepSide`: today one side; make it a set or apply it per active side when both are human (`GameState.kt:677`, the only state field touched; it stays in `GameState.kt`). `Deployment.run`'s `humanSide` / `choiceSide`: both seats deploy manually and answer their own choices.
5. Undo with two seats: off (`canUndo` false), decision 4.
6. Optional app touch (small, Sonnet-sized, only if time allows): "Pass and play" in Setup with a "hand the phone to <player>" curtain between seats. If left out, write it as a 06 finding.
7. Tests: `TwoSeatSessionTest`: a whole game with two scripted seats (answers from `HeuristicAi` through each seat's answer functions) ends with `GameOver`; an answer from the wrong seat is ignored; side 1's view never contains side 0's hidden charges; the one-seat sessions behave as before (the existing interactive tests stay green). Mark the whole-game case `@Tag("slow")` if it plays more than a handful of games.
Commit: `APP: APP-105 two seats in the interactive session`.

## APP-106 [THREAD] [Opus], 5-7 h: the wire protocol (⛓ waits for APP-105: built on its seats and per-side views)
Goal: everything a seat sees and answers crosses a byte stream; a whole game plays between a host and a client over an in-memory transport.
1. `play/net/Protocol.kt`, `@Serializable`, versioned (`PROTOCOL = 1`, refused on mismatch with a clear message):
   - **Host to client:** `Hello(version, matchId, seat, rosters, scenario, map as MapDto)`, `View(seq, ViewDto)`, `Ask(seq, promptId, PromptDto)`, `FxEvent(seq, FxDto)`, `EndNoteEvent`, `DiceEvent`, `QueryReply`, `GameOver(summary, record?)`, `Error`.
   - **Client to host:** `Join(version, name, roster)`, `Answer(promptId, AnswerDto)`, `Query(id, QueryDto)`, `FxDone(fxId)`, `Ack(seq)`, `Leave`.
   - DTOs mirror `ViewState`, `ModelView`, each `Prompt` kind and each answer, with models as ids (never `ModelState`), `Action` as a sealed DTO. Generate nothing by hand twice: one mapping file each way, and a test that every `Prompt` subclass has a DTO (reflection over the sealed subclasses, like `ModelProfileTest`'s coverage rule) so a new prompt kind fails the build until it is mapped.
   - Text: views carry the host's resolved strings today; send keys plus arguments where `Tr` makes them, so a Spanish joiner sees Spanish with an English host (APP-64 L2 made engine text go through `Tr`). Where a string is not keyed yet, send the text and list it as a 06 finding.
2. `Transport` interface (`send(bytes)`, `onMessage`, `onClose`, `close`) and `LoopbackTransport` for tests. JSON frames first (readable while debugging); size is small (a view is a few KB). Compression only if APP-108's phone check shows it is needed.
3. `HostSeat`: attaches to a seat of an `InteractiveSession`, forwards that seat's prompts, views and events, and turns `Answer`s into the seat's answer calls. The session's `ask(valid)` stays the only judge; an answer for a closed `promptId` is dropped. `RemoteSession` on the client: exposes the same read surface the screen uses (`view`, `prompt`, listeners) and the same answer functions, sending them as `Answer`s.
4. A `GameDriver` interface in `play/` with what `GameScreen` needs (view, prompt, listeners, answer functions, queries, skip calls), implemented by `InteractiveSession` (local) and `RemoteSession` (network), so APP-108 swaps one for the other. Do it here, in the engine, with no app change yet beyond compiling.
5. Tests: `ProtocolRoundTripTest` (every DTO encodes and decodes equal; every prompt kind mapped); `LoopbackMatchTest`: a host with seats 0 and 1 both remote, two `RemoteSession`s answered by scripted AIs, plays whole games to `GameOver` with the same result as the same seed played locally (`@Tag("slow")` for the multi-game set, one quick game in the quick suite, TEST-4 style); a forged answer (illegal move, another seat's model, a stale `promptId`) is ignored and the game goes on.
Commit: `APP: APP-106 network protocol, host seat and remote session`.

## APP-107 [THREAD] [Opus], 4-6 h: sync, reconnect, resume, fair dice (⛓ waits for APP-106: same files)
1. **Sequence and resync:** every host frame has `seq`; the client acks. On reconnect the client sends its last `seq`; the host answers with a fresh `View` and the open `Ask` (state, not a replay of missed events: animations missed while away are skipped, the log shows them). Simple and robust; no event buffer beyond the last frame.
2. **Host resume:** the host writes the match record (rosters, scenario, seed, `Step`s, the seat names) after each answer, to the app's files (an engine-side `MatchRecord` serializable class; the app chooses the path). After the host app is killed, "Resume" rebuilds the session with `replay` (the undo mechanism) and reopens the room with the same code. Test: a record cut at a random answer replays to the same `ViewState` as the live game had there.
3. **Verifiable dice (decision 5):** the seed is `SHA-256(hostSecret || joinerNonce)` truncated to a `Long`. The host sends `SHA-256(hostSecret)` in `Hello` before the joiner sends `joinerNonce` in `Join`; the game starts only then. `GameOver` carries the record and `hostSecret`; the client recomputes the seed, replays the record headless (`InteractiveSession(replay = ...)`, no prompts) and checks the final `ViewState` (models, statuses, VP) equals what it was shown. Mismatch: "This match's dice could not be verified." Test: honest record verifies; a changed step or seed fails.
4. **Timeouts and leaving:** a seat's socket gone for more than 2 minutes (setting) offers the other player "Wait / Claim the win"; `Leave` concedes. Heartbeat ping every 15 s. No turn timer (decision: casual play; add later if asked).
5. **Animation pacing:** the host never waits on the remote client longer than the action's own `ms` (its local `fxListener` wait stays as it is for the host's own screen); `FxDone` only shortens it. The joiner plays animations from `FxEvent` as they come; if it falls behind it jumps to the latest `View`.
6. **Remote queries:** `PickAction` already carries `moveCells`, `dashCells`, `retreatCells`, budgets and options, so the joiner draws legal cells and targets locally. The drag ruler (`dragTo`, `deploySnap`) and the previews (`routeTests`, `routeNotes`, `previewPoint`, `preview`, `coverFrom`) go as `Query` frames, at most one in flight, the latest replacing a pending one (a drag sends while moving and the reply moves the ghost). Each query is answered only for the asker's seat and only with what that seat may see. If phone tests show the drag feels slow, the follow-up is to ship the `Board` (already in `Hello` as `MapDto`) and compute the snap locally; noted, not planned.
Commit: `APP: APP-107 resync, host resume, verifiable dice`.

## BUILD-21 [THREAD] [Sonnet], 2-3 h (gate: Christian creates the Cloudflare account and names the Worker; agents never create accounts or hold keys)
1. `relay/` at the repo root: a Cloudflare Worker (TypeScript) with one Durable Object per room. `POST /room` makes a 6-character code (no 0/O/1/I), returns it; `GET /room/<code>` upgrades to WebSocket; the first socket is the host, the second the joiner, a third is refused. Frames are forwarded as they are; the relay reads nothing in them.
2. Limits: frame size 64 KB, 20 frames per second per socket, room expires 30 minutes after both sockets are gone (so the host can resume), at most one active room per host connection. WebSocket Hibernation so idle rooms cost nothing.
3. A reconnect with the room code and the seat's token (random, given in the first frame by the relay) takes the seat back.
4. Tests with the Worker's local test runner (Miniflare / `wrangler dev`): two sockets relay both ways, a third is refused, a reconnect takes its seat. `relay/README.md` with deploy steps for Christian (`wrangler deploy`, run by him).
5. CI: a separate job runs the relay tests only when `relay/` changes (BUILD lane rules in 05).
Commit: `BUILD: BUILD-21 WebSocket relay for hosted matches`.

## APP-108 [THREAD] [Opus], 5-7 h (⛓ waits for APP-107 and BUILD-21: the app connects to the deployed relay)
1. `WebSocketTransport` on Android (OkHttp WebSocket; add the dependency to `app/` only) with the relay URL in `BuildConfig`.
2. Main menu: **Play online** > **Host a match** (pick your warband from saved rosters, scenario, then a room code with Share and a QR code) / **Join a match** (type or scan the code, pick your warband). Lobby: both names and warbands (open lists, decision 6), the host's `Rosters.validate` result on the joiner's list, Start on the host when both are ready.
3. `GameScreen` takes a `GameDriver` (APP-106) instead of an `InteractiveSession`; local games pass the session as before. Network-only UI: a connection banner (reconnecting / opponent away, with "Wait / Claim the win"), Undo hidden, "Offer rematch", Concede in the ☰ menu. While the other player acts, the screen shows their actions as it shows the AI's today.
4. Host resume: on start-up, a saved unfinished hosted match offers "Resume".
5. Strings in both catalogs (English, Spanish; APP-64's rules).
6. Tests: app compile; an engine test that `GameDriver` from a `RemoteSession` drives the same prompt sequence as the local session for a scripted game. 07: a phone-only test "APP-108: two phones, one hosts and one joins over mobile data, play to turn 2, kill the host app and resume, kill the joiner's connection and reconnect; note the drag-ruler lag".
Commit: `APP: APP-108 host and join a match over the network`.

## APP-109 [THREAD] [Opus], 8-12 h (gate: after APP-108's phone check passes, Christian confirms he wants web and iOS joining; ⛓ waits for APP-108)
1. `web/play.html` (+ `web/play.js`): joins a room by code, draws the 2D map from `MapDto` and `ViewDto` (canvas, the 2D board's look in plain shapes and the sprites already in `app/src/main/assets/sprites/`), and answers every prompt kind from its DTO with a generic card (title, choices, cells to tap). Plain JS like `engine.js`, no build step, so it can be served from GitHub Pages; the protocol test fixtures from APP-106 are checked by a `node` test like `tools/test_engine_js.cjs`.
2. iOS: the same page in Safari, added to the Home Screen (a web app manifest). No native iOS app.
3. Joiner only (decision 3). 07: "APP-109: an iPhone joins an Android host and plays to turn 2".
Commit: `APP: APP-109 web joiner page`.

## Not in this plan (write as findings if Christian wants them)
Hosting from web or iOS; a server that runs the game (no host); matchmaking, accounts, friends, chat; spectators; turn timers; campaign play between two people (BUILD-1 decides campaigns first).

## Amendment (2026-12-18, APP-116)
Christian asked for the game in a PC web browser (plan `docs/plans/2026-12-18-app-116-web-port.md`). That plan compiles `:engine` for the browser (BUILD-22), runs it in a Web Worker as a local host speaking this plan's protocol (APP-117), and shares the Compose screens between Android and web (APP-118). What changes here:
- **Decision 3 no longer holds for the web:** the web can host as well as join, since the engine runs in the browser. iOS is still served only through the browser.
- **APP-106:** unchanged, but its protocol is now also the link between the web page and its Worker, so keep frames free of anything JVM-only (already the plan), and leave room for an `Undo` frame (added by APP-117, honoured only against the AI).
- **APP-107 step 3:** the joiner may be a browser; the replay check runs there too. BUILD-22 makes `Rng` give the same numbers on both platforms, which this check relies on.
- **APP-108 step 3** ("`GameScreen` takes a `GameDriver`") is done by APP-118 when APP-118 runs first (the 03 order puts it first); the step then only adds the network-only UI. Its size drops to about 4-6 h.
- **APP-109 is re-scoped** and no longer gated on Christian's confirmation (he asked for the web on 2026-12-18): Play online in the web app (the shared Compose UI after APP-118), join and host, over the BUILD-21 relay with a browser WebSocket `Transport`; a web player hosting runs the host in its Worker (APP-117). The plain-JS `web/play.html` of the original step 1 is dropped, and with it the hand-drawn 2D map. Step 2 (iOS through Safari, Home Screen web app) stays, with the browser limits of the web plan (Wasm GC: Safari 18.2+). Step 3 ("joiner only") is dropped. Size 4-6 h, still [THREAD] [Opus]. Waits: APP-108 (the relay and the protocol proven on phones) and BUILD-23 (the site exists). 07: "APP-109: a PC browser hosts and an Android phone joins, and the other way round, to turn 2".

## Amendment (2026-12-20, code)
APP-106 builds on APP-105 as it was built, which needs no design choice: a prompt's seat is read from the session (`promptSeat`, `promptFor(side)`), not from a `Prompt.seat` field, so `Ask` is sent to the seat `promptSeat` names. `Fx.byAi`, `Fx.text` and `EndNote.mine` are relative to `humanSide`; `HostSeat` turns them round when it serves the other seat.

## Amendment (2026-12-20, code: APP-106)
Nothing here needs a design choice; what changes against the text above:
- **Step 1:** the engine's own classes are the wire form (`@Serializable`, a model written as its id), so there are no mirror DTOs to map by hand and a new prompt kind that cannot be sent fails `ProtocolRoundTripTest`. `GameOver` is not a frame of its own: it arrives as a prompt; APP-107 adds the record. `Hello` carries a `BoardDto`, not a `MapDto`, because a match changes its table (Altars, fire, demolished pieces) and a `MapDto` holds only the map it started from.
- **Step 1, text:** each seat's views, prompts and previews are made on the host in the language that seat reads (`SeatOptions.lang`, sent in `Join`), instead of sending keys. Texts made once for both players stay in the host's language: APP-172 (finding).
- **Step 4:** the questions a screen asks while aiming or dragging go through `GameDriver.query(Ask..., done)`, answered at once by a local session and later by a remote one; APP-118 moves the screen to it.
- **BUILD-21 step 2:** the longest message of 12 matches was 54 KB, too near the relay's 64 KB: the relay's frame limit is 256 KB.
- **APP-107 step 5** is done here: with a screen on the host only that screen cuts an animation short; with none (the web Worker) the remote screens do.

## Amendment (2026-12-20, code: APP-107)
Nothing here needs a design choice; what changes against the text above:
- **Step 3:** the client speaks first (`Hi`), because the host is alone in its room when it opens it; the host answers with `Offer`, which holds the sealed secret (not `Hello`, which comes with the match), and only then does the client send `Join` with its own half of the seed. The protocol is version 2.
- **Step 4:** the engine has no timer. The app calls `HostSeat.tick()` and `RemoteSession.tick()` about once a second; they send the pings and notice a silent line after 40 s. A joiner whose host is gone can claim the win on its own phone.
- **APP-108:** keep the host's line and each player's `SeatTicket` in mind. Host: `JoinDesk`, then `MatchPapers.of`, a session with `papers.seed`, a `HostSeat`; save `MatchRecord(session, papers).encode()` from `session.onAnswered`; after a restart `MatchRecord.decode(...).session(data)` and a `HostSeat` without a join. A phone with a new socket calls `attach` (host) or `reconnect` (joiner). Joiner: `checkDice()` after the end, off the screen's thread. Concede is `session.concede(side)` and `RemoteSession.stop()`. "Offer rematch" still needs a frame of its own.
- **BUILD-21:** the longest message is now the proof at the end of the match (the record of 217 answers was 51 KB), well inside the 256 KB limit.

## Amendment (2026-12-23, Christian: hosted play first)
Written against b54b1593. Christian asked to prioritize hosted multiplayer. Order: BUILD-21, APP-108, BUILD-23, APP-109, APP-172. BUILD-23 can run beside BUILD-21 or APP-108. The model tags stay.

**What Christian does, once, for BUILD-21 and BUILD-23 together** (nothing waits for it but the first deploy):
1. Create a free Cloudflare account at dash.cloudflare.com.
2. Workers & Pages > Your subdomain > Change: pick the name in the addresses (`<name>.workers.dev`). Copy the Account ID shown in the dashboard.
3. Account API tokens > Create Token > "Edit Cloudflare Workers", for this account only. Copy it.
4. GitHub, `CMejia93/trench-crusade-2d` > Settings > Secrets and variables > Actions: secrets `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID`. The token never goes into a chat, a file or a commit.
5. Tell the planner the subdomain name.

**BUILD-21** (gate only before step 6; steps 1 to 5 start now):
- The Worker is called `tc-relay` (`relay/wrangler.jsonc`), so its address is `tc-relay.<name>.workers.dev`.
- **Two kinds of WebSocket message.** Binary: a frame of the game (`Transport.send` gives bytes), forwarded as it is. Text: the relay's own words, small JSON (`seat` with the token and room code, `peer` here or away, `refused` with a reason). The relay reads nothing in a binary message.
- **Step 2, limits:** 20 frames a second is too low: one action sends a view, an animation and dice together, and a drag asks as fast as the answers come. Allow 60 a second on average with bursts of 300. Over that, or over 256 KB (amendment of 2026-12-20), close the socket with a reason: never drop a frame, since the game counts on every one arriving in order. A frame for a player who is away is thrown away; `HostSeat` sends the table again when they come back.
- **Free plan** (developers.cloudflare.com, 2026-12-23): 100,000 requests a day with 20 incoming messages counted as one, 13,000 GB-s a day, SQLite-backed Durable Objects only; over a limit, calls fail and nothing is charged. Record in the Outcome what one match uses, with the ping every 15 s, which may keep a room awake.
- **Step 5:** its own workflow, `.github/workflows/relay.yml`, on changes under `relay/`; `ci.yml` is not touched, and `relay/**` is added to its `paths-ignore` only if that leaves its other rules as they are.
- **Step 6 (new, behind the gate):** the same workflow deploys on a push to `main` when its tests pass and the secrets exist; with no secrets it says so and stays green. This replaces `wrangler deploy` run by hand. After the first deploy: two sockets through the real address, then the address goes into `relayUrl` (below).
- Runs anywhere with Node; it needs neither Gradle nor the PC. **Done** when steps 1 to 5 are on main; step 6 stays in 03 as what is left if the gate is still closed.

**APP-108** (⛓ waits for BUILD-21 steps 1 to 5 only: the app is built and tested against the relay run locally, `wrangler dev`):
- **Relay address:** `relayUrl` in `gradle.properties`, read into the build. Empty (until step 6 of BUILD-21): **Play online** is not shown, so main stays releasable.
- **Step 2:** the screens go in `app/src/commonMain`, in files of their own (`Online*.kt`), so APP-109 has them too; only the socket is per platform (`app/src/main`: OkHttp). The menu gets one wide **Play online** tile between the three large tiles and the small ones, so the row PR 222 changes is left alone.
- **Step 3** is done (APP-118: `GameScreen` takes a `GameDriver`); only the network-only UI is left. Concede is done too (APP-210, `GameDriver.concede()`). "Offer rematch" needs a frame of its own: `PROTOCOL` goes from 6 to 7.
- **Step 4 and PR 222** (APP-211, APP-223, not merged, held by Christian): start from main, do not build on that branch or wait for it. Both change `AppRoot.kt`, `Menu.kt`, `MatchRecord.kt`, `HostSeat.kt`, `RemoteSession.kt` and both language files: keep the edits there small. Whichever merges second takes in the other. The hosted match has its own store, not `MatchStore`.
- **Resume can be slow** until PR 222 is in: a late match took 34 to 46 s to load on the emulator there. Do it off the screen's thread with "Loading...", and tell the other player the host is coming back. Measure it.
- **Phone check** (07): only after BUILD-21 step 6. The item closes without it, as other items do; the check stays in 07.
- Size: 4-6 h.

**APP-109:** also after APP-177 (both change how the page runs the engine's Worker).

**APP-172:** as planned, after APP-108; best after PR 222, SIM-51, SIM-52 and APP-192, which change the same protocol or movement code. Its `PROTOCOL` step is one more than whatever main has then.

## Amendment (2026-12-23, the gate is cleared)
Christian has the Cloudflare account and says both GitHub secrets are saved (not checked from here; the first deploy shows it). The subdomain is `trench2d`: the relay is `tc-relay.trench2d.workers.dev`, the site `tc-web.trench2d.workers.dev`. BUILD-21 step 6 and BUILD-23 step 4 can run.

## Amendment (2026-12-23, code: BUILD-21)
Nothing here needs a design choice. What APP-108 and APP-109 build on (all of it in `relay/README.md`):
- `POST /room` answers `{"code":"..."}`; both players then open `/room/<code>`. A seat is taken back with `/room/<code>?token=<token>` (a browser cannot set headers on a WebSocket). The app keeps the token with the code: without it the room is full.
- Text messages: `seat` (seat, code, token), `peer` (here), `refused` (`no_room`, `full`, `bad_token`; then close 4001). The relay closes with 1003 `binary_only`, 1009 `too_big`, 4000 `replaced`, 4002 `too_fast`.
- "At most one active room per host connection" holds by construction: a socket belongs to the one room in its address. `POST /room` itself is not limited.

## Amendment (2026-12-23, code: APP-108)
Nothing here needs a design choice. What APP-109 and APP-172 build on:
- **`PROTOCOL` is 7.** `HostFrame.Lobby` tells a joiner whose list is taken whom it plays and what; `JoinDesk` takes a `check` that refuses a list for a reason of this match (the format), in the joiner's language. `HostFrame.Rematch` and `ClientFrame.Rematch` agree on another match with a new sealed seed: `HostSeat.offerRematch` and `rematch`, `RemoteSession.rematch` and `onNext`. Whoever offers first, the client's half of the seed goes out only once the host's is sealed.
- **`Relay` and `Socket`** (`OnlineLine.kt`) are all a platform has to give (`Device.relay`; null hides Play online). `RelayLink` opens the line again by itself after 0.5, 1, 2, 5 and then 10 s; `RelayLine` is the engine's `Transport`. The matches are in `OnlineMatch.kt` (`OnlineHost`, `OnlineGuest`), the screens in `OnlineScreen.kt`.
- **The host plays through a `SeatDriver`** (`shared = false`), never the bare `InteractiveSession`: the session's `prompt` is the one open for either seat, so the bare session shows the host the joiner's choices. A web host (APP-109) needs the same.
- **A seat is kept in the lobby too:** a player who leaves the room and comes back needs the token, so the app keeps the last one.

## Amendment (2026-12-23, code: APP-109)
What APP-172 and later work on online play build on:
- **`Device.hostTable`** gives where a hosted match runs: `HereTable` (threads of the app, Android) or `WorkerTable` (the web). `OnlineHost` only talks to `HostTable`. **`RoomHost`** (engine, `play/net`) is the match itself without any screen or line, so its test runs on the JVM; `WebRoom.kt` holds the page's end and the Worker's end.
- **The page's Worker takes three kinds of work,** told apart by the first word of its setup: a match against the AI, `room ` (a hosted match) and `check ` (the check of the dice).
- **The host's page is itself a seat with a local line** (`HostSeat`), so it plays with the frames a joiner gets. A new frame or prompt field reaches both without more code.
- **Timers of a hidden tab are slowed by the browser,** so the page's waits run in a small Worker of their own (`Relay.pause`).

## Execution log
APP-105:
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC thread) | 2026-12-20T06:44 | 2026-12-20T06:48 | see start and end | `APP: APP-105 two seats in the interactive session` | Stopped at a context compaction, part done. Steps 1 to 5 and 7 are written. Passed: `TwoSeatSessionTest` (5), the wider session, prompt, undo, deployment, altar, i18n and activation-end tests (149 in that run), and the app compile. Not run: `quicktest.py --run`, `:app:testDebugUnitTest`, CI. Left: those checks, the PR, step 6 (Pass and play, not built) as a 06 finding, the Outcome and the close-out. For the Outcome: the prompt's seat is on the session (`promptSeat`, `promptFor(side)`), not on each `Prompt`; `Fx.byAi`, `Fx.text` and `EndNote.mine` stay relative to `humanSide`, so APP-106 must turn them round for the other seat. |
| 2 (PC thread) | 2026-12-20T07:07 | 2026-12-20T07:14 | 0h 07m | docs close-out | done |

Started 2026-12-20T06:44 · Resolved 2026-12-20T07:14 · Elapsed 0h 30m · Active 0h 11m

APP-106:
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC thread) | 2026-12-20T10:29 | 2026-12-20T10:49 | 0h 20m | `APP: APP-106 network protocol, host seat and remote session` | done; amended; stale check: small drift |

Started 2026-12-20T10:29 · Resolved 2026-12-20T10:49 · Elapsed 0h 20m · Active 0h 20m

APP-107:
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC thread) | 2026-12-20T12:05 | 2026-12-20T12:45 | 0h 40m | `APP: APP-107 resync, host resume, verifiable dice` | done; amended; stale check: no drift |

Started 2026-12-20T12:05 · Resolved 2026-12-20T12:45 · Elapsed 0h 40m · Active 0h 40m

BUILD-21:
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud thread) | 2026-12-23T07:09 | 2026-12-23T07:16 | 0h 07m | `BUILD: BUILD-21 WebSocket relay for hosted matches` | steps 1 to 5 done; step 6 waits for the Cloudflare secrets; amended; stale check: no drift |
| 2 (cloud thread) | 2026-12-23T07:22 | 2026-12-23T07:31 | 0h 09m | `BUILD: BUILD-21 the relay workflow deploys from main` | step 6: the deploy failed on the account ID secret (Cloudflare error 7003); waited for Christian |
| 3 (cloud thread) | 2026-12-23T07:32 | 2026-12-23T07:34 | 0h 02m | `BUILD: BUILD-21 the relay's address` | done |

Started 2026-12-23T07:09 · Resolved 2026-12-23T07:34 · Elapsed 0h 25m · Active 0h 18m

APP-108:
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud thread) | 2026-12-23T07:17 | 2026-12-23T08:27 | 1h 10m | `APP: APP-108 host and join a match over the network` | done; amended; stale check: no drift |
| 2 (cloud thread) | 2026-12-23T08:58 | 2026-12-23T09:15 | 17m | `APP: APP-108 the host watches while the other player is asked` | fix: CI 51348483723 (`OnlineRoomTest`: the host was shown the joiner's prompts) |

Started 2026-12-23T07:17 · Resolved 2026-12-23T09:15 · Elapsed 1h 58m · Active 1h 27m

APP-109:
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud thread) | 2026-12-23T10:02 | 2026-12-23T10:46 | 0h 44m | `APP: APP-109 Play online on the web, host and join` | amended; stale check: no drift; waited for CI |
| 2 (cloud thread) | 2026-12-23T11:05 | 2026-12-23T11:27 | 0h 07m | `APP: APP-109 no JavaScript on one line that reads as a text of the app` | fix: CI 51372283256 (`NoHardcodedUiTextTest`); waited for CI and the deploy |
| 3 (cloud thread) | 2026-12-23T12:02 | 2026-12-23T12:08 | 0h 06m | docs close-out | done: tried on the live site |

Started 2026-12-23T10:02 · Resolved 2026-12-23T12:08 · Elapsed 2h 06m · Active 0h 57m

## Outcome (2026-12-20): APP-105
**Intent:** one session that two people can play, each with their own prompts, answers and view, as the base of the network items.

**Applied solution:** `InteractiveSession(seats = setOf(0, 1))` makes both sides human; the default, `setOf(humanSide)`, plays as before. Every answer function takes a `seat` (default `humanSide`), and `ask` drops an answer from a seat that is not asked. `viewFor(side)`, `promptFor(side)`, `options(side)` (`SeatOptions`) and `summary(side)` give each seat its own table, prompt, settings and ending. `GameState.multiStepSides` is a set, and `Deployment.run` takes sets of sides that place and choose. Undo is off with two people. Tests: `TwoSeatSessionTest` (5); the quick engine suite and the app tests pass (2,077 passed, 2 skipped).

**Differs from the plan:** the prompt's seat is on the session (`promptSeat`, `promptFor(side)`), not on each `Prompt`. `Fx.byAi`, `Fx.text` and `EndNote.mine` stay relative to `humanSide`, so APP-106 turns them round for the other seat.

**Left out:** step 6, the optional "Pass and play" screen: APP-161 (finding).

**Phone test:** none (nothing in the app changed).

## Outcome (2026-12-20): APP-106
**Intent:** everything a player sees and answers crosses a byte stream, so a match can be played from another device.

**Applied solution:** PR 136. `play/net/Protocol.kt` (version 1, JSON), `Transport`, `JoinDesk` (refuses another version or a list with an error, in words), `HostSeat` (serves one seat of an `InteractiveSession`) and `RemoteSession` (the same seat on the other device). `GameDriver` is what a screen needs of either; `InteractiveSession` implements it and the app compiles unchanged. A session takes any number of watching seats beside its own screen, numbers its prompts, and treats an answer its check cannot even read as a refused one. The long lists of a view (log, history, rolls) are sent once. Tests: `ProtocolRoundTripTest` (every kind of prompt, answer, query, frame, action and motion; every map), `LoopbackMatchTest` (a whole match over the line equals the same seed at one table, view by view; forged, late and foreign answers; options, languages, leaving; 12 more matches as a slow test). Quick engine suite 1,920 passed; app tests and app compile pass.

**Measured:** about 750 messages and 9 MB for each seat in a whole match, the longest message 54 KB.

**Differs from the plan:** see the amendment of 2026-12-20 (APP-106).

**Left out:** texts made once for both players stay in the host's language: APP-172 (finding).

**Phone test:** none (nothing in the app changed).

## Outcome (2026-12-20): APP-107
**Intent:** a match over the network survives a broken line and a closed app, nobody can be kept waiting for ever, and the joiner can check that the host's dice were honest.

**Applied solution:** PR 140. A client that comes back shows its seat's key and gets the table and the open prompt as they are, with the log, history and rolls it missed (`ClientFrame.Resume`, `HostSeat.attach`, `RemoteSession.reconnect` and `rejoin`). `MatchRecord` holds the whole match as its answers and plays it back to where it was. `FairDice` makes the seed from a secret the host seals first and a number from each joiner; `RemoteSession.checkDice` plays the finished match again and compares every dice and the last table. `InteractiveSession.concede` ends a match that a player leaves, or whose player has been away for 2 minutes and the other claims it. Questions from the joiner's screen go one at a time, the latest of a kind replacing an earlier one; a joiner's screen more than 6 s behind goes straight to the latest table. Tests: `MatchResumeTest` (10) and the updated `LoopbackMatchTest`, with 12 whole matches as a slow test.

**Also changed:** a change to a seat's options now counts from the next answer taken, and each answer is kept with the options changed before it. Before, a replay (also Undo) could ask other questions than the first time when an option had been changed in between.

**Differs from the plan:** see the amendment of 2026-12-20 (APP-107).

**Left out:** nothing.

**Phone test:** none (nothing in the app changed).

## Outcome (2026-12-23): BUILD-21
**Intent:** a relay that pairs a host and a guest over WebSockets and knows no rules, built and tested before any Cloudflare account exists.

**Applied solution:** `relay/` (Worker `tc-relay`, one SQLite-backed Durable Object per room, WebSocket Hibernation), its README, and `.github/workflows/relay.yml`; `relay/**` added to `ci.yml`'s `paths-ignore`. Passed: `npm run check` and 10 tests against a local Worker (`relay/test/relay.test.mjs`, Node's runner with wrangler's `unstable_startWorker`).

**What one match uses (estimated from the protocol, not measured):** a few thousand incoming messages (answers, views, animations, acks, and a ping each way every 15 s, which is 480 an hour), so 100 to 250 billed requests of the free plan's 100,000 a day. Duration is billed only while the object runs or cannot hibernate, so idle time between pings should not count; check the dashboard after the first real match.

**Step 6:** the workflow deploys on a push to `main` (or by hand) after its tests, and stays green with no secrets. The relay is at `https://tc-relay.trench2d.workers.dev` (`relayUrl` in `gradle.properties`, for APP-108 to read). Checked through that address from a browser: a room is made, binary frames go both ways, a third player is refused, the other hears of a departure, and the token takes the seat again. The limits, the replacing of a live socket and the room's expiry were tested locally only.

**Left out:** nothing.

**Phone test:** none yet (nothing in the app changed).

## Outcome (2026-12-23): APP-108
**Intent:** two people play a match on two Android phones, wherever they are, with nothing but a room code.

**Applied solution:** **Play online** in the main menu, between the large and the small buttons, shown when the app is built with a `relayUrl`. One player opens a room (warband, scenario, table, format, edge) and shares its code as text or as a QR code; the other types or scans it. The host's phone checks the joiner's list, each sees the other's warband, and the host starts. The match is the usual match screen, with a note while a line is down or the other player is away, "Claim the win" after 2 minutes, no Undo or Restart, a rematch at the end, and the check of the dice for the joiner. A lost line comes back by itself. A match cut short is offered again on both phones: the host plays its record again behind "Loading the match...", and the joiner is told to wait. The menu open does not stop the other player. Android's socket is OkHttp, its scanner `zxing-android-embedded` (`OnlineRelay.android.kt`), which asks for the camera when it is first used.

**Tests:** engine quick suite: 2261 tests, all passed or skipped (14 failed in the first run only because another build rewrote `engine/build` meanwhile; the 6 classes passed when run again), with `RematchTest` (5) new; the engine's web build and test, and the Android compile on the PC. A scratch desktop build of the shared code played whole matches between two apps over a local relay, with lines cut and both apps closed and opened again, once with the host leaving and once with the guest. New app tests: `OnlineLineTest` and `MenuModelTest` passed on that desktop build; `OnlineRoomTest` and `MenuFitTest` run only in CI. CI 51348483723: 389 of 390 passed; `OnlineRoomTest` failed and showed that the host saw the joiner's prompts. Fixed, and the test now checks in either order of deployment that the player who is not asked watches; it passed 6 times out of 6 on the desktop build, and the whole matches passed again. CI after the fix was still to run when this was written. Not tried: the deployed relay, and real phones.

**Measured:** loading a match of 60 history entries again takes 2.4 to 2.8 s on a cloud JVM, a cold start included; the phone is not measured (a late match took 34 to 46 s on the emulator before PR 222).

**Differs from the plan:** see the amendment of 2026-12-23 (APP-108).

**Left out:** nothing. A match whose room the relay has forgotten (both players gone for 30 minutes) cannot go on, and the app says so.

**Phone test:** 07, APP-108.

## Outcome (2026-12-23): APP-109
**Intent:** play online from the web page, hosting or joining, against another browser or an Android phone.

**Applied solution:** the web page has the same **Play online** as Android. A browser that hosts runs the match in the page's Worker and keeps its record after every answer; a browser that joins is a screen for the host's match, as on Android. Reloading either page offers the match again. "Share the code" opens the share sheet on a phone or tablet and copies the text on a PC. The page's relay address comes from `relayUrl` (`relay.txt`, written by the build); with none, Play online is not shown. For iOS the page can be added to the Home Screen (icon, name, full screen).

**Tests:** engine quick suite 2258 passed, 0 failed, 6 skipped; the engine's web tests; the Android compile on the PC. CI passed on the second commit; the first failed on `NoHardcodedUiTextTest`, which read a line of JavaScript as a text of the app. `RoomHostTest` is new. `tools/test_web_host.mjs` and `tools/test_web_browsers.mjs` now also play a hosted match between Workers (`?room`): the joiner's line breaks, the host is closed and opened again, the dice are checked, a rematch, and the host leaves. On the real screens, in two Chrome windows over a local relay: room, code, joining, deployment, a reload of each page and Resume, a move, Concede, the dice check, a rematch and End match, with no error in the console. That page was built with Compose 1.8.2, since the cloud cannot fetch 1.10.3's web files. Then on the live site (0.2.932) with the deployed relay, two tabs in Spanish: room, code, joining, deployment and Turn 1, one tab hidden while the other played, with no error in the console.

**Differs from the plan:** see the amendment of 2026-12-23 (APP-109). The relay also serves the game to iPhone only through the browser, as planned: Safari 18.2 or later.

**Left out:** the web shows no QR code and cannot scan one; the code is typed or pasted. Not tried: a browser against an Android phone, and an iPhone.

**Phone test:** 07, APP-109.
