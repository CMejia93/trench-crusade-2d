# SCENARIOS-20: what a map needs to be a real place: floor plans, paved ground, new pieces (plan)

Written against 75af02ec (main, 2026-12-25, the planner). No code changed or run. Christian, 2026-12-25: "re-structure maps around a scenario and an actual location (for example a corssroads, a factory, train station, a small townsquare, a villa, etc)".

**Lane, model, size:** [THREAD] [Opus], 2-3 h Active in three parts, a commit each. Compare SCENARIOS-6 (3 h 22 min, more pieces) and SCENARIOS-18 (44 min).
**Waits:** none. SCENARIOS-21 (backlog) builds the places from this.
**Collisions checked (75af02ec):** APP-227: light values only, only Christian's look is left; APP-146: figures, no shared file, on branches kept on the PC; BUILDER-24, BUILDER-19, APP-28, APP-39, APP-36, APP-103: none; 06 has no open finding. Unmerged branches naming SCENARIOS IDs are leftovers of finished items. SCENARIOS-22 to 28 (planned the same day): `Maps.board`, `BoardDto` and `TerrainPieces`, ordered, not locked: whoever lands second rebases; SCENARIOS-25 uses the wagon, and whoever builds it first, the other reuses it. The campaign plan was still being written and could not be read.

## Why
Today a table is loose pieces on bare earth, each with a twin turned half way round. Three things stop it reading as a place: every building is a small box from a fixed maker, there are no roads, rails or floors, and nothing can stand once only without failing `half-turn-symmetry`.

## P1: buildings from a floor plan
1. `TerrainPieces.building(name, plan, floors, kind)`: `plan` is a list of strings, one character a cell, read as `Canvas.wallRun` reads walls: a digit is masonry of that height, `.` floor or a door, `r` rubble, and a new `x` for a cell outside the building (no cell at all, so an L or a U shape is possible). `floors` marks the cells with a deck at 3" and its ladder; the deck rests on walls as `floorOnWalls` does (SCENARIOS-18 step 3).
2. Refuse at build time: over 12" either way (Rulebook p.30), a deck cell not joined to a wall 3" or higher, a deck without a ladder, a room no 32 mm base can enter. A building has at least two ways in.
3. `kind` is RUINED_BUILDING; `protectionOf` already reads one of 20+ cells as protecting a marker.

Commit: `SCENARIOS: SCENARIOS-20 P1 ruined buildings from a floor plan (Rulebook p.30)`.

## P2: paved ground
Drawing only: a paved cell plays exactly as it did. Movement, cover and sight never read it.
1. Five surfaces in `tools/terrain/surfaces.py`: `cobbles`, `road` (rutted, two wheel tracks), `rails` (sleepers and track), `flagstones`, `floorboards`. `scrub` is the lawn. The README says to add at the end of `SURFACES`; the two decor layers are baked after it, so in `TableMesh.Surface` the new entries go after HEDGE and before DECOR_FACE. `bake.py --check` passes.
2. `MapLayout.paving: List<Paving>`: a surface, a rectangle in layout cells, and whether it is turned. `Maps.board` puts it on `Board.paving: Map<Pos, Paved>`. The later rectangle wins. Paving may cross a zone's level gaps, never its trench, parapet or rim.
3. `TableMesh.groundSurface` and `groundTurned` read it for flat OPEN cells at 0" only (the 2D map follows through `fromAbove`). A building's own floor is `floorboards` or `flagstones`, chosen by the building.
4. Carry it wherever a board is copied: `layoutView`, `onOneTable`, Lordship of This World's moved piece (`Board.kt`, the `copy` near line 444), `BoardDto` (default empty; `PROTOCOL` up by one, since `Wire` refuses unknown fields), saved matches (an old one opens with none).
5. `MapIo`: `paving` with an empty default in `MapFileDto`, schema stays 4 (it ignores unknown keys). The map builder keeps a copied table's paving; painting it is not in this plan.

Commit: `SCENARIOS: SCENARIOS-20 P2 roads, rails and paved ground, drawn only`.

## P3: the pieces places need, and tables that are not mirrored
1. New pieces, each in `PieceCatalog` with names in both catalogs, so the map builder has them too:

