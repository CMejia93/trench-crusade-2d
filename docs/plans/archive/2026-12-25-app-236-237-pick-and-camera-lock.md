# APP-236, APP-237: picking without the action bar, and a camera locked on the acting model (plan)

**Changed (Christian, 2026-12-25, while APP-236 was built):** "when chosing activsing model remove de left and right arrows plus the activate play button and reuse the deploy panel but onlys show the remainig non activsted models and replace the deploy rest with activate button". It replaces the square arrows.

Written against accfd131 (main, 2026-12-25, the planner). No code changed or run.

**Asked (Christian, 2026-12-25):** while moving, the camera stays centred on the acting model and can still rotate; the same while choosing the model to activate; the buttons that cycle through the models square; the action bar hidden, "only while picking".

**Lane, model, size:** APP-236 [CODE] [Sonnet], 1-1.5 h. APP-237 [THREAD] [Opus], 3-4 h. Two threads.
**Order:** APP-236 done. APP-237 after APP-120's P2a to P2c are on main (Dec 26, Lima): they move `HdBoard.kt` to `commonMain` and rewrite about 200 of its lines, and the web then has the same 3D camera. APP-237 lands after APP-236 (both edit `GameScreen.kt`), on any day.
**Collisions checked (accfd131):** APP-231 (`Board.kt` drawing, `LevelDraw.kt`, `MoveDraw.kt`): APP-237 edits other parts of `Board.kt` and comes after it. APP-120's bundle: none of APP-236's files. APP-218: `TableRenderer.kt` only, 3 lines; no shared file. APP-28 H7 deletes the Classic layout later: nothing here depends on it. RULES-25 to 29, SIM-59, MOVE-22: `engine/` rules only. APP-103, APP-146, APP-227: none.

## APP-236: a row of units to activate, no action bar while picking
Tactical HUD only. "While picking" is `Prompt.PickModel`; during the Activation the bar is as it was.
1. **The row** (`HudDeployRow.kt`, `HudPickRow`): the deployment panel (a row along the bottom in portrait, a column at the left in landscape) lists the models that can still activate, each with ⓘ, under "Choose a unit to activate". A tap on a token previews it, as a tap on the table does; ▶ Activate stands where "Deploy rest" is. A second tap on the table still activates; Tab still steps.
2. **No ‹ ›, no on-table ▶, no action bar.** `PickMarks.kt` keeps only 🎯 Fire's mark (`HudLayout.underMark`).
3. **The stat panel** stands above the row in portrait, and at the right in landscape.
4. **The end-of-Activation note** stands there with no row; the row comes in after it.

## APP-237: the camera locked on the model
**Readings:**
- *Locked* means the model stays in the middle of the part of the map the HUD leaves free. A drag no longer pans. Pinch, the wheel and −/+ zoom about the model; a tap on a side edge (3D) and the Classic turn buttons turn round it.
- *While picking:* on the previewed model; a token of the pick row, Tab or a tap on another candidate takes the lock along.
- *While moving:* from the Activation's start while a Move, Dash or Retreat is what a tap means (`hoverMode`'s conditions, a lifted figure and a laid-out route included), and while the figure walks. The opponent's walks too: it is the acting model then.
- *Not locked:* choosing or arming a target, aiming at a point, the Eye view, a question to answer, deployment, a shot or spell playing. Those frame more than one model, as today. The lock returns after them.
- **The way out:** ⤢ shows the whole field and frees the camera, ⟲ too, until the next pick, the next step of the move, or another ⟲ or ⤢. Without it the table could not be looked over during your own Activation.
- Options > "Camera follows the action" off: no lock, everything as today. Its note says so (EN, ES).

