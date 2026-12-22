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

## Amendment (2026-12-21, code, P1: the design note)
Status: **at the gate, waiting for Christian's approval.** No code before it. Read again: Rulebook p.15, p.18-22, p.24, p.29-32. Sketch for the gate: `build/move-17/deck-sketch.png` (not tracked).

### Rulings
The book has no catwalk rule; p.29 recommends "levels linked by ramshackle walkways and bridges" and 3" between levels. A deck is treated as a floor of a ruined building: Open terrain (p.30).

| # | Subject | Ruling | Source |
|---|---|---|---|
| 1 | Room under a deck | A deck is 1/4" thick. A model may stand or pass under it when its body height (`Geometry.bodyHeight`) is at most the deck's height minus 1/4" minus the ground under it. At 3" (2.75", 69.8 mm) all fit except Brazen Bull (70 mm), Praetor (72), Amalgam (78), Anchorite Shrine (80), Desecrated Saint (82); at 4" all fit. Replaces the plan's flat 2.5". Same sum over a dug trench (floor -3", deck at 0": 2.75") | choice; heights from `models.json` |
| 2 | Sight | The deck is a solid slab: a sight line that crosses it is blocked, one that passes over, under or past its edge is not. Posts block nothing | p.15 |
| 3 | Cover under a deck | A model with more than half its base under a deck is in Cover from an attacker whose view of it the deck partly blocks, if the deck is at least as wide as its base across the line of fire. Reads "on or in contact with a terrain piece" as including "in" it | p.19; choice |
| 4 | Cover on a deck | The deck itself gives none to a model standing on it (as a platform's edge today). A rail or sandbags on it give Cover as on the ground | p.19 |
| 5 | Getting up | Stairs and ladders: Open. A post, or a wall the deck rests on: a Climb (Risky Success Roll, movement for the full height). An open edge between posts cannot be climbed: there is no surface to touch. From under a deck a model first steps out from it | p.19; choice |
| 6 | Getting down | Jump Down from any edge; 3" or more is a Fall (+1 INJURY DICE per 3"). A Fall ends on the first surface below that holds the base. Diving Charge from a deck as from any height | p.20, p.22 |
| 7 | Gaps | Two decks, or a deck and a platform, are jumped between as any gap; the depth is measured to the surface below | p.20 |
| 8 | Distances | Between bases, height included, as today (`Geometry.edgeDistance`): models on the two levels of one spot of a 3" deck are 3" apart, so not within 1", and neither crowds the other | p.15 |
| 9 | Elevated Position | From a deck 3" or more above the target's base | p.21 |
| 10 | Blast | As written: radius measured vertically too, and only models with a Line of Sight to the target or point. The deck so shields the other level, except round its edge. A point may be picked on either level | p.24 |
| 11 | Hazards | Dangerous or Difficult ground, mines, fire and Elemental Obstacles belong to one level. Smoke covers both | p.19 |
| 12 | Objectives | The piece is the objective, so both levels of its cells count | as `Board.objectiveArea` |
| 13 | FLYING | Lands on either level; a flight path may not cross the slab | p.15 |
| 14 | Narrow decks | p.15 as it is (more than half the base on the surface): even a 60 mm base fits on a 1" deck when centred (52%) | p.15 |

### Data
- **`Pos` gets a level:** `data class Pos(x, y, up: Int = 0)`; `up = 1` is the deck of that cell. Every `Map<Pos, ...>` and `Set<Pos>` (search costs, parents, reach cells, mines, fire) is then keyed on (cell, level) with no new type. `Pt` stays flat.
- **`ModelState.level`** (0 or 1): `pos` reads `at.cell` with it, and setting `pos` sets it. Code that sets `at` alone keeps the level, so each such place is checked. Undo replays the answers, so it needs nothing.
- **`Board.decks: Map<Pos, Deck>`**, `Deck(h, terrain = OPEN, obstacle = 0, look, ladder, post)`; terrain is OPEN, DIFFICULT (a broken floor) or COVER (sandbags on it). `at`, `heightAt`, `groundAt`, `obstacleAt`, `lookAt`, `standableAt`, `featureAt` and `inBounds` answer for `p.up`; `inBounds` is false for a deck that is not there. `neighbors(p)` returns both levels of the 8 cells round it. Every board copy (`columns`, `withPieces`, `withoutPieces`, `withFire`, `withElement`, `without`) carries the decks. `without` also removes the decks of a destroyed piece; models on them Fall.
- **`MapIo` schema 3:** a cell gets an optional `deck` object. Schema 1 and 2 files load as before.
- **Wire** (APP-106 is done, so P2 does this): `PosText` writes "x,y" for level 0 and "x,y,1" for a deck; `BoardDto.decks`, empty by default; `ModelView.pos` carries the level.
- **ACTION commands** write cells as "x,y" and nine places split them by hand (`Ai` 466, 475, 764; `GamePreviews` 289; `GameSpecials` 244, 579, 1046, 1055, 1087; `GameTurns` 513). P2 gives them one parser that knows the level.
- **`Sight`:** `blocks` tests the lowest height of the segment over a cell; with a deck it also needs the highest (blocked when the two overlap the slab). The cache key's 64 bits are full, so the level goes into `sizeId` (28 base and height pairs in the data, twice that fits its 64).
- **`ClearanceMap`:** one per base size and level, and per body height where decks are low (ruling 1).
- **No decks, no change:** a table without decks takes today's path; golden and seeded tests must not move in P2.

### Main risk
`Pos(x, y)` built from another cell's coordinates silently means the ground. About 110 lines in 24 main files do arithmetic of this kind (`jumpsFrom`, `climbOversFrom`, `flightSearch`, `flameLine`, `ring`, `Board.line`). P2 lists them all, and each is either level-aware or marked ground only.

### Places that read a height (`heightAt`, `groundAt`, `obstacleAt`, `standableAt`, `standHeight`, `standing`)
- **The level comes with the `Pos`, checked by tests:** `GameState`, `GameAttacks`, `GameSpecials`, `GameTurns`, `GameFactions`, `GamePreviews`, `ReachField`, `FxPose`, `Projectiles`, `TableSprites`, `CameraDirector`, `FocusSet`, `HdBoard`, `MoveDraw`.
- **Logic changes:** `Board`, `Geometry` (`placeOnCell`, `raised`, `ClearanceMap`), `Sight`, `GameMovement`, `EyeCamera` (a ray meets the slab first), `TableMesh`, `TableRenderer`, the app's `Board`, `MapIo`, `Protocol`, `MapValidator` (P7), `Render`.
- **Ground only:** `Deployment` (zones have no decks on the six tables; a deck in a zone is allowed for a test board), `GameBattery` and `GameSultanate` (pieces are set up on open ground, never on or under a deck), `MapGenerator`, `Scenario`, `Setup`.
- `GameState.toPoint` and `toCell` measure flat today. P4 checks them for points on a deck.

### The views
- **2D:** the upper level shows by default: planks at about 65% over the ground, a gold edge, the height, the posts. A model under it keeps its colour, with a dashed ring and an arrow down. A Ground / Upper switch, only on tables with decks, shows the ground instead: the deck becomes a dashed outline and a model on it a faint ring with an arrow up. A tap picks on the level showing; where only the other level has a model, it picks that one. Selecting or aiming at a model switches to its level. The reach region is filled on the level showing and outlined on the other.
- **3D:** slabs 1/4" thick on posts, with rails and ladders. APP-50's see-through cuts a slab that hides the model acting or aimed at. The same switch hides the slabs, for taps under them.

### Parts
Unchanged, P2 to P7. SCENARIOS-7's tables exist (its P3), but its P4 and P5 are open, so P7 keeps its wait.

## Amendment (2026-12-21, P2 to P6 as built)
- **`Pt` has a level too** (`Pt(x, y, up = 0)`), so a base's exact point, a ghost and a range's border each say which deck or ground they are on. `ModelState.level` reads it; nothing else stores it.
- **`Deck`** has no `ladder` field: ladders stay in `Board.ladders`, on the deck's cell.
- **Ranges:** `ReachView` and `Preview.reach` carry the loops of both levels in one list (`ReachField.outlines`); `RangeShape.on(loops, up)` takes one level.
- **Room under a deck** goes by the model's height, so `clearanceFor` needs `heightMm` wherever it is asked about a model: a call without it lets a 60mm Brazen Bull (2.76") under a 2.75" clearance.
- **Deployment:** a deck over a zone is offered with the ground under it. An objective's area counts on both levels.
- **The switch** is under the camera row (Ground / Upper). A drag means the level showing.
- **`PROTOCOL` stays 3:** no table has decks yet. P7 decides on a new number when it adds them: an app from before this item would read such a table without its decks.
- **For P7:** the look in 3D was checked by its mesh and picking tests only, not on a screen, since no table has a deck yet. P7 looks at it on a phone with the first table.

## Amendment (2026-12-22, SCENARIOS-7: P7 unlocked)
Written against 07dcc2c. SCENARIOS-7 is done (PR 166), so P7 waits for nothing. Its P1 sheets with the bridge spans are not in the repo, so the spans were measured again on the finished layouts in `Maps.kt`. This replaces P7's first two sentences. Size 2-3 h (was 1-1.5 h: the validator and the generator need more than the plan said); tag unchanged.

**Decisions** (the planner's recommendations; Christian asked on 2026-12-22 to take them and report):
- Decks join platforms that are 1"-5" apart, and cross the dug trenches. Nothing over the guildhall of Barracks Row (an 8" span over the middle objective).
- Scaffold towers, gun decks and bastions stay solid. Opening the towers would take away sight blockers and the solid 5" level that `two-levels` asks for.
- Barracks: the upper floor becomes a deck, and the marker stays on it (`up = 1`). Both levels count (ruling 12).
- `PROTOCOL` goes up by one.

### 1. Pieces (`TerrainPieces`)
- `catwalk` and `bridge` run east-west only: add a north-south form of `bridge` (a `vertical` flag).
- `Maps.O` takes a marker on a deck (`up`, 0 by default).

### 2. The six tables
Layout coordinates of the left-hand copy (`S(...)`; the half-turn twin comes by itself). `bridge(len, wide, top)`. Checked by hand against the layouts: each deck stands higher than what is under it, as `Board` requires, and every step along it is 1" at most.

| Table | Piece | At (x, y) | What it does |
|---|---|---|---|
| Gallows Redoubt | `bridge(3, 2, 4)` | 13, 11 | gun deck (3", through its parapet's gap) to scaffold tower (5") |
| Gallows Redoubt | `bridge(2, 2, 4)` north-south | 17, 13 | scaffold tower (5") to the redoubt (3", over its 1" sandbags) |
| Cinder Shelf | `bridge(5, 2, 5)` | 12, 11 | cinder shelf (6") to rock stack (5"), over the rubble; the stack is no longer climbed only |
| Barracks Row | `barracks(deck = true)`, marker `up = 1` | 10, 4 (as now) | room under the upper floor |
| Barracks Row | `bridge(1, 1, 4)` | 11, 9 | gun deck (3", over its sandbags) to the upper floor (3"), over the 3" broken wall |
| Shattered Abbey | `bridge(3, 1, 3)` | 12, 20 | gun deck (3") to the altar dais (3"), over the sandbags at both ends |
| Forward Saps | `bridge(1, 2, 5)` | 18, 11 | bastion (6", through its parapet's gap) to scaffold tower (5") |
| Forward Saps | `bridge(2, 2, 0)`, twice | 8, 9 and 8, 25 | duckboards over the dug trench in front of the zone's two exits (rows 9-11, 24-26) |
| Crossing Saps | `catwalk(3, 1, 3)`, ladder at its west end | 14, 17 | from the table over the trench to the command post (3") |
| Crossing Saps | `bridge(2, 2, 0)` | 15, 9 | duckboards over the dug trench |

A failing test first (`NewTablesTest`): for each row, a 32 mm model walks the deck from end to end with no Climb and no Fall, and one stands under it where ruling 1 gives the room. If a parapet makes a step a Climb, open a gap in it there instead of moving the deck. A deck that breaks a hard check moves by an inch or two, or is left out; say which in the Outcome.

### 3. `MapValidator`
It reads the ground only (`cells(b)` has no `up` cells). With decks:
- `half-turn-symmetry` compares decks too (height, terrain, obstacle, post, ladder).
- `no-unreachable-cells` counts deck cells a model can stand on.
- `footprint` counts a spot once, whichever levels a piece has there.
- A new hard check, `deck-room`: a 32 mm model fits under every deck that has bare ground or trench floor under it (ruling 1).
- `two-levels` stays on solid ground. The routes and openings for 60 mm and 80 mm bases must not get worse than today's: compare the reports before and after.

### 4. The generator (`MapGenerator.buildStrip`)
- `ruin()` uses `barracks(deck = true)` with its marker on the deck.
- A last step, after the smoke, so that every earlier roll and piece stays as it is: (a) one bridge pair between two platforms with a straight, clear gap of 1"-5" and tops at most 2" apart (the deck 1" above the lower when they are 2" apart, else level with the lower), 2" wide where it fits; if there is none, a free-standing `catwalk` of 5"-8" with its ladder where it fits; (b) one duckboard pair over each dug trench.
- No room is no failure: the table has no deck. `MapGeneratorTest` still passes at least 50 of 60 seeds (60 today); report how many tables got a deck. The five presets keep their seeds and pass at the first attempt. Regenerate `golden-burnt-convoy.txt` and check that only decks changed.

### 5. The rest of P7
- **AI:** `Board.platformSpots` already reads decks. Play the AI against itself on the six tables, with the same games as SCENARIOS-7 P5, and compare the win spread with its Outcome. Cinder Shelf's lean to the right is SIM-48 (finding): report it, do not fix it here. Games finish, and no model is stranded on or under a deck.
- **Seeded tests** on these tables may shift: pick new seeds and give the reason in the Outcome.
- **Network:** `PROTOCOL` one higher than on `main` that day (3 at 07dcc2c). A match saved before the update is not resumed (`MatchRecord` checks the number).
- **Docs:** the table texts in `map.*` (English and Spanish) only where a bridge changes what they say; `docs/map-audit-v1.1.md`; the comments "MOVE-17 later opens the room under it" in `TerrainPieces`; in 07, smoke step 2 gets "walk under a catwalk, climb onto it, shoot from it" and a look at the decks in 3D (never seen on a screen yet).

### Order
No lock. SIM-47, SIM-45, SIM-46 and SIM-44 measure the AI on these tables: do not run P7's AI games while one of them is unmerged, and name the commit each measurement was taken on.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-21T20:48-05:00 | 2026-12-21T20:51-05:00 | 3m | (this docs commit) | part: P1; amended; gate: the design note |
| 2 | 2026-12-21T20:58-05:00 | 2026-12-21T22:06-05:00 | 1h08m | P2 24d76cd0, P3 32767752, P4 f125206e, P5 a16e8199, P6 140e9f2e (PR 155) | part: P2 to P6; amended; P7 waits for SCENARIOS-7. Quick suite 2,053 passed, 1 failed (text keys out of order, fixed, its tests rerun); slow movement, map and whole-game classes and the app tests pass |
| 3 | 2026-12-22T04:02-05:00 | 2026-12-22T05:58-05:00 | 1h56m | P7 467775b1, cd3e6b98, 0aadf1e6, d5b91963 (PR 170) | done: P7. The classes that failed on the way pass, with the slow map, movement and whole-game classes and the app's HUD tests; CI runs the quick suite |

## Outcome (2026-12-22)
- **Intent:** a cell can have a floor over it that models walk on and under, so a catwalk, a bridge or an upper floor works as the book has it (Rulebook p.15, p.19, p.20, p.29) and the tables use them.
- **Applied solution:** P1 to P6 as in "P2 to P6 as built". P7: bridges join platforms on five of the six tables, the barracks have an upper floor with room under it, and duckboards and a catwalk cross the saps, where the P7 amendment places them. The generator joins platforms 1"-5" apart with a bridge, else adds a catwalk, and lays duckboards over a dug trench. `MapValidator` has the hard check `deck-room` and counts decks for symmetry, reach and routes. `PROTOCOL` is 4: both phones need the same version, and a match saved before it does not resume.
- **Measured (f5c68ab0; probe on the PC, not committed):** all 11 tables legal, scores 88.2 to 91.4, none below main's; three routes for 60mm bases on every table, as before (80mm not measured). Generator: 60 of 60 seeds pass, 52 with a deck, at most 13 attempts; with a dug trench 54 of 60, the same as before, all 54 with a deck. The AI against itself, 144 games a table, left/right/draw (main in brackets): Gallows Redoubt 66/73/5 (58/80/6), Cinder Shelf 60/72/12 (67/67/10), Barracks Row 71/68/5 (64/71/9), Shattered Abbey 75/62/7 (72/67/5), Forward Saps 49/63/32 (57/56/31), Crossing Saps 60/61/23 (68/47/29). Every game finishes; models are on a deck in 1% to 4% of model-turns.
- **Differences from the plan:** Shattered Abbey's statue stands 1" further in each direction, at (14, 22), clear of the 1" bridge. Cinder Shelf's stack is no longer reached only by climbing. "Nothing stranded" was checked by the crossings test of `NewTablesTest`, not in the AI games.
- **Bugs the games showed, fixed here:** the AI crashed when it weighed a model on a deck against one off the table (`apartByDeck`); a base under a deck could end a charge on top of the model above (`standAt`); a jump that ended in a Fall could leave a model on a piece nobody stands on (`jumpGap`, older than this item). Tests in `DeckMoveTest`.
- **Tests changed:** new seeds in `BloodFrenzyPromptTest` (17, 23, 30) and `MortalSufferingPromptTest` (1), since the tables changed; `MovementCostOracleTest` plays the tables without their decks (its second implementation knows one level).
- **Left out:** the Altar of Torment set up on a model already deployed (SIM-49, older than this item).
- **Phone test:** smoke step 2 (the decks in 3D have not been seen on a screen).
