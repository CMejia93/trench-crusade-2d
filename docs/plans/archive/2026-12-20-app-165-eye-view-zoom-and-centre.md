# APP-165: Eye view zoom, slower turning when zoomed, a tap centres the crosshair, and the Eye view for every ranged attack (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Opus]. 1-1.5 h: camera maths in `EyeCamera` (engine, tested), gestures and two buttons in the app. Opus because it is 3D camera work (01, "IDs and tags"). Compare APP-102 (6 min, the same files) and APP-13 phase 4.

## The findings (Christian, 2026-12-20)
1. "When given the option to make a ranged attack give the option to the player to preview the FIRST PERSON VIEW just like when point targeting."
2. "Add a zoom option for the FIRST PERSON VIEW, also make the pan slower the more zoomed in the view is."
3. "When point targeting on FPS when the player taps a point on the screen also center the crosshair on that point."

## Today (16edcb7)
- **APP-102 (done 2026-12-20 02:06, 0d8798d)** offers 👁 while a Shoot ACTION's target is chosen or armed (`aimsShot`, `GameScreen.kt` ~66 and ~827). Christian's phone may have had an APK from before it. It does not cover a spell that makes a Ranged Attack at a model (Burning Inferno or Light of Samael cast at a target, `castSpell`/`castTgt`, the spell cards), nor a Fight with a PISTOL (that is within 1", no need).
- `EyeCamera` (`engine/.../play/EyeCamera.kt`) has `fovDeg` (default `FOV_DEG = 60`), used by `project`, `ray`, the renderer (`TableRenderer.kt` ~1024) and the inset (`HdBoard.kt` ~747). Nothing changes it.
- `EyeOverlay` (`HdBoard.kt` ~660): a drag turns by `80° / screen width` per pixel, whatever the field of view; a tap aims at the cell under the finger (point aim) or picks a target (shot), and the view does not move.
- In the Eye view the camera bar shows only ⤢ (`HudCameraBar`, `eye = true`, `HudCamera.kt` ~254).

## Steps
1. **Engine, failing tests first** (`EyeCameraTest`):
   - `zoomed(factor)`: `fovDeg` divided by the factor, kept to `MIN_FOV_DEG = 12.0 .. FOV_DEG` (up to 5x). A pinch is a factor; a button is x1.5 or /1.5.
   - `turnScale`: `fovDeg / FOV_DEG`, so a drag at 4x turns a quarter as far (`turned` keeps its signature; the overlay multiplies).
   - `centredOn(sx, sy, w, h)`: the camera turned so the ray through that pixel becomes `forward` (yaw and pitch from the ray, pitch kept in `MIN_PITCH..MAX_PITCH`); `ray(w/2, h/2)` after it equals the old `ray(sx, sy)` within 1e-6 when the pitch limit is not hit.
2. **Zoom in the overlay.** `EyeOverlay` takes pinch (`detectTransformGestures`, zoom only; keep the one-finger drag for turning and the tap as today) and calls `onTurn(e.zoomed(z))`. Add ＋ and − buttons to the Eye view's camera bar next to ⤢ (`HudCameraBar` eye mode), 32 dp like the other camera buttons, and a small "x2.5" label while zoomed; ⤢ back to the table resets the zoom (a new `EyeCamera` starts at `FOV_DEG`, as today).
3. **Slower turning when zoomed.** In the drag handler: `k = Math.toRadians(80.0) / size.width * latest.turnScale`.
4. **A tap centres the crosshair.** Point aim: after `latestAim(cell)`, `onTurn(e.centredOn(o.x, o.y, w, h))`, animated over about 150 ms (a few `onTurn` steps from a `LaunchedEffect`, or one jump if the frame-on-change renderer makes steps costly; say which in the Outcome). Shot target pick: centre on the tapped point too, so both taps feel the same. A tap on nothing (sky, wall) does not turn the view.
5. **👁 for every ranged attack at a model.** Widen `aimsShot` (rename it `aimsRanged` only if the tests are renamed with it) so it is also true while a spell card that makes a Ranged Attack at a model is choosing or has armed its target (`castSpell` with `castTgt`; the spells whose `CastView` has attack `stats` and a range). `eyeTargets` then lists that spell's targets, and a tap on one arms the cast at it, as `eyeTarget` does for shots. Check the four ways a shot is armed (tapping an enemy on the map, the target card, the action bar's Shoot, the Classic panel) all show 👁; `TargetPickTest` gets one case per way.
6. App compile, `:app:testDebugUnitTest`, `python tools/quicktest.py --run` (engine change). Commit: `APP: APP-165 Eye view zoom, slower turning when zoomed, a tap centres the crosshair, 👁 for ranged spells`.

