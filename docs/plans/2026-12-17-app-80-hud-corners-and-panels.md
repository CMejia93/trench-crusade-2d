# APP-80, APP-79, APP-81, APP-82, APP-83, APP-84, APP-86, APP-87, APP-91: HUD corners, markers and sliding panels (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** all [CODE] [Sonnet], well-specified layout work. 2.5-4 h together (APP-76/77 took 2m, APP-74 16m; this is nine pieces, so one or two sessions, in the order of the steps). APP-84 (sliding) goes last because it wraps the pieces the others place.

**Decided (Christian, 2026-12-17, Match screen review):**
- No lists of models to activate (yours or the enemy's). Bottom right: `[your faction logo] [active count] vs [enemy active count] [enemy faction logo]`, counting models not Out of Action.
- A ring under every model, the size of its base.
- Activating: a small marker over each unit that can still activate; tap the model to show a confirm marker over it; tapping that activates. No Activate button.
- The model status panel: about 30% of the screen width on the right; it never covers the action bar or the bottom message area, never reaches the top or bottom edge (no corners), and leaves a clear gap to the action bar.
- Top left: only **Menu** (the game menu) and **Undo** next to it. Undo keeps exactly what it does today.
- Camera buttons: only "reset to the match's starting angle", "whole field" and "2D view", in one row in the top-right corner, about 15% larger.
- Game menu: the log in a left panel, a button to the game options (the first screen's Options), a button to end or restart the match or cancel back to it.
- Every panel slides in and out instead of appearing.

**Readings taken (tell Christian):** the app has no faction logos: the counter uses a round badge in the faction's colour with its initials until art exists (a 06 finding for the art). Portrait keeps today's bottom model sheet (the 30% panel is landscape). The fps label (APP-79) shows only with Options > Show timings, at the top left under the Menu row.

## Today (3fbf1b8)
`HudRosterRail` (`HudActionBar.kt` ~91-117) at the bottom right while picking a model, with an Activate button on the previewed model's card (`GameScreen.kt` ~360-373, ~717). Undo (↶) and restart sit in the drawer's header (`Sidebar.kt` ~288-320; `GameScreen.kt` ~681 `onUndo`, `onRestart`). `HudCameraBar` and `HudLayout` in `HudCamera.kt` (top right since APP-77). The model sheet: `ModelSheet` (`HudModelSheet.kt`), placed by `sheetMod` (`GameScreen.kt` ~715). Rings in 3D: `drawHdOverlay.ring` (`HdBoard.kt` ~358); in 2D: `Board.kt` ~1118-1133. fps label: `HdBoard.kt` ~341.

## Steps
1. **APP-80** Remove `HudRosterRail` and its enemy toggle. Add `HudForceCounter` at `Alignment.BottomEnd`: two badges and counts from `view.models` (`alive && !outOfAction`, by side), "vs" between; `hudRect("hud-count")` so `HudPlacement` keeps the roll strip off it.
2. **APP-79** fps label: only with Options > Show timings, under the top-left row.
3. **APP-81** A thin ring under every model on the table, radius `Geometry.radius(baseMm)`, your colour or the enemy's, drawn before the other rings (3D `drawHdOverlay`, 2D `Board.kt`), so selection rings stay on top. Its size follows RULES-14 later through `baseMm`.
4. **APP-82** While `Prompt.PickModel`: a small marker (gold chevron) above the head of each candidate (`Geometry.eyeHeight(baseMm) + 0.7`, as the cover badge ~389), 3D and 2D. A tap on a candidate previews it (today's preview) and shows a larger "▶" confirm marker over it; a tap on that marker (or on the previewed model again) activates. Remove the card's Activate button. Hit-test the marker before the models (`tapped`, `GameScreen.kt` ~54).
5. **APP-86** Top-left row: Menu (☰) and Undo (↶, the same `onUndo` and `canUndo`); remove ☰ from the action bar and the bottom-left menu pieces; the top bar keeps the turn/VP.
6. **APP-87** `HudCameraBar` keeps three buttons: reset (frames the match's starting shot, APP-95's deployment view once it exists; today's "home" framing until then), whole field, 2D view; one row in the top-right corner (`CAMERA_TOP` at the top inset), sizes ×1.15 (`HudLayout.CAMERA_SCALE`).
7. **APP-83** Landscape `sheetMod`: width `0.30 × screen width`, right edge with a margin, top under the camera row plus a gap, bottom above the top of the action bar's and the message area's `hudRect`s plus a gap; never full height. `HudLayout.sheetBounds(...)` as a pure function.
8. **APP-91** The game menu: Menu opens a left panel (`HudGameMenu`): the log (today's history list, the drawer's log; APP-92 replaces its content), **Options** (opens the first screen's Options over the match and returns to it), **End / Restart** (a small dialog: End match → `onExit`, Restart → `onRestart`, Cancel → close).
9. **APP-84** Sliding: `AnimatedVisibility` with `slideInHorizontally`/`slideOutHorizontally` for side panels (model sheet from the right, game menu and drawer from the left) and `slideInVertically`/`slideOutVertically` for bottom and top pieces (action bar, target card, messages, roll strip, deployment row later); 200-250 ms; one helper `HudSlide(edge)` so later pieces use it too.

## Tests
`HudLayoutTest`: the counter, the top-left row and the camera row never meet; the sheet bounds keep the gaps from the action bar, the message area and both edges in landscape at 16:9 and 20:9. App compile and app tests; the quick suite before delivering. 07: smoke check steps 4 (activate a model: marker, confirm marker) and 16 (camera row) reworded; no new phone test.

Commits: one per ID (`APP: APP-80 force counter at the bottom right`, …), or shared where two change the same lines (say so in the Outcome).

## Amendment (2026-12-17, APP-83)
Christian confirmed (2026-12-17): the 30% side panel is for landscape; portrait keeps today's bottom model sheet.

## Execution log (APP-80)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-79)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-81)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-82)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-86)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-87)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-83)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-91)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-84)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
