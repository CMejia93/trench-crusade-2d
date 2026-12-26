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
