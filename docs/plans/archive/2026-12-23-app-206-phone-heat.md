# APP-206: the phone heats up during a match (plan)

Written against 3192ac0 (main, 2026-12-23, the planner). No code changed.

**Lane, model, size:** [THREAD] [Opus], 2-3 h, one session. Rendering only; no rules, no protocol change.

## Christian's ask (2026-12-23)
"MAX PRIORITY, PHONE HEATS UP A LOT."

## Causes found in the code (3192ac0; read, not measured on a phone)
1. **The 3D table is drawn on every screen refresh, all match long,** even when nothing moves: `TableRenderer.frame.doFrame` renders whenever `eyeCam == null`. Only the Eye view rests (APP-13). On a 120 Hz screen that can be 120 full frames a second.
2. **Each frame is dear:** full resolution, with a 2048 shadow map, ambient occlusion, bloom, depth of field, fog and FXAA.
3. **Resting only when nothing changes would not be enough:** every figure's idle runs at 5 fps with its own offset (`SpriteRows.atRest`, `id * 137 % 1000`), so with 16 figures some frame changes about 80 times a second, and `touch()` then draws `STALE_FRAMES` (4) more.
4. **The 2D map redraws without end** while a unit is active: the gold pulse (`Board.kt` ~1094) asks for a new frame at every refresh.
5. **Small:** `HdBoard.kt` ~189 polls `renderer.fps` twice a second even with the counter hidden; if composition reads it, `setModels` touches the scene each time.

## Steps
1. **Draw only on change, table view too.** In `doFrame` the condition becomes `stale > 0` for both views. Every setter that changes the picture calls `touch()`, and only when something did change: `setBoard`, `setHighlights`, `setBaseDiscs`, `setMotion`, `setModels`, `setGhosts`, `setRanges`, `setFocus`, `setCamera` and `aim` (a different camera), `setEye`, `followShot`, `stopFollow`, the ghost colours and embers. `setBlast`, the resize and the swap chain do already; `moving` and a changing cut stay. `setModels` stops touching on an unchanged list. A frame `beginFrame` refuses does not count as drawn.
2. **One idle beat for all.** In `SpriteRows.atRest` the offset becomes a whole number of frames (`(id * 137 % frames) * 1000 / fps`), so all idles change on the same tick: 5 draws a second at rest. An idle change draws 1 frame, not `STALE_FRAMES` (`touch(frames = 1)`, never lowering a larger count).
3. **At most 60 frames a second while something moves.** Skip a refresh that comes less than about 15 ms after the last drawn frame, and on Android 11 or later ask the surface for 60 (`Surface.setFrameRate`), so a 120 Hz phone does not draw twice as much.
4. **The 2D pulse in steps.** Replace the endless `Animatable` with a value stepped 8 times a second over the same 1.8 s, still running only with an active unit. Two tests move the clock by hand because of it (`SelectionTest`, `TargetRowTest`): keep them green.
5. **Rest off screen.** Post no frame callback while the activity is stopped or the surface is gone, and post again when it is back.
6. **The fps counter tells the truth.** It counts frames drawn, and `HdBoard` polls it only with Options > Show timings on. Beside it, with timings on, show the phone's thermal status (`PowerManager.currentThermalStatus`, Android 10 or later) so Christian can report it.
7. **Options > Battery saver, off by default:** the 3D table at 0.75 of the resolution each way (`View.dynamicResolutionOptions`, fixed scale), without ambient occlusion or depth of field. English and Spanish. It turns itself on for the rest of the match when the thermal status reaches SEVERE, with one notification; the saved option does not change.

Do 1 to 6 first and commit them; 7 is a second commit.

## Tests
- Pull the decision out into a pure class (`engine/.../play/FramePacer.kt`: `touch`, `shouldDraw(nowNs)`, `drawn`), with `FramePacerTest`: nothing to draw at rest; 5 draws in a second of idles for 16 figures; at most 60 a second at 120 Hz; a refused frame is drawn at the next refresh; a touch during an idle draw keeps its larger count.
- `SpriteRowsTest`: idles of different ids change frame on the same tick and do not all show the same frame.
- App: compile, `:app:testDebugUnitTest`, the catalog tests and `OptionsTest` for step 7.
- On the PC's emulator, with timings on: 3D at rest reads about 5, a Move and a camera drag up to 60, and nothing stays stale: pan, pinch, turn, select, highlights, Undo, a shot, a model taken Out, the 2D/3D switch, the Eye view and back, turning the phone, home and back.

## Phone check (07 B, add it with the code)
`### APP-206: the phone's heat [PHONE]`
1. Options > Show timings on. In 3D, touch nothing for 10 seconds on your turn. Expect: the counter falls to about 5.
2. Play 15 minutes in 3D, not charging. Expect: warm at most. Note the battery percentage before and after and the thermal status shown.
3. If it is still hot, turn Battery saver on, play 10 more minutes and say whether it helps.

Not a gate for other items. If step 2 fails, the numbers become a finding.

Commits: `APP: APP-206 the table is drawn only when something changes`, `APP: APP-206 battery saver`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T23:46:50-05:00 | 2026-12-23T00:38:12-05:00 | 51m | 86eff333, 5fa188f6, e92bfed8, df6ef67a | stale check: small drift; wait: the second check on the PC |
| 2 | 2026-12-23T02:40:57-05:00 | 2026-12-23T02:41:25-05:00 | 0m | docs only | done |

Started 2026-12-22T23:46:50-05:00 · Resolved 2026-12-23T02:41:25-05:00 · Elapsed 2h 54m · Active 51m

## Outcome (2026-12-23)
**Intent:** the phone heats up a lot during a match (Christian, max priority): stop drawing when there is nothing new to see.

**Applied solution** (PR 212), steps 1 to 7 as planned:
- `engine/.../play/FramePacer.kt` decides when the 3D table draws; `TableRenderer` calls `touch()` where the picture changes, and an unchanged camera, model list, ghosts or focus does nothing. No frame callback while the activity is stopped or the surface is gone. The surface asks for 60 Hz.
- Idles share one tick (`SpriteRows.atRest`, `idleClock`, `idleTick`), so the pictures are looked at again only 5 times a second at rest. The 2D pulse has 8 steps a second.
- The counter shows frames really drawn, with "heat n of 6" beside it (Android 10 or later).
- Options > Display > Battery saver; `HeatGuard` turns it on for the rest of the match at SEVERE (`Holder.hotMatch`, so an Undo keeps it).
- **Not in the plan:** with every idle changing in the same frame, the one upload buffer they shared put figures beside their bases. Each now has its own (`showFrame`).

**Measured on the PC's emulator:** 5-6 fps at rest (table and Eye view), 57 while dragging the camera, at most 60 in AI moves. No phone was measured.
**Tests:** `FramePacerTest`, `SpriteRowsTest`, `HeatGuardTest`, `OptionsTest`; app unit tests 342 passed. On the emulator nothing stayed stale: pan, turn, select, highlights, Undo, a shot, a model Out, 2D/3D, Eye view, rotation, Home and back, the saver on and off.
**Not checked:** pinch (the emulator takes no two-finger input), and the Eye view beside low cover (APP-204's mesh built off the frame loop; `putTerrain` asks for frames itself, but it was not seen).
**Left out:** the strip over the top of the 3D view that bloom makes, also on main: APP-218 (finding).
**Phone test:** APP-206 (07 B).
