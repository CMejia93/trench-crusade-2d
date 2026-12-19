# SCENARIOS-3: more varied terrain, thin pieces that look unstandable (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 3-5 h (new pieces, 3D meshes, maps regenerated and validated). After MOVE-13 (thin pieces are crossed by its climb-over): ordered, not locked.

**Decided (Christian, 2026-12-17, Match screen review):** terrain is too thick, blocky and alike. Both: add walls and obstacles of more varied shapes, including thin pieces whose shape shows there is no room on top, and replace some of the current blocky pieces.

## Today (3fbf1b8)
Pieces: `TerrainPieces.kt` (`lowWall`, `ruinWallV`, `sandbagsV`, towers, ruins…), cells with `Look` (`Board.kt` ~24: `standable` per look). Maps: `Maps.kt`, `MapGenerator.kt`, checked by `MapValidator.kt`; 3D meshes: `play/TableMeshes` (one block per cell).

## Steps
1. 3D: non-standable obstacle cells (`!Look.standable`) drawn as a slab thinner than the cell along their run (`Board.runsNorthSouth`), about 0.35", with a broken or sloped top (no flat surface to read as a floor); standable pieces keep full cells. The engine's cells, cover and Line of Sight do not change.
2. New pieces in `TerrainPieces`: an L-shaped wall, a wall with gaps and a broken end, a plank barricade, a broken fence, a column row, a wall with a ledge (standable 2-cell top at one end). Each with its `Look` and heights within `MAX_COVER_HEIGHT` / `MAX_BLOCKER_HEIGHT`.
3. Replace some blocky pieces in the fixed maps and the generator's pools with the new ones (keep each scenario's cover and Line-of-Sight balance: `MapValidator` passes, and compare cover counts before and after).
4. Re-run `PlacementScanTest` and the map tests; update counts with the reason.

## Tests
`MapsTest`, `MapGeneratorTest`, `MapValidator` checks, `PlacementScanTest`, `TableMeshes` tests (thin slab inside its cell, no flat top), the quick suite and the slow classes (`ScenarioTest`, `MapPickerTest`). App compile. 07: no new test (Christian looks at the maps on the phone as part of the smoke check).

Commit: `SCENARIOS: SCENARIOS-3 thinner walls and more varied pieces`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T07:32:34-05:00 | 2026-12-19T07:53:22-05:00 | 21m | d3f53f0, 3940ac6 (PR 75) | done; stale check: small drift |

Started 2026-12-19T07:32:34-05:00 · Resolved 2026-12-19T07:53:22-05:00 · Elapsed 21m · Active 21m

## Outcome (2026-12-19)
**Intent.** Terrain was too thick, blocky and alike: add varied and thin pieces whose shape shows there is no room on top, and replace some blocky ones.

**Applied solution** (d3f53f0, 3940ac6, PR 75).
- 3D (`TableMeshes`): line pieces nobody stands on (walls, hedges, sandbags) are slabs 0.35" thick (`THIN`) with a broken top; where a wall turns, its arms meet in the corner cell. Planks and fences are thinner still. Pillars, barrels and crates are not lines, so they keep their shape and only lose their flat top (slanted or domed). Standable pieces keep a flat top.
- New looks `PLANKS`, `FENCE` (not standable) and `LEDGE` (standable), with 2D art. New pieces in `TerrainPieces`: `wallL`, `brokenWallV`, `ledgeWallV` (ledge 2" high), `barricadeV`, `fenceV`, `columnRowV`.
- They replace some walls, hedges, crates, crate stacks, barrels and pillars on all 14 hand-built tables, and join the generator's major, cover and lane-breaker pools. The five generated presets keep their seeds but have new layouts; the golden default table was regenerated for that reason.
- Balance: every table passes `MapValidator`, scores moved by at most 1.5 points. On the hand-built tables cover and sight-blocker cells each moved by at most 2. Over 60 generated seeds (before, after): cover cells 43.0, 39.3; sight blockers 54.0, 56.4; pairs in sight 15.9%, 15.3%; shots meeting cover 11.7%, 11.5%. The default table (Broken Halls) moved most, as a new layout: cover 58 to 20 cells, sight blockers 16 to 48.
- Tests: `TableViewTest` (no flat top on any non-standable look, slab inside its cell and at most `THIN`), `MapsTest.thinPiecesComeInVariedShapes`, `TileDrawTest` (new looks turn with their line). `PlacementScanTest`, `MapGeneratorTest`, `MapPickerTest` and `ScenarioTest` pass unchanged, slow tests included.

- Found on the way and fixed here (3940ac6), since the new tables made `HumanMoveStressTest` hit it: the Move range offered points at the near edge of Difficult ground that the Move then refused. The route to such a cell was searched only 0.75" past the budget; it is now 1.5" (`ROUTE_MARGIN`), the same as the range's own search (Rulebook p.19). Test in `ReachFieldTest`.
- Nine new piece names have Spanish ones (`names.es.json`, `docs/i18n-names-es.md`), not yet reviewed by Christian. `SkirmisherPromptTest`'s quick sample moved to seeds 4-6: seeds 1-3 see no charge on the new village table.

**Left out.** Nothing.

**Phone test.** None; Christian looks at the maps as part of the smoke check.
