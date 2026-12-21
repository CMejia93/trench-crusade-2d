# SCENARIOS-6: statues, a ruined barracks, real masonry walls, and more sandbags and debris (plan)

Written against 01b1a74 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 3-5 h Active in three parts, a gate after P2. It has new pieces, a climbing rule for walls (the AI paths change), 3D meshes and 2D art. Compare SCENARIOS-3 (six pieces, thin slabs: 21 min) and MOVE-13 (climb-over: 33 min). The climbing rule and the AI check make this one bigger.

## Christian's choices (2026-12-20, this planning conversation)
- "More terrain variety: sandbags, debris, statues, barracks, real walls."
- **Real walls:** "Both". Walls look like real masonry (thick, brick or stone, with buttresses and windows), and they are climbed by the book: Rulebook p.30, "A ruined building's walls can be climbed using the rules for climbing a sheer surface", and linear terrain "must be climbed ... if it is more than 1" high".
- **Barracks:** ruined, with an upper floor over part of it, reached by stairs. The book recommends ruined buildings (p.31). Until MOVE-17 (backlog) gives cells two levels, the upper floor is solid ground with nothing under it. MOVE-17 P7 turns it into a deck with room underneath.
- **Objective protection** (used by SCENARIOS-7): mixed, a different kind per objective: sandbag rings with gaps, a raised redoubt with a parapet, and inside a ruined building. This item builds the pieces.

## The rules (read again in P1 with `tools/book.py rulebook 19-20` and `29-31`)
- p.30 Landmarks: "a single piece of Impassable terrain, such as a statue, shrine or altar". Only FLYING models cross it.
- p.30 Linear terrain: crossed as Open up to 1" high, climbed if higher. Ruined buildings: their walls are climbed as sheer surfaces, stairs and floors are Open, rubble is Difficult. Openings may give Line of Sight and may be moved through (p.20, Moving Through Openings).
- p.19 Climbing; p.20 Jumping Down and Falling. `climbOversFrom` (`GameMovement.kt` ~286, MOVE-13) already climbs a thin piece and drops down beyond it in one go.
- p.77 Blocking Terrain: no piece may stop a model from leaving its zone or reaching a Marker (the validator checks this).

## Today (01b1a74)
- `Terrain.WALL` cells are impassable and never climbed (`Board.passable` ~165). Every building, corner ruin, tower and landmark is made of them (`TerrainPieces.ruinedBuilding` ~118, `cornerRuin`, `tower`, `objectiveRuin` ~389, `landmark` ~365). The 3D view draws them 2.5"-4.5" high (`TableMeshes.column` ~50).
- Line pieces are obstacles: `COVER` up to `MAX_COVER_HEIGHT` 2" and `BLOCKER` up to `MAX_BLOCKER_HEIGHT` 3" (`Board.kt` ~31). Their `Look` decides the drawing and whether a model may stand on them (`Board.kt` ~25). Sandbags and debris exist (`sandbags`, `sandbagsV`, `debris` ~215-230), and there is one shape of each.
- 2D art per look: `app/.../Board.kt` `drawTile` (~212), tested by `TileDrawTest`. 3D: `TableMeshes.prop` (~285), tested by `TableViewTest`. Piece names in Spanish: `engine/src/main/resources/i18n/names.es.json` and `docs/i18n-names-es.md`.

