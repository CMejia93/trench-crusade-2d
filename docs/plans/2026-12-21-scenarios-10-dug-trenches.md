# SCENARIOS-10: trenches in the combat strip dug below the table (plan)

Written against 8d86c36 (main, 2026-12-21; the planner in the secondary account's project, cloud thread). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 3-4.5 h Active in three parts, no gate. It is an engine change (ground below 0") through the pieces, the validator, the generator and both views. Compare SCENARIOS-5 (zone trenches, 2 h 33 min Active) and MOVE-16 (raised-ground sides, 14 min): the rules carry over unchanged, so most of the work is making every height reader and the 3D table accept ground below 0".

## Christian's choices (2026-12-21)
- SCENARIOS-7 P1 gate, 6:30-6:35 AM: "trenches should go underground in order to cover models from enemy fire", in the rules too (decision card, 6:33 AM). Only the trenches in the combat strip (the 24" between the zones); the zone trenches stay as `zoneTrench` builds them today (Rulebook p.31: a table-level corridor between raised banks).
- **Depth and floor** (decision card in this planning thread, recommended option; a different pick is corrected here in place before the first session): **3" deep, flat floor, no fire step.** Inside, a model is hidden and sees out only to the lip; it steps up to the lip (Open, p.19) to shoot. A fire step can be its own item later.

## The rules (no new reading needed; the thread checks the pages once)
- p.31, Trenches: the book builds a trench as a 2"-4" corridor between pieces of raised ground 2"-4" high whose flat tops are "the ground level of the battlefield". A dug corridor 3" below a table at 0" is the same shape with the banks as wide as the table, so every rule that applies today keeps applying.
- p.19: "Trench Walls up to 3" high" are Open terrain: stepping in and out of a 3" dug trench is an ordinary move, no Climb and no Falling (`trenchWall`, `falls` already work on the height difference).
- p.21, Elevated Position: +1 DICE when the shooter's base is 3" or more above the target's: a shooter at the lip over a model on the floor gets it, as a shooter on a bank does today.
- p.19, Cover: a model on the floor that a shooter can partly see (from the lip) is in Cover from the trench wall.

## Today (8d86c36)
- `Board` (`sim/Board.kt`) keeps `ground` as an `IntArray` with no lower limit, but nothing below 0" was ever built: `Maps.board` paints `ht[i] = c.h`, `Canvas.put` takes any `ht`.
- Strip trenches: `TerrainPieces.trenchCorridor` (~473, a 0" corridor between two 3" banks, `FeatureKind.TRENCH_CORRIDOR`, `sectionRow`) used by `MapGenerator` (~165-168, `profile.trenchCorridors`); `trenchSection` and `trenchBend` (~357-368, flat TRENCH cells at 0", no walls) used only by old hand-built tables that SCENARIOS-7 P3 deletes. The SCENARIOS-7 probe's `trenchV` and `junction` (not committed) are built the same raised way. Zone trenches: `zoneTrench` (~490) and `Maps.board` (~573), unchanged by this item.
- Movement: `GameMovement.kt` `trenchWall` (~120), `raisedSide`, `openStep`, `climbs`, `falls` (~149), all on height differences through `standHeight` (MOVE-6 `ClearanceMap`, `Geometry.kt` ~252).
- Sight: `Sight.top`, `blocker`, `view`, `cover`, `rises` (~89-193) cast through the height field; no floor at 0".
- Validator: `MapValidator.kt` `trench-present` (~129: wants trench cells with ground ≥ 1" beside them), `trench-width` (~405: a corridor needs a bank ≥ 1" on both sides), `second-level` (~117, ~383), the height bands (~237), elevation counts (~321-324), zone checks on `heightAt == 0` (~99, ~164, ~245).
- Text and files: `Render.kt` ~35 (a digit for ground ≥ 1"; TRENCH cells print `=`), `MapIo.kt` (~43-49, heights relative to `min` ground of a stacked piece), `play/net/Protocol.kt` ~250 (`BoardDto` ground list).
- 3D: `TableMesh.kt` `BASE = -1.5` (the slab's bottom; an off-table neighbour's `topOf`), `build` (~300: tops, planks on TRENCH cells, sides facing lower neighbours, side colour by `g > 0`). App: `HdBoard.kt` (~445 `stand`, ~783-842 heights and a grey shade `44 + 18 * height`), `TableRenderer.kt` (~410-420 embers, ~1245 the battery spot), `Setup.kt` ~599 (map preview colours by ground), `TableCamera` framing.

## Parts
- **P1, the engine, the pieces and the validator (about 1.5-2 h).**
  1. Failing tests first (`DugTrenchTest`, new; cases in `MapsTest` for the validator and `MapIo`, `SightTest`, `ProtocolRoundTripTest`): a dug trench cell has ground -3; a model steps in and out with no Climb or Falling roll and pays no extra movement; a 60 mm base walks a 2" dug corridor as it walks today's (MOVE-6 opening rule); a model on the floor is not seen from a shooter at 0" 2" to 12" away nor from a 6" tower 9" away, and is seen (partly, in Cover) from the lip; a shooter at the lip gets Elevated Position on it; a `MapLayout` with a dug trench round-trips through `MapIo` and `Protocol` with its negative ground; `Render` prints the floor as `=`.
  2. `TerrainPieces`: `dugTrench(len, corridor = 2..4, depth = 3)` running east-west (`sectionRow`), `dugTrenchV` running north-south, and `dugBend`, all `FeatureKind.TRENCH_CORRIDOR`, corridor cells TRENCH at ground -depth, no banks, the ends stepped 1" and 2" up to the table like `trenchCorridor`'s so a model walks out of the end. `Piece` gets `sectionCol` (the column that counts as the section for Trench Raider, Rulebook p.93), read by `Maps.board` next to `sectionRow`; SCENARIOS-7 P2 needs it for its north-south trenches. `trenchCorridor` stays (the book's raised form, for tests and zones); `trenchSection` and `trenchBend` stay as they are until SCENARIOS-7 P3 removes the old tables.
  3. Every reader that assumes ground ≥ 0": go through `tools/grep.sh -n "heightAt\|groundAt\|standHeight\|coerceAtLeast(0)" -- engine/src/main` and fix any floor at 0" (none known; `ClearanceMap` and `Sight` are the ones to check by test).
  4. `MapValidator`: `trench-present` and `trench-width` accept a corridor whose floor is 1" or more below the cells beside it (a dug trench) as well as one between banks; new hard check `trench-dug`: every `TRENCH_CORRIDOR` cell outside the zones has ground below 0" (the strip's trenches are dug; `Maps.isZoneTrench` features are left out). The height bands and `second-level` count only ground above 0" as raised; the report adds a "below the table" count. Zone checks (`heightAt == 0`) stay, since zones keep table-level ground.
- **P2, the generator and the tables (about 30-45 min).**
  1. `MapGenerator` places `dugTrench` (or `dugTrenchV`) where it placed `trenchCorridor` (`profile.trenchCorridors`). Regenerate the golden table only if its profile has trenches. `MapGeneratorTest` passes on its seeds; a profile with trenches yields a valid table on most seeds as before (SCENARIOS-8 still stands for the 24" strip).
  2. No hand-built table today has a strip trench of the raised kind (`trenchCorridor` is only in the generator), so `Maps.kt` needs no change. Seeded tests that move with the generator are re-seeded with a probe loop (reason in the Outcome).
- **P3, the views and the close (about 1-1.5 h).**
  1. 3D (`TableMeshes.build`): the slab's bottom goes below the lowest ground (`BASE` becomes the lower of -1.5 and the lowest ground minus 1.5), so a trench reaching the table edge shows its cut, not a hole; the sides of the lip cells facing a dug floor are drawn as revetment (timber planks over earth), not as cliff; the duckboards lie at the floor's height. Failing test first in `TableViewTest`: a dug trench's floor quads sit at -3 and its walls reach from 0 to -3; no face falls below the slab. Sprites, shadows, aim lines, embers and APP-50's see-through cut already use the standing height: check a model on the floor is drawn on it and cut-through works with the camera at the lip.
  2. 2D (`HdBoard.kt`): the grey shade of a cell below 0" reads darker than the table (the `coerceIn(24, 150)` floor already holds); the map preview in `Setup.kt` colours a dug floor as trench. Taps on a model in a trench pick it (`TappedModelTest` case).
  3. A contact sheet of a dug trench (top-down and 3D, with a figure on the floor, at the lip and 9" away) made with the SCENARIOS-6 renderer (`/mnt/project-files/scenarios-6/tools/`) goes to `build/scenarios-10/` (or `/mnt/project-files/scenarios-10/` in a cloud thread) for Christian to see with the SCENARIOS-7 P2 sheets; it is not a gate.
  4. `docs/map-audit-v1.1.md`: the dug strip trench and its rules with their pages. 07: none (the SCENARIOS-7 smoke line covers the tables).

## Tests to run
`python tools/quicktest.py --run` after each part; the slow movement and sight classes (`docs/testing.md`) after P1; `MapGeneratorTest` and the map classes (`MapsTest`, `ScenarioTest`, `PlacementScanTest`) after P2; the app compile and `:app:testDebugUnitTest` after P3 (watcher `app` request, then CI, from a cloud thread).

## Order and locks
- Blocks SCENARIOS-7 P2: its Trench Lines tables (Forward Saps, Crossing Saps) and their `trenchV` and `junction` pieces are built on these pieces and checks (03: SCENARIOS-7 "⛓ waits for SCENARIOS-10").
- Ordered before APP-171 (both change `TableMeshes.build`'s sides) and MOVE-17 (decks over dug trenches); their plans are amended for it, no lock.
- The network match (APP-106 on) sends `BoardDto` ground as plain integers: P1's round-trip test covers negative ground.

Commits: `SCENARIOS: SCENARIOS-10 P1 dug trenches below the table (Rulebook p.19, p.21, p.31)`, `SCENARIOS: SCENARIOS-10 P2 the generator digs its trenches`, `APP: SCENARIOS-10 P3 dug trenches in 3D and 2D`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
