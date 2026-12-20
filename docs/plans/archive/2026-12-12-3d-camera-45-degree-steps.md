# 3D view: turn the camera in 45° steps instead of 90° (plan)

Written against commit 93d6698 (2026-12-12). No code changed. Lane: APP, with a small engine part (`play/TableCamera.kt`).

## Today (checked on 93d6698)
- `TableCamera.turn` is a quarter, 0..3; `yaw = 45° + 90° × floorMod(turn, 4) + spinDeg`, so the view is always from a **diagonal corner**.
- `turned(by)` adds a quarter and sets `spinDeg = -90 × by`; `HdBoardPane` animates `spinDeg` back to 0 in 450 ms (`HdBoard.kt:~103`).
- Everything else derives from `yaw`: projection, tap ray and picking, `panned`, the renderer's camera, and the standees, which turn to face the
  camera about the vertical (`TableRenderer.kt:427-430`). The sun is fixed in the world (`direction(-0.55, -0.62, -0.35)`), shadows on.
- Tests: `TableViewTest` loops `turn in 0..3` (lines 63, 83) and uses `turn = 2` as "the opposite corner" (line 97).

## Change
1. **`TableCamera`:** `turn` becomes an eighth, 0..7. Add `STEPS = 8`, `STEP_DEG = 45.0`.
   `yaw = 45° + STEP_DEG × floorMod(turn, STEPS) + spinDeg`. Even turns are today's corner views (old turn k = new turn 2k); odd turns look
   straight along a table axis (from an edge). `turned(by)` uses `floorMod(turn + by, STEPS)` and `spinDeg - STEP_DEG × by`.
   Keep the 45° offset so the **default view stays the same diagonal** as today.
2. **`HdBoardPane`:** spin animation 450 → 300 ms (half the angle). Repeated taps while spinning must add up: start the new spin from the
   current `spinDeg` (today `turned` already subtracts from `spinDeg`; check that a tap mid-spin does not jump: launch the animation with
   `Animatable(tc.spinDeg)` from the latest value, cancelling the old one, which `LaunchedEffect(cam.n)` already does).
3. **"Fit" (⤢)** keeps the turn (it already passes `turn = tc.turn`); `fitDistance` uses the table diagonal, so an edge-on view still fits.
4. **A small compass** in the map's top-right column under ⟲ ⟳: an arrow pointing at the player's deployment edge (or "N"), rotated by `yaw`.
   With 8 views it is easy to lose which way is which. Tapping it returns to turn 0. **[decide]** include it (recommended) or not.
5. **Optional, not asked:** two-finger twist to turn, snapping to the nearest 45° on release. `detectTransformGestures` already gives the
   rotation; today it is ignored (`_`). Listed as a follow-up item, not in this change.

## Things to check at the edge-on (odd) views
- Wall and trench-bank sides facing the camera are seen square-on: walls hide more of what stands behind them. Picking already walks the ray
  over the height grid, so taps stay right; only the look changes.
- Standees: a flat picture seen edge-on never happens, as they billboard to `yaw`.
- Sun and shadows: fixed in the world, so faces facing away from the sun are darker in some views. Check that no view is badly lit (for example
  one with the camera looking straight into the shadowed sides); if one is, tilt the sun a little, not per view.
- The overlay rings, route and ghost base are projected with the same camera, so nothing to change.

## Tests (`TableViewTest`)
- Loops over `0 until TableCamera.STEPS` instead of `0..3`.
- The "opposite corner" case uses `turn = 4`.
- New: `turned(1)` eight times returns to the start; `turned(1).copy(spinDeg = 0).yaw - yaw == 45°`; an odd turn's eye is straight above
  one table axis (`eye.x == target.x` or `eye.z == target.z` within 1e-9, depending on the step).
- New: at an edge-on view a tall column hides the cell straight behind it along that axis.
- PC app compile.

## Size
About 1-2 hours. `[CODE]`.

## Proposed backlog items
- **APP-20** [CODE]: 3D camera turns in 45° steps (`TableCamera` eighths, 300 ms spin, compass) per
  `docs/plans/2026-12-12-3d-camera-45-degree-steps.md`.
- **APP-21** [PHONE]: check the eight 3D views on the phone: lighting, picking at edge-on views, quick repeated turns, compass.
- **APP-22** [TEAM] (optional): two-finger twist to turn the 3D view, snapping to 45°.

## Amendment (2026-12-17, APP-97)
APP-22 is dropped (Christian, 2026-12-17, Match screen review): APP-97 (backlog) removes the two-finger twist and turns the 3D view by 22.5° per tap on the middle of the left or right edge, so there is no free twist left to snap to 45°. APP-22 is removed from 03 without an 08 entry (nothing was built).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Amendment (2026-12-19, plans audit)
Done before 08 existed: APP-20 (eight 45° views, `TableCamera.STEPS = 8`) is in `docs/fixed-bugs.md`; APP-22 was dropped (amendment above). Nothing to run. Moved to `docs/plans/archive/` at Christian's request (2026-12-19, `docs/plans/2026-12-19-plans-audit.md`).
