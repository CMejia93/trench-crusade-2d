# APP-241: the map check, the random table and the calculator off the page's thread (plan)

Written against fbeaf927 (main, 2026-12-26, planning conversation). No code changed or run.

**Lane, model, size:** [THREAD] [Sonnet], 2-2.5 h Active in three commits.
**Collisions checked (fbeaf927):** APP-240: no shared part. SCENARIOS-29 P0: new pieces in `PieceCatalog.kt` and rules in `MapValidator.kt`, which this only calls. SCENARIOS-25 and 28: a 48" table makes the check longer, one more reason for this. PRs and branches: none.

On the web `Dispatchers.Default` is the page's only thread. Longest stops: the map builder's check 493 ms, a random table 353 ms, the calculator 481 ms on opening and 136 ms for the Grid. The engine's Worker already takes one-off jobs by a prefix: `RIVALS`, `CHECK` (`WorkerTransport.kt` `runWorkerHost`, `WebBatch.kt` `WebRivals`, `WebRoom.kt` `checkInWorker`).

## P1. The map builder and Setup (about 1 h)
1. Move the data of `Checked` and `randomTable` (`MapBuilderState.kt`) into the engine as `sim/MapCheck.kt`: a serializable result (lines: key, blocks, cells; scenarios that fit by id; misfits: id, why, need, have) and `MapCheck.of(layout)`. `Checked` in the app keeps its shape and is made from it. The map travels as `MapIo` writes it, with the language, since a misfit's reason is text.
2. Jobs `MAP_CHECK` and `MAP_RANDOM` in `runWorkerHost`, and one class for their page's end, as `WebRivals`. A Worker takes a moment to start: keep one open while the map builder is open and use it again; end it on leaving. A new job for a map that has changed replaces the one waiting.
3. `Device`: `suspend fun checkMap(l: MapLayout): MapCheck` and `suspend fun randomMap(checked: Boolean): MapLayout`; on Android as now, on the web the Worker, and if the Worker cannot start, on the page as now. All callers use them: `MapBuilder.kt` ~117, ~129, ~198, ~296, `Setup.kt` ~257, `TableStore.check`.
4. `Device.background` is then true on the web: the check runs by itself 1 s after a change, the random table is one the generator accepts, and the special cases on leaving go. Remove `background` if nothing reads it.

## P2. The calculator (about 40 min)
1. Time what the 481 ms are: the likely part is `CalculatorState.boughtBy` (`Rosters.options` for the first attacker). Open with the model's own weapons at once and add the ones it can buy when they are ready; until then a remembered weapon it does not carry stays picked and its duel waits.
2. That list comes from a Worker job (`BOUGHT`: model id in, item ids out, kept by model). The Grid: give the thread back (`yield`) after every few cells, about every 6 ms as `paintSliced` does, not only after a row; no Worker for it.

## P3. The campaign (about 20 min)
Written after the finding: `CampaignUi.kt` ~189 (`RivalGame.of`) and ~369 (`CampaignAi.play`) also run in `Dispatchers.Default`. Time both on the web in a campaign's fifth round. Over 50 ms: a Worker job the same way, with `Campaign`'s own encoding. Else leave them.

**Target:** no stop over 50 ms in any of these, by the page's Long Tasks, same browser as APP-239. Write before and after in the Outcome.
**Tests:** `MapCheckTest` (engine): the same result after encoding for every table of the collection and three broken ones, both languages; `MapBuilderStateTest`, `CalculatorTest`, `TableStoreTest`; `:engine:wasmJsNodeTest`; `webHostTest` with one check and one random table; app compile, `:app:testAndroidHostTest`, `:app:compileKotlinWasmJs`.
Commits: `APP: APP-241 P1 maps are checked and made in the Worker`, `APP: APP-241 P2 the calculator opens at once`, `APP: APP-241 P3 ...` if needed. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-26T06:15:30-05:00 | 2026-12-26T07:07:00-05:00 | 0h 52m | PR 266 | done (not on the tagged model) |

Started 2026-12-26T06:15:30-05:00 · Resolved 2026-12-26T07:07:00-05:00 · Elapsed 0h 52m · Active 0h 52m

## Outcome (2026-12-26)
**Intent.** On the web nothing the map builder, the calculator or a campaign works out stops the page.

**Applied solution** (PR 266).
- **One Worker for all of it.** `PageJob` (engine, `play/net`): a kind, its argument and the language, as text: `MAP_CHECK`, `MAP_RANDOM`, `BOUGHT`, `PHASE`. `WebDesk` does them one after another in one Worker, which starts with the first job and ends when nothing waits and no screen holds it (`HoldWorker`). A job whose caller has gone, such as the check of a map changed since, is dropped before it begins.
- **P1.** `TableCheck` and `randomTable` are the engine's now (`sim/TableCheck.kt`); not `MapCheck`, a name `MapValidator` has. `Device.checkMap`, `randomMap`; `Device.background` is gone: the web checks by itself like Android, and its random table is one the generator accepts. Without a Worker the page does the work, as before.
- **P2.** The slow part was `Rosters.options`, now `Rosters.arms` (0.2 s with the Worker's start). The calculator opens with the model's own weapons. A picked weapon the new attacker does not carry waits for the list ("Working it out"). The Grid stops about every 6 ms.
- **P3.** `RivalGame.of` stays on the page (no more than 63 ms, the screen's opening included). `CampaignAi.play` was 499 ms after the player's trading in the fifth round: the job `PHASE`.

**Measured** (headless Chrome, 874x402 at 3 pixels to the point, one run each, before on 0.2.1171, the campaign on this build before P3): stretches of work over 50 ms. Other builds ran on the PC at the time, so a few tens of ms are noise.

| What | Before | After |
|---|---|---|
| Random table, made and opened | 191, 179, 418 ms | 190, 100 ms: the editor's opening |
| The map check | 264 ms | none |
| Calculator opened | 129, 52 ms | 68 ms: the screen's opening |
| Grid | 87, 73 ms | 60, 50 ms: its opening |
| End of trading, fifth round | 499 ms | none |

The target of 50 ms is met for the work itself, not for the opening of the screens round it.

**Tests:** `PageJobTest` (every table and three broken ones in both languages, a random table, what a model buys, a Campaign Phase), `CalculatorTest` (the weapons to buy come later), `webHostTest` with a new page `?desk`; 3,335 tests, `CampaignRunTest` among them.

**Left out.** Opening the map builder's editor and the calculator still stops the page 0.06 to 0.3 s, for the drawing of the screen: APP-243 (finding).

**Phone test.** None.
