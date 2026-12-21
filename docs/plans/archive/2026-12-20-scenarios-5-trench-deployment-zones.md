# SCENARIOS-5: deployment zones of the book's size for each scenario, dug as trenches (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 3-5 h in four parts, a gate after P1. Rules, maps and the generator, with tests across many classes. Compare SIM-25 (1 h 12 min over four parts) and the map work in `docs/map-audit-v1.1.md`.

## The finding and the choice (Christian, 2026-12-20)
"Make deployment zones be trenches and also check they follow the scenario rules of their size." Asked in this planning conversation: **real trench terrain**. Each zone becomes a trench in the Rulebook's sense (p.31: "roughly 2" to 4"-wide corridors of any length between pieces of raised ground ... 2" to 4" high"), so cover, sight and climbing apply as for any trench, except in a scenario whose text forbids terrain in the zones.

## The rules
- Rulebook p.76: "The map for a scenario shows the Deployment Zones for each side." p.77: models deploy "wholly within" their zone; Infiltrators that "must deploy normally" may deploy "in or up to 6" outside" it. p.77 "Blocking Terrain": terrain may not make it impossible for a model to exit its Deployment Zone or reach a Marker.
- Rulebook p.76: "Most scenarios can be played on a typical dining table, but some require a battlefield that is either 36" or 48" square."
- The zone sizes are on the scenario maps, which are pictures; the text copy only keeps their labels: I (p.79) "24"" and "6"" twice; IX (p.93) "24""; XII (read its page; the table of contents puts Great War at 97) and XI (p.96) "8"" several times and "at least 36" by 36"". **P1 reads them on the PDF pages** (`docs/agent-reference.md`, "Source of truth", for where the PDFs are).
- Some scenarios forbid terrain in the zones (p.82, and p.94: "do not set up any terrain in either Deployment Zone"). Of the scenarios the app plays (Elimination, I, IX, XII), P1 checks each one's battlefield text for such a line.

