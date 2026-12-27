# MOVE-23: climbs with no roll or no height counted (plan)

Written against 64c2d7d2 (main, 2026-12-26, the planner). No code changed. The causes were found by reading the code, not by running it: step 1's tests must fail first.

**Lane, model, size:** [CODE] [Opus], about 90-120 min (MOVE-21, one rule function with the same count and games, took 64 min active). Three parts, a commit each.
**Collisions checked (64c2d7d2):** SCENARIOS-25 part 1 (PR 279): `GameMovement.kt` (`raisedSide`, `deckBars`), `MovementCostOracleTest` (`costOf`, `climbsUp`), nearby lines but another rule, ordered, no lock: whichever merges second rebases and keeps both. APP-244 (PR 278): none. Uncommitted work on the PC was not seen.

## Christian's finding (2026-12-26)
"most models ignore climb distance or their risky climbs rolls don't show up".

## The rules (Rulebook V1.1)
- p.19: "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs, and other devices meant for climbing - are treated as Open terrain."
- p.19, Climbing Sheer Surfaces: "the model must have enough movement to clear the entire surface"; "You must take a Risky Success Roll for the model when it reaches the sheer surface"; on a Failure it moves no further and its Activation ends; placing it on the top is free.
- p.20: a Jump is over a gap "as wide as the model’s base"; Jumping Down is free, 3" or more is a Fall.