1. **Who is locked:** a pure function in `GameScreen.kt`, `lockOn(...)`: the model's id or null, from the prompt, `previewId`, the choices open and the setting. Tested by itself. It goes to `CameraCtl` as `lock`, with `freed` set by "fit" and "reset" and cleared as above. Both panes read it.
2. **2D** (`Board.kt`): `centreNow()` with a lock is `centring` on the model (while it walks, on the figure's own clock, as `Track` does). `onPan` and the drag do nothing, `onZoom` keeps the centre. `clamp` would push a model near the table's edge out of the middle: with a lock it is not applied, and the ground beyond the table is `P.bg`. Check that the terrain picture and the drawing of "cells in view" bear that. When the lock ends, the view eases back inside.
3. **3D** (`HdBoard.kt`): the same with `TableCamera.centring`; `turned` swings round the target, so the centring is worked out again on each frame of the swing, for the model to stay put on the screen. `centredOn` keeps the target on the table, and `panned` too: with a model at the edge the HUD's offset may be cut off; let the lock pass it.
4. **What else moves the camera:** under a lock the "focus" of Move and Dash and the framing of a previewed unit (`forPreview`) change only the zoom, so that the range fits; "centre" from a tap on another model does nothing (its stat panel still opens). `take()` no longer stops the following while locked: only ⤢ and ⟲ do.
5. **A new lock** glides there in 300 ms, at the present zoom, unless that is under 1.5 (the whole field): then as `forPrompt` frames it.
6. **The marks** (`PickMarks.kt`): nothing to do. APP-236 removed ‹ › and the on-table ▶; the pick row does not move with the camera. `FireMark` stays as it is (a target is not locked).
7. **Heat:** a lock that rests must not ask for frames (APP-206): work out the centre when it is read, no endless animation.
8. Tests: `lockOn` for each prompt and choice; `CameraFollowTest`: with a lock a drag leaves the centre, a pinch keeps it on the model, a walk ends on it, ⤢ frees, the next pick locks, setting off leaves all as before; the cases there where a drag takes the camera from a walk change; a model in a corner is in the middle. `TableViewTest`: `centring` after `turned`, for every step and with insets, projects the model to the same point. `TappedModelTest`.

**Look at:** pictures in 2D and 3D, landscape and portrait, of a model in a corner, locked, and turned; `p2/tools/drv.mjs` in `/mnt/project-files/app-120/` drives the web's 3D table without a phone.

Commit: `APP: APP-237 the camera stays on the model you pick and move`
**Phone test:** smoke steps 4, 5, 6 and 16, reworded in the same commit (the lock, ⤢ to look round). For Christian: does a drag that does nothing feel right, and is a long Dash easy to lay out from the locked view.

## Execution log
APP-236:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-24T22:59:30-05:00 | 2026-12-24T23:25:00-05:00 | 26 min | b3e8fe8 | done, with Christian's change of the pick screen |

APP-237:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-24T23:55:46-05:00 | 2026-12-25T01:21:16-05:00 | 86 min, 59 active | b1d34b26, 5a004d7b | done (PR 241) |

## Outcome (2026-12-25)
**Intent (APP-236):** picking the unit to activate without the action bar, with easier buttons to go through the units. **Applied:** as "APP-236" above, in Christian's changed form (commit b3e8fe8, `HudPickRow`; tests in `SelectionTest` and `HudLayoutTest`, run on the cloud desktop harness). The plan's square arrows were dropped, and with them the change to where they stand off the screen. **Left out:** nothing. **Phone test:** smoke steps 4 and 14, APP-54 step 1.

**Intent (APP-237):** while you pick a unit or move it, the camera stays centred on it and can still turn. **Applied:** as planned (PR 241, commits b1d34b26 and 5a004d7b). `lockOn` in `GameScreen.kt` says which model holds the camera; the 2D map (`Hold` in `Board.kt`) and the 3D table (`HdHold` in `HdBoard.kt`) keep it in the middle of what the panels leave free, at the table's edge too (`TableCamera.standing`). A drag does nothing, a zoom or a turn is about the model, and ⤢ or ⟲ frees the camera until it is pressed again or until the next pick, step or action. The option "camera follows" turns the lock off too. **Tests:** `CameraFollowTest`, `SelectionTest`, `TableViewTest`; also played on the real web page in Chromium, 2D and 3D, landscape and portrait, and again with APP-120's 3D table on for everybody. **Different from the plan:** the camera no longer zooms again when the locked unit's Activation starts; an opponent's Activation and walk are locked too; in 2D the lock replaced `Track` (APP-194). `CameraFollowTest` and `TargetRowTest` now let the screen go idle before they move the clock: under Robolectric a change was otherwise seen one step late. **Left out:** nothing. **Not checked:** on a phone. **Phone test:** smoke steps 4, 5, 6 and 16; judge whether a drag that does nothing feels right, and whether a long Dash is easy to lay out.

**Changed later (APP-237, 2026-12-25, Christian's request; PR 249, commit abe3f6aa):** once a unit is activated the camera is free while you choose its route; it locks only while the Move or Dash plays. Picking the unit stays locked. `lockOn` lost its case for `PickAction`; tests in `SelectionTest`.