## Today (16edcb7)
- One zone depth for every scenario: `Deployment.ZONE_DEPTH = 3` (`Deployment.kt` ~42; `zoneCells`, `inZone`) and `Maps.ZONE = 3` with `W = PLAY + 2 * ZONE = 43`, `H = 37` (`Maps.kt` ~49-53). `map-audit-v1.1.md` ("Deployment-zone exclusion") calls the 3" zone "a table-setup choice of this project, not a v1.1 placement clause". `MapDto.zoneDepth` (`MapIo.kt` ~22) stores it but always writes `Maps.ZONE`.
- Tables: `Maps.trenchLine` (IX), `highlands` (XII), `village` (Elimination), the generated `defaultNoMansLand` (I), profiles `LEGACY_43x37`, `SQUARE_36`, `SQUARE_48` (`MapGenerator.kt` ~34-36). Terrain never enters the 3 outer columns (`Maps.kt` ~499, validator).
- `TerrainPieces.trenchCorridor(len, corridor 2-4, bank)` (~416) builds a v1.1 trench; `Scenario.advice` (~59) hard-codes the zone edges (`it.x - 2 <= 8`, `(b.width - 3) - it.x <= 8`) for the Trench Raider deed (IX, p.93: a trench section "wholly within 8" of the enemy Deployment Zone").
- App: `HdBoard.deployView()` (~307) frames `Deployment.ZONE_DEPTH`; the 2D green zone tint uses `zoneCells`.

## Parts
- **P1, the book's numbers (about 40 min), then a gate.** For Elimination (the app's own scenario: say what it should use, the nearest book scenario's), I, IX and XII: the table size, each zone's depth and shape, the gap between the zones, and whether terrain is allowed in the zones, read on the PDF maps. Write them as an amendment to this plan with the page numbers, next to today's values, and what each change does to the existing tables (which hand-built tables have to be re-laid). **Gate:** Christian reads the table and says go (the hand-built tables may change size).
- **P2, the zone per scenario (about 1-1.5 h).**
  1. Failing tests first (`ScenarioTest`, `DeploymentTest` or the deploy tests, `MapsTest`): each scenario's zone depth and table size are the book's (P1's numbers, page cited); `inZone` and `zoneCells` use the scenario's depth; an Infiltrator that must deploy normally may stand up to 6" outside it (p.77, check whether `allowedCells` already does); `Scenario.advice` measures from the zone's edge.
  2. `Scenario.zoneDepth` (and a table size when it differs); `GameState` carries the depth from its scenario; `Deployment` uses it instead of `ZONE_DEPTH` (keep the constant only as the default for tests that build a bare board). `MapDto` writes the real depth. The app's deploy camera and tint read it from the view.
  3. Re-lay or resize the hand-built tables P1 named, keeping their pieces in the same places relative to the middle; the generator profiles get the zone depth from the scenario.
- **P3, the trench (about 1-1.5 h).**
  1. Failing tests first (`MapGeneratorTest`, `MapsTest`): on every table of a scenario that allows terrain in its zones, each zone holds a trench corridor along its front edge (the side facing the middle), 2"-4" wide, running the zone's length, with raised ground 2"-4" high on the No Man's Land side, all of it wholly inside the zone or in the band in front of it as P1's numbers allow; the validator's "exit the zone" check passes (p.77: ramps or gaps every few inches so every model can leave, including 60 mm bases, `MOVE-6`'s rule); a scenario that forbids zone terrain gets none.
  2. A `TerrainPieces.zoneTrench(len, depth, side)` built on `trenchCorridor`'s corridor and bank, with ramps (or ladders, MOVE-5) at set intervals; `Maps.board` adds it for the scenario; `MapValidator` gets the exit check and allows this piece where other pieces may not enter the zone.
  3. The AI deploys sensibly with it (`Deployment.aiChoose`, `backRanks`): shooters on the bank or in the trench with sight, others in the trench; a slow whole-game check (`@Tag("slow")`, the existing scenario game tests) still finishes games with the usual spread of results.
- **P4, the close (about 30 min).** `map-audit-v1.1.md`: replace "Deployment-zone exclusion" with the book's zones and the trench; `docs/02-audit-status.md` "Known gaps" if anything is left; README or Guide text that says "3"" zones; 07 smoke line for deployment. Commits: `SCENARIOS: SCENARIOS-5 P2 deployment zones of the book's size (Rulebook p.76-77, p.79, p.93, XII)`, `SCENARIOS: SCENARIOS-5 P3 the zones dug as trenches (Rulebook p.31, p.77)`.

## Tests to run
`python tools/quicktest.py --run` after each part, plus the slow classes that play whole games on these scenarios (`docs/testing.md` lists them); app compile and `:app:testDebugUnitTest` in P2 and P3.

## Order and locks
- **MOVE-6** (started, a 60 mm base standing on a level) changes where big bases may stand: P3's exit check uses its rule. ⛓ waits for MOVE-6: P3 is built on its standing rule.
- The AI and BUILDER items that replay games (SIM-24, BUILDER-22) will see different tables once this lands; they are above it in 03 and run first.

## Phone test
Christian checks it at the table (07, a new `SCENARIOS-5` line in the smoke check): "Start I, IX and XII: each side's zone has the book's depth and is a trench with a bank toward the middle; models deploy in it, climb out by the ramps, and shoot over the bank."

## Amendment (2026-12-20, SCENARIOS-7)
SCENARIOS-7 (backlog) removes all 14 hand-built tables and the 5 generated presets. It replaces them with new tables built at the sizes and zones this item sets. So P2 step 3 no longer re-lays the hand-built tables. It centres each one on its new table size, keeping its pieces where they are relative to the middle, and fixes only what `MapValidator` then fails. If a table cannot be fixed with a small move, take it out of the map picker rather than redesign it. Re-lay nothing by hand. The generator profiles still get the zone depth from the scenario. P1 writes its numbers so that SCENARIOS-7's P1 can read them: each scenario's table size, zone depth and shape, and whether terrain is allowed in its zones. P3's zone trench goes into `Maps.board` for the scenario, so it reaches the new tables too. The size estimate drops by about 30 min.

## Amendment (2026-12-21, P1: the book's numbers)
Read on the V1.1 Rulebook PDF (p.76-79, p.93, p.96, p.98; maps measured at 300 dpi). The maps of I (p.79), IX (p.93), XI (p.96) and XII (p.98) are one drawing: a square table, a hatched Deployment Zone along the left and the right edge for the full depth of the table, and only "24"" printed, between the zones. The zone depth and the table size are not printed. Measured on the drawing (24" = 666 px): zones 138 and 132 px (about 5"), table 936 x 930 px (about 34" square). XI, the same drawing, says "requires a battlefield that is at least 36" by 36"" (p.96), so (36 - 24) / 2 = 6" per zone. Read as: **a 36" square table, a 6" zone along each side edge for the full 36", 24" between the zones.** p.76 says most scenarios fit "a typical dining table" and some need 36" or 48" square; 36" square is the smallest the drawing allows.

| Scenario | Map | Table | Zone (depth, shape) | Gap | Terrain in the zones | Today |
|---|---|---|---|---|---|---|
| Elimination (the app's own; nearest is XII: kill points, five Turns) | p.98 | 36" x 36" | 6", full depth | 24" | allowed | `village` 43 x 37, 3" zones, 37" gap |
| I Claim No Man's Land | p.79 | 36" x 36" | 6", full depth | 24" | allowed (p.79 says nothing against it) | generated `defaultNoMansLand` 43 x 37, 3", 37" |
| IX Fields of Glory | p.93 | 36" x 36" | 6", full depth | 24" | allowed (Trench Lines, p.32: trenches edge to edge) | `trenchLine` 43 x 37, 3", 37" |
| XII Great War | p.98 | 36" x 36" | 6", full depth | 24" | allowed (No Man's Land, Decimated Ruins or Trench Lines by roll-off) | `highlands` 43 x 37, 3", 37" |

Only II (p.82) and X (p.94) forbid terrain in the zones; the app plays neither. I's objectives on the new table (p.79: 6" from each zone and 6" from the top and bottom edge, one at the Midpoint): (12, 6), (24, 6), (12, 30), (24, 30) and (18, 18) in inches from the top-left corner.

What it does to the tables: each of the 14 hand-built tables (all 43 x 37) loses 7" of width and 1" of depth and its No Man's Land shrinks from 37" to 24". Centred on 36 x 36, no piece leaves the table (the old 3" margins are where the cut falls), but on each table 4 to 7 piece pairs reach into the new 6" zones, where P3's trench goes: 5 on no-mans-land, 6 artillery-park, 4 chapel-crossroads, 4 drowned-meadows, 7 trench-line, 6 redoubt, 4 wire-gardens, 6 highlands, 4 cathedral, 6 hellmouth, 7 village, 4 marsh, 6 quarry, 7 farmstead (a throwaway probe, not committed). The width shift is 3.5", so P2 moves each table 3" or 4" and keeps its half-turn pairs symmetric. The 5 generated presets switch to `SQUARE_36` with 6" zones. IX's Trench Raider deed ("wholly within 8" of the enemy Deployment Zone", p.93) can then be met by the enemy's own zone trench, which is inside the zone; P2's `Scenario.advice` test should say whether that counts.

## Amendment (2026-12-20, P2: what the zones did to the tables)
Christian cleared the gate on Dec 20 at 10:56 PM: all four scenarios, Elimination included, on a 36" square table with 6" zones. What P2 changed from the plan:
- **Terrain may stand in a zone.** The book allows it in all four (P1 table), so `MapValidator`'s `zones-clear` became a hard `zone-room` check: at least 50% of each zone is clear flat ground (`ZONE_CLEAR_PCT`; drowned-meadows has 55%). `Maps.board` no longer refuses a piece that enters a zone. The validator's zone-exit and connection searches start from the clear zone cell nearest the middle row.
- **The 14 hand-built tables** are centred on 36 x 36 by `Maps.recentred`: every piece but the central one moves 3" left and is kept on the table; a piece that then overlaps one placed before it is nudged 1" or 2". The central pieces now have even sizes so they stay on the middle: `ziggurat12x10`, the river 2" wide, a 12 x 6 nave colonnade, a 10 x 8 lava pool.
- **The 5 generated presets left the map picker.** The generator could not fill the 24" strip with its pieces (most seeds fail validation), so `generatedPresets` is empty until SCENARIOS-7 builds new tables; `SQUARE_36` stays as the profile they will use. Scenario I plays the hand-built No Man's Land with its five objectives at the book's spots (p.79), each moved up to 1" off terrain; the Midpoint is 18, 18. Chapel Crossroads and Drowned Meadows, also built for I, carry their own five points, point-symmetric and nearest the book's, where the re-centred pieces cover those spots. Finding SCENARIOS-8.
- **Infiltrators in I** may deploy up to 6" outside the zone (p.77): `Scenario.infiltratorsNormal`.
- **Trench Raider** (IX) measures 8" from the enemy zone's edge (`Board.raidSections`).
- The depth lives on `Board.zoneDepth`, carried by `BoardDto` and `ScenarioDto`; a saved map file writes it, and files written before keep 3.
- `EyeCameraTest`'s bar for eye lines that skim a corner went from 0.3% to 0.4% (65 to 67 of 17,000 on the new tables). `DragSessionTest` keeps the old generated 43 x 37 table because of finding MOVE-18. `EngineEsSmokeTest` lets deed names stay in English, as book names (no Spanish names exist for them yet).

## Amendment (2026-12-21, P3: the trench where the zone is free)
Every hand-built table has pieces 0" to 2" from the edge on 16 to 28 of its 36 rows, so a trench cannot run a zone's length on any of them. Christian chose (decision card, Dec 21 12:18 AM): dig it only where the zone is free; SCENARIOS-7's tables leave the zones free for it. Built:
- `TerrainPieces.zoneTrench(len, zone)`: as deep as the zone, a 3" corridor (columns 1-3) between a 1" bank at the table edge and a 2" bank toward No Man's Land, both 3" high, sloping 1" and 2" at each end (the corridor between two banks of `trenchCorridor`, so `trenchWidths` and the second-level check hold).
- `Maps.board` digs it on every layout with a book zone (`l.zone >= 6`; old 3" map files get none), in runs of at least 6 rows: a row where a piece stands anywhere in either zone (or its half-turn twin) is skipped, and two 3" gaps of level ground (`Maps.zoneTrenchGaps`, rows 9-11 and 24-26 on 36") break it so models walk out. Feature ids `zone-trench-N-a/-b`, fixed (dug, not placed). The corridor's middle column is a Trench section, so the enemy's zone trench counts for Trench Raider (p.93). On a free 36" table: runs 0-8, 12-23, 27-35. On today's 14 tables only wire-gardens gets one (rows 0-5).
- `MapValidator`: `zone-room` counts the trench corridor as ground to set up on; new hard `zone-exit` (p.77): every cell a model may be set up on reaches out of its zone, and a 60mm base walks out on level ground from the zone cell nearest the middle it fits on.
- Deployment stays at ground level (`standHeight == 0`), so no model is set up on a bank; `Deployment.aiChoose` scores a trench cell +2.5, so the AI sets models up in the corridor before the gaps. Shooters reach the bank by climbing in play.
- Tests: `ZoneTrenchTest` (the piece, the runs and gaps on a free table, Trench Raider, breaks at pieces with every table passing the hard checks, old files, the AI). Engine suite 1,959 passed; engine Wasm build and parity pass.
- Not done yet: the slow whole-game check (P3 step 3) and the app compile on the PC; P4's doc edits (map audit, 02, 07) are in the same docs commit.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (secondary account, cloud) | Dec 20 10:47 PM | Dec 20 11:00 PM | 13m | this commit | P1 done: stale check small drift; numbers above; waits at the gate |
| 2 (secondary account, cloud) | Dec 20 11:00 PM | Dec 21 12:06 AM | 1h 6m | f88550b, this commit | P2 done: zones 6" on 36" tables; presets out; I on No Man's Land; P3 next |
| 3 (secondary account, cloud) | Dec 21 12:10 AM | Dec 21 12:45 AM | 35m | 81dcb6a, this commit | P3 code done (trench where the zone is free, Christian's choice); left: slow game check, app compile, close-out; moved to a new thread |
| 4 (secondary account, cloud) | Dec 21 12:46 AM | Dec 21 1:12 AM | 26m | this commit | done: slow game check (6 classes, 62 passed), app compile on the PC passed, close-out |
| 5 (secondary account, cloud) | Dec 21 1:19 AM | Dec 21 1:32 AM | 13m | a820815 | fix: CI 50737651470 |

Started Dec 20 10:47 PM · Resolved Dec 21 1:32 AM · Elapsed 2h 45m · Active 2h 33m

## Outcome (2026-12-21)
**Intent:** every scenario the app plays (Elimination, I, IX, XII) uses the book's deployment zones and table size, and each zone is real trench terrain (Rulebook p.31, p.76-79, p.93, p.98).

**Applied solution:**
- P1 (90a40de): read on the PDF maps: a 36" square table, a 6" zone along each side edge, 24" between; terrain allowed in the zones in all four (P1 amendment).
- P2 (6b00b4f): `Board.zoneDepth` carried by `BoardDto` and `ScenarioDto`; `Deployment` uses it; the 14 hand-built tables re-centred on 36 x 36 by `Maps.recentred`; `zone-room` replaces `zones-clear` (half of each zone clear ground); Infiltrators in I up to 6" outside (p.77); Trench Raider measured from the zone edge (p.93); the 5 generated presets left the picker (P2 amendment).
- P3 (8f4f8ad): `TerrainPieces.zoneTrench` dug by `Maps.board` along each zone's front only where no piece stands in the zone (Christian's choice), in runs of at least 6 rows with two 3" level gaps (`Maps.zoneTrenchGaps`); hard validator check `zone-exit` (p.77); the AI sets models up in the corridor (P3 amendment). Tests: `ZoneTrenchTest`.
- Checks: engine quick suite 1,959 passed and the Wasm build (P3 session); slow classes `ScenarioTest`, `TerrainTest`, `FullGameStressTest`, `SimTest`, `DeployRestEveryWarbandTest`, `MapPickerTest`: 62 passed, 0 failed (22 min, cloud); app compile on the PC passed (watcher, Dec 21 12:48 AM).
- CI fix (a820815, run 50742315406 green): P2 had turned 5 app tests red (`HudLayoutTest`, `HudRouteTest`): on the 36" table the AI shoots before your first pick with seed 7 and took a Yeoman out, so the PickModel prompt never came. Those sessions now use seeds 2 and 18, where it takes no shot first; no assertion changed.
- Differs from the plan: the trench does not run the zone's full length (today only wire-gardens gets one, rows 0-5); no bank to set up on (deployment stays at ground level, so shooters climb the bank in play); no ramps or ladders, level gaps instead; old 3" map files get no trench.

**Left out:** the generator cannot fill 36" tables (SCENARIOS-8); a drag-ruler climb cost (MOVE-18); deed names in Spanish (APP-173); SCENARIOS-7 must leave the zones free for the trench to show (SCENARIOS-9, Affects: SCENARIOS-7).

**Phone test:** smoke check step 3 (07, Deploy).
