# MOVE-6: a 60mm base may stand where over half of it is on a level (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 3-5 h (a model's standing height kept with the model instead of read from its cell touches Line of Sight, movement, deployment and both views). Low value: 60mm bases only, at a few spots.

## The problem (MOVE-4, `Geometry.place`, `PlacementScanTest`)
A 60mm base is refused on the three-cell floor of a Corner ruin and at 8 spots of the 12" tower tops (Trench Line, Redoubt), although over half of it would be on that level (Rulebook p.15). Its centre is over a lower cell there, and a model stands at the height of the cell under its centre. Smaller bases are fine.

## Approach
Keep the standing height with the model: `ModelState.standZ: Int?` (new state in `GameState.kt`), set when a placement is decided and `null` meaning "the cell under the centre" (today's rule, so nothing changes for the cases that work).
1. `Geometry.place`: for a base whose centre cell is lower than the level that holds more than half its area (count the footprint's cells per height), return that level as the standing height when no part of the base reaches into a piece above it. Return it in `Placement`.
2. Every place that reads a model's height from its cell (`tools/grep.sh -n "heightAt(.*pos" -- engine/src/main`): LoS eyes and targets (`Sight.kt`), Elevated Position, falling and jumping, climbing in movement, Cover, the 3D standee height and the 2D level badge, go through one `fun GameState.standHeight(m)`.
3. Movement: a route that ends at such a spot sets `standZ`; any move clears it and recomputes at the end.
4. Re-run `PlacementScanTest`: the 60mm exceptions in the Corner ruin and the towers go; update the counts.

## Tests
`PlacementScanTest` (60mm spots now accepted), `LargeBaseLevelTest`: a 60mm model on the Corner ruin floor sees and is seen as at that level, falls correctly when pushed off, and its 3D height matches. `SightTest`, the movement classes, `HumanMoveStressTest` and the slow classes.

Commit: `MOVE: MOVE-6 standing height kept with the model (Rulebook p.15)`.

## Amendment (2026-12-15, MOVE-7)
Locked behind MOVE-7 (backlog). MOVE-7 makes crate stacks and wrecks standable through `Geometry.place` and changes `PlacementScanTest`'s counts. Start from that code: the footprint count per height in step 1 must also treat a standable crate stack or wreck top as a level, so a 60mm base over half on one is accepted at its height, and `LargeBaseLevelTest` gets one such case. Re-take the scan counts after MOVE-7's.

## Amendment (2026-12-17, MOVE-13)
MOVE-13 (backlog, ranked above this) makes a climb legal only where `Geometry.place` accepts the mover's base on the surface (more than half of it, Rulebook p.15, which holds for every base size) and adds climbing over thin pieces. When this plan changes `Geometry.place` for 60mm bases, the climb edges follow it with no extra work: add to `LargeBaseLevelTest` a 60mm climb onto a level that is accepted only after this change, and re-run MOVE-13's `ClimbRoomTest`. Nothing else in this plan changes; the ⚠ line in 03 is removed.

## Amendment (2026-12-20, code)
**Where the code is:** one WIP commit on top of main, on `claude/project-thread-rgw3ge` (local copy: branch `move-6-wip`). It compiles (engine, engine tests, app). **No test has been run on it** and `LargeBaseLevelTest` is not written.

**Probe (every table, strict reading: over half the base exactly on the level, nothing under it more than 1" above, every cell passable and standable):** 28 centre spots where no neighbouring cell takes the base, all 60mm: 24 on Corner ruin floors (3" drop, 12 tables) and 4 on tower tops (12" drop: Trench Line 18,16 and 24,20; Redoubt 24,10 and 18,26). In all 28 the cell has no room for the base at its own height, so a 60mm base has only one possible height in each cell.

**Change to the approach:** no `ModelState.standZ`. Because the height depends only on the cell and the base size, it is looked up, not stored, so nothing has to be cleared, saved or undone:
1. `Geometry.place` tries the ordinary test, then for 60mm and larger the new `raised` (the higher level holding over half the base). `ClearanceMap.height(cell)` keeps the raised height, only for cells with no ordinary spot.
2. `Board.standHeight(cell, mm)` and `GameState.standHeight(cell, model)` / `standing(cell, model)` replace `heightAt` wherever a model's height is meant: sight, Elevated Position, falls, climbs, pushes, deployment, AI, previews, both views. `climbs`, `drop`, `falls`, `climbsOver` and `openStep` take the mover as an optional last argument (none = the cells' own heights, as the older tests call them).

**Side effect to check and put in the Outcome:** a 60mm base can no longer pass at ground level through such a notch cell.

**Left:**
1. Review the WIP diff, above all `ClearanceMap.raised` (it sets `stop`, `pass` and `wide` and clears `offLattice`) and any `heightAt` read of a model's cell that was missed.
2. `PlacementScanTest` (slow): remove the 60mm exception and update the counts.
3. Write `LargeBaseLevelTest`: the Corner ruin floor (sees and is seen at 3", falls when pushed off, 3D height), a crate stack or wreck top (MOVE-7), a 60mm climb accepted only now (MOVE-13).
4. `SightTest`, the movement classes, `PlatformStandTest`, `ClimbRoomTest`, `HumanMoveStressTest`, `quicktest.py --run` once, the slow classes for movement, the app compile and `:app:testDebugUnitTest`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| code, PC (project thread) | 2026-12-20T07:32:00-05:00 | 2026-12-20T07:38:16-05:00 | 6m | WIP on `claude/project-thread-rgw3ge`, not merged | part: probe and design, code written and compiling, untested (stopped at a context compaction) |
| code, PC (project thread) | 2026-12-20T07:42:00-05:00 | 2026-12-20T07:56:00-05:00 | 0h 14m | none | part: review and tests (stopped at the usage limit); stale check: small drift |
| code, PC (project thread) | 2026-12-20T09:22:00-05:00 | 2026-12-20T09:50:00-05:00 | 0h 28m | PR 134 | done |

Started 2026-12-20T07:32:00-05:00 · Resolved 2026-12-20T09:50:00-05:00 · Elapsed 2h 18m · Active 0h 48m

## Outcome (2026-12-20)
**Intent:** let a 60mm base stand where more than half of it is on a level, as the Rulebook allows (p.15), also where its centre is over a lower cell.

**Applied solution (PR 134):** `Geometry.place` takes the level that holds over half of a base of 60mm or more when the ordinary test refuses the spot. `ClearanceMap.height` keeps that level for each cell with no other room, and `Board.standHeight` / `GameState.standHeight` are read wherever a model's height is meant: sight, Elevated Position, falls, climbs, forced moves, deployment, the AI, previews and both views. Tests: `LargeBaseLevelTest` (Corner ruin, crate stack, wreck, climb, fall, 3D height, every table); `PlacementScanTest` without its 60mm exception; `MovementCostOracleTest` prices the mover's own heights.

**Different from the plan:** the height is looked up from the cell and the base size, not stored on the model (Amendment 2026-12-20).

**Side effect:** at those few cells (Corner ruin floors, tower tops) a 60mm base no longer passes at the lower height, and going in costs the climb.

**Left out:** nothing. **Phone test:** none.
