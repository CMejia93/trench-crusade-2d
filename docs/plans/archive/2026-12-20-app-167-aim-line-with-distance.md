# APP-167: a ranged attack's aim line with the distance and the Long Range mark (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. 45-75 min: two fields on `Option`, the same line drawn in the 2D board, the 3D overlay and the Eye view. Compare APP-100 (3 min) and APP-131 (30 min).

## The finding (Christian, 2026-12-20)
"When targeting with a ranged attack display a line from the activated model to the target with the distance to the target, as well as the long range limit."

## The rule
Rulebook p.21 ("Short Range & Long Range"): beyond half the weapon's range the attack is at Long Range, -1 DICE (SHOTGUN: -1 INJURY DICE instead, p.27). The engine measures the gap between the bases: `attackContext` (`GameAttacks.kt` ~122): `long = ranged && w.range != null && gap * 2 > w.range`, with `gap = gapIn(a, aPos, t, tPos)` or, for a gun battery, `batteryGap` (SIM-25). The line must show that same number, not a centre-to-centre distance.

## Today (16edcb7)
- 3D: `drawHdOverlay` (`HdBoard.kt` ~513-518) draws a dashed gold line at eye height from the active model to the armed target; no distance, no Long Range mark.
- 2D: no line; the armed target gets a ring (`Board.kt`, `armedTarget`).
- Eye view: the weapon's full range as a dashed ring on the ground (`EyeOverlay` ~696).
- Point aim: the bar says "Long range" (`pv.longRange`), no line on the table.
- `Option` (`InteractiveSession.kt` ~139) carries `range` (the weapon's) but not the gap.

## Steps
1. **Engine, failing test first.** Add `val gap: Double? = null, val longRange: Boolean = false` to `Option`, set for every ranged Shoot option (and a ranged spell's cast at a model) from the same `attackContext` call the odds use (`gap` from `gapIn`/`batteryGap`, `longRange` from `ctx.range == RangeBand.LONG`, so Guided Sacrament's "no Long Range" shows right). Test in the session tests: a shot at 7" with a 24" rifle has `gap` 7.0 within 0.01 and `longRange` false; at 13" `longRange` true; a Guided shot at 13" false.
2. **One drawing rule** (app, a pure function so it is tested without Compose, next to `rangeOf` in the file `RangeDrawTest` covers): `aimLine(view, attackerId, targetId or point, gap, range)` returns the two ends (attacker centre, target centre or the aimed point), the label point (middle of the line) and the Long Range mark: the point on the line at `range / 2 + attacker base radius` from the attacker's centre, or none when the whole gap is within half range and the line is shorter than that point. The label reads `9.5" / 24"` (gap / range, one decimal), amber with "Long" after it when `longRange`.
3. **Draw it the same way in three places**, only while a ranged attack is armed or a point is aimed:
   - 3D overlay: today's dashed line, gold up to the mark and amber beyond it, a short tick across the line at the mark, the label in a small dark pill at the middle.
   - 2D board: the same line between the token centres, the tick and the label.
   - Eye view: a second dashed ring at half range (amber) inside the full-range ring, and the label under the crosshair when the armed target or aimed point is set.
   - Point aim: from the active model to `pointAt`, with `toPoint` as the distance and `pv.longRange`.
4. App compile, `:app:testDebugUnitTest`, `python tools/quicktest.py --run` (engine change). Commit: `APP: APP-167 aim line with the distance and the Long Range mark`.

## Tests
Step 1 (engine) and step 2 (`RangeDrawTest`: the mark's position for a 24" weapon from a 25 mm base, none when there is no Long Range on the line, the label text).

## Phone test
None new: add to 07's smoke-check line for shooting: "the aim line shows the distance and turns amber past half range".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-20T17:20:00-05:00 | 2026-12-20T18:00:00-05:00 | 40m | see PR 147 | stale check: small drift (APP-118 moved the app files; `InteractiveSession.kt` grew); done (Sonnet, tagged Sonnet) |

Started 2026-12-20T17:20:00-05:00 · Resolved 2026-12-20T18:00:00-05:00 · Elapsed 40m · Active 40m

## Outcome (2026-12-20)
**Intent.** Aiming a ranged attack draws a line from the shooter to the target (or the aimed point) with the distance and where Long Range begins.

**Applied solution.** PR 147. Engine: `Option.gap`, `longRange`, `weaponRange` (a third field: `Option.range` is the rounded distance, not the weapon's range) for ranged shots, from the same `attackContext` and `shotGap` the odds use; `PointPreview.gap`. App: `AimLine` / `aimLine()` (MoveDraw.kt, pure, `RangeDrawTest`) carried in `RangeDraw.aim`; the 2D board (`drawAimLine`) and the 3D overlay draw it gold to the mark, amber beyond, a tick at the mark and a `9.5" / 24"` tag (+ "long range"); the Eye view draws a gold ring at half range inside the amber full ring and the tag under the crosshair. The Eye view's ring now uses the weapon's range (it used the rounded distance to the target). Tests: `ExplainTest` (gap and long range of real options), `RangeDrawTest`.

**Left out.** A ranged spell's cast at a model has no gap or mark (its option is not a Shoot option); the Guided Sacrament case relies on `ctx.range`, with no separate test.

**Phone test.** Smoke check step 7 extended in 07.
