# APP-239: the web page lags on phones (plan)

Written against 63418e59 (main, 2026-12-25, the planner). No code changed.

**Lane, model, size:** [THREAD] [Opus], 4-5 h, two sessions (P1 and P3, then P2 and P4; order: amendment). Drawing and the page only: no rules, no engine change, no `PROTOCOL` change.
**Collisions checked (63418e59):** SCENARIOS-20 (being built, `Board.kt` uncommitted in its worktree): paving and pieces in the drawn ground; ordered, P2 starts from a main that has its drawing commits, or rebases on them. SCENARIOS-22 (being built): no shared drawing file seen. APP-227: `TableRenderer.kt`, its light values only. APP-28 H7: `GameScreen.kt`, removes the Classic layout, ordered. APP-39: see its amendment of today. Open PRs 146 and 147 and the APP-146 branches: none (the PRs' items are done, 08).

## Christian's report (2026-12-25)
On an iPhone 17 Pro the web page "is way too lagging", and on both phones that opened it there is "a lot of lag between action and what is shown on screen". Not said: 2D or 3D, and the other phone's model.

## Measured (planner, 2026-12-25, live site 0.2.1151)
Headless Chromium 151 on Christian's PC (RTX 3060 Laptop), 874x402 at 3 pixels to the point (an iPhone 17 Pro's landscape size), a 700 quick match. "Freeze": one stretch of work on the page's only thread, during which nothing is drawn and no tap is read. One run each, and the AI's moves differ between runs.

| What | 2D | 3D |
|---|---|---|
| Tap a unit, or Activate | one freeze of about 300 ms each | not timed |
| Place the path's end | not timed | none over 50 ms |
| Confirm a Move | not timed | one of 87 ms |
| End, then the AI acts (7 s) | freezes of 933 and 704 ms | none over 50 ms |
| The same, "See-through terrain" off | none over 50 ms | not timed |
| An AI Dash with the camera moving, see-through on | 50 to 108 ms for most frames | not timed |
| Dragging the map, nothing else changing | none over 50 ms | one of 67 ms |
| 2D to 3D / 3D to 2D | - | about 1.1 s in all / 855 ms |

The Worker is not the slow part: its answers came 225 to 295 ms after the test began each tap, its own 40 ms press and Chromium's 100 ms frames included, and a view is about 26 KB.
**Not measured:** a real phone, Safari, and the frame rate (this Chromium draws at most 10 frames a second).

## Causes
1. **Every change on the 2D map repaints the whole table, on the page's thread.** `BoardPane` (`Board.kt`) paints the terrain into a picture of up to 2048 px (`renderTerrain`) in `Dispatchers.Default`. On Android that is another thread; Kotlin/Wasm has only one, so the page stops. `TerrainKey` holds `overlays`, so every Move area, selection and prompt repaints it. The profile shows the time in Skia's software painting.
2. **The see-through fade needs a second whole picture** (`plainKey`), so an action's start can cost two in a row.
3. **Zoomed in past `rasterK`** (the camera does this by itself) **the picture is painted and not used**: the tiles are drawn one by one in each frame, twice while the fade runs.
4. **3D at the screen's full density** (likely, from the code): Filament's canvas is 2622x1206 on that iPhone, 1.5 times the 1920x1080 timed in `docs/web-3d-spike.md`. `SpeedGuard` gives something up only below 30 frames a second over 2 s.
5. **The page cannot be measured by Christian:** `timingsNow()` is empty for a match in a Worker, so "Show timings" shows nothing there, and there is no frame counter in 2D.
Some waiting is meant: about 3 s for the dice (APP-73) and the AI's pauses (APP-212). It stays.

## P1. Timings on the web (first, so the phone can compare before and after)
1. "Show timings" on the web, 2D and 3D, in `TimingsPanel`: for each of the last 4 answers, the time from the tap to the Worker's first message, to the next choice, and the longest gap between two frames in that time. Clock it in the page (a small class in `app/.../commonMain` fed by `GameScreen`'s answer and listeners); no new message to or from the Worker. A tap copies it, as now.
2. A frame counter in 2D too, with the timings on.
Commit and let it deploy before P2: `APP: APP-239 P1 timings on the web page`.