## Tests
`EyeCameraTest` (step 1); `TargetPickTest` (step 5: every way of arming a shot or a ranged spell offers the Eye view).

## Phone test
Touch gestures, so a phone-only test (07, as `APP-165`): "In the Eye view: pinch to zoom in and out, and use ＋/−. Expect: turning with one finger is slower the more you zoom; tapping a point centres it under the crosshair; ⤢ comes back to the table and the next Eye view starts unzoomed. Arm Burning Inferno at a model: 👁 is offered." Nothing in 03 waits for it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (secondary account, cloud thread) | 2026-12-21T01:30:00-05:00 | 2026-12-21T01:42:00-05:00 | 0h 12m | 56284b4 | done (Opus 5.5, tagged Opus); stale check: small drift |

Started 2026-12-21T01:30:00-05:00 · Resolved 2026-12-21T01:42:00-05:00 · Elapsed 0h 12m · Active 0h 12m

## Outcome (2026-12-21)
**Intent.** Christian's three Eye view asks: zoom (and slower turning when zoomed), a tap centres the crosshair on the tapped point, and 👁 for a spell that attacks a model, as for a shot.

**Applied solution** (56284b4):
- `EyeCamera` (engine): `zoomed(factor)` (field of view kept to `MIN_FOV_DEG = 12` .. `FOV_DEG`, up to 5x), `zoom`, `turnScale` (`fovDeg / FOV_DEG`) and `centredOn(sx, sy, w, h)` (yaw by the shorter way round, pitch kept to its limits). Four new `EyeCameraTest` cases.
- `EyeOverlay` (`HdBoard.kt`): the drag became one gesture loop like the table's: one finger turns, scaled by `turnScale`; two fingers pinch to zoom and never turn. A tap that aims at a point or picks a target turns the view so the tapped point is under the crosshair, animated in 6 steps over 150 ms (cheap: a drag already sends one `onTurn` per event); a drag or pinch stops it. A tap on the sky or a wall neither aims nor turns.
- `HudCameraBar` eye mode: − and + (x1.5 each, `EYE_ZOOM_STEP`) beside ⤢, and a "×2.3" label while zoomed (`eyeZoomLabel`). ⤢ back to the table drops the camera, so the next Eye view starts unzoomed.
- `GameScreen`: `rangedCasts` (the chosen or armed spell's casts at a model that carry attack odds: Burning Inferno and Light of Samael at a target) widens the 👁 offer; the Eye view then rings that spell's targets and a tap arms the cast at it (`eyeCast`: the armed one, else the cheapest). `aimsShot` kept its name; `nearestTarget` became `nearestOf(ids)`. `TargetPickTest`: one case per way of arming a shot, ranged spells, the tap on a spell target, the zoom label.
- Tests: `EyeCameraTest` 11 passed (cloud); app compile PASS on the PC (watcher); app unit tests on CI.

**Left out.** The range ring in the Eye view shows for shots and point aims only: a spell's cast carries no range (`CastView`), so none is drawn for an armed spell (APP-174, finding).

**Phone test.** 07, APP-165.

