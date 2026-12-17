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