## P2. The 2D map
1. **Take `overlays` out of `TerrainKey`.** The picture holds the table alone; the areas are drawn live over it (`regionFill`, `regionBorder`, `overlayCell`, and what `drawDecks` does with them). What `drawBase` draws above the areas today (sheer edges, ladders, decks, fire, altars, objectives) must stay readable: draw it again over them, or keep it in a second, transparent picture. Compare pictures before and after.
2. **Paint in strips on the web.** A platform flag (Android false) makes `renderTerrain` paint a few rows of cells at a time and give the thread back between strips; no strip over about 10 ms on the PC. Until a new picture is ready the last one of the same board stays.
3. **The two pictures (full and bare) are painted at the match's start** and kept, so a fade starts with both ready. Keep at most these two and the last board's: 16 MB each.
4. **While the camera, a unit or the fade moves on the web, draw the picture, also zoomed in; draw the sharp tiles once it rests.** If the change of sharpness is ugly, raise `rasterK` for the web within the 2048 px limit and say so in the Outcome.
5. Look for the same mistake elsewhere: the `Dispatchers.Default` uses in `MapBuilder.kt`, `Setup.kt` and `Calculator.kt` also run on the page's thread. Do not fix them here: findings, with a time.

## P3. The 3D table
1. `GpuSurface`/`WebGpu.at`: Filament's canvas at no more than 2 pixels to the point; the page stretches it. Compose's canvas keeps the full density, so texts stay sharp. Check that picking, `TableCamera.project` and the rings still agree: they use the pane's size, the renderer its own.
2. `SpeedGuard`: 45 frames a second over 1 s in place of 30 over 2 s, so it reacts within a second or two. One slow moment still changes nothing.
3. Time 3D to 2D again after P2; it should need no repaint.

## P4. Measure again
The planner's table, same size and steps, before and after, in the Outcome. **Target:** in 2D no freeze over 50 ms on a tap, Activate, a Move or an AI action; 2D to 3D not slower than now. If the phone still lags after that, its P1 numbers say which part: open a finding, do not guess.

## Tests
- `TerrainKey`: the same board with other overlays gives the same key; another board, level or objective owner gives another.
- The strips give the same picture as one pass (pixel for pixel, on the JVM), decks and altars included.
- The page's timing class with a fake clock: first message, next choice, longest gap, two answers in a row.
- `SpeedGuardTest` with the new numbers.
- App compile, `:app:testAndroidHostTest`, `:app:compileKotlinWasmJs`, CI. On the PC's emulator: 2D at rest, a Move area, a Dash, the fade, zoomed in and out: as before.

## Phone check (07 B, add it with P2)
`### APP-239: lag on the web page [PHONE]`
On each phone, in its browser, Options > Show timings on. In 2D: tap a unit, Activate, Move, Dash, End. Then the same in 3D. Expect: no visible stop after a tap. Send one screenshot of the timings for each, with the phone and browser. Not a gate.

## Amendment (2026-12-25, Christian: both phones played in 3D)
Safari on the iPhone 17 Pro was "way too" laggy, Brave on Android "a bit". So 3D comes first. **New order: P1, P3, the phone check for 3D, then P2, P4.** The first session (P1, P3) does not touch `Board.kt` and waits for nothing; only P2 follows SCENARIOS-20's drawing commits.

**What is known about 3D.** On the PC the page's thread is nearly idle there, so the 2D cause does not explain this report. The likely place is the phone's graphics side: Filament's frame, Compose's full-size canvas drawn over it at each camera move, and the browser joining the two. The PC cannot tell which: 100 frames at 2622x1206, 1748x804 and 1311x603, with and without ambient occlusion and bloom, took 5 to 15 ms with no order by size (two rounds, the second about twice as slow as the first in most looks). Pixels are cause 4, still unproven.

