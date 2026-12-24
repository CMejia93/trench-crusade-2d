# SCENARIOS-18: sandbags at will, more corner ruins with real floors, lower barrels and emplacement (plan)

Written against d974ac02 (main, 2026-12-24, the planner). No code changed or run. Christian, 2026-12-24, on the map builder: "Sandbags can't be placed at will( add strips and corners)"; "The ruined corners, want more variations on walls  length  and height, also windows / doors between walls"; "The ruined corners with a 2nd floor have some sort of dirt starts [stairs] inside, it should have a floor that supports itself with the actuall walls instead"; barrels "way too hight"; "Sandbags emplacement is too high".

**Lane, model, size:** [THREAD] [Opus], 3-4.5 h, two parts, a commit each.
**Waits:** ⛓ SIM-48: it measures and fixes Cinder Shelf over hundreds of games, and P2 changes the corner ruin on that table. ⛓ APP-234: same lines of `TableMesh.kt`, and the windows need its squared walls.
**Collisions checked (d974ac02):** SIM-48: Cinder Shelf, locked. APP-234: `TableMesh.kt`, locked. APP-120: no shared file (it moves the renderer, not the mesh); its picture checks use Gallows Redoubt, which has neither corner ruin nor barrels, but land on another day all the same. APP-231: levels of the 2D map; the new floors are decks, so re-run `LevelLabelsTest`. APP-233: only the catalogs. BUILDER-19 and the others: none.

