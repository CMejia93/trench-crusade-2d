# SIM-28: the SCATTER preview knows a Sultanate Assassin slips out first (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 25-40 min (extract one helper, use it in the preview, one test; SIM-23 took 19 min).

## The rule
Time Slip (Sultanate p.13; SIM-23, done 08): when a SCATTER attack against the Assassin fails, the blast scatters from where it stood, then the Assassin is redeployed, then who is hit is worked out. Since SIM-23 the engine slips it to a cell outside the blast when one is free (`GameTurns.kt` `timeSlip` ~657-673, `caught(p)`).

## What the engine does (3de5fee)
`GamePreviews.kt` `scatterLandings` (~601-615) lists, per missing roll, the landing point and `hit = blastHits(at, radius, a)`, judged from where every model stands now. The Assassin aimed at is in that list even when it would slip out of the blast, so the area preview (`InteractiveSession.areaView` ~1151) overstates the chance that a miss hurts it.

## Steps
1. Extract from `timeSlip` the candidate cells as a pure function, e.g. `slipCells(t): List<Pos>` (within 6", in bounds, walkable for `t`, not dangerous, ground level, not touching an enemy), and the blast test `slipCaught(t, p, blast, radius)`. `timeSlip` uses both, unchanged in behaviour.
2. In `scatterLandings`: when the area's TARGET model has `time-slip` and is an enemy of `a` (the same `!friendly` test as `GameAttacks.kt` ~649), drop it from a landing's `hit` when `slipCells(target).any { !slipCaught(target, it, at, area.radius) }`. Keep it in when every free cell is in the blast (it slips into the blast and is hit, as the game does).
3. Nothing else in the preview changes (the direct-hit chance and the Injury odds stay).

## Tests
Add to `TimeSlipScatterTest` (Sultanate p.13): on a board where the Assassin has a free cell outside every landing's blast, no `ScatterLanding.hit` contains it; on a board boxed in so every free cell is within the blast, it is listed. `AreaPreviewGapsTest` stays green. Quick suite before delivering (no slow class reads previews; run `quicktest.py --run`).

Commit: `SIM: SIM-28 scatter preview leaves out an Assassin that slips clear (Sultanate p.13)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T15:29:25-05:00 | 2026-12-16T15:45:09-05:00 | 15m | c71e793 | done; stale check: small drift |

Started 2026-12-16T15:29:25-05:00 · Resolved 2026-12-16T15:45:09-05:00 · Elapsed 15m · Active 15m

## Outcome (2026-12-16)
**Intent.** The area preview should not count damage to a Sultanate Assassin that will slip out of a scattered blast.

**Applied solution** (c71e793). `slipCells` and `slipCaught`, taken from `timeSlip`, are used by both it and `scatterLandings`. Two tests in `TimeSlipScatterTest`; quick suite and slow classes green (1795 tests, 0 failed). As planned. No phone test.
