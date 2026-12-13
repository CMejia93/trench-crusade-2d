# APP-48: HUD camera controls together in the upper left (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account):
"The roster rail and the camera controls overlap; all camera controls go to the upper left of the screen."

Lane: APP, `[CODE]`, about 0.5 day. Files: `GameScreen.kt` (HUD branch), `HudActionBar.kt` (or a new `HudCamera.kt`), `Board.kt` (`MapButton`). No engine change.

## What the screen does today (HUD layout, landscape)
| Element | Where (`GameScreen.kt` ~600-640) | Size |
|---|---|---|
| ☰, turn / VP chip, "Your choice ☰" | `TopStart` row | 28 dp high |
| 2D/3D switch, ⟲, ⟳, compass (3D only) | `TopEnd` column | about 4 × 34 dp = 136 dp tall |
| −, +, ⤢, ? | `BottomEnd` row | 28 dp |
| Roster rail (`HudRosterRail`) | `CenterEnd`, `heightIn(max = 220.dp)` | on a 360 dp-high screen it spans about y 70-290 |
| Target card (`HudTargetCard`) | `BottomEnd`, 260 dp wide, 52 dp up | about 130 dp tall |
| Roll toast (`RollToast` → full `RollCard`) | `BottomCenter`, 240 dp wide, 70 dp up when the action bar shows | 150-210 dp tall for a hit + injury roll |
| Calculation bars (odds, charge, tests) | `TopCenter` | 1-4 rows |

So on a 360 dp-high phone the top-right column (y 6-142) and the bottom-right row run into the roster rail (y 70-290) and the target card,
and the roll toast covers more than half the height of the screen at its centre, which is where `CameraDirector` frames the attacker and target.

## Plan
- New `HudCameraBar` (in `HudActionBar.kt` or a new `HudCamera.kt`), under the ☰ / turn row at the top left, two rows of `MapButton`s:
  - row 1: **2D/3D** (`ViewSwitchButton`, keeps its lock ring), and in 3D **⟲ · compass · ⟳**;
  - row 2: **− · + · ⤢ · ?**.
  About 140 dp wide and 70 dp tall, so the top-left block (☰ row + camera bar) ends at about y 110.
- The `TopEnd` column and the `BottomEnd` tools row go away in the HUD layout (the Classic layout keeps its own; it is deleted in APP-28 H7).
- When the drawer is open it covers the left of the map: the camera bar moves to the drawer's right edge (`start = leftWidth + 6.dp`), so the
  view can still be turned while a prompt is read.
- Eye view (APP-13): the bar shows only ⤢ (back to the table), as the aim row does today.
- The right edge then holds only the roster rail and the target card: the rail is anchored `TopEnd` at y 46 and its max height is
  "screen height − 46 − (target card height + 58 if it shows, else 6)", measured with `onGloballyPositioned` on the card, so the two never touch.
- The calculation bars (`TopCenter`) get a start padding of the camera bar's width when the screen is narrower than 600 dp (portrait), so
  they do not run under it.
- Check: at 800 × 360 dp and 360 × 800 dp no two of ☰ row, camera bar, calc bars, rail, target card, action bar and roll strip overlap
  (a Robolectric layout test, `HudLayoutTest`, if the ui-test dependencies of BUILD-7 are in place; otherwise a phone check).

## Order and links
Independent of the other items; do it first (it frees the right edge that APP-49 and APP-53 use). Touches APP-28 (backlog) H5's roster rail.
Checks: PC app compile; engine tests for any engine piece; phone check APP-54 (reserved for 07, shared by APP-48 to APP-53).

## Proposed backlog item
- **APP-48** [CODE]: HUD camera controls (2D/3D, ⟲ ⟳ compass, − + ⤢ ?) moved together to the upper left under the ☰ row; the roster rail sized so it never meets them or the target card. Plan: `docs/plans/2026-12-13-app-48-hud-camera-controls.md`.