**P1 also gets, for 3D:**
1. The counter's line adds the canvas's size and how many frames Filament refused in the last second (`beginFrame` false: the graphics card is behind).
2. With the timings on, a button "Time the 3D table": it turns the table by itself for about 2 s in each look and copies one line for each (frames a second, slowest 5%, refused): as now; at 2 and at 1.5 pixels to the point; no ambient occlusion; no bloom; no sun shadow; as now without Compose's layer over the table. It then puts everything back. `SpeedGuard` rests meanwhile.

**P3 also:**
3. Take what the phone's numbers name; the cap of 2 pixels to the point goes in at once, as it is safe.
4. Try `powerPreference: 'default'` in `gpu.mjs` (two places). WebKit bug 276959 had `high-performance` at 20 frames a second on an iPhone; it was fixed in August 2024, so it is a cheap trial, not the expected cause.
5. If Compose's layer is the dear part: draw it again only when what it shows moves on the screen, or at 2 pixels to the point while the camera moves.

**Phone check for 3D, a gate for the rest of P3** (07 B, with P1): on both phones, 3D, "Time the 3D table", send the copied text. **Target:** at least 45 frames a second while the table turns, on both.

## Session 1: as built (P1, first part of P3)
- **P1:** `AnswerClock` clocks an answer from the last tap before the game's first news (the 108 places that answer are left alone; keys are not clocked), and its longest stop runs until 0.5 s after the next choice, as the screen draws that choice then. The counters and the button stand in the middle at the top on the web: the row of units covers the left.
- **"Time the 3D table"** (`TableTrial`): 10 looks of 0.4 s warm-up and 1.8 s counted, about 22 s. "As now" is already 2 pixels to the point, so "full sharpness" is the look before the cap. Added: all savings together, Compose's layer still (shown, not redrawn) apart from hidden, "as now" once more at the end, and the page's own ms a frame. The lines come up in the timings' box; a tap copies them (Safari copies only on a tap).
- **P3.1** cap of 2 pixels to the point. **P3.2** `SpeedGuard`: one second without its longest stop, so one hitch changes nothing; the limit is 44, as a 90 Hz screen that draws every other refresh gets exactly 45. A phone that holds its browser at 30 (low power mode) now gets the saver's look.
- **P3.4** `powerPreference: 'default'` on touch screens only: on a computer with two graphics chips it could pick the slow one. The button cannot compare the two.
- **On the PC** (headless Chromium, RTX 3060 Laptop, 144 Hz, 3 pixels to the point, one run each): the button works in landscape and portrait. All looks drew 82 to 151 frames a second with no order by size, as in the planner's timing. In landscape Filament refused about a third of the frames in the looks where Compose redraws its layer, and none with that layer still or hidden, nor in "as now, again" after them; in portrait it refused about as many in every look. Unexplained: compare with the phones' "refused".

## The phones' 3D timings, and P3.3 (2026-12-25)
Frames a second while the table turns, and the page's own ms a frame; portrait, 0.2.1169.

| Look | iPhone 17 Pro, Safari | Samsung, Brave (refused in 1.8 s) |
|---|---|---|
| As now (2 pixels to the point) | 60, 12.9 ms | 42, 2.2 ms (32) |
| Full sharpness (before) | 42, 20.4 ms | 40 (36) |
| 1.5 pixels to the point | 60, 12.0 ms | 39 (37) |
| No occlusion / no bloom / no shadow | 60: 14.3 / 5.7 / 13.0 ms | 40 / 39 / 40 |
| 1.5 pixels, none of the three | 60, 4.4 ms | 40 (35) |
| Compose's layer still / hidden | 60 / 60 | 57 (6) / 53 (12) |
| As now, again | 60, 12.7 ms | 42 (32) |

