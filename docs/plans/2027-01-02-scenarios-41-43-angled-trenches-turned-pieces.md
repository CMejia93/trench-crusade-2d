# SCENARIOS-41, SCENARIOS-42, SCENARIOS-43: angled trenches, pieces at any turn, and the tables laid out with them

Written against 4236e9d8. **Model:** [Opus], all three. **Size:** SCENARIOS-41 2-3 hours Active, a gate after its P1; SCENARIOS-42 2-3 hours; SCENARIOS-43 about 2 hours plus the games in the background, a gate. One thread and one PR for each, in this order. Compare SCENARIOS-10 (dug trenches, 28 min), SIM-69 (45 min), SCENARIOS-16 with APP-199 (1 h 34 min), SCENARIOS-33 (2 h 06 min).

**Collisions checked (4236e9d8):** APP-299 (backlog): `ObstacleShape.kt`, `WholePiece.kt`, `TableMesh.kt`; SCENARIOS-42 waits for it. SCENARIOS-40 (backlog): `TerrainPieces.kt`, `PieceCatalog.kt`, `Places.kt`; 41 and 42 only add to the first two, 43 waits for it. SCENARIOS-39 and SIM-72 (backlog) measure tables that 43 changes: 43 waits for both. APP-297 (quick finding): `SolidLook` in `MapBuilder.kt`, another function than 42's. MOVE-25, MOVE-27, RULES-38 (quick findings): `GameMovement.kt`, `Flights.kt`, not changed here. Open PR 147 (APP-167): app `Board.kt`, old, it rebases. Branches with an open ID: none shares a file.

**Asked (Christian, 2027-01-02, with photos of three real tables):** trenches and terrain are too squared. On the real tables trench corners are cut at an angle, runs go diagonally, a trench rings an eight-sided island, and wire, bridges and wrecks lie at any angle.

**The rules allow both:** a trench is a corridor roughly 2" to 4" wide, of any length, between pieces of raised ground (Rulebook p.31); nothing there fixes its direction.

**The idea.** The table stays a grid of 1" cells: movement, climbing, the AI and the map checks are built on it. Two additions: a cell can be **cut** corner to corner (41), and a piece can be **turned** in steps of 15°, its cells worked out from its outline (42). What is drawn and what blocks sight stay one shape (SIM-69).

**What does not change:** every table shipped today, cell for cell, until 43; a table a player saved keeps its square corners and turns. Ruined buildings, towers, decks, stairs, landmarks, streams and trenches still turn by quarters only: their walls, floors, doors and ladders are tied to the grid.

## SCENARIOS-41: trenches and raised ground with cut corners