## Readings
- Barrels and the emplacement become **1" high** (today 2"), as every other sandbag piece. Rules effect: they still give Cover and never block sight, but are crossed as Open terrain instead of climbed (Rulebook p.30, linear terrain up to 1").
- A corner ruin's floor is a deck at 3" resting on the two walls, with room under it, reached by a ladder (p.30: floors that remain are Open terrain; the engine's decks, MOVE-17). No earth, no stairs.
- **Saved maps keep what they were saved with** (a map holds its pieces' cells; a saved match holds its board). An old piece can be changed to the new one with its size buttons.

## P1: sandbags, barrels
1. **Old shapes stay known.** In `PieceCatalog` the changed pieces keep their old shape under the old key "1", `offered = false` (as `barracks-solid`), and the new shape gets a new key: `barrels` "3x1in", `sandbag-emplacement` "4x3". `TerrainPieces.barrels` and `sandbagEmplacement` get `high: Int = 1`.
2. **Strips:** `sandbags` offers 1, 2, 3, 4, 6 and 8 (made 1..8 today, offered 3, 4, 6). The palette still puts down 3 first: `PieceEntry` gets an optional first key.
3. **Corners:** new entry `sandbag-corner`: an L of 1" sandbags with arms 2x2, 3x3, 4x4, 3x2 and 2x3 (`TerrainPieces.sandbagCorner(w, h)`), four turns. Name in both catalogs.
4. **Strips join.** Today a line is only joined within one piece (`featureAt(q) == f` in `Board.runOf` and `cornersJoined`, and `mate` in `TableMesh.prop`), so strips laid end to end would show a broken end at each seam. For `Look.SANDBAGS` of the same height, a neighbour in another piece counts too. A single cell follows its neighbours. These three are used for drawing only: check that before the change.
5. The random tables (`MapGenerator`) take the 1" barrels and emplacement. Their places do not change, but the validator's figures can: `MapGeneratorTest` and `generated-pieces.txt`. A preset that no longer passes gets the next seed that does; name it in the Outcome.

Commit: `SCENARIOS: SCENARIOS-18 P1 sandbag strips and corners, barrels and emplacement 1" high`.

## P2: corner ruins
1. **One maker:** `TerrainPieces.cornerRuin(row, col, floor)`: two wall plans as `Canvas.wallRun` reads them (a digit is the height, `.` a door, `r` rubble, `1` a window's sill), `row` along the north, `col` down the west from the second cell, and the size of the floor or none.
2. **The palette** (new keys are "WxH"; the old floor and long ruins stay known under "1", not offered; the old stubs stay offered):

| Entry | Size | row | col | Floor |
|---|---|---|---|---|
| `corner-ruin-floor` | 5x5 | `44311` | `4321` | 2x2 |
| | 6x6 (first) | `443.34` | `43112` | 2x2 |
| | 8x6 | `4443..43` | `44312` | 3x2 |
| | 6x8 | `443113` | `443..34` | 2x3 |
| `corner-ruin-long` | 7x5 | `4431123` | `3321` | 2x2 |
| | 10x4 | `4431143.34` | `431` | 2x2 |
| `corner-ruin-stubs` | 1 (today's) | | | none |
| | 4x4 | `42r1` | `321` | none |
| | 5x3 | `3.211` | `21` | none |
| `corner-ruin-tall`, new: "Corner ruin, high walls" | 6x6 | `441144` | `44..4` | none |
| | 8x6 | `44114..4` | `41144` | none |
| `corner-ruin-low`, new: "Corner ruin, low walls" | 5x5 | `221.2` | `2112` | none |
| | 7x4 | `2211.21` | `211` | none |

   Some rubble or crates inside as today, never in a doorway. The size text shows the height, as now.
3. **The floor:** deck cells at 3" from (1, 1), each touching a wall at least 3" high beside it or joined to one that does. `post` only on the cells that touch a wall; the ladder on the cell farthest from both walls. No ground raised under it.
4. **Drawing the floor (`TableMesh.deck`):** on a side where a masonry wall at least as high as the floor's underside stands, no post, and the boards go on to the wall's face (the wall is 0.6" thick in the middle of its cell, so today there is a 0.2" gap), with a beam under them let into the wall. This also mends the barracks and the gantry.
5. **Doors and windows read as such:** an opening of 1-2 cells (`.` or `1`) with walls at least 3" high on both sides gets a stone lintel, 0.3" thick, its underside at least 2.6" up. It is drawn only: sight and movement go on through the opening as today, so a shot from high up can pass where the lintel is drawn. Say so in a comment.
6. **The same dirt elsewhere:** `ruinedBuilding` (3x2 floor on stairs of earth) gets a deck and a ladder the same way, its old shape known under "1". The barracks keep their stairs, drawn as stone.
7. **The tables:** Cinder Shelf's corner ruin becomes `corner-ruin-floor` 6x6 and Shattered Abbey's Refectory the new ruined building, in the same places. The generator's three variants keep their outlines, with the deck floor. The new ruins are not used by the generator: its seeds would all change.
8. **Balance:** 400 games on Cinder Shelf, sides and first pick balanced, as SIM-48 step 6. A lean of 5% or more is a finding in 06, not a fix here.

Commit: `SCENARIOS: SCENARIOS-18 P2 corner ruins in more shapes, their floors on the walls`.

## Tests (failing first)
- `PieceCatalogTest`: its loops cover the new sizes; a map saved before (barrels, emplacement, floor ruin under "1") opens with its old cells, is recognised, and changes to the new shape by its size.
- Sandbags: a strip of 2 beside a strip of 3 is drawn as a strip of 5; a corner and two strips make a closed U without a broken end; `runsNorthSouth` of a lone cell between two others.
- p.30: barrels and the emplacement are crossed as Open, give Cover, do not block sight.
- Every ruin with a floor: a 25 mm, 32 mm and 50 mm base stands on it (`PlatformStandTest` on the real piece), goes up the ladder without a Climb, and one model stands under it; every floor cell is held as in P2 step 3; no cell of the piece has raised ground.
- A door is walked through, a window is seen and shot through and its sill crossed (p.20, p.30).
- `TableViewTest` / `DeckViewTest`: no post against a wall; the boards reach the wall's face.
- `python tools/quicktest.py --run` once per part, the slow classes for maps (`PlayerMapGameTest` and the ones `docs/testing.md` lists), app compile, CI. Seeded games on the changed tables move: re-seed and say which.
- **Pictures:** every new piece in 3D and 2D, and Cinder Shelf and Shattered Abbey whole, attached to the report. Go on without waiting.

**Phone test:** add to APP-199's in 07: "lay sandbags in a line and round a corner from strips and corner pieces; they look like one line".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| cloud thread (Opus) | 2026-12-24T14:15:00-05:00 | 2026-12-24T14:59:43-05:00 | 44m | f59ae51a, f69a88d6 | done |

Started 2026-12-24 14:15 · Resolved 2026-12-24 2:59 PM · Elapsed 44m · Active 44m (Lima)

## Outcome (2026-12-24)
- **Intent:** Christian: sandbags "can't be placed at will( add strips and corners)"; ruined corners with "more variations on walls length and height, also windows / doors between walls" and a floor "that supports itself with the actuall walls"; barrels and the emplacement too high.
- **Applied solution, P1 (f59ae51a):** strips of 1, 2, 3, 4, 6 and 8 (3 first) and `sandbag-corner` in five sizes; sandbags of one height join across pieces, in the drawing only (`Board.lineGoesOn`, `TableMesh.mate`). Barrels and the emplacement are 1" high; the 2" shapes stay known under "1", not offered.
- **Applied solution, P2 (f69a88d6):** `TerrainPieces.cornerRuin(row, col, floor)` makes the corner ruins of the plan's table, with the new high and low walls. Floors are decks at 3" held by the walls (`Canvas.floorOnWalls`), with a ladder and room under them; `TableMesh.deck` lets the beams into the wall, and 1-2 cell doors and windows between walls of 3" or more get a stone lintel, drawn only. The ruined building has the same floor. Cinder Shelf and Shattered Abbey use the new ruins; the barracks' stairs are drawn as stone.
- **Differs from the plan:** a floor cell that rests on a wall has no post at all (the plan kept those on its open sides); the old 2x2-floor sizes "6x6-table" and "7x5-table" stay known, not offered, for the generator's three variants. No generated preset needed a new seed.
- **Stale plan check:** small drift only.
- **Balance** (Cinder Shelf, Scenarios I and Elimination, sides and first pick balanced): the plan's 400 games (seed 201) read 185 left, 207 right, 8 draws, right +5.5%. 800 more (seed 202) read +3.2%. All 1200: 559, 607, 34, right +4.0% (chance 2.8%); Scenario I +1.2%, Elimination +6.8% (chance 4.0% each). Finding SIM-59.
- **Tests:** `BuilderPiecesTest` (new), `DeckViewTest` (floor on its walls, lintels), `RimTest` and `NewTablesTest` (the new decks; two new crossings). New seeds in `BloodFrenzyPromptTest` and `SkirmisherPromptTest`: their old games no longer reached the moment they check. The whole quick suite (320 classes, 2,429 tests; those two re-run after their new seeds) instead of `quicktest.py`, the slow parts of `PlayerMapGameTest`, `MapPickerTest`, `BloodFrenzyPromptTest` and `SkirmisherPromptTest`, and the app's map drawing tests; CI green (f69a88d6). Pictures went to Christian.
- **Left out:** the way down a ladder of the two new crossings is not checked there, since the shortest route is a jump down; `LadderClimbTest` covers ladders down.
- **Phone test:** APP-199, step 8.