## Causes (`engine/src/main/kotlin/tc/engine/sim/`)
1. **Trench walls cost no height.** Models deploy in the zone trench, behind a 3" parapet. `openStep` makes that side Open, and `heightCost` (`GameMovement.kt` ~256) counts height only for climbs, ladders and handholds. So 3" up costs 1", in nearly every opening Move. No roll is right (p.19); the height counts from now on (Decision).
2. **Anything beside a trench cell counts as a trench wall.** `trenchWall` (~180) asks only that one of the two cells is TRENCH and the step is 3" or less. Crates in the zone corridor, and walls, blockers or platforms beside a trench, are climbed with no roll and no height. `raisedSide` already leaves out obstacles; `trenchWall` does not.
3. **Stepping across a narrow gap hides the climb.** In `jumpsFrom` (~418) and `jumpGap` (~1558) a gap narrower than the base takes no roll, even when the far side is higher by more than 1". A 1" gap is narrower than every base of 32 mm or more; a 25 mm base (0.98") does roll. `walkOrJump` then prefers that way, since it has fewer rolls.
4. **The Jump's roll is missing from the odds.** `routeTests` (`GamePreviews.kt` ~20) lists Dash, Climb and wire, never RISKY JUMP; `explainTest` has no text for it, and `riskySuccess` (`GameRolls.kt` ~146) gives its card no explanation.

## Decision (Christian, 2026-12-26)
A trench wall uses up its height in movement, still with no roll, as ladders do (MOVE-5). The planner's reading, as his card said: going up only, since climbing down stays free (p.20).

## Part A: what a trench wall is (cause 2)
1. **Failing tests** (`ClimbCostTest`): from a TRENCH cell at table level, a 2" crate stack, a 3" wall and a 3" platform each need a Climb with its roll and cost their height; a 3" platform at the lip of a dug trench does too. Still Open: both sides of a zone parapet, the banks of a trench piece, and a dug trench 3" deep up to the table.
2. `trenchWall`: also asks that the higher cell has no obstacle (`obstacleAt` 0) and is a trench cell, a trench's bank (the test in `raisedSide`: share it in one helper), or the table beside a dug trench (`groundAt` 0 or less). `climbs`, `falls`, `climbsOver`, the previews and the AI follow from it.
3. `Geometry.place` (~245-254) has the same exception for a base lapping over a step. Leave it, unless a test shows a base standing half on a crate; then use the same helper there.
4. The oracle (`MovementCostOracleTest.climbsUp`): the same branch, written on its own.
5. **Count,** as MOVE-21 did: per map, the steps that change, and whether each Deployment Zone, objective and flat top reached before with no roll still is. One cut off: stop and report.

Commit: `MOVE: MOVE-23 only a trench's own walls are Open terrain (Rulebook p.19)`.

## Part B: narrow gaps and the Jump's odds (causes 3 and 4)
1. **Failing tests** (`JumpTest`, `RouteOddsTest`): a 32 mm base on a 2" top, a 1" gap to the ground, then a 5" top: a Climb of 3" with one RISKY CLIMB; on a Failure it stays where it was and its Activation ends. A far side level, lower or up to 1" higher: no roll, as now. A Levitate model: no roll. A wide gap: only RISKY JUMP, with its chance in `routeTests`.
2. One helper, `climbsAcross(from, to, m)`: two or more cells apart, not `climbsOver`, the gap not wide, the far side more than 1" higher. Used by:
   - `jumpsFrom`: risk +1, the cost as now (distance plus height);
   - `jumpGap`: `climbRoll` first, the Failure handled as in `climbOver`;
   - `routeTests` and `hazardNotes` (`InteractiveSession.kt` ~1322): shown as a climb;
   - `Ai.kt` ~342: a failure ends the Activation, as for `climbsOver`.
3. `routeTests`: add RISKY JUMP for a wide gap, with the dice `jumpGap` rolls (`agile` + `athletic`), none for Levitate. `explainTest`: its case, text in English and Spanish. `riskySuccess`: RISKY JUMP in `testLabel`.
4. `hazardNotes`: no "risky roll" note for a model that levitates.

Commit: `MOVE: MOVE-23 a climb across a narrow gap is rolled, and the odds show the Jump (Rulebook p.19-20)`.

## Part C: a trench wall costs its height (cause 1)
1. **Failing tests:** `ClimbCostTest`, a 2" and a 3" trench wall cost 200 and 300 going up and only their length going down, by tap, by drag and in a Dash, with no roll. The two tests that say a trench wall costs only its length change to this rule, naming his decision. `DragSessionTest`: the ruler reads the same.
2. `heightCost`: the height also counts for an `openStep` up of more than 1". Straight runs, the drag, the ranges and the Charge route all read it. The way down stays free (p.20).
3. The forced pull with `rise` (`GameMovement.kt` ~1860): count the height there too.
4. The oracle's `costOf`: the same. `DugTrenchTest` and `ZoneTrenchTest`: update what assumed 1".
5. In-app text, English and Spanish: `guide.move_walk_up_to_your` and `ui.legend.trench` say that a trench wall needs no roll and costs its height.
6. **100 AI games** of Scenario I before and after, same seeds: wins, Turns, VP, time. If a warband stays in its trench for a whole Turn more than before, stop and report it.

Commit: `MOVE: MOVE-23 a trench wall costs its height (Rulebook p.19)`.

## Checks
After each part `python tools/quicktest.py --run`; at the end the slow `MovementCostOracleTest`, `HumanMoveStressTest`, `MapPickerTest`, `ScenarioTest`, `MapsTest` and `PlacementScanTest`. No app code changes. Golden values that change go in the same commit, each with its reason.

If Christian still sees a climb with no roll after this, ask for the table, the model and the spot.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-26T18:00:11-05:00 | 2026-12-26T21:09:47-05:00 | 3h 9m | faba8626, 21790922 | stale check: small drift; part: A, B, C written (much of it queued behind other threads' builds; stopped by the usage limit) |
| 2 | 2026-12-26T22:31:42-05:00 | 2026-12-26T23:08:00-05:00 | 36m | e0e1ea6f, PR 285 | part: C; wait: the plan on main |
| 3 | 2026-12-26T23:08:49-05:00 | 2026-12-26T23:19:27-05:00 | 11m | PR 285 | amended; done |

Started 2026-12-26T18:00:11-05:00 · Resolved 2026-12-26T23:19:27-05:00 · Elapsed 5h 19m · Active 3h 56m

## Outcome (2026-12-26)
**Intent.** Christian: "most models ignore climb distance or their risky climbs rolls don't show up". Every climb takes its roll and its height (Rulebook p.19), and a trench wall its height with no roll.

**Applied solution (PR 285).** The four causes were right; each new test failed first.
- **A** (faba8626): `trenchWall` is Open only where the higher cell is trench floor, a trench's bank (`trenchBank`, shared with `raisedSide`) or the table beside a dug trench, with no obstacle on it.
- **B** (21790922): `climbsAcross` (a gap narrower than the base, the far side more than 1" higher) is rolled as a Climb; on a Failure the model stays where it was. `routeTests` lists RISKY JUMP, `explainTest` explains it, and a model that levitates gets no "risky roll" note (`ClimbNotesTest`).
- **C** (e0e1ea6f): `heightCost` counts every step up of more than 1". The guide and the legend say so in both languages.

**Differences from the plan.**
- The preview already listed the climb across a narrow gap; only the walk did not roll it. A wide jump to a higher side was shown as a Climb; it is a Jump now.
- `walkOrJump`: with as many risks, the cheaper way across a narrow gap is taken instead of going down into it and climbing all of the far side.
- Puppet Master's lines count a trench wall's height too, as the pull does.
- `RulebookV11Test`: its bank had no trench piece behind it, so it got one. `PointTargetSessionTest`: new seeds (66, 76), since the games changed.
- `Geometry.place` was left as it is, as the plan allows: no test showed a base standing half on a crate.

**The count,** all 14 tables: climbs, falls and Open steps between neighbouring cells do not change (cause 2 has no such spot on a built-in table; custom maps can), and every Deployment Zone, objective and flat top reached before with no roll still is. Climbs across a narrow gap that are rolled now, for a 32mm base: buried-sap 14, burnt-convoy 10, broken-manors 6, angels-rest 6, crossroads 5, canal-docks 5, train-station 4, factory 3, smoke-hollow 2, town-square 1, the other four 0.

**100 games of Scenario I,** the lists of SIM-53, same seeds:

| | Before | After |
|---|---|---|
| Wins, Sultanate-New Antioch (draws) | 66-23 (11) | 71-20 (9) |
| Turns | 4.00 | 3.97 |
| VP per game | 15.82-13.24 | 15.55-12.41 |
| Mean Turn a model leaves its trench | 1.03, 1.10 | 1.07, 1.12 |
| Time, median of 3 | 82.5 s | 77.6 s |

In every game each side has a model out of its trench in Turn 1.

**Tests.** Local quick run: 2,963 passed, 1 failed (`PointTargetSessionTest`, which passes with its new seeds; the whole run was not repeated locally, CI ran it). Slow classes of the plan: 9 passed.

**Left out.** MOVE-24 (finding). **Phone test:** none (smoke step 5 adjusted).
