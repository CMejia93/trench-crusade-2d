# APP-178, APP-177: the web page's fonts, sharpness and batch speed (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** APP-178 [CODE] [Sonnet], 1 h; APP-177 [THREAD] [Opus], 3-4 h. Two threads.

## APP-178: serif headings, sharp after a zoom
1. **Serif:** the site already takes its fonts from Robolectric's jar (`WEB_FONTS`, `app/build.gradle.kts`), which also holds `NotoSerif-Regular.ttf` and `NotoSerif-Bold.ttf` (about 250 KB each). Add both. `Platform.kt` gets an expected `serifFont` like `monoFont`: Android returns `FontFamily.Serif`, the web the loaded family (`loadFonts`, `Platform.web.kt`). Replace the uses of `FontFamily.Serif` in `commonMain` (about 38, and `Theme.kt` 89-91).
2. **Zoom:** the canvas keeps its old pixel size when `devicePixelRatio` changes. Listen with `matchMedia("(resolution: <now>dppx)")`, re-armed after each change, and have Compose size its canvas again (a resize event first; if ui-wasm-js 1.10.3 ignores that, put up a small "Reload for a sharp picture" note rather than reloading a running match).
3. Check in Chrome or Edge with `gradlew :app:webSite` and `tools/serve_web.mjs`: a heading in serif, text sharp at 100, 125 and 150%. App compile and `:app:testDebugUnitTest`.

Commit: `APP: APP-178 web serif font and zoom`.

## APP-177: Warband vs warband on the web
Today 100 games take about 80 s in up to 12 Workers on the PC (`WebBatch.kt`), so 1000 take over 10 minutes.
1. **Measure first:** the same 100 games (seed and warbands fixed) on the JVM on one thread, and in one Worker; then a Chrome profile of one Worker with function names kept (a development build). Write the table: start-up and data loading per Worker, then the ten costliest functions.
2. **Start-up:** if a Worker's loading is a large part, keep Workers alive between batches and hand out games in chunks.
3. **The hot functions:** fix the top few. Usual suspects on Wasm: hashing data-class keys (`Pos`, cache keys), boxed collections in line of sight and reach, exceptions as control flow, regex and string building for log lines nobody reads in a batch. A batch should build no log text.
4. **Results must not change:** the same seeds give the same games on both sides; the parity test (`:engine:wasmJsNodeTest`) and the quick suite stay green. JVM speed must not fall.
5. **Done** at 1000 games in 3 minutes or less on the same PC, or when the profile is flat; report the numbers either way.

Commit: `APP: APP-177 faster batch on the web`. **Phone test:** none.

## Execution log
APP-178:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| APP-159, APP-178 batch | 2026-12-22T04:29:21-05:00 | 2026-12-22T05:32:58-05:00 | 1h 4m | `APP: APP-178 web serif font and zoom` | done (Opus, tagged Sonnet) |

Started 2026-12-22T04:29:21-05:00 · Resolved 2026-12-22T05:32:58-05:00 · Elapsed 1h 4m · Active 1h 4m (shared with APP-159)

APP-177:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| APP-177 | 2026-12-23T06:55:14-05:00 | 2026-12-23T08:23:22-05:00 | 1h 28m | `APP: APP-177 faster batch on the web` | done (Opus) |

Started 2026-12-23T06:55:14-05:00 · Resolved 2026-12-23T08:23:22-05:00 · Elapsed 1h 28m · Active 1h 28m

## Outcome of APP-178 (2026-12-22)
**Intent:** serif headings on the web as on Android, and a sharp picture after a browser zoom.

**Applied solution:** the site brings `NotoSerif-Regular` and `NotoSerif-Bold`; `serifFont` (`Platform.kt`) replaces `FontFamily.Serif` in `commonMain`, and `TcTypography` is made on first use, after the fonts are fetched. Compose for web 1.10.3 fixes its density when the page opens (`ComposeWindow.density` is a `val`), so a resize event cannot help: `SharpnessNote` (`Main.kt`) says "Reload for a sharp picture" while the pixel ratio differs from the opening one; a tap reloads, ✕ puts it away until the next zoom. Checked in headless Chrome at 100, 125 and 150%, with the zoom emulated.

**Differs from the plan:** the picture is sharp only after the reload. The main menu's headings stay in the default font, as on Android: `Menu.kt` never asks for the serif one.

**Left out:** nothing. **Phone test:** none.

## Outcome of APP-177 (2026-12-23)
**Intent:** a Warband vs warband batch on the web in minutes, not tens of minutes, with the same results.

**Measured** in the cloud (4 cores), 700 ducats, Court infernal elite against Methodian pilgrimage, Scenario I, seed 77:

| | Before | After | |
|---|---|---|---|
| 100 games in Chrome, 4 Workers | 376.6 s | 82.8 s | 4.5 times as fast |
| 24 games in Chrome, 4 Workers | 115.2 s | 27.4 s | 4.2 times |
| 24 games on the JVM, one thread | 181.3 s | 32.0 s | 5.7 times |
| a Worker's start (code ready) | 35 ms | 41 ms | nothing to gain, so no step 2 |

On the PC 100 games took about 80 s in 12 Workers, so 1000 should take about 3 minutes (80 s x 10 / 4.5 = 176 s). That is worked out, not measured there.

**Where the time went** (share of one thread's own time, before): on the JVM `HashMap.put` 16%, `HashMap.getNode` 13%, `computeIfAbsent` 10%, `Geometry.place` 6%, `Sight.blocker` 4%, `crowded` 4%, `clearanceFor` 4%, `lineClear` 3%, `ptOf` 2%, `ArrayList.indexOf` 2%; on the web garbage collection 7%, `HashMap.node` 6%, `ptOf` 5%, `anyoneHas` 4%, `Sight.blocker` 4%, `lineClear` 4%, `crowded` 4%, `clearanceFor` 2%, `floorDiv` 2%, `discRect` 2%. Route searches were about half of it all, and the clearance maps of each new game about a fifth.

**Applied solution:** a Worker builds its table once (`Scenario.onOneTable`), and a table with an Altar or gun set up reads most of its `ClearanceMap` from the table before (`Board.withPieces`). `dijkstra` runs on arrays by cell number, not on maps of `Pos`; `Board` answers decks, pieces, fire and ladders from arrays. Kept instead of worked out again: a model's weapons and gear (`GameData.weaponsOf`, `gearOf`), `Injury.distribution`, `SuccessRoll.passChance`, `ClearanceMap.spot`, objective areas. The web's `HashMap.put` looks its key up once.

**Checked:** the games are the same as before the change: 24 games on the JVM and 100 in Chrome of the match above, and 6 games each of four other matches (Scenarios I, IX, XII, Skirmish) on the JVM. The quick suite, seven slow classes, `:engine:wasmJsNodeTest` and `:engine:webHostTest` pass. New: `ClearanceCopyTest` (a map read from the table before equals one worked out afresh).

**Differs from the plan:** Workers still start anew for each batch, as their start costs nothing. Log text was not among the costly functions, so it was left.

**Left out:** the time on the PC's own browser. Android still builds a table for each game (its games run side by side and `ClearanceMap` is not made for that), but gains the rest. **Phone test:** none.
