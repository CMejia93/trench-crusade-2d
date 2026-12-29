# SIM-69: low cover and wrecks block as they are drawn (plan)

Written against e284bb47 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Opus], 3-4 h, one pull request, no gate.
**Order:** after SIM-71 (the same functions of `Sight.kt`).
**Collisions checked (e284bb47):** SIM-71: `Sight.kt`, locked behind it. APP-269, APP-271: `PROTOCOL`, `Sight` only called; the later one takes the next number. SCENARIOS-39, SCENARIOS-40, SIM-67 (findings): measured AI games, their numbers may move. Open PRs 146 (APP-164) and 147 (APP-167): app only. Other unmerged branches: leftovers of merged work.

## Why
- Christian, 2026-12-29: a piece gives Cover only when it hides part of the body from the attacker; from the flank it does not.
- `Sight.blocker` fills an obstacle's whole 1" cell. Sandbags, hedges and low walls are drawn 0.35" thick, masonry 0.6", planks about 0.1", crates, barrels and trunks as smaller blocks. A line through the empty part of the cell is "blocked", so it gives Cover, or hides a model in plain view (`EyeSeesTest`: 9 of 377).
- Worked out by hand for a 25mm model touching the middle of a 3" line of sandbags, shot from 12": at 70 and 75 degrees from straight across, the rules hide 5 and 1 of the 9 body points and give Cover, and the drawn bags hide none. Up to 55 degrees both agree.

## Decided
- Christian, 2026-12-28 (SIM-70): p.15 strictly, one shape for the drawing and the rules, for players and the AI alike.
- Movement, contact (p.15) and height do not change: contact is still with the piece's cell, which no base can enter, so a model against the bags touches them though 0.3" of ground shows between.
- Looks that are stood on (rubble, rocks, crate stacks, wrecks, ledges) keep their whole cell: their top is ground to a model.

## Steps
1. **Count first**, in the Outcome: over `EyeSeesTest`'s pairs on every map, by look: targets in Cover with none of the 9 points behind anything drawn, and targets hidden in plain view.
2. **Failing test:** the 70 degree case above, on the flank of a line of sandbags: seen in full, no Cover. Straight across: Cover.
3. **Shapes in `sim`:** `sim/ObstacleShape.kt`, for each obstacle cell the blocks and drums in table inches, clipped with SIM-70's `Clip`. `TableMeshes.prop` takes its sizes from it, as it does from `SolidParts`; what a hash picks there (stacked barrels, loose ends) moves with it. First the lines: SANDBAGS, HEDGE, STONE_WALL, MASONRY, with their turns, curves (`cornersJoined`), loose ends and openings; then PLANKS, FENCE, CRATES, BARREL, PILLAR, TRUNK, TANK_TRAP, BUNKS, BEAMS, CART, AMMO, SHELLS; then the wrecks `WholePiece` draws (tank, truck, gun, wagon, boiler). Sandbags on decks too.
4. **No peepholes:** gaps inside a piece narrower than 0.25" (between planks, fence rails, bags) count as closed. A PLANKS or FENCE cell is one slab of its drawn thickness and height.
5. **`Sight.blocker`:** an obstacle cell with a shape blocks a segment that meets it, its ground as today. Built once per board, shared with its copies (`withPieces`). `Sight.stop`, `EyeCamera.hit` and `Projectiles.stop` stop at the same shape. `looksOver` (SIM-50) and `hasPiece` do not change.
6. **`Sight.cover`:** nothing but what `blocker` now answers; `rises` and `touches` stay by cell. `runWidth` measures the lines (sandbags, hedges, walls, masonry, planks, fences) by their shapes across the line of fire, so a wall seen from its end is as wide as it is thick. Every other look counts its whole cells, as today, or a 25mm base would lose the Cover of a crate or a barrel.
7. **`PROTOCOL`** one up, the old number into `MatchRecord.READS`.

