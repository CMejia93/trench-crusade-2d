# SCENARIOS-21: six real places, each built for one scenario, in place of the hand-made tables (plan)

Written against 75af02ec (main, 2026-12-25, the planner). No code changed or run. Christian, 2026-12-25: "re-structure maps around a scenario and an actual location (for example a corssroads, a factory, train station, a small townsquare, a villa, etc)".

**Lane, model, size:** [THREAD] [Opus], 3-5 h Active in four parts, a gate after P1; the balance games of P3 add about 2-3 h of machine time in the background. Compare SCENARIOS-7 (3 h 46 min) and SIM-48 (1 h 16 min for one table's lean).
**Waits:** ⛓ SCENARIOS-20: the buildings, paving and pieces these tables are made of.
**Collisions checked (75af02ec):** SCENARIOS-20: locked. SCENARIOS-22 to 28: `Maps.kt`, `Scenario.mapId`, `ScenarioTest`, split below. The rest as in SCENARIOS-20: none.

## Decided (Christian, 2026-12-25)
1. **Buildings stand once:** no half-turn twins. The sides are made even by measuring (P3).
2. **The six hand-made tables go** once the places are in. The five random ones stay in the list under "Random ground", or Scenario I would drop from eleven tables to two.

## The places
All 36" square, the zones and their trenches unchanged (SCENARIOS-5, 12, 14): pieces stand in x 8 to 27, only paving and craters reach further. Each has a 3" level and one of 5" or more (p.29), cover from zone to zone, two routes wide enough for a 60 mm base and some for infantry only (p.29, "Lanes and Shortcuts").

| Place (id) | Home scenario | Also | Archetype (p.32) | What is there |
|---|---|---|---|---|
| The Crossroads (`crossroads`) | I, default | XII | No Man's Land | a cobbled road north-south and a cart road east-west, a sandbagged checkpoint where they meet; a ruined inn, a farmhouse, a smithy and a wayside chapel at the corners; a windmill stump (5") on its mound, hedges, a wrecked convoy, wire, shell holes |
| The Villa (`villa`) | I | XII | No Man's Land | a U-shaped ruined house with an upper floor in the middle, a 3" terrace with stairs before it; gatehouse, orangery, stables and garden pavilion; hedge walks, statues, a fountain, a 5" belvedere, a flooded pond |
| The Town Square (`town-square`) | Elimination, default | XII | Decimated Ruins | a paved square with a fountain; the town hall with its belfry stump (5"), a church front, a café and a row of shops round it; alleys behind, barricades across the streets |
| The Factory (`factory`) | XII, default | Elimination | Decimated Ruins | a machine hall in two halves with a lane between, boilers and machines as cover, a gantry over the lane; boiler house, chimney stump, a 5" coal bunker, office, a siding with a wagon, coal heaps, a chemical spill |
| The Train Station (`train-station`) | Elimination | XII | Decimated Ruins | two tracks from edge to edge, a 3" platform along each, a footbridge over them; the station house, goods shed and signal box; wagons on the rails, one on its side; a 5" water tower |
| The Canal Docks (`canal-docks`) | IX, default | XII | Trench Lines | a dry canal dug 3" from the top edge to the bottom one with two side basins: the trench line p.32 asks for (p.31 names canals and docks); quays at 3", a 5" crane, barges and lock gates to cross on, crates and coal. No ruined buildings: p.32 does not list them for Trench Lines |

- **Markers:** only I places any (p.79): the Crossroads and the Villa have five objective pieces near the book's spots (middle; 6" from a zone and 6" from an edge), protected in at least two ways. The other four carry none, so I is greyed there, with the reason, as today.
- **XII** allows every archetype (p.98), so all six serve it.

## P1: the designs, then a gate (about 1-1.5 h)
1. Draw the six as `MapLayout`s in a probe (not committed). Each passes every hard check of the validator. Longest open lane 24" or less; neither zone sees into the other from its floor.
2. A sheet a place: from above, and in 3D from both zones; pieces, heights, markers and routes for 60 mm bases marked; two lines on the story (p.29, "Imagine a little story for the battlefield").
3. A quick lean: 200 games each, to catch a layout that is far off before it is shown.
4. The Villa also has a piece on each of II's four spots, (18,8) (18,28) (11,18) (25,18) (SCENARIOS-22, "The book's numbers"), so it can become II's table. If I's five and II's four do not fit together, say so at the gate and keep I's.
5. **Gate:** Christian approves, changes or renames each place. He can approve some and send back others: P2 starts with those.

## P2: build them (about 1-1.5 h)
1. `Maps.places` replaces `Maps.newTables`; `MapProfile.strictTables` reads it. `MapLayout.madeFor` becomes a list, its first entry the home scenario.
2. `Scenario`: defaults as in the table. The own table of I is `Maps.defaultNoMansLand`, now the Crossroads.
3. Texts `map.*` in English and Spanish (names in `names.es.json`, marked for Christian in `docs/i18n-names-es.md`): the scene names the place and why both sides want it; the logic says how it plays.
4. Failing tests first: `NewTablesTest` becomes `PlacesTest`: the archetype counts of p.32, two levels, routes for every base size, markers only on the two places for I, every scenario's default a place built for it.

## P3: even sides (1-1.5 h, most of it waiting for games)
1. For each place in its home scenario: 1,200 games, AI against itself, the same lists on both sides, sides and first pick balanced, new seeds. Chance swings that by about 3%.
2. Right minus left under 5%: done. 5% or more: move terrain on the weak side (cover near its zone, distance to a marker, the high platform), never a bonus for a side; then 1,200 new games. After three tries leave a finding and say so.
3. Then 400 games in each other scenario it is listed for; only 10% or more is acted on.
4. No change to who gets which edge: Quick match draws it by coin, and Skirmish lets the player pick left, right or random (the book: the roll-off winner picks, p.77).

## P4: the picker, and the old tables out (about 1 h)
1. The table list (`Setup.TableBox`) is grouped: "Built for <scenario>" (home places first, then the others that serve it), "Random ground", "Your maps". Quick match draws from the first group, and from the random ones for I.
2. The six old layouts, their texts and Spanish names go. A saved setup that names one falls back to the scenario's default (`SetupState.ownMap` does so today; keep its test). Saved matches hold their own board and still open; a player's copy of an old table is his own map and stays.
3. Tests that use an old table move to a place or a bare board, checking the same thing. About 20 files name one; re-seed where a seed was pinned and list them in the Outcome.
4. `docs/map-audit-v1.1.md`: a row for the places. 07: the smoke check's table line.

Commits: `SCENARIOS: SCENARIOS-21 P2 six places, each built for a scenario (Rulebook p.29-32, p.77-98)`, `P3 even sides`, `P4 the table list by scenario; the six old tables removed`.

## Shared with the other plans
- **The nine scenarios not in the app** are SCENARIOS-22 to 28. Rules, markers and table sizes belong there; the places belong here and follow this pattern (one place, one home scenario, the pieces of SCENARIOS-20). A scenario built before its place gets a plain table with its mandatory pieces, which the place replaces. Those places are not in this plan's size: plan each once its scenario is under way. Proposed homes, checked against SCENARIOS-22's table of sizes and archetypes:

| Scenario | Place | Table | Must hold |
|---|---|---|---|
| II Hunt for Heroes | the Villa | 36" | four objective pieces |
| III Relic Hunt | an abbey and its graveyard | 36" | six reliquaries on reachable ground |
| IV Trench Warfare | a fortified farm | 36" | three 8" x 4" trench sections in the defender's zone, nothing else in either zone |
| V Armoured Train | a railway bridge | 48" | two embankments 5" high, a bridge, three 4" x 8" wagons |
| VI Dragon Hunt | burning farmland with a ruined hamlet (No Man's Land or Trench Lines only) | 40" | room for a 120 mm base |
| VII Supply Raid | the Train Station's goods yard | 36" | room for six caches |
| VIII From Below | a quarry | 40" | three 4" pits, no terrain within 1" |
| X Don't Breathe | a gasworks | 48" | six trench sections, four bunkers, nothing else in either zone |
| XI The High Ground | a hill town | 36" | five pieces 5" or taller, 3" apart, the middle one tallest |

- II and I need different markers on the Villa: a table has one set of markers for all scenarios today. The first plan that needs it adds markers by scenario; this one does not.
- **Campaign mode** picks scenarios (p.51), and a scenario brings its place: nothing to wait for either way.

## Tests to run
`python tools/quicktest.py --run` once a part, the slow map and whole-game classes (`docs/testing.md`), app compile and `:app:testAndroidHostTest` in P4, `:engine:compileKotlinWasmJs`, CI.

**Phone test:** in 07, "open each place in 2D and 3D: can you tell what it is without its name?"

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Thread, Opus | 2026-12-25T17:53:00-05:00 | 2026-12-25T18:22:00-05:00 | 29m | none (probes) | gate: Christian approves the six designs (he did at 6:57 PM, all six) |
| Thread, Opus | 2026-12-25T18:57:00-05:00 | 2026-12-25T19:06:00-05:00 | 9m | PR 259 | part: P2, most of P4; paused: usage limit |
| Thread, Opus | 2026-12-25T21:27:00-05:00 | 2026-12-26T01:22:52-05:00 | 3h 55m | PR 259 | done, most of it waiting for games |

Started 2026-12-25T17:53:00-05:00 · Resolved 2026-12-26T01:22:52-05:00 · Elapsed 7h 29m · Active 4h 33m

## Outcome (2026-12-26)
- **Intent:** tables that are real places, each built for one scenario, in place of the six hand-made ones that all looked alike.
- **Applied solution** (PR 259):
  - `sim/Places.kt`: `PlacePieces` (27 buildings from floor plans, stone blocks, bandstand, loading stage) and `Places` (the six). `MapLayout.madeFor` is a list, the home scenario first; `Maps.places`, `Maps.madeFor`. New piece: `TerrainPieces.canalSideBasin`.
  - The six old tables, their texts and Spanish names are gone. A saved setup that names one falls back to the scenario's table.
  - The table list (`Setup.tableChoices`): Built for the scenario, Other places, Random ground, Your maps.
  - Map editor: a small piece can stand on a building's clear floor, as the Factory's machines do.
  - SIM-62: an engine crash the games found (`docs/fixed-bugs.md`).
  - Tests: `PlacesTest`; about 25 test classes moved to the places or bare boards. Re-seeded: `PointTargetSessionTest` (46, 96, 138), `SpellSheetTest` (9).
- **Sides (P3), right minus left, AI against itself with the same lists; chance is about 3% at 1,200 games and 5% at 400:**

| Place | Home, 1,200 games | Others, 400 games | Changed for it |
|---|---|---|---|
| Crossroads | I -0.8%, -1.0% (first +8.3%) | XII +1.0% | a wire field moved from the left's way to the right's; the chapel's south door 2" wide |
| Villa | I +1.9% | XII +2.8% | |
| Town Square | Elimination +0.8% | XII -0.5%, VII +1.5% | |
| Factory | XII -2.8% (first -7.8%) | Elimination -3.3% | the coal bunker turned round: its ladder and parapet serve the right |
| Train Station | Elimination -0.8% | XII +9.8%, then -3.0% over 1,200; VII +5.0% | |
| Canal Docks | IX +4.0% (382 of 1,200 drawn) | XII +1.3% | |

- **Differences from the plan:** the old tables went with P2, not P4. SCENARIOS-23 landed meanwhile on two old tables: VII moved to the Train Station and the Town Square, III to the Burnt Convoy (a random table, No Man's Land as p.81 asks). III leans left on every table with terrain: Crossroads -13.8% and -13.3%, Villa -22.7%, Burnt Convoy -8.6% though its halves match, an empty table -2.3%. IX has one table built for it, the Canal Docks, since no other has a trench from edge to edge.
- **Left out:** SIM-63 (finding), III's lean. The measuring scripts and picture sheets are kept out of git in `build/scenarios-21/` of the PC's main folder (`snap.sh`, `lean.sh`, `ZzLean.kt`, `sheet.py`), for SCENARIOS-29.
- **Phone test:** smoke check, step 2.
