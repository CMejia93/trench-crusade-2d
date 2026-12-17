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

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
