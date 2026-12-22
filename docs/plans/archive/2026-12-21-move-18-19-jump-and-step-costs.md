# MOVE-18, MOVE-19: the ruler, the offered points and the walk agree on what a climb and a jump cost (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** both [THREAD] [Opus], one thread, 2-3 h. Opus: movement geometry.

## The rules (Rulebook p.19-20, re-read in `rules/`)
Two 1" steps are Open ground (p.19). A Jump costs the gap, and placing the model on the far side is free; a gap narrower than the base is stepped across, with no Jump (p.20). `JumpTest` already fixes "placing it on the far side is free" (a 1" gap with a 2" climb costs 3").

## Today
- **MOVE-19:** `jumpsFrom` (`GameMovement.kt` 349-386) charges `gap + climb`, where the gap is `k * step`, but the centre moves `(k + 1) * step`, and a diagonal step is 1.41". So a jump lands up to 1.41" further than its cost says. On Gallows Redoubt a Move 6 model is offered a border point 7.38" away. A narrow gap is charged the same way though it is ordinary movement.
- **MOVE-18 (read, not reproduced):** `reachAt` prices a straight run with `ptLineRate` over `cellsAlong`, which can pass through a 1" step cell that the grid plan does not use. The ruler's 1.03" to 1.27" may then be right for the straight line, while `walkPath` walks `plan.cells` and rolls for a 2" climb. Whichever is wrong, the three must agree.

## Steps
1. **Failing tests first.** `JumpTest`: a diagonal jump, and a narrow gap stepped across, on a small `Board`; the centre never ends further away than Move plus one base diameter through a jump, nor further than Move through a step across. `ReachFieldTest`: the same bound over every offered point on Gallows Redoubt. `DragSessionTest`: a small `Board` with the corner of the finding ((16, 9) to (17, 10): ground, a 1" cell beside it, a 2" top).
2. **MOVE-19.** Real jump (gap at least the base): cost = max(gap, centre distance minus base diameter) + climb. Step across (gap under the base): the full centre-to-centre distance + climb, and no Jump. `Geometry.canJump` stays. The straight-ahead 1" + 2" case must still cost 3".
3. **MOVE-18.** Reproduce it, then use one line for all three: when the drag is priced as a straight run (`ptLineRate` not 0), the preview's hazards (`planHazards`) and `walkPath` use `cellsAlong` of that run, not `plan.cells`. If the reproduction shows the straight line really climbs 2" without the step, fix the price in `reachAt` instead. Say in the Outcome which it was.
4. Move `DragSessionTest` off the old generated 43 x 37 table and give `GhostPathSessionTest` its Gallows Redoubt path test back, with the bound of step 1.
5. `python tools/quicktest.py --run`, plus the slow movement classes `docs/testing.md` names (the movement oracle). If a seeded whole-game expectation moves, check the first differing move is a jump or a step before updating it.

Commits: `MOVE: MOVE-19 jumps cost the distance they cover (Rulebook p.20)`, `MOVE: MOVE-18 the ruler, the preview and the walk use one line (Rulebook p.19)`.

## Order
Before SCENARIOS-7 P4 where possible: its tables have many gaps. Not locked. **Phone test:** none.

## Execution log
MOVE-19:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-21T23:37:49-05:00 | 2026-12-22T00:08:53-05:00 | 31m | 3ad27ce5, the TEST commit | done; stale check: no drift |

Started 2026-12-21T23:37:49-05:00 · Resolved 2026-12-22T00:08:53-05:00 · Elapsed 31m · Active 31m

MOVE-18:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-21T23:41:00-05:00 | 2026-12-22T00:08:53-05:00 | 28m | 898e2cf3 | done; stale check: no drift |

Started 2026-12-21T23:41:00-05:00 · Resolved 2026-12-22T00:08:53-05:00 · Elapsed 28m · Active 28m (alongside MOVE-19)

## Outcome (2026-12-22)
**Intent.** No point past the Move is offered through a jump, and a drag's ruler, its preview and its walk agree on what a climb costs.

**Applied solution.**
- MOVE-19 (`GameMovement.kt`, `gapCost`): a Jump costs the distance from the base to the exact landing point less one base, never less than the gap, plus the height; a gap narrower than the base costs the whole distance. The first jump is measured from where the base stands. A base counts as at least 1" wide, so a 25mm one still jumps a 3" gap after 3" (Rulebook p.20).
- MOVE-18 (`legPlan`): reproduced. The ruler was right: the straight run goes up by the 1" step (Open ground, p.19), while the preview and the walk used the route to the middle of the cell, which Climbs. All three, the line drawn and the ladder marks now use the straight run when the point is priced as one.
- Tests: four new in `JumpTest`, one in `ReachFieldTest` (Gallows Redoubt), `LegPlanTest`. `DragSessionTest` and the path test of `GhostPathSessionTest` run on Gallows Redoubt.

**Different from the plan.** The bound is one base for each jump on the way, not one in all: a route of two jumps is placed free twice. Seeds re-chosen in `BloodFrenzyPromptTest`, `DiceTimelineTest` and `SplitDashSessionTest`: replayed under both costs, only MOVE-19 changes these games (a step across the gap at the old price, or the AI weighing other jumps and so drawing other dice). `GhostPathTest`'s Move, Shoot, Dash test ended its game with the shot, and a walk stops at its first cell once the game is over; the shot now misses.

**Left out.** Nothing. **Phone test:** none.
