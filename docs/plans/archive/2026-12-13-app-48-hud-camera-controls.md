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
- **APP-48** [CODE]: HUD camera controls (2D/3D, ⟲ ⟳ compass, − + ⤢ ?) moved together to the upper left under the ☰ row; the roster rail sized so it never meets them or the target card. Plan: `docs/plans/archive/2026-12-13-app-48-hud-camera-controls.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Execution log

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T09:18:53-05:00 | 2026-12-14T09:47:22-05:00 | 28m | 86323a0 | done |

Started 2026-12-14T09:18:53-05:00 · Resolved 2026-12-14T09:47:22-05:00 · Elapsed 28m · Active 28m

## Outcome (2026-12-14)
- **Intent:** in the tactical HUD the camera controls and the roster rail no longer overlap: all camera controls sit together at the upper left, and the right edge holds only the roster rail and the target card.
- **Applied solution (86323a0):** new `HudCamera.kt` with `HudCameraBar` (row 1: 2D/3D with its lock ring, and in 3D ⟲ · compass · ⟳; row 2: − · + · ⤢ · ?) under the ☰ row, beside the drawer in landscape and under it in portrait, only ⤢ in the Eye view; and `HudLayout` (the HUD's numbers: camera top 40 dp, rail top 46 dp, card 52 dp up, `railMaxHeight`, `cameraOffset`). In `GameScreen.kt` the HUD drops the `TopEnd` column and the `BottomEnd` tools row (the Classic layout keeps both); the rail is anchored `TopEnd` at 46 dp with its max height down to 6 dp above the target card, measured with `onGloballyPositioned` (130 dp until measured); the calculation bars start 156 dp in on screens under 600 dp wide. Test tags on the HUD pieces.
- **Tests:** `HudLayoutTest` (Robolectric, 4 tests): no two of the ☰ row, camera bar, calculation bars, rail, target card, action bar and roll card overlap at 800 × 360 dp and 360 × 800 dp (in the opening position: ☰ row, camera bar, rail and roll card in landscape; ☰ row, camera bar, calc bars and roll card in portrait), the camera bar is under the ☰ row, and `railMaxHeight` / `cameraOffset` give the planned numbers (the target card only shows with an attack armed, so its room is checked on those numbers). All app unit tests green on the PC (HudLayoutTest 4, SmokeTest 3, TileDrawTest 11); app compile green; no engine change, so no engine tests (quicktest: none needed). CI run 49308083389 green.
- **Differences from the plan:** none in substance; the bar's width is a constant (156 dp) rather than measured.
- **Left out:** nothing from this plan. Found on the way: BUILD-13 (finding), the history APK names from `tools/publish-apk.ps1`.
- **Phone test:** APP-54 (07), steps 1-9 for APP-48.
