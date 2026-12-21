# MOVE-17: catwalks, bridges and upper floors with room underneath: two levels per cell (plan)

Written against 01b1a74 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 12-20 h Active in seven parts, a gate after P1, several sessions. It is an engine change across the Board, movement, sight, cover, attacks, the AI and both views. Compare MOVE-14 (free tabletop movement: 2 h 34 min Active) and SIM-25 (1 h 12 min over four parts). This item touches more of the code than either: `heightAt` and `groundAt` alone are read 103 times in 30 files.

## Christian's choices (2026-12-20, this planning conversation)
- "Real platforms to fight on." Asked what kind: **catwalks with room underneath**, after being told it needs two levels in one cell and is several days of work.
- **Order:** "Ship solid first, catwalks after." SCENARIOS-7 (backlog) lands the new tables with solid platforms. This item comes after it, and its P7 adds catwalks and bridges to those tables.
- **Levels:** two per spot: the ground (or a solid platform) plus one deck over it. A third level (a roof over an upper floor) is out of scope.
- **The barracks** (SCENARIOS-6, backlog) is ruined, with an upper floor over part of it. Here that floor becomes a deck with room underneath.

## The rules (P1 reads them again: `tools/book.py rulebook 15-20`, `29-31`, and the Elevated Position and Diving Charge pages)
- p.15: a model may not be set up or moved with its base overlapping Impassable terrain or another base. p.19-20: Climbing, Jumping Over Gaps, Jumping Down, Falling (3" or more). p.20: Moving Through Openings.
- p.30: a ruined building's stairs and floors are Open; its walls block sight, but openings may give sight. p.31: intact buildings need floor plans. The book has no catwalk rule, so a deck is treated as a floor of a ruined building, or as raised ground with a sheer side (P1 writes which, with the page).
- Elevated Position and Diving Charge: they apply from a deck the same as from any height (P1 finds the pages).

## Today (01b1a74)
- `Board` (`sim/Board.kt`) is a height field: one `ground`, one obstacle height (`obst`), one `Look` and one `Terrain` per 1" cell. `MapIo` (schema 2) stores the same. A placed piece adds its height to the ground under it (`Placement.onTopOf`).
- A model is a point `ModelState.at: Pt` with a cell `pos` (`GameState.kt` ~29). Its height is read from the board where it stands. Movement searches cells (`GameState.dijkstra`, `GameMovement.kt` ~201; `climbOversFrom` ~286; `jumpsFrom` ~321; falls ~1043). Sight casts through the height field (`Sight.blocker` ~86, `view` ~127, `cover` ~153).
- 3D: one mesh from the height field (`TableMeshes.build`); APP-50 cuts terrain that hides a model. 2D: one tile per cell (`app/.../Board.kt` `drawTile`, `renderTerrain`).
- A network match (APP-106 to APP-109) and the web port (BUILD-22, APP-117) send or replay the game state. Whichever lands first, the other carries the new level field (see "Order").

## Parts
- **P1, the design (about 1.5-2 h), then a gate.**
  1. A design note (an amendment to this plan). It covers: the data (a `Deck` layer on `Board`: per cell an optional deck height, thickness and `Look`, with supports where it rests; `MapIo` schema 3 with migration); a model's level (on the ground, or on the deck of its cell), stored on `ModelState` and set by every move, placement and push; what a deck blocks (sight between the levels through it, but not past its edges; cover for a model under it at its edge); what may stand under a deck (the room needed under it, about 2.5" for a 32 mm model; a big base that does not fit cannot go under); how a model gets up (stairs and ladders ending on the deck, climbing a support, or a jump down from it); falls from an edge; Blast and template attacks hitting both levels or one; and every place that reads a height (list them by `tools/grep.sh -n "heightAt\|groundAt\|obstacleAt\|standableAt"`).
  2. How each view shows two levels. 2D: the deck drawn over the ground in part see-through, with models under it marked; a tap picks the level that is showing, and a toggle shows the other. 3D: deck slabs on posts, cut open by APP-50's see-through when they hide a model.
  3. **Gate:** Christian approves the note (the sight and cover rulings, the room under a deck, and the 2D look).
- **P2, the data and the pieces (about 1.5-2 h).** Failing tests first (`BoardTest`, `MapIoTest`): a deck cell has two standing heights; schema 2 files load unchanged; a model's level survives save, load and undo. Add `Board` decks, `MapIo` schema 3, and `ModelState.level`. New `TerrainPieces`: a catwalk (1"-2" wide, 3"-4" up, on posts), a bridge between two platforms, a gantry along a wall, and the barracks' upper floor as a deck. Every height reader takes the model's level instead of the cell's height. Mechanical where it can be; each change is checked by the existing tests.
- **P3, movement (about 3-4 h).** Failing tests first (`ReachFieldTest`, the climb, jump and fall tests): walking under a deck and over it; stairs and ladders between the levels; climbing a support; jumping down from a deck (p.20) and falling off one; bases too big to go under; charges and retreats on and under decks; mines and Dangerous ground under a deck. The search works on (cell, level) nodes. Keep its speed: check `HumanMoveStressTest` and the slow movement classes against today's times.
- **P4, sight, cover and attacks (about 2-3 h).** Failing tests first (`SightTest`, the cover and blast tests): two models on the two levels of one spot do not see each other through the deck; a model under a deck is seen from beside it; cover at a deck's edge; Elevated Position and Diving Charge from a deck; blasts by P1's ruling. `Sight`'s caches key on the level too.
- **P5, the AI and deployment (about 1.5-2 h).** The AI scores the levels (shooters on decks with sight, others under for cover) and never strands a model. Deployment may place a model on a deck inside its zone. Run the slow whole-game classes on a test table with decks; games finish and nothing loops.
- **P6, the views (about 2-3 h).** 3D: deck slabs, posts, rails and stairs in `TableMeshes`, textured as APP-171 does if it has landed, and APP-50's cut for a model under a deck. Sprites stand at their level (`TableSprites`, `FxPose`, the camera). 2D: P1's drawing, the level toggle, and taps that pick a level (`TargetPickTest`, `TappedModelTest`). Move previews, range rings and aim lines start at the model's level.
- **P7, decks on the tables and the close (about 1-1.5 h).** Add catwalks and bridges to SCENARIOS-7's tables where its P1 left room, and to the generator's pools. Turn the barracks' upper floor into a deck. `MapValidator` checks reach on both levels. In `docs/map-audit-v1.1.md`, add the deck rules with their pages. In 07, replace the smoke line for platforms ("walk under a catwalk, climb onto it, shoot from it"). Add a B test only for tapping a model under a deck, if P6 shows it is hard on a phone.

## Tests to run
`python tools/quicktest.py --run` after each part. The slow movement, sight and whole-game classes in P3-P5 (`docs/testing.md`). The app compile and `:app:testDebugUnitTest` in P6.

## Order and locks
- ⛓ waits for MOVE-6: it changes where a big base may stand on a level, and P3's search is built on that rule.
- ⛓ P7 waits for SCENARIOS-7: it adds decks to that item's tables. P1-P6 may start before it, on test boards.
- After SCENARIOS-6, which makes walls climbable in the same movement code. Ordered, not locked: the climb-over is reused here.
- APP-106 (wire protocol) and BUILD-22 / APP-117 (the engine on the web) send or replay the state. Whichever of them lands after this item must carry `ModelState.level`. If APP-106 lands first, P2 adds the field to its protocol and its tests.

Commits: `MOVE: MOVE-17 P2 decks on the board and a level for each model`, `MOVE: MOVE-17 P3 moving on and under decks (Rulebook p.19-20)`, `MOVE: MOVE-17 P4 sight and cover through decks`, `MOVE: MOVE-17 P5 the AI on two levels`, `APP: MOVE-17 P6 decks in 3D and 2D`, `SCENARIOS: MOVE-17 P7 catwalks and bridges on the tables`.

## Amendment (2026-12-21, SCENARIOS-10)
SCENARIOS-10 (backlog, runs first) brings ground below 0": the strip's trenches are dug 3" below the table. P1's design note also covers a deck over ground below 0" (a bridge or duckboard crossing at table level over a dug trench: the room under it is measured from the trench floor, 3", enough for a 32 mm model). P2's list of height readers includes the ones SCENARIOS-10 checked. P7 may add trench crossings to the Trench Lines tables (Forward Saps, Crossing Saps) where SCENARIOS-7 leaves room. Size and tag unchanged.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