### P1: the cut cell
1. **Data.** `Cell.cut: Corner?` (NW, NE, SE, SW; `TerrainPieces.kt`), turned by `rotated90` and `rotated180`. `Board` gets `cuts`, filled in `Maps.board` and kept by `withPieces`, `withoutPieces`, `withFire`, `layoutView`. `CellDto` gets `cut`, null by default: older files read as before.
2. **Meaning.** A cut cell is a cell of the lower ground (a trench's floor, the foot of a hill). The half of it on the side of its corner is a wedge of the higher ground. The wedge's top is the lower of the grounds of the two cells beside that corner; with no higher ground there, the cut does nothing. So an outer bend is a floor cell with its outer corner filled, and an inner bend is a bank cell made floor with its bank corner filled: both with the same rule.
3. **Standing and moving** (`Geometry.place`, `ClearanceMap`). A base's centre is never inside the wedge; the cell's middle, which lies on the cut, is allowed, so the routes from cell to cell hold. A base that reaches into the wedge is judged as if it reached into a neighbouring cell of that height: fine for a trench wall up to 3", "sheer surface" elsewhere over 1". Going up over the cut is a climb as at the cell's edge today.
4. **Sight** (`Sight.blocker`, `stop`). The wedge is ground: a prism cut with `Clip` (one sloping side, its top), never looked over. Cover from it as from the bank beside it (`rises`, `touches`).
5. **Drawing.** `TableMesh.parts`: two triangles at their two heights, one wall along the cut with the lining, posts and lip a straight trench wall has; no side faces behind the wedge. `caps` and `HeightCut` follow. `groundTurned`: duckboards run across a diagonal corridor at 45°. `TrenchDecor` and `TableScatter` put nothing on a cut cell. 2D (`drawTile`, app `Board.kt`): the cell in two triangles, with the wall's edge along the cut.
6. **One trial piece**, a bend with both corners cut. **Gate:** it goes to Christian in 3D and 2D beside today's bend, with a model in the corner.

### P2: the pieces, in the map builder
7. New functions in `TerrainPieces.kt`; the old ones are not changed. Corridors at 45° are 3 to 5 cells across a row, which is 2.1", 2.8" and 3.5" from wall to wall (p.31). Open ends are stepped up as `dugFloor` does.
   - bend with cut corners, 7x6 and 9x8; the junction with cut corners;
   - diagonal run, 6", 8" and 10", and a length that joins a straight one to a diagonal one;
   - zigzag, about 12x7;
   - ring round an eight-sided island, 12x12, with two or three ways out (photos 1 and 2);
   - low rise, rock shelf, bastion and strongpoint with cut corners.
8. `PieceCatalog`: the cut ones are offered first under the same entries; the square sizes stay known and are offered after them. Names in both catalogs.
9. `MapValidator.trenchWidths`: on a diagonal run the width is measured between the two cut walls. `Maps.straightRuns` (Trench sections, p.93) also takes diagonal runs.

### Tests for 41
`CutCellTest`, Rulebook pages in the names: a cut turns with its piece and comes back after four turns; no base stands with its centre in the wedge, for every base size; 25, 32, 40 and 60 mm bases go round a cut bend and along a diagonal run; a sight line past the cut corner is clear where the square one blocked it, and one through the wedge is blocked, the same both ways and on the half-turn twin; a model in a diagonal trench is hidden and has Cover as in a straight one; each new piece passes `MapValidator.playable` on an empty table. `MapIoTest`: a file with cuts comes back the same. `MapsUnchangedTest`: a checksum of the cells of every shipped table, equal before and after. Same checksum in 42.

## SCENARIOS-42: pieces turned in steps of 15°
⛓ waits for APP-299 (the parts it turns) and SCENARIOS-41 (`Geometry.place`, `Board`, `CellDto`: same lines).

1. **Which pieces.** Those on flat ground with no deck, ladder, masonry, raised ground, trench or impassable cell: wrecks, guns, carts, beams, crates, barrels, sandbags, walls, hedges, fences, barricades, tank traps, trunks, rubble, wire, craters, swamps. `Piece.turnable` says so.
2. **Data.** `Piece.angle` (0 to 345, step 15; multiples of 90 are today's quarter turns), also in `PieceRef`, `TerrainFeature` and, 0 by default, in `PieceDto`. A half-turn twin has the angle plus 180.
3. **Its cells** (`Piece.atAngle`): the outline is turned about the piece's middle; a cell belongs to it when at least half of it is covered, with the height and look of the part that covers most of it. Worked out for 0 to 165 and turned half way round for the rest, so twins match cell for cell. An app before this one opens such a file with the same cells, drawn square.
4. **Its shape.** The parts are made once, from the piece at angle 0 on a small board of its own (`ObstacleShapes`), then each is turned about the middle (`ObstaclePart.turned`: slab, drum, barrel, wheel, trunk), for sight and for both drawings. A box at an angle is drawn as a slab. The pattern numbers (`cellHash`) also take the piece's place on the table, so two lines of sandbags are not alike. Wire, craters and swamps have no parts: only their cells change.
5. **Touching and standing.** `Board.gapTo(base, cell)`: the distance to the cell, or, on a turned piece, to its drawn outline. Used by `Geometry.place` (a model never stops reaching into the outline, unless the piece is one that is stood on), `Sight.looksOver` and `touches`, `Sight.runWidth` (p.19: the line's width as drawn) and `BaseContacts` (the ghost's marks, APP-292). Crossing and climbing go by the cells, as now.
6. **Map builder.** `MapEdit.turn(l, id, degrees)`: a piece that can be turned has "⟳ 15°" and "⟳ 90°" in the panel (`MapBuilder.kt` ~716), the others today's "⟳". The panel names the angle. Overlap, edge and twin checks are today's, on the new cells.
7. **Generator.** `MapGenerator` can give turnable pieces an angle, **off** until 43, so its seeds make the same tables.

**Tests:** `TurnedPieceTest`: for each turnable entry and each angle, the cells are joined, within 15% of the piece's own number, and the twin's are the same turned half way; the drawn shape lies within 0.75" of its cells; sight through each is the same both ways and on the twin; no base stops inside an outline, for every base size; a model touching a turned sandbag line has Cover and looks over it; routes round and over it exist for 25 to 60 mm. `MapEditTest`: 24 turns of 15° come back to the start; refusals leave the table as it was. `MapIoTest`: an angle survives, a file without one reads as 0. Map builder UI test: both buttons, and only "⟳" for a building.

## SCENARIOS-43: the shipped tables, laid out with both
⛓ waits for SCENARIOS-42, and for SCENARIOS-40, SCENARIOS-39 and SIM-72: they measure tables this one changes.

1. **Generated tables** (`MapGenerator`, presets in `Maps.kt`): angles on for loose pieces, mostly 15° to 75°; cut bends, diagonals and rings among its trenches; cut corners on raised ground. Each preset gets a new seed where the old one no longer passes.
2. **Battlefields** (`Battlefields.kt`), the trench tables first: the Old Front Line, the Command Post, the Mine Crater, then the Gun Line, the Tank Graveyard and the Broken Fort: cut bends and diagonal runs in place of square ones, wrecks, wire and sandbags turned. **Real places** (`Places.kt`) and the hand-made tables of `Maps.kt`: only loose pieces are turned; streets and houses stay square. Trench Warfare's sections (IV, p.82) and the Gas Line's (X) stay as the book gives them.
3. Objectives, Deployment Zones and ways across stay where they are. Every table passes `strictTables`.
4. **Gate:** a sheet of every changed table, before and after, 2D and 3D. Christian can approve some and send back others; only approved ones go on.
5. **Measure** each approved table in its home scenario as SCENARIOS-38 did: 1,200 AI games, sides swapped, in the background. **Aim:** the gap between the sides under 5%, draws within 5 points of the table's last numbers (`docs/map-audit-v1.1.md`). One that misses gets one correction, then keeps its old layout and a finding.

**Tests:** the table tests (`PlacesTest`, `MapGeneratorTest`, the battlefields'), the new checksums. **07:** the Old Front Line in 3D on both phones: 45 frames a second or more, and the trenches read as on the photos.

## For all three
**Run:** `python tools/runtests.py --quick --focus`, the slow classes of `docs/testing.md` that test maps, the app compile, `:app:testAndroidHostTest`, CI.
**Protocol:** the next number in `play/net/Protocol.kt` for 41 and for 42: both players' apps must know cuts and angles. A match saved before still opens.
**Speed:** in 41 and 42, the time of `ClearanceMap` and of 200 AI games on a shipped table is at most 5% longer than before.

## Amendment (2027-01-02, SCENARIOS-45)
SCENARIOS-45 adds the hard check `openings-clear`: no door, window, breach or firing slit of a building may be completely shut by another piece.
- **SCENARIOS-41:** no change. Cut corners belong to trenches and raised ground, and the check reads them through the engine's own movement search.
- **SCENARIOS-42:** a turned piece reaches past its cells, so the check must see the drawn outline: it does once `Geometry.place` uses `Board.gapTo` (step 5), since it asks the movement search. Added to `TurnedPieceTest`: a crate stack one cell from a door, at every angle, leaves the door clear or is reported, as a 25 mm base can or cannot get past the outline. In the map builder a turn is checked like a move. If SCENARIOS-42 is built first, SCENARIOS-45 writes this test.
- **SCENARIOS-43:** waits for SCENARIOS-45 too. Every table laid out again must pass `openings-clear`; the pieces SCENARIOS-45 moved away from doors stay away from them.

## Execution log
SCENARIOS-41
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

SCENARIOS-42
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

SCENARIOS-43
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
