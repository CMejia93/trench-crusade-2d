# APP-166: while aiming a blast at a point, tapping an enemy targets that model (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. 30-45 min: one helper and two tap paths. The choice is made (below). Compare APP-102 (6 min, the same pattern for shots).

## The finding and the choice (Christian, 2026-12-20)
"Point target should also allow to target enemies." Asked in this planning conversation: tapping an enemy while aiming at a point **targets that model**: the same weapon switches to a normal shot at it, so cover and the target's own rules apply and the blast is centred on it (Rulebook p.24, a BLAST aimed at a model or at a point).

## Today (16edcb7)
- Point aim (`pointAim`, `GameScreen.kt` ~267, ~480): every map tap calls `aimPoint(p)`. On a cell where a base stands, `previewPoint` (`InteractiveSession.kt` ~1404) refuses it: `prompt.a_model_stands_there_target` ("a model stands there: target it"), so the player has to cancel the point aim and start again from the model.
- In the Eye view with point aim, `EyeOverlay` gets no `foes` (`HdBoard.kt` ~660; `eyeTargets` is set only when `shootAim`), so a tap on an enemy's picture aims at the ground behind or under it (`EyeCamera.hit`).
- `eyeOption(id, armed, shoots)` (`GameScreen.kt` ~70) already finds the Shoot option that takes a model, preferring a given weapon.

## Steps
1. **Failing test first** (`TargetPickTest`): a helper `pointToTarget(id: Int, aim: PointAction, shoots: List<Option>, casts: ...)` returns the option to arm for enemy `id`: the Shoot with weapon `aim.id` at that model; for `burning-inferno`, the Burning Inferno cast at that model (its `CastView` target option, with the Sin Markers chosen so far); null when the weapon cannot take that model (out of range, no sight), and always null for `rend-the-world` (it aims along a line at a point; leave it as today) and for a friendly model.
2. **Map tap.** In `tap` (~480), when `pointAim != null` and the tap is on an enemy model (`id` of an enemy): if `pointToTarget` gives an option, clear the point aim (`pointAim = null; pointAt = null; pointPv = null`, keep `eyeCam`) and arm it (`armed = o.action`, as `eyeTarget` does); else keep today's `aimPoint(p)` and its refusal text. A tap on an empty cell is unchanged.
3. **Eye view tap.** Pass `foes` to `EyeOverlay` during point aim too, with `targets` = the enemies `pointToTarget` accepts. In its tap handler, try `e.pick(...)` first when foes are given; a pick calls `onTarget(id)`, otherwise fall through to the ground hit and `onAim(cell)` (today it returns after a failed pick; keep that for shot aim only). The screen's `onEyeTarget` uses `pointToTarget` while `pointAim != null`.
4. **What the player sees.** The point-aim bar's line under ✕/✔ gets a hint while no point is set: "Tap the ground to aim at a point, or an enemy to target it" (new string in `en.json` and `es.json`).
5. App compile, `:app:testDebugUnitTest`. Commit: `APP: APP-166 a tap on an enemy while aiming at a point targets it`.

## Order
After APP-165 (same `EyeOverlay` tap handler; APP-165 adds centring after a tap). No lock: both are small and in the same file, so they run in order.

## Phone test
None new; 07's APP-165 test (Eye view) gets one more line: "While aiming a BLAST weapon (not a Grenade) or Burning Inferno at a point, tap an enemy: it becomes the target."

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 21 7:24 PM | Dec 21 7:35 PM | 11m | e8052589 | done (Sonnet); stale check: small drift |

## Outcome (2026-12-21)
- **Intent:** while aiming at a point, a tap on an enemy targets that model (Christian, 2026-12-20).
- **Applied:** `pointToTarget` and `targetFromPoint` (`GameScreen.kt`) on the map tap and the Eye view tap; `EyeOverlay` gets `ground` so a tap on no picture still aims at the ground; hint `ui.map.aim.orEnemy` (en, es). e8052589, PR 153.
- **Differences:** the helper returns the `Action` to arm, not the option; with a weapon that has a range the hint ends with it (`· ≤ 24"`). The tests were written with the helper, not run failing first. Not tried on a phone.
- **Left out:** nothing.
- **Phone test:** one line added to 07's APP-165 test.
