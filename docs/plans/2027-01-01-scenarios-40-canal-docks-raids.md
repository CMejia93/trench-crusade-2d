# SCENARIOS-40: trenches to raid on the Canal Docks

Written against d8d4cf18. **Model:** [Opus]. **Size:** about 1 hour, plus the games in the background; one commit. **Order:** before or after the AI items, never while one of them measures on the same PC.

**Collisions checked (d8d4cf18):** no open item or quick finding touches `Places.kt`, `TerrainPieces.kt` or `PieceCatalog.kt`. SCENARIOS-39, SIM-67, SIM-72 (backlog) play other scenarios and tables. RULES-42: no shared file. Open PRs 147 (APP-167) and 146 (APP-164): old, they rebase on the others.

## Why
In 1,200 AI games of IX (SCENARIOS-38, seed 3801) the Canal Docks drew 44.2%, nearly all at equal VP. Trench Raider (Rulebook p.93) needs "a Trench section that is at least 6" long and is wholly within 8" of the enemy Deployment Zone", and the canal runs down the middle, so only the zones' own trenches count: 563 raids by 2,400 sides. The Old Front Line got such sections in SCENARIOS-38 and went from 41.4% to 27.6%. The rule is right; the table lacks what it asks for.

## Steps
1. **Where it must be.** The 2" parapet beside each zone counts, so in the layout's columns (36 wide) a section is within 8" at x <= 11 on the left and x >= 24 on the right (SCENARIOS-38's outcome). The basins reach x = 8 and x = 26, but their arms run towards the zone and only 3 or 4 of their cells are near enough.
2. **Piece.** `TerrainPieces.canalSideBasin` gets `leg: Int = 0`: at the arm's outer end the 3" cut goes on for `leg`" along the quay, 3" deep, its far end stepped up, so the basin is an L. The catalog's piece without a leg stays the same, cell by cell. With a leg the piece names no `sectionCol`, so `Maps.straightRuns` finds its runs: the canal's and the leg's.
3. **Table.** "north" and "south" in `PieceCatalog.kt` and `Places.canalDocks` (`Places.kt` ~181): a leg of 7" or 8" on each, the south basin's at x = 8 to 10, the north one's at x = 24 to 26, one the other's twin as nearly as the basins are today. Move what stands there (`coal-1`, `coal-2`, `crates-1`, `crates-2`, `stack-1`, `stack-2`) so that it stays clear of the cut and of its steps, and both sides have as much cover as before. The ways between the zones and the quays stay at least 3" wide.
4. **Measure** as SCENARIOS-38 did: 1,200 AI games of IX, six 700-ducat templates of six factions, each against itself, 200 games a list, sides swapped every other game, seed 3802, in the background. **Aim:** draws within 5 points of the Old Front Line's 27.6%, sides less than 5% apart. One more try with the legs' place or length if it misses; then keep the better table, write the figures down and stop: what is left is the scenario as printed.
5. Docs: the row in `docs/map-audit-v1.1.md` and the table's blurb if it names the basins.

## Tests
- `TerrainTest` ~212: at least one section outside the zones for each side to raid, 6" to 12" long, all trench; the number of sections as it comes out; a model in the new section completes Trench Raider.
- `PlacesTest`: the two sides have the same number of sections to raid, and every cell of a leg can be walked into and out of. Adapt `ScenarioZonesTest` ~72 and `MapsTest` ~345. `MapIoTest`: a map saved with the old pieces opens as it was.
- Run: `runtests.py --quick --focus`, CI.

**Result to Christian:** one picture of the new table, 2D and 3D, and the draws before and after. Undone easily if he does not like it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
