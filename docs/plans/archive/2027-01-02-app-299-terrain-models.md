# APP-299: rounder, more detailed terrain models in 3D

Written against 4236e9d8. **Model:** [Opus]. **Size:** 1.5-2.5 hours Active in two parts, a gate after P1. Compare SIM-69 (45 min) and SCENARIOS-33 (2 h 06 min).

**Collisions checked (4236e9d8):** SCENARIOS-42 (backlog) turns the parts this plan redraws and runs after it; SIM-72 (backlog) measures the Tank Graveyard, whose wrecks get a slightly other outline for sight: never while it measures; APP-297 (quick finding): `SolidLook` in `MapBuilder.kt`, not touched here. Open PRs 147 (APP-167) and 146 (APP-164): no shared file. Branches with an open ID: none shares a file.

**Asked (Christian, 2027-01-02):** the 3D terrain models look too squared and low in detail; the transport wreck has square wheels and panels that go through each other.

**Found in the code (read, not run):**
- `transport` (`Maker`, `sim/ObstacleShape.kt` ~528): each wheel is one box, 0.6" x 0.6". Each of the three "hoops" is one plate 1.6" wide across the whole bed, from 1" up to the top, and it sticks out through the bed's sides.
- `gun` (~542): its standing wheel is one box. `wheel` (~473, and its copy `Pen.wheel` in `play/WholePiece.kt` ~312) is three boxes, a stepped cross and no circle. `cannon` (`play/TableMesh.kt` ~823) has box wheels too.
- A piece on several cells can only be made of boxes, slabs and upright drums: `WholePiece.piece` stops with an error on any other part.

## What stays
Cells, heights, Cover, climbing and place of every piece. The shape that is drawn is still the one that blocks sight (SIM-69): a solid part stays inside its piece's cells and under its height. Trim thinner than 0.1" is drawn only, as in `SolidParts`.

## P1: round parts, and the vehicles (then the gate)
1. **A round part.** `ObstaclePart.Wheel` (centre, direction of its axle, radius, width, solid or spoked) and the lying `ObstaclePart.Barrel`, both allowed in a piece on several cells: `Maker.wheel` makes a `Wheel`, `WholePiece` gets the same two parts and `Pen.wheel` uses them, `TableMesh.Builder` draws a wheel with 12 sides, a tyre, a sunk face, a hub and, if spoked, 8 spokes; `drawWhole` (`app/.../Board.kt` ~420) draws it from above as the rectangle it is. For sight (`solids`) a wheel is today's three boxes, inside the circle.
2. **Trim.** `WholeObstacle` gets `trim`, parts that are drawn and block nothing.
3. **Redraw in `Maker`:**
   - **transport:** round wheels under mudguards, one missing and one lying flat; a bonnet with a radiator; a cab with open windows and a torn roof; a bed of boards with a tailgate hanging; the hoops as thin bent bars (two posts and a top bar each) standing inside the sides, one broken.
   - **tank:** tracks with sloped ends, road wheels and links, a hull with sloped sides, an eight-sided turret knocked askew with a round barrel, a hatch, an exhaust.
   - **gun** and **fieldGun:** spoked wheels, a round barrel, a shield of two plates with a slot.
   - **cart**, **brokenWagon**, **boiler**, **wreck:** round wheels; a 12-sided boiler barrel in place of its three boxes; the wreck's top stays flat (models stand on it), its sides get torn plates, ribs and a wheel arch.
   - `cannon` of the gun batteries: round wheels and barrel.
4. **Nothing goes through a panel.** New `PieceShapeTest`, over every `PieceCatalog` entry and size:
   - no part comes out on both faces of a plate thinner than 0.15", unless it is on a short list by name (an axle through its wheel);
   - no two faces of different colours lie within 0.01" of each other and overlap (they flicker);
   - every solid part is inside its piece's cells and height.
   Run it first on today's shapes: what fails is the list for P2.
5. **Gate:** a sheet of the vehicles, before and after, from two sides in 3D, as SCENARIOS-6 and SCENARIOS-33 made theirs. Christian says yes or what to change; P2 follows his answer.

## P2: everything else that reads as a box
6. First a sheet of every catalogue piece as it is after P1. Then redraw what fails step 4 and what still reads as plain boxes. Expected: crates and ammunition boxes (boards, battens, rope handles), bunks, pillars and columns (round or eight-sided, broken at the top), sandbags (rounded bags along the top as `Builder.pillow` draws them), rocks and rubble (uneven faces), railway wagon and train wheels, landship tracks, the wheels in `TableScatter`.
7. **Cost:** at most about 1,500 triangles a vehicle and 300 a small thing. On the Tank Graveyard, measure the 3D table's opening time and the timings of Options > Show timings before and after: opening at most 10% slower, 45 frames a second or more.

