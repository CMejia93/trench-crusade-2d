# MOVE-11: movement does not count climbing distance (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 30-90 min (find the case, fix, one test).

## The problem (Christian, Match screen review 2026-12-17)
For models that do not fly or float, the distance a move climbs is not counted against the move.

## What the books say (checked 2026-12-17)
Rulebook p.19, CLIMBING & JUMPING: terrain up to 1" high, Trench Walls up to 3" high, and ladders, ramps, ropes and stairs are treated as Open terrain. Climbing Sheer Surfaces: the model must have enough movement to clear the entire surface (it cannot stop halfway up a wall), takes a Risky Success Roll, and the movement needed to place it stably on the top is free.

## Today (3fbf1b8)
`GameMovement.kt` ~122-135: a step's cost is its length, double in difficult ground, and `maxOf(length, height)` for a climb (`climbs()`: up more than 1", not a trench wall, not a ladder) or a ladder (MOVE-5). A step up of 1" or less and a trench wall of up to 3" cost only their length, as the Rulebook's "treated as Open terrain" reads. The free-position drag reads its inches from `DragSnap` (`InteractiveSession.kt` ~205).

## Steps
1. **Find the case.** Write tests for each kind of step up: 1", 2" sheer, 3" trench wall, ladder, a 4" climb inside a Move and inside a Dash, and the drag's `DragSnap.inches` along the same route. The failing one is the bug (likely the drag readout or the route search's budget, which may use `cheb` steps and not `stepCost`).
2. If every engine test passes, ask Christian for the spot (map, piece, base size) before changing anything: a step the Rulebook treats as Open (up to 1", trench walls, ladders) costs no height by design, and the plan does not change that without his say.
3. Fix: the route search, the move overlay's cells and the drag readout use the same cost, with the height of a climb counted (and `FLY` / `FLOAT` models skip it as today; check `tools/grep.sh -n "FLY\|FLOAT" -- engine/src/main/kotlin/tc/engine/sim/GameMovement.kt`).

## Tests
`ClimbCostTest` (new): the cases in step 1, citing Rulebook p.19. `HumanMoveStressTest`, the movement classes, the quick suite and the slow classes.

Commit: `MOVE: MOVE-11 climbing counts against the move (Rulebook p.19)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T03:49:27-05:00 | 2026-12-17T04:09:32-05:00 | 20m | b29cdc8 | done |

Started 2026-12-17T03:49:27-05:00 · Resolved 2026-12-17T04:09:32-05:00 · Elapsed 20m · Active 20m (mostly test runs).

## Outcome (2026-12-17)
- **Intent:** the distance a move climbs counts against the move for every model that does not fly.
- **Found:** the route search, the cells offered and a tap on a cell already charged the height. The drag did not: `reachAt` scaled the whole last step, its height included, by how near the chosen ¼" spot was, so a base put down by the edge of the top paid too little (a 2" climb cost 1.5", a 3" ladder 2.25", a 6" wall 4.74"). The ruler showed the lower figure and the model kept the rest of its Move to spend.
- **Applied solution:** `GameMovement.kt`: `stepCost` is now the larger of its ground part and its height part; a nearer spot shortens only the ground part, so a climb or a ladder never costs less than its height (Rulebook p.19). The ruler, the Move and the Dash all use it.
- **Tests:** `ClimbCostTest` (7 tests: 2"-6" climbs, ladder, 1" step, 3" trench wall, flying model, Move and Dash budgets, what is left after a dragged climb) and a ruler test in `DragSessionTest`; three of the first and the ruler test fail without the fix. Quick suite and slow classes green.
- **Differences from the plan:** none; the gate did not apply, as engine cases failed.
- **Unchanged by design:** a step of up to 1" and a trench wall of up to 3" still cost only their length (Open terrain, Rulebook p.19).
- **Left out:** nothing. **Phone test:** smoke check step 5.