- **iPhone:** the cap of 2 pixels was the fix (42 to 60). Bloom takes over half of the page's time there (12.9 to 5.7 ms of the 16.7 a frame has), so it is the next to go if the iPhone still lags.
- **Samsung:** nothing about the picture matters, only the refusals: Filament's `beginFrame` advises to skip a frame while the one before is not finished. The PC refuses as often (87 fps of 144 with the smallest picture as with the largest), so in a browser it is late news, not a busy card. `gpu.mjs` now draws all the same. Same PC run, portrait: 136 fps, against 76 with the advice taken.
- The button has two more looks: "Lighter bloom" (3 steps in place of 6) and "Late frames left out" (as before). Its "refused" is now "late".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-25T17:36:00-05:00 | 2026-12-25T18:08:36-05:00 | 0h 32m | `2951c053` | part: P1, P3.1, P3.2, P3.4; gate: 3D timings from both phones |
| 2 | 2026-12-25T21:43:00-05:00 | 2026-12-25T22:09:11-05:00 | 0h 26m | `0dbd6a4d` | part: P3.3; the Samsung then drew 60 (timed 2026-12-25, 0.2.1172) |
| 3 | 2026-12-25T23:25:00-05:00 | 2026-12-26T00:04:12-05:00 | 0h 39m | `4ad0b143` | done: P2, P4 |

## Outcome (2026-12-26)
**Intent.** The web page answers a tap at once and draws smoothly on Christian's iPhone 17 Pro and Samsung, in 3D and 2D.

**Applied solution.**
- **P1, P3 (3D):** see "Session 1: as built" and the timings above. The Samsung timed again on 0.2.1172: 60 frames a second in every look, slowest 5% 17 ms, 47 to 109 "late" that no longer cost a frame; with the late frames left out as before, 36. Both phones are over the target of 45.
- **P2 (2D), `Board.kt`:** the picture holds the ground alone (`TerrainKey`: board, props, icons, surfaces). Areas, edges, decks, altars and objectives are drawn over it in a layer of their own (`drawOver`), so a tap, a choice or an objective's new owner paints nothing again. `paintSliced` paints a tile at a time and on the web gives the thread back about every 6 ms. `TerrainPictures` keeps them: on the web three (as shown, as while a move is planned, bare), painted at the match's start and kept through a look at the 3D table; on Android two, as before. Until a new one is ready the last of the same table stays.
- **Not in the plan:** a finished picture is marked unchanging on the web (`finished()`), meant to spare the graphics card a new copy each time it is drawn; not timed apart. Three pictures, not two, as planning a move shows other marks: up to 48 MB on the web.
- **Zoomed in on the web** the picture is drawn while the camera, a unit or the fade moves, and the sharp tiles 0.25 s after it rests.

**Measured** (headless Chromium, RTX 3060 Laptop, 402x700 at 3 pixels to the point, the same table and warbands, one run each): stretches of work over 50 ms.

| What | Before | After |
|---|---|---|
| Match start | 260, 239, 235, 662 ms, more under 121 | 94 ms |
| Tap a unit | none | none |
| Activate | 531 ms | none |
| End, then the AI's Dash (9 s) | 597, 374, 60 ms | none |
| 2D to 3D, the longest | 681 ms | 516 ms |
| 3D to 2D | 346, 74 ms | none |

Another table in the same shape had one of 54 ms after End, and in landscape one of 51 ms. So the target of 50 ms is met but for a few ms now and then. Confirming a Move was not timed in 2D: the script did not reach it.
**Looks:** the match's first picture is the same before and after but for 119 pixels, the counter's digits among them. On the emulator (Android) the map at rest, zoomed in and out, with decks and a Move area draws as it should; the fade was seen only on the web.
**Tests:** `TerrainPicturesTest` (sliced as in one go, pixel for pixel; kept; what stands in). 470 app tests.

**Left out.** 2D to 3D still stops the page about half a second or more: APP-240 (finding). The map builder's and the calculator's work on the page's thread: APP-241 (finding).

**Phone test.** APP-239 in 07: does a tap still feel late, in 2D and 3D. Not a gate.