## Tests
`PieceShapeTest` (step 4); `SightTest` and the SIM-69 tests stay green, with a new case: a model is seen between the transport's hoops and not through its cab; `TerrainTilesTest` (app) for the 2D drawing. `TableMesh` tests that count parts follow the new ones.
**Run:** `python tools/runtests.py --quick --focus`, the app compile, `:app:testAndroidHostTest`, CI.
**Protocol:** the next number in `play/net/Protocol.kt`, as for SIM-69: both players' apps must see alike.
**07:** a smoke step: the Tank Graveyard in 3D, a turn round a transport and a tank.

## Amendment (2027-01-02, code)
- Step 1: in place of the lying `Barrel` there is `ObstaclePart.Prism`, a solid with flat faces between two outlines of as many corners. It makes the round bars (drooping ones too), the sloped hulls and the bent plates, and blocks sight exactly as it is drawn. A `Wheel` blocks sight as its 12-sided disc, not as three boxes; a spoked one hides the gaps between its spokes, as a fence does (`EyeSeesTest` allows 12 lines of 300 for guns and carts).
- Step 3: the gun of a gun deck stands on one cell, where the wrecked field gun was squeezed to a spike: it is a gun on a pedestal now (`Maker.deckGun`). The burnt wreck became an armoured hulk on big wheels: with plates and ribs alone it still read as a box.
- Step 4: a round part (wheel, drum, bar of 8 sides or more) and a bar less than 0.25" wide are no panels: what they sit on may go through them. Left for P2, `PieceShapeTest.LATER`: armoured train, battlefield piece, felled tree, landship, quay crane, railway wagon, angel statue.
- Step 7: the limit is 1,600 triangles a vehicle, tested in `PieceShapeTest`.
- The pictures: `PieceMeshDump` writes the meshes (`PIECE_MESH`, `PIECE_IDS`); they were drawn outside the app with the table's own textures and a plain light.

