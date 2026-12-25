# APP-236, APP-237: picking without the action bar, and a camera locked on the acting model (plan)

Written against accfd131 (main, 2026-12-25, the planner). No code changed or run.

**Asked (Christian, 2026-12-25):** while moving, the camera stays centred on the acting model and can still rotate; the same while choosing the model to activate; the buttons that cycle through the models square; the action bar hidden, "only while picking".

**Lane, model, size:** APP-236 [CODE] [Sonnet], 1-1.5 h. APP-237 [THREAD] [Opus], 3-4 h. Two threads.
**Order:** APP-236 any time. APP-237 after APP-120's P2a to P2c are on main (Dec 26, Lima): they move `HdBoard.kt` to `commonMain` and rewrite about 200 of its lines, and the web then has the same 3D camera. APP-237 may be built that day but lands on another (not on the day of another drawing item), and after APP-236 (both edit `PickMarks.kt` and `GameScreen.kt`).
**Collisions checked (accfd131):** APP-231 (`Board.kt` drawing, `LevelDraw.kt`, `MoveDraw.kt`): APP-237 edits other parts of `Board.kt` and comes after it. APP-120's bundle: none of APP-236's files. APP-218: `TableRenderer.kt` only, 3 lines; no shared file. APP-28 H7 deletes the Classic layout later: nothing here depends on it. RULES-25 to 29, SIM-59, MOVE-22: `engine/` rules only. APP-103, APP-146, APP-227: none.

## APP-236: square arrows, no action bar while picking
Tactical HUD only. "While picking" is `Prompt.PickModel`; during the Activation the bar is as it was.
1. **Arrows** (`PickMarks.kt`): ‹ and › get the action bar's 6 dp corners in place of `CircleShape`; same 34 dp, colours and 48 dp touch box. ▶ Activate keeps its shape.
2. **No bar** (`GameScreen.kt`): `barShown` no longer counts `pickModel`. Remove `pickBarButtons`, `pickShown`, `pickOff` and `onOff` with their branches, tests and comments. ⓘ is not lost: the stat panel has "Full status", and a long press opens the sheet.
3. **The end-of-Activation note** stands in the bar's place while no bar shows. A picked model must still send it away: `noteShown` also asks that `pickModel` is null.
4. **Off the screen:** the bar offered ▶ then. Now `HudLayout.pickMarks` never gives null for a model on the table: with its middle off the map, ▶ and the arrows stand at the nearest edge (its `free` already keeps boxes on the map). `FireMark` uses the same function: it stays as it is, null when its point is off the screen (a parameter).
5. **Room:** in portrait the stat panel may stand lower (`STAT_BOTTOM` was the bar's row): the 6 dp margin while picking. The scoreboard drops back by itself (`counterLift`).
6. Tests: `HudLayoutTest` (the pick bar's cases go; no "hud-actionbar" at a `PickModel` prompt, both orientations; the marks for a model off each edge), `SelectionTest` (the panel shows without the bar; ▶ and the arrows still work; the note goes when a model is picked), `HudRouteTest`.

Commit: `APP: APP-236 square arrows and no action bar while picking a unit`
**Phone test:** smoke steps 4 and 14, APP-54 step 1 (reword them in the same commit: no ⓘ in the bar, "in the bar instead" goes).

## APP-237: the camera locked on the model
**Readings:**
- *Locked* means the model stays in the middle of the part of the map the HUD leaves free. A drag no longer pans. Pinch, the wheel and −/+ zoom about the model; a tap on a side edge (3D) and the Classic turn buttons turn round it.
- *While picking:* on the previewed model; ‹ ›, Tab or a tap on another candidate takes the lock along.
- *While moving:* from the Activation's start while a Move, Dash or Retreat is what a tap means (`hoverMode`'s conditions, a lifted figure and a laid-out route included), and while the figure walks. The opponent's walks too: it is the acting model then.
- *Not locked:* choosing or arming a target, aiming at a point, the Eye view, a question to answer, deployment, a shot or spell playing. Those frame more than one model, as today. The lock returns after them.
- **The way out:** ⤢ shows the whole field and frees the camera, ⟲ too, until the next pick, the next step of the move, or another ⟲ or ⤢. Without it the table could not be looked over during your own Activation.
- Options > "Camera follows the action" off: no lock, everything as today. Its note says so (EN, ES).

1. **Who is locked:** a pure function in `GameScreen.kt`, `lockOn(...)`: the model's id or null, from the prompt, `previewId`, the choices open and the setting. Tested by itself. It goes to `CameraCtl` as `lock`, with `freed` set by "fit" and "reset" and cleared as above. Both panes read it.
2. **2D** (`Board.kt`): `centreNow()` with a lock is `centring` on the model (while it walks, on the figure's own clock, as `Track` does). `onPan` and the drag do nothing, `onZoom` keeps the centre. `clamp` would push a model near the table's edge out of the middle: with a lock it is not applied, and the ground beyond the table is `P.bg`. Check that the terrain picture and the drawing of "cells in view" bear that. When the lock ends, the view eases back inside.
3. **3D** (`HdBoard.kt`): the same with `TableCamera.centring`; `turned` swings round the target, so the centring is worked out again on each frame of the swing, for the model to stay put on the screen. `centredOn` keeps the target on the table, and `panned` too: with a model at the edge the HUD's offset may be cut off; let the lock pass it.
4. **What else moves the camera:** under a lock the "focus" of Move and Dash and the framing of a previewed unit (`forPreview`) change only the zoom, so that the range fits; "centre" from a tap on another model does nothing (its stat panel still opens). `take()` no longer stops the following while locked: only ⤢ and ⟲ do.
5. **A new lock** glides there in 300 ms, at the present zoom, unless that is under 1.5 (the whole field): then as `forPrompt` frames it.
6. **The marks** (`PickMarks.kt`): they no longer hide while a finger drags or the camera glides between two candidates, so ‹ and › stay under the finger. They are placed by where the camera is heading (`FocusCtl.project`).
7. **Heat:** a lock that rests must not ask for frames (APP-206): work out the centre when it is read, no endless animation.
8. Tests: `lockOn` for each prompt and choice; `CameraFollowTest`: with a lock a drag leaves the centre, a pinch keeps it on the model, a walk ends on it, ⤢ frees, the next pick locks, setting off leaves all as before; the cases there where a drag takes the camera from a walk change; a model in a corner is in the middle. `TableViewTest`: `centring` after `turned`, for every step and with insets, projects the model to the same point. `TappedModelTest`.

**Look at:** pictures in 2D and 3D, landscape and portrait, of a model in a corner, locked, and turned; `p2/tools/drv.mjs` in `/mnt/project-files/app-120/` drives the web's 3D table without a phone.

Commit: `APP: APP-237 the camera stays on the model you pick and move`
**Phone test:** smoke steps 4, 5, 6 and 16, reworded in the same commit (the lock, ⤢ to look round). For Christian: does a drag that does nothing feel right, and is a long Dash easy to lay out from the locked view.

## Execution log
APP-236:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

APP-237:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
