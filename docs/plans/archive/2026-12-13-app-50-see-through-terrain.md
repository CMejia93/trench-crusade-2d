# APP-50: See-through terrain around the action (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account):
"The terrain should become see-through when the view focuses on a unit and its target, so it does not hide the action."

Lane: APP, `[THREAD]`, about 2.5 days. Files: `app/src/main/materials/terrain.mat` (+ rebuilt `.filamat`), `TableRenderer.kt`, `HdBoard.kt`, `Board.kt` (2D props fade), `Options.kt` / `Settings.kt`, engine `play/FocusSet.kt` (new).

## What the screen does today
3D: one opaque lit mesh (`TableMeshes.build`, `terrain.mat`, `TableRenderer.setBoard`). Models hidden behind it get a see-through
silhouette (`ghost.mat`), but the wall itself stays solid, so the action behind it is not seen. 2D: tokens are drawn over the cached terrain
bitmap, so terrain never hides a token there; what clutters the 2D map during an action is the prop icons, height labels and cover badges.

## Plan
**3D (the main part).** A cut-away in the terrain material, so the one mesh stays one draw call:
- `terrain.mat` gets `blending : masked` and parameters `float4 focus[4]` (x, y, z of a model's foot, w = radius in inches),
  `float3 camPos`, `float cut` (0 to 1, animated). In the fragment shader, for each focus point: the distance from the fragment's world position
  to the segment camera → focus (a capsule a little wider than the base, about 1.2"); a fragment inside a capsule, nearer the camera than the
  model and higher than the model's foot + 0.1" (so the ground under and around it stays) gets alpha `1 − cut × 0.7`, applied as screen-door
  dither (4×4 Bayer on `gl_FragCoord`) against the mask threshold. The wall reads as about 30% solid; models behind it are seen in full colour
  (their ghost silhouette is still drawn where the wall is left solid).
- `camPos` is set from the app, not read from the built-in camera, so the shadow pass cuts the same fragments (shadows of the cut part
  disappear near the focus: accepted for v1; listed in Risks).
- Rebuild with `tools/build_materials.sh` and matc 1.75.1 (same release as filament-android); commit the `.mat` and the `.filamat`.
- Embers and glow sprites inside a capsule fade the same way (tint alpha).
**Which models are the focus** (a pure engine helper `play/FocusSet.kt`, tested by `FocusSetTest`):
- while an Fx plays: its actor and target (or the area's centre for a BLAST, the path's end for a Travel);
- while you aim (an armed attack, a charge, a point ACTION): the active model and the target or the aimed cell;
- with a unit previewed (rail tap, PickModel): that unit;
- otherwise nothing (cut = 0). The eye view (APP-13) turns the cut off: it has its own look.
- To avoid cutting walls that hide nothing, a focus point counts only when `Sight` says terrain stands between the camera and that model
  (reuse the 3D camera's ray against the board heights, as `EyeCamera` does).
- `cut` eases in over 200 ms and out over 300 ms after the Fx ends, in `TableRenderer.doFrame` (no recomposition).
**2D (small).** During an Fx or while aiming, the terrain props layer (icons, height labels) is drawn at 35% alpha and the cover badges of
models that are not in focus are hidden, so the line between attacker and target reads clearly. Nothing else changes in 2D: tokens are
already drawn over the terrain.
**Options** (In a match): "See-through terrain": Around the action (default) / Off. A second mode, "All raised terrain at 50%", is cheap
to add with the same shader (cut everywhere above foot level) if the default is not enough on the phone.

## Order and links
Independent of the other items, and the largest. Makes APP-34 (backlog) (camera turns to see a hidden target) less needed, not obsolete. APP-13 (backlog)'s eye view turns the cut off.
Checks: PC app compile; engine tests for any engine piece; phone check APP-54 (reserved for 07, shared by APP-48 to APP-53).

## Risks
- Screen-door dither can shimmer when the camera moves. Fallback if it looks poor on the phone: draw the terrain twice, the opaque material
  skipping the cut fragments and a second, `transparent` material instance on the same mesh drawing only them at 30% (the mesh cannot be split
  ahead of time because the focus moves). Shadows near the focus are cut with the walls (v1).

## Proposed backlog item
- **APP-50** [THREAD]: see-through terrain around the focus models in 3D (masked dither cut-away in `terrain.mat`, `FocusSet` + `FocusSetTest`), 2D props faded during actions, Options switch. Plan: `docs/plans/archive/2026-12-13-app-50-see-through-terrain.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T14:40:06-05:00 | 2026-12-14T15:19:31-05:00 | 39m | 3ed09d3 | done (Opus) |

Started 2026-12-14T14:40:06-05:00 · Resolved 2026-12-14T15:19:31-05:00 · Elapsed 39m · Active 39m

## Outcome (2026-12-14)
**Intent.** When the view is about a unit and its target, the terrain between the camera and them turns see-through, so it does not hide the action.

**Applied solution** (3ed09d3, CI run 49379808711 green):
- `engine/.../play/FocusSet.kt`: `FocusSet.of` gives the focus (the action playing: actor and target, a BLAST's centre as wide as the blast up to 3", the mover; aiming: the active model and the armed target or the aimed cell; a previewed unit; nothing in the Eye view), `FocusSet.hidden` / `isHidden` keep only points that terrain hides from the camera (a cell walk from the eye to the model's foot, middle and head against `TableMeshes.solidTop`; one lookup per cell crossed, so it runs on every frame the camera moves). `FocusSetTest` (10 tests).
- `terrain.mat`: `blending : masked`, `focus` (float4[4], metres), `camPos`, `cut`; a capsule from the camera to 0.6 radii above each focus foot, only between them and above foot + 0.1", keeps 1 - 0.7 x cut of its pixels by a 4x4 ordered dither, with a soft rim (full cut inside 80% of the radius). `terrain.filamat` rebuilt with matc 1.75.1 for Windows.
- `TableRenderer`: `setFocus(armed, aimedCell, preview, on)`; each frame the focus follows the models where they are drawn, the hidden check reruns only when the camera or a point moved, `cut` eases in 200 ms and out 300 ms; embers inside a capsule fade with it. `camPos` is the app's own camera eye (table, Eye or chase camera).
- 2D (`Board.kt`): while an action plays or you aim, a bare-table picture (no props, no tile pictures) is drawn under the full terrain picture, which fades to 35% (200 ms in, 300 ms out; zoomed in, the same with a layer); the cover marks of models the focus does not name are hidden. Painted once when first wanted, then kept.
- Options > In a match > "See-through terrain": Around the action (default) / Off (both views).
- Differences from the plan: the hidden test walks cells instead of reusing `EyeCamera.hit` (it needs a segment, not a ray, and a skip round the model's own base). The second mode "All raised terrain at 50%" was not added (the plan made it optional, for after the phone check).
- Tooling: there was no matc on the PC and no WSL; Christian approved fetching the Windows release (2026-12-14). Only `matc.exe` is kept, in `C:\Users\Crist\tools\filament-1.75.1\` (outside the repo). It runs `tools/build_materials.sh` from Git Bash: `tools/build_materials.sh /c/Users/Crist/tools/filament-1.75.1/matc.exe` (only `terrain.filamat` was rebuilt here; a test rebuild of the unchanged `sprite.mat` came out the same size as the committed one). APP-30's Out of Action fade can use it.
- Tests: `FocusSetTest`; engine quick suite and the slow classes on the PC (one failure, `WarbandRulesTest` Choir "Dread Harmony", caused by uncommitted SIM-15 edits in the working tree, not in this commit; CI's quick suite is green); app compile and app unit tests.

**Left out.** Nothing from the plan. Not verified on a device: how the dither looks while the camera moves, shadows near the focus (accepted for v1), the frame rate cost of the masked terrain; all in the phone check.

**Phone test.** APP-54 steps 26-31 (07).