## Amendment (2027-01-02, Christian's answer at the gate)
He asked for changes before P2. Built (`WreckShapes.kt`, new kinds in `Dress`), shown to him again; the gate stays.
- **Wrecks:** tanks light 3x2, medium (the old one), heavy 5x3, tank hunter 4x3; a second transport (lorry, 5x2); "Wreck" is a gun tractor, a full 3x2 now (one cell more). Litter beside each.
- **Guns:** machine gun, mortar and siege gun (6x4, twice the field gun), each as a wreck and in a pit; the siege gun's pit is round, 10" across.
- **Gun deck:** the gun in the middle of the front, sandbags on both sides, 3" x 3" clear behind it (a 60mm base); before, a lone sandbag was what a 3" deep deck left of its parapet. Five ready tables and some generated ones have it.
- **Cart:** 1" high, not 2"; its broken front is drawn only.
- **Wagons:** three, hollow, with ammunition, supplies or tools inside and out.
- **Factory:** smelting furnace, steam engine, pipes, silo (one or two), blast furnace, platform and walkway with a corner (decks 3" up, ladders; their rails are drawn only).
- **Gun battery:** larger and richer (1.6" high); it is the Sultanate's Grand Cannon (Sultanate p.21), so its 50mm base stays.
- **Drawn only** (`WholeObstacle.trim`): what lies beside a piece is no terrain, and is left out where the ground beside it is not level, open and empty.
- **Sight:** a cell of a large piece with none of it in it hid everything behind it; it hides nothing now.
- The limit is 3,000 triangles a piece, its litter included; the cost on the Tank Graveyard is still to measure (P2, step 7).

## Amendment (2027-01-02, second answer and P2)
Christian's second answer: the machine gun pointed through its pit, the mortar's mouth looked closed, the rest is fine; taken as the yes at the gate.
- The machine gun pit is 4" x 5" with a 1" gap before the barrel; the mortar has an open bore.
- **Step 6:** redrawn: the seven pieces of `PieceShapeTest.LATER` (the list is gone), all three statues, crates, ammunition boxes, shells, rocks, rubble, columns, tank traps and the wheels of `TableScatter`. Sandbags, barrels, bunks, hills and rock shelves stay: they read well, or models stand on their levels (SCENARIOS-41 is about those).
- What blocks sight follows where the outline changed: statues (`LandmarkShape`), the landship's sides, the crane's mast and arm (`SolidParts`), shells and columns (`ObstacleShape`). Battens, lids, struts, cables and folds are drawn only; `EyeSeesTest` lets 20 lines of 200 pass through a crane's picture, as for a walkway's rails.
- **Step 7:** Tank Graveyard 19,530 to 38,834 triangles, its mesh built in 11 ms instead of 6 (JVM, msi); all tables together 524,502 to 671,708. 54 frames a second while the view was dragged on the emulator (not a phone). The opening time in the app was not measured: phone test APP-299.

## Follow-up (2027-01-02, after the merge; Christian, with two photos)
- **Crates and ammunition boxes:** level tops, as high as their Cover. Five crates (framed, slatted, chest, open, iron-bound), three groups (row, corner, pile); three kinds of ammunition box (cartridge cans, grenade boxes, shell boxes), each shut or open. All are in the catalogue; where a piece names no kind, each cell takes its own by its place, so every table, a saved one too, has the new models without a change to its layout (`StoreShapes.kt`).
- **Defective shells** (were "Spent shells"; the catalogue key `spent-shells` stays, saved maps hold it): four rusted heaps, and two larger pieces, 2" x 2" and 3" x 1".
- **Landship:** 8" x 6" and 2" high, its guns in sponsons on its sides, no ladder; blocks sight, gives Cover, climbed over, not stood on, as the tanks. The 5" one (`tallLandship`) is for maps saved before.
- **Tank Graveyard:** the landship was its only level at 5" or more, which the map rules ask for (p.29), so a 5" spoil heap stands behind it, and the flooded ground moved north to 22, 11. Every table passes the validator.
- **Columns:** four more kinds (fluted with its capital, brick pier, church pier, drums shaken out of line) beside the plain one, each alone and as a row of three; a column or row that names no kind takes one by its place, the same for the whole piece (`RuinShapes.kt`). They block sight as drawn.
- **Debris** (and the stones of rubble heaps, ruins and barracks): a low heap with broken wall, roof timbers, dressed stones and bent iron, in four kinds, of what the ruins of the table were built of; before, upright stumps. Drawn only: models stand on it as before. The earth lip of a great crater is as it was.
- Found by the tests: the map builder let a piece with a solid body under its deck stand over something too high, and the table then could not be built; it refuses that now (`MapEdit.kt`).
- Network protocol 50: what blocks sight changed.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| claude/project-thread-tuwll1 (msi) | 2027-01-02T07:24:16-05:00 | 2027-01-02T07:55:38-05:00 | 0h 31m | 806eaebe | part: P1 (steps 1 to 5), stale check: no drift; 3,345 engine and 675 app tests green, not merged; gate: does Christian like the vehicles? Left: P2 (steps 6, 7), the 07 smoke step, SIM-72 to measure after this |
| claude/project-thread-tuwll1 (msi) | 2027-01-02T08:46:00-05:00 | 2027-01-02T09:37:56-05:00 | 0h 51m | ab9c6934 | part: the changes Christian asked for at the gate; 3,348 engine and 675 app tests green, not merged; gate: does Christian like them? Left: P2 (steps 6, 7), the 07 smoke step |
| claude/project-thread-tuwll1 (msi) | 2027-01-02T09:43:00-05:00 | 2027-01-02T10:24:25-05:00 | 0h 41m | f2d090bd, e2e71626, 159ad546 | done: the second answer, P2 (steps 6, 7); quick suite 3,348 passed and the 2 that failed fixed and green, 675 app tests; seen in the app on the emulator |
| claude/project-thread-tuwll1 (msi) | 2027-01-02T11:17:00-05:00 | 2027-01-02T11:46:17-05:00 | 0h 29m | a0ececc0, 4ff6171f | done: the follow-up after the merge (crates, ammunition boxes, defective shells, low landship, debris, columns, Tank Graveyard); quick suite, app tests and CI green before the merge |

## Outcome (2027-01-02)
**Intent:** 3D terrain models that are less square and richer, with round wheels and no panel through another.
**Applied solution:** two new solids, `ObstaclePart.Prism` and `Wheel`, draw round bars, wheels and sloped plates and block sight as they are drawn. Vehicles and guns redrawn (`WreckShapes.kt`), new kinds of them (tanks, lorry, tractor, machine gun, mortar, siege gun, pits, wagons, factory pieces) at Christian's wish, then the rest of the catalogue that read as boxes. `PieceShapeTest` checks every piece: nothing through a panel, no two colours on one face, at most 3,000 triangles. `PROTOCOL` 49. Differences from the plan: the amendments above.
**Left out:** the opening time of the table on a phone (phone test).
**Phone test:** APP-299.