## Parts
- **P1, climbable walls (about 1-1.5 h).**
  1. Failing tests first (`ClimbTest` or the MOVE-13 tests, `ReachFieldTest`, `SightTest`): a 3"-4" masonry wall is climbed over in one move with one Risky roll, costing its height (p.19, p.30). A ruined building's wall is climbed the same way. A landmark is still Impassable, except to FLYING models. The wall still blocks sight and still gives cover to a model in base contact behind it.
  2. Make the walls of ruined buildings, corner ruins and towers (pieces of kind `RUINED_BUILDING`, `RUINED_CORNER` and `TOWER`) obstacles that `climbOversFrom` can cross. The likely way: a new `Look.MASONRY` (not standable), on `BLOCKER` cells with their real height. `MAX_BLOCKER_HEIGHT` goes to the tallest wall that is climbed (4"; a tower's 7" stays as tall as today, so write down whether a 7" climb-over is allowed or the tower keeps `WALL`). `Terrain.WALL` stays for landmarks, lava edges and anything the book calls Impassable. Two cells thick at most, as MOVE-13 allows.
  3. The AI paths over the climbable walls. Run the slow whole-game classes that play on built-up tables (`docs/testing.md`). Results may shift; report the spread before and after in the Outcome. Fix anything that never ends a game.
- **P2, the new pieces (about 1.5-2 h), then a gate.**
  1. In `TerrainPieces`, each with its `Look`, kind and an `about` text:
     - **Masonry walls:** straight (4"-8" long, 3"-4" high), with a buttress, with a window (a sill section 1" high that sight crosses), with a firing step (a standable 2" step behind a 3" wall, so a model behind it can see and shoot over), and a rampart (a wall two cells thick with a standable top at 3", reached by stairs at one end).
     - **Ruined barracks:** about 10" x 6", masonry walls with two doors, windows and a breach, rubble inside, bunks or crates as cover, and an upper floor over one end at 3" reached by stairs (solid for now, see MOVE-17).
     - **Statues:** a landmark on a plinth (2" x 2", Impassable, sight-blocking). Vary the plinth sizes and the figure on top (a saint, a broken angel, a horseman). The 3D view draws each as a plinth with a silhouette on it.
     - **Sandbags:** a curved run, a U-shaped emplacement, a ring with 2-3 gaps around a point (the objective ring), and a low sandbag bank on raised ground (the redoubt's parapet).
     - **Debris:** rubble heaps of three shapes (Difficult, standable), fallen beams (cover, not standable), a wrecked cart (cover).
     - **Redoubt:** raised ground 3" high, 6"-8" across, a 1" parapet of sandbag cover round its rim, with gaps where two ramps or ladders come up (MOVE-5 ladders). The objective marker goes in the middle.
  2. 2D art for each new look in `drawTile`, turned along its line like the others. 3D shapes in `TableMeshes.prop` and `column`: masonry has a thickness, courses of brick, a broken top and buttresses; a statue has its silhouette. Keep vertex colours (APP-171, backlog, adds textures later).
  3. Spanish names in `names.es.json` and `docs/i18n-names-es.md`, marked for Christian to review.
  4. **Gate:** a contact sheet, with a 2D tile view and a 3D render of each new piece, goes to Christian (`build/scenarios-6/`, or `/mnt/project-files/scenarios-6/` in a cloud thread). He approves the shapes and heights before P3 puts them on tables.
- **P3, the generator pools and the close (about 30-45 min).**
  1. The generator's major and cover pools (`MapGenerator.majorPiece` ~172, `coverPiece` ~210) draw the new pieces. The old tables stay as they are (SCENARIOS-7, backlog, removes them). `MapGeneratorTest` and `PlacementScanTest` pass. The golden default table is regenerated and the reason given.
  2. `docs/map-audit-v1.1.md`: walls are now climbed (p.30), and the new pieces. 07: replace one line of the smoke check ("climb a wall and look at the barracks and a statue in 3D").

## Tests to run
`python tools/quicktest.py --run` after each part. The slow classes for movement and whole games after P1 (`docs/testing.md`). The app compile and `:app:testDebugUnitTest` in P2.

## Order and locks
- After MOVE-6 (started: a 60 mm base standing on a level). Both change where bases may stand. They are ordered, not locked: P1 only touches climbing over walls.
- SCENARIOS-7 (backlog) and APP-171 (backlog) wait for this item.
- SIM-24 and BUILDER-22 replay games on today's tables and sit above this item in 03, so they run first.

Commits: `SCENARIOS: SCENARIOS-6 P1 walls of ruined buildings climbed (Rulebook p.19, p.30)`, `SCENARIOS: SCENARIOS-6 P2 masonry walls, ruined barracks, statues, sandbags, debris and the redoubt`, `SCENARIOS: SCENARIOS-6 P3 new pieces in the generator`.

## Amendment (2026-12-21, code thread, P1-P2)
- **Tower:** keeps `Terrain.WALL` (Impassable): its walls stand 7" round a 12" stair, taller than `MAX_BLOCKER_HEIGHT`; no 7" climb-over.
- **Kinds:** `ruinedBuilding` and `cornerRuin` now carry their kind (`RUINED_BUILDING`, `RUINED_CORNER`). Before, a name with no keyword ("Command post", "Cloister", "Weigh house") made a ruined building a `CRATER_FIELD`, and "Farmhouse" (a corner ruin) a `RUINED_BUILDING`.
- **Wall heights:** outer walls 4", the ruined building's inner wall and the corner ruin's loose ends 3".
- **Golden default table regenerated in P1, not P3:** its hall walls print as `B`, and the generator's validation, which now sees climbable walls, keeps one 3" wall fragment in another place.
- **AI check (P1 step 3):** 144 AI games on eight built-up tables (trench line, highlands, village, chapel crossroads, redoubt, cathedral, quarry, farmstead; three warband pairs, 6 games each). Before: side A won 67, 6 draws, 4.90 turns on average, no stuck game. After: 76 wins, 7 draws, 4.94 turns, none stuck; the AI's climbs rose from 249 log lines to 356. Within the noise of 144 games; nothing to fix.
- **SCENARIOS-8 (finding):** the big pieces are sized for the 24" strip: the barracks 10" x 6", the redoubt 7" x 7", every new piece 12" across at most.
- **P2 shapes:** the rampart and the firing step are raised ground (a standable 3" walk, a 2" step) with kind `SIGHT_BLOCKER`, so their faces are climbs, not raised ground's Open 3" sides. Rubble is 1" debris (stood on, Cover) in a ring of Difficult scree: a cell cannot be Difficult and carry an obstacle. Statues are drawn with their figure in 3D only; the 2D map shows them as Impassable like every landmark. New looks: `BUNKS`, `BEAMS`, `CART` (not standable).
- **Gate:** the contact sheet (a 2D view drawn by a script after the app's tile art, and a render of each piece's 3D mesh) is in the project's files, `scenarios-6/contact-sheet-1.png` to `-3.png`.

## Amendment (2026-12-21, gate feedback on P2)
Christian's feedback on the contact sheet: more corner variants, more windows and gaps to shoot from, broken wall tops, less clean pieces, battlefield clutter. Done in 88586828:
- **Masonry runs** (`Canvas.wallRun`): each cell's height is 1"-4", a 1" cell is a window (a sill fired over, seen over at the 1.5" eye line), `r` a rubble breach (Difficult), `.` a doorway. Ruined building, barracks, corner ruins and the redoubt's tops are broken; plain masonry walls get ragged tops and a 1" gap from 6" long.
- **Corner ruin variants:** `cornerRuin(name, variant)`, 0 the old one, 1 a 7" x 5" ruin with crates and ammunition, 2 one with a doorway, a breach and fallen beams.
- **Clutter and wrecks:** supply dump, ammunition boxes, spent shells (Cover, 1"-2"), wrecked tank (3", blocks sight, climbed), burnt-out transport (2", blocks sight, climbed), wrecked field gun (Cover). New looks `AMMO`, `SHELLS`, `TANK`, `TRUCK`, `GUN`; the vehicles are drawn as one model per piece in 3D.
- **Weathering:** 3D props and masonry carry a grime tint and soot patches; broken masonry drops stones at its foot.
- `SplitDashSessionTest` re-seeded (seed 1): the new walls changed seed 4's first Risky roll.
- **Gate:** the new contact sheet (30 pieces) is `scenarios-6/contact-sheet-1.png` to `-4.png` in the project's files.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (secondary account, cloud thread) | 2026-12-21T01:28-05:00 | 2026-12-21T03:25-05:00 | 1h 57m (about 20 min of it lost to a stalled turn) | fc0ad73e, dfc933b4 | P1 and P2 done; stopped at the gate; stale check: small drift (KMP platform imports, SCENARIOS-5 zones) |
| 1 (continued) | 2026-12-21T03:38-05:00 | 2026-12-21T04:10-05:00 | 32m | 8e8ee8c0 | fix: CI #471 (the web target has no `Math`: the rubble heap uses `kotlin.math.abs`); CI #472 green |
| 1 (continued) | 2026-12-21T04:56-05:00 | 2026-12-21T05:30-05:00 | 34m | 88586828 | gate feedback: broken tops, windows, corner variants, clutter and wrecks; back at the gate |
| 1 (continued) | 2026-12-21T05:31-05:00 | 2026-12-21T05:50-05:00 | 19m | 095623ac | gate approved by Christian ("Ok", 5:31 AM); P3 done, closed out |

## Outcome (2026-12-21)
**Intent:** more terrain variety (sandbags, debris, statues, barracks, real walls), with the walls of ruined buildings climbed as the book says (Rulebook p.19, p.30).

**Applied solution:**
- P1 (fc0ad73e): the walls of ruined buildings, corner ruins and the objective halls are masonry obstacles (`BLOCKER`, `Look.MASONRY`, `MAX_BLOCKER_HEIGHT` 4) climbed over by MOVE-13's climb-over with one Risky roll; towers and landmarks stay `WALL`. AI check: 144 games, no stuck game (amendment).
- P2 (dfc933b4, wasm fix 8e8ee8c0): masonry walls (plain, buttressed, window, firing step), the rampart, the ruined barracks, three statues, sandbags (curve, emplacement, ring, bank), rubble heaps, fallen beams, a wrecked cart and the redoubt, with 2D art, 3D meshes and Spanish names.
- Gate feedback (88586828): broken wall tops, windows and breaches, two more corner ruins, weathering, and clutter and wrecks (supply dump, ammunition boxes, spent shells, tank, transport, field gun). Christian approved the second contact sheet.
- P3 (095623ac): the generator's major and cover pools draw the new pieces; golden default table regenerated (the pools changed).
- Checks: engine quick suite 1,984 passed, 0 failed; the Wasm build; app compile on the PC (watcher); CI green on each code push.
- Differs from the plan: rampart and firing step are raised ground of kind `SIGHT_BLOCKER`; rubble is 1" debris in Difficult scree; `SplitDashSessionTest` re-seeded twice by the wall changes (seed 1 now); the slow whole-game classes were not re-run after P2-P3 (the quick suite and the P1 AI check cover them).

**Left out:** objective protection on real tables (SCENARIOS-7); textures (APP-171); the barracks' upper floor as a deck with room under it (MOVE-17 P7); Spanish names of the 25 new pieces still to be reviewed (`docs/i18n-names-es.md`).

**Phone test:** smoke check step 5 (07, Move: climb a broken masonry wall, look at the ruins and wrecks in 3D).