## Tests
- `EyeSeesTest`: the limit of 3% in `a body in plain view is seen on every map` goes to 0, or what is left is named by look; a new one, every obstacle look turned four ways hides what its picture hides, as for landmarks and solid parts.
- `SightTest` (p.19): around a line of sandbags in steps of 5 degrees, Cover exactly where the drawn bags hide one of the 9 points; the same for a corner, a curve and masonry. A 25mm base straight behind one crate and one barrel keeps its Cover.
- `TurnedTableTest`: both halves of a mirrored table have the same shapes. `DeckSightTest`, `SmokescreenTest`, `EyeCameraTest`, `EyeTableTest`, `TableRendererTest`, the network tests.
- `python tools/runtests.py --quick --focus` once, the app compile, CI.
- 400 AI games before and after on two tables, the same seeds: each side's wins within 5 points and AI time at most 5% longer, else a finding.
- One picture of a table with sandbags, walls and wrecks before and after: the drawing must not change.

**07:** none.

Commit: `SIM: SIM-69 low cover and wrecks block sight as they are drawn (Rulebook p.15, p.19)`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-29T08:46:52-05:00 | 2026-12-29T09:32:16-05:00 | 45m | 74412306 | done |

Started 2026-12-29T08:46:52-05:00 · Resolved 2026-12-29T09:32:16-05:00 · Elapsed 45m · Active 45m

## Outcome (2026-12-29)
**Intent:** what is drawn of low cover, walls and wrecks is what blocks sight and gives Cover (Rulebook p.15, p.19), so a shot past the end of sandbags meets none.
**Counted, 400 pairs on every map, before and after:** targets in Cover with nothing drawn in the way: 10 of 154 (masonry 3, sandbags 2, one each for a gun, a tree, a fence, a stone wall, rubble with a tree) to 1 of 152 (rubble, which keeps its whole cell). Targets hidden in plain view: 28 of 1,520 (17 by trees alone) to 0.
**Applied solution:** as the steps. `sim/ObstacleShape.kt` (`Board.obstacleShapes`) holds the shape of every obstacle no model stands on, and of the wrecks drawn over several cells; `TableMeshes` and `WholePiece` only add the colours. `Sight`, `EyeCamera.hit` and `Projectiles.stop` stop at it. `PROTOCOL` 34 (33 still opens).
**Different from the plan:**
- `touches` by cell was not enough: from a flat angle the sight line leaves the thin line some cells before the target. A line that hides the target also counts when it goes on beside the sight line, within 1.5", to a cell the base touches (`Sight.alongLine`).
- On the 9 tables made of twins the far half now takes its hash picks (stacked barrels, loose ends, broken tops) from its twin, turned: with a shape that blocks sight, the sides would not be alike otherwise. So small props look different on that half; on the other tables and in all looks the drawing is the same, triangle by triangle.
- Pillbox walls keep whole cells, as thick as they are drawn.
**Tests:** `EyeSeesTest`: nothing unseen in plain view on any map; every look and every wreck of the collection, four ways, hides what its picture hides; Cover in steps of 5 degrees round a line, a corner and a curve; one crate, barrel, tree or ammunition stack still covers a 25mm base. `SightTest`: the 70 degree case. `TurnedTableTest`: the same lines are stopped turned. Quick focus run, `SimTest`, `FullGameStressTest`, the app compile and the app's host tests green. Four tests that look for a game with a certain event (`ExplainTest`, `BloodFrenzyPromptTest`, `PointTargetSessionTest`, `SkirmisherPromptTest`) play other seeds, since the games changed.
**Measured, 400 AI games each, the same seeds, wins of the left side:** Tank Graveyard 51.0% to 45.5%, Angels' Rest 49.75% to 51.5%. AI time 786.6 s to 766.8 s of CPU (-2.5%). Tank Graveyard is over the 5 points, so 1,200 more games there with other seeds, wins of the first warband (New Antioch): 33.3% to 27.8%. SIM-72 (finding).
**Left out:** nothing.
**Phone test:** none.