| Piece | Size | Plays as |
|---|---|---|
| Railway wagon, upright | 8x4, roof at 3" | raised ground, sheer, a ladder on each long side, a door drawn in the middle of each (the size Scenario V asks for, p.84) |
| Railway wagon, on its side | 8x4 | a 3" sight blocker with a gap |
| Station platform | 8x3, 10x3, 12x3 at 3" | raised ground, a ramp at each end, an edge of flagstones |
| Water tower | 4x4 at 5" | raised ground, two ladders |
| Chimney stump | 3x3 | landmark, Impassable |
| Boiler / machine | 3x2, 4x2, 2" high | sight blocker (cover) |
| Coal heap | 4x4, 5x4 | Difficult |
| Quay crane | 4x4 at 5" | raised ground, a ladder; its arm is drawn only |
| Canal, straight and basin | dug 3", 2"-4" wide | `dugTrenchV` and `dugBend` faced in stone |
| Barge | 8x3, deck at table level | a deck across a canal |
| Fountain | 3x3 | landmark, Impassable |
| Terrace | 8x4, 12x4 at 3" | raised ground, wide stairs, a 1" balustrade |
| Windmill stump | 5x5 at 5" | raised ground, a stair and a ladder |

2. Levels of 1"-2" flat ground stay out (`second-level`), so platforms and quays are 3" (p.29: levels 3" apart).
3. `half-turn-symmetry` stays hard for a mirrored layout and is left out for one with `mirror = false`. Check what else expects twins: `zoneTrenchRuns`' two hole sets, `wallThickness`, `TurnedTableTest`, `MapValidator` metrics. Every other check stays.

Commit: `SCENARIOS: SCENARIOS-20 P3 pieces for stations, factories, docks and villas; tables without a twin side`.

## Tests (failing first)
- `building`: an L-shaped plan; each refusal of P1 step 2; walls climbed, floors and stairs Open, rubble Difficult (p.30); a window seen through; a 32 mm base goes up each ladder without a Climb.
- Paving: the same board with and without it gives the same `probeReach`, cover and sight; it survives `MapIo`, `BoardDto`, a saved match and a piece moved by Lordship of This World; an old map and match open.
- `PieceCatalogTest`'s loops cover the new entries; `PlatformStandTest` on the platform, roof, terrace and towers for 60 mm bases.
- A layout of single pieces passes the validator; a mirrored one with a piece out of place still fails.
- `python tools/quicktest.py --run` once a part, the slow map classes (`docs/testing.md`), `:engine:compileKotlinWasmJs`, app compile, CI.
- **Pictures:** each new surface and piece in 3D and 2D, attached to the report. Go on without waiting.

**Phone test:** none; SCENARIOS-21 has it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| P1-P3, code thread | 2026-12-25T16:58:00-05:00 | 2026-12-25T17:38:11-05:00 | 40m | 951c1e43, de989187, b0010e80 | done |

Started 2026-12-25T16:58:00-05:00 · Resolved 2026-12-25T17:38:11-05:00 · Elapsed 40m · Active 40m

## Outcome (2026-12-25)
- **Intent:** give SCENARIOS-21 what its six places need: buildings drawn as a floor plan, roads and rails, pieces for a station, a factory, a dock and a villa, and tables whose two sides are not twins.
- **Applied solution** (PR 252: 951c1e43, de989187, b0010e80):
  - P1: `TerrainPieces.building(name, plan, floors)`. It refuses a deck over a wall or outside, one that rests on no wall, one with no ladder, a building with too few ways in, and a room no 32 mm base can enter. `FloorPlanBuildingTest`.
  - P2: `Pavement`, `Paving`, `MapLayout.paving`, `Piece.floor`, `Board.paving`; five new surfaces in the terrain atlas (26 now) and the lawn; drawn in 3D and on the 2D map, read by no rule. `PavingTest`. Protocol 13; matches of 12 still open.
  - P3: the plan's thirteen pieces in the map builder (`PieceCatalog`, both languages), the canal also with one or both ends open so that lengths join. What a piece is drawn as is `Piece.dress` (`Dress`), saved and sent with it; its extra parts (doors, wheels, the crane's arm, the sails) are drawn only, in `WholePiece`. `MapValidator` leaves `half-turn-symmetry` out for `mirror = false` and there compares what each side pays to reach all the objectives. `PlacePiecesTest`.
- **Differences from the plan:** paving is drawn under walls, barrels and other cover too, not on Open cells alone, since they stood on squares of earth. A canal is drawn with water but plays as a dug trench, as planned. The boilers are 3x2 and 4x2 for the plan's "boiler / machine". A layout with single pieces has `mirror = false` by default, so a test that wants the symmetry check on one says `mirror = true`.
- **What else expects twins:** `zoneTrenchRuns` already takes a hole on either side for both, so a piece in one zone leaves both zones the same trenches; `wallThickness` reads only the table's id; `TurnedTableTest` now plays mirrored tables only.
- **Left out:** nothing.
- **Phone test:** none; SCENARIOS-21 has it.
