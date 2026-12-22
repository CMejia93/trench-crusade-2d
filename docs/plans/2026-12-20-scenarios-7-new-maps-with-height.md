# SCENARIOS-7: new tables with real height and protected objectives; the 19 old tables removed (plan)

Written against 01b1a74 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 5-8 h Active in five parts, a gate after P1. It covers map design, the generator, removing tables that tests and saved setups use, and AI checks on the new tables. Compare SCENARIOS-3 (14 tables re-laid: 21 min) and the map work in `docs/map-audit-v1.1.md`. Designing tables from scratch, with levels, takes longer.

## Christian's choices (2026-12-20, this planning conversation)
- "Redesign the maps with more height: real platforms to fight on, and protection around the objective points. Remove the old maps."
- **Which tables go:** all 19: the 14 hand-built tables (`Maps.handBuilt`) and the 5 generated "No Man's Land" presets. **The generator stays**, and its presets are built again from the new pieces with the same rules for height and objectives.
- **How many new tables:** about six hand-built tables, two for each book archetype (No Man's Land, Decimated Ruins, Trench Lines; Rulebook p.32).
- **Platforms:** solid platforms now (bastions, gun decks, scaffold towers, ramparts, 3"-6" high, with flat tops, sheer sides, ladders and stairs). Catwalks and bridges with room underneath come later: MOVE-17 (backlog) adds two levels per cell, and its P7 adds them to these tables. "Ship solid first, catwalks after."
- **Objective protection:** mixed, a different kind per objective: a sandbag ring with gaps, a raised redoubt with a parapet, and inside a ruined building (the barracks or a hall). SCENARIOS-6 (backlog) builds these pieces.

## The rules (P1 reads the pages again)
- p.29, Golden Rules: "More Is More" (lots of terrain), and "Two (or More) Levels": at least two levels on every table.
- p.30: raised ground up to 12" across and 6" high; steep sides over 3" are climbed. p.31: trenches are 2"-4" corridors between raised ground 2"-4" high.
- p.32, archetypes: **No Man's Land** needs at least two of each: Dangerous, Difficult, landmarks, raised ground, ruined buildings, smoke, trenches (a piece over 8" counts as two). **Decimated Ruins** needs at least six ruined buildings. **Trench Lines** needs trenches running from one edge to the opposite edge, set up first.
- Which archetypes each scenario allows: I (p.79), IX (p.93; p.91 lists all three), XII (p.97-98), and Elimination (the app's own scenario; use the nearest book scenario's rule). P1 reads each page.
- p.77, Blocking Terrain: every model must be able to leave its zone and reach every Marker. Table sizes and zones come from SCENARIOS-5 P1.

## Today (01b1a74)
- `Maps.kt`: 14 hand-built `MapLayout`s (~62-430) in `handBuilt` (~436), 5 `generatedPresets` (~445), `defaultNoMansLand`, `all`, `byId`, `madeFor`. `Scenario.kt` ~72-95: Elimination plays on `village`, I on `defaultNoMansLand`, IX on `trenchLine`, XII on `highlands`.
- `MapGenerator.kt`: profiles (~10-45), five objective halls placed first (~123-165), major, cover and lane-breaker pools (~172-279), `withLevels` (~286). `MapValidator.kt` checks reach per base size, openings and levels.
- Tests that name old tables: `MapsTest`, `MapGeneratorTest` (golden table `src/test/resources/maps/golden-nml-broken-halls.txt`), `DashCellsTest`, `SetupStateTest` (app), and a few that use `Maps.village`, `Maps.trenchLine`, `Maps.highlands`, `Maps.artilleryPark` or `Maps.noMansLand` (`tools/grep.sh -l "Maps\.<name>" -- engine/src/test app/src/test`). `src/test/resources/maps/no-mans-land-v1.json` is a migration fixture for `MapIo`, so it stays.
- Map names and blurbs are catalog keys (`map.*`, APP-64) with Spanish names in `names.es.json`. `SetupMemory` saves the map id of the last setup (`setup.map`).

## Parts
- **P1, the designs (about 1.5-2 h), then a gate.**
  1. Read the pages above, and SCENARIOS-5's P1 amendment for table sizes and zones. Write the brief for the six tables in an amendment to this plan: the archetype, the scenarios each serves, the scene in a line, where the platforms are and how high, how each objective is protected (each table uses at least two kinds), the lanes of fire, and where MOVE-17 P7 will later put catwalks or bridges (leave the gaps between platforms open for them).
  2. **Height targets on every table:** at least two raised levels (p.29), one of them 3" and one of 5"-6". At least three platforms whose flat tops fit a 60 mm base and two more models (by MOVE-6's standing rule). Every platform is reached by stairs, a ramp or a ladder, and some only by climbing. Tables stay point-symmetric, as today, so the sides are fair.
  3. A top-down PNG of each table (heights shaded, pieces outlined, objectives and zones marked), made from the `MapIo` JSON by a short script, plus `Render`'s text map.
  4. **Gate:** Christian approves the six designs (`build/scenarios-7/`, or `/mnt/project-files/scenarios-7/` in a cloud thread). He may cut, swap or rename tables.
- **P2, build the tables (about 1.5-2 h).**
  1. Failing tests first (`MapsTest`): each new table passes `MapValidator` for every base size; has the levels and platforms of P1's targets; has every objective protected by a piece within 1" of its marker (or the marker on or in the piece), with at least two kinds on the table; meets its archetype's piece counts (p.32); and every model can leave its zone and reach every marker (p.77).
  2. The six `MapLayout`s in `Maps.kt`, with their `map.*` texts in English and Spanish (names marked for Christian to review). `Scenario`'s default table for each scenario becomes a new one. Add new validator checks: "has two levels" and "objectives protected", soft or hard as P1 decides.
- **P3, remove the old tables (about 1 h).**
  1. Delete the 14 hand-built layouts and the 5 presets, with their catalog keys and Spanish names. A saved setup or a quick match that names a removed id falls back to the scenario's default table, with no crash (test in `SetupStateTest` and an engine test for `Maps.byId` callers).
  2. Move every test that used an old table to a new table or to a bare test board (`Board(w,h,cells)`), keeping what it checked. Where a test pinned seeds to see an event on an old table (as `SkirmisherPromptTest` did), pick new seeds and give the reason in the Outcome.
- **P4, the generator (about 1-1.5 h).**
  1. The profiles require the same as P2: two levels with platforms, objectives protected by a mix (sandbag ring, redoubt, ruined building), and the new pieces in the pools (SCENARIOS-6). The objective halls placed first become a random pick of the three protections, placed point-symmetrically.
  2. New presets (about five, named and seeded anew) replace the old ones. Regenerate the golden table for the new default preset. `MapGeneratorTest` passes on 60 seeds; report cover, sight blockers and the share of the table above ground, before and after.
- **P5, the AI and the close (about 1 h).**
  1. The AI uses the height: shooters take platforms with sight (Elevated Position), others the protected objectives. Run the slow whole-game classes on the new tables (`docs/testing.md`). Games finish with the usual spread of results; report any lean in the Outcome.
  2. `docs/map-audit-v1.1.md` describes the new tables and the generator's new rules. In 07, replace the smoke check's map line ("pick each new table; platforms reachable; objectives protected"). The Guide or README text that names old tables is updated.

## Tests to run
`python tools/quicktest.py --run` after each part. The slow classes that play whole games and the map classes (`MapPickerTest`, `ScenarioTest`, `PlacementScanTest`) in P2-P5. The app compile and `:app:testDebugUnitTest` in P3.

## Order and locks
- ⛓ waits for SCENARIOS-5: it sets the table sizes and digs the zones as trenches in `Maps.board` and the generator, the same code and data these tables are built on.
- ⛓ waits for SCENARIOS-6: its pieces (masonry walls, barracks, statues, sandbag rings, the redoubt) and climbable walls are what these tables are made of.
- SIM-24 and BUILDER-22 replay games on today's tables, and they run first (higher in 03).
- MOVE-17 P7 later adds catwalks and bridges to these tables.

Commits: `SCENARIOS: SCENARIOS-7 P2 six new tables with platforms and protected objectives (Rulebook p.29-32, p.77)`, `SCENARIOS: SCENARIOS-7 P3 the 19 old tables removed`, `SCENARIOS: SCENARIOS-7 P4 generator presets with height and protected objectives`.

## Amendment (2026-12-21, code thread, P1: the six designs)
Read again: Rulebook p.29-32, p.77, p.79, p.91, p.93, p.97-98. Corrections to "The rules" above: p.91 and p.97 are other scenarios (Ichor Pits; XI, high ground); IX is Trench Lines (p.93); XII (p.98) lets the roll-off winner pick any of the three archetypes, and so does Elimination (nearest: XII). Only I places markers; IX's Trench Raider is met on every table by the zone trenches (SCENARIOS-5 P3), since every new table keeps its zones free (SCENARIOS-8, SCENARIOS-9; Christian, 2026-12-21). The designs are built as real `MapLayout`s in a probe (not committed; `/mnt/project-files/scenarios-7/tools/S7ProbeTest.kt`), checked by `MapValidator` and rendered as top-down and 3D sheets (`/mnt/project-files/scenarios-7/tables-1..3.png`, text maps beside them). Each passes every hard check but `objective-pieces` and `objective-access` (below). All six: 36" square, pieces only in the 24" strip, five objectives (the middle one central, two half-turn pairs near the book's spots, p.79), point-symmetric, every piece 12" or less.

| # | Table (id) | Archetype | For | Platforms (flat top of 16+ cells with room for a 60mm base) | Objectives (protection) |
|---|---|---|---|---|---|
| 1 | Gallows Redoubt (`gallows-redoubt`) | No Man's Land | I (default), Elimination | bastion 6" x2, scaffold tower 5" x2, gun deck 3" x2, redoubt 3" | middle a redoubt; quarters a 7" sandbag ring, a ruined chapel |
| 2 | Cinder Shelf (`cinder-shelf`) | No Man's Land | I, XII | rock shelf 6" x2, rock stack 5" (climbed only) x2, gun deck 3" x2, redoubt 3" x2 | middle a ruined hall; quarters a redoubt, a 5" sandbag ring |
| 3 | Barracks Row (`barracks-row`) | Decimated Ruins (8 ruins by p.32's count) | XII (default), Elimination | scaffold tower 5" x2, gun deck 3" x2 (barracks floors 3", 12 cells) | middle inside a 10" x 8" guildhall; quarters on a barracks' upper floor, a 7" sandbag ring |
| 4 | Shattered Abbey (`shattered-abbey`) | Decimated Ruins (6) | Elimination (default), XII | bell-tower base 6" x2, fallen spire 5" x2, gun deck 3" x2, altar dais 3" | middle the altar dais (a redoubt); quarters inside a chapter house, a refectory |
| 5 | Forward Saps (`forward-saps`) | Trench Lines | IX (default), XII | bastion 6" x2, scaffold tower 5" x2, redoubt 3" x2, trench banks 3" | middle inside a dugout ruin; quarters a 5" sandbag ring, a redoubt (2"-3" in from the book's spots, where the trench runs) |
| 6 | Crossing Saps (`crossing-saps`) | Trench Lines | IX, Elimination | bastion 6" x2, scaffold tower 5" x2, gun deck 3" x2, junction banks 3" | middle a command post at 3" inside the trench junction; quarters a 5" sandbag ring, a ruined pumphouse |

- **Scenes, lanes and MOVE-17 gaps:** in the sheet's notes per table (longest open lane 20"-23" on every table; bridge spans of 1"-4" left open between platforms, listed per table for MOVE-17 P7).
- **New pieces for P2** (`TerrainPieces`, from the probe): `bastion(w, d, top)` (raised ground, stair on one side, ladder, 1" sandbag parapet with a gap), `gunDeck` (3", ramp, parapet, wrecked gun), `scaffoldTower(n, top, ladders)` (solid until MOVE-17; without ladders it is climbed only), `trenchV(len, corridor, bank, joinTop)` (a trench running north-south; a joined end steps to 2" so the join is one 1" crossing row, not a flat 1" landing) and `junction()`. `trenchV` and `junction` need a section column for Trench Raider, as `sectionRow` gives horizontal trenches.
- **Validator for P2:** `objective-pieces` (ruined building of 20+ cells) becomes "objectives protected": the marker on or in a sandbag ring, a redoubt or a ruined building, at least two kinds per table, hard. `objective-access` counts entrances per kind: a ring's gaps, a redoubt's ladders and gaps, a ruin's doors and breaches (today a ring's rim is one entrance cluster and a redoubt's sheer sides none). `trench-width` measures a junction's cross-saps across their own run (Crossing Saps reads 6" today). `footprint-range` leaves out the zone trenches (they are a third of every table). "Has two levels" is hard (a 3" level and a 5"-6" one).
- **Gate:** these six designs, for Christian to approve, cut, swap or rename.
- **Gate feedback (2026-12-21, 6:30 AM):** "trenches should go underground in order to cover models from enemy fire"; Christian chose to dig them in the rules too (decision card, 6:33 AM). Scope (6:35 AM): only the trenches in the combat strip; the zone trenches stay table-level corridors between raised banks (Rulebook p.31). **Gate approved** (Christian, "OK", 6:37 AM): the six layouts as designed; P2 starts once SCENARIOS-10 is planned and done. Finding SCENARIOS-10 (needs a plan): P2 waits for it. The designs' layouts stand; their trench pieces change with it.

## Amendment (2026-12-21, SCENARIOS-10)
SCENARIOS-10 (backlog, `docs/plans/2026-12-21-scenarios-10-dug-trenches.md`) digs the strip's trenches 3" below the table, with no banks, and runs before P2 (⛓ in 03). What changes here:
- **P2 pieces:** `trenchV` and `junction` are built from SCENARIOS-10's dug pieces (`dugTrenchV`, `dugBend`, `sectionCol` for Trench Raider), not as 0" corridors between 3" banks. The zone trenches are unchanged.
- **Forward Saps and Crossing Saps** lose their "trench banks 3"" and "junction banks 3"" from the platform list; both keep the other platforms in the P1 table, so the height targets (a 3" level and a 5"-6" one, three platforms) still hold. Crossing Saps' command post becomes a redoubt standing at table level between the dug cross-saps (3" top, ladders from the table), still the middle objective's protection.
- **Lanes:** the banks no longer block sight at table level along the trenches. P2 measures the longest open lane on the two Trench Lines tables again and, if it grows past P1's 20"-23", adds cover (sandbag lines with gaps, wrecks) beside the trenches.
- **Validator:** P2 builds on SCENARIOS-10's `trench-present`, `trench-width` and `trench-dug` checks; its own `trench-width` fix for the junction's cross-saps (above) still applies.

## Amendment (2026-12-21, SCENARIOS-11)
SCENARIOS-11 (done, 08; `docs/plans/archive/2026-12-21-scenarios-11-zone-trench-at-the-edge.md`, Christian's ask to make the whole 6" zone playable) runs before P2 (⛓ in 03). `Maps.board` then builds every book-zone table 38" wide: a 1" outer rim on the left and right that no model enters, the 6" zones and the 24" strip inside it; the zone trench is a 3" corridor along the rim and a 3" bank models may set up on. What changes here: nothing in the six layouts (`MapLayout` stays 36" wide and the rim is added at build time; they keep the zones free, and the 24" strip and the objectives stay where they are relative to the battlefield); P2's tests read positions on the board through SCENARIOS-11's battlefield helpers (board x = layout x + 1); P2's validator runs and sheets show the rim and the new zone trench, and P5's AI check sees models set up on the bank.

## Amendment (2026-12-21, SCENARIOS-12)
SCENARIOS-12 (backlog, runs first; `docs/plans/2026-12-21-scenarios-12-full-6-inch-zone-corridor.md`, Christian's ask that the whole 6" zone be trench corridor, his choice of a 1" parapet between each zone and No Man's Land) runs before P2 (⛓ in 03). `Maps.board` then builds every book-zone table 40" wide: 1" rim, 6" corridor (all TRENCH at 0"), 1" parapet (3" high, level at the gap rows), 24" strip, and the same mirrored. What no longer holds from the SCENARIOS-11 amendment: "board x = layout x + 1" is +1 in the near zone, +2 in the strip, +3 in the far zone (read positions through SCENARIOS-12's helpers); models set up anywhere in the 6" corridor, not on a bank (P5's AI check). The six layouts still need no change (`MapLayout` stays 36"); small scatter (at most 2" x 2", 2" high) may stand in a zone without breaking its trench, larger pieces still break it (finding SCENARIOS-9). The validator gaps noted for P2 that SCENARIOS-12 closes: `trench-width` reading a zone trench, `footprint` counting zone trenches and the parapet. (SCENARIOS-12 Outcome: the parapet is out of every count and `trench-width` skips zone trenches, but `footprint` still counts the zone trenches: finding SCENARIOS-13, a soft score.)

## Amendment (2026-12-21, code, P2)
- **Scenario defaults move to P3.** Switching each scenario's own table to a new one (P2 step 2) shifts 11 seeded tests that ran on the old default tables (`SplitMoveSessionTest`, `GhostPathSessionTest` x2, `NoMansLandTest.objectivesAreStandable`, `TerrainTest` IX trenches, `DeploymentTest` x2, `LogEntryTest`, `DragSessionTest`, `InfiltratorObjectiveTest`, `ExplainTest`, `DefuseMinePromptTest`). P3 moves those tests anyway, so P3 step 1 now also sets the defaults (Elimination: Shattered Abbey, I: Gallows Redoubt and `Maps.defaultNoMansLand`, IX: Forward Saps, XII: Barracks Row) and re-seeds them. P2 adds the six tables to the picker (`Maps.newTables`, after the old ones in `Maps.all`).
- **Validator as built:** `objective-pieces` became `objectives-protected` (hard: a ruin of 20+ cells, a marker on raised ground of 3"+, or inside a sandbag ring) and `objective-protection-kinds` (two kinds on a table of 3+ objectives); `two-levels` (a flat 2" x 2" level at 3"-4" and one at 5"+). Those two are hard only under `MapProfile.strictTables` (the new tables, through `MapProfile.forLayout`), warnings elsewhere: the old tables, bare test boards and the generator's 43" x 37" profile would fail them. P4 turns `strictTables` on for the generator's new profiles. `objective-access` counts only doors, gaps and breaches (cells with no obstacle) and ladders (MOVE-5). `trench-width` reads each cell's largest all-trench square, one width per position along the trench. `footprint` is left to SCENARIOS-13 (finding): the new tables read 61-67%, a warning.
- **Layout changes, no design change:** Barracks Row's 7" ring has a third gap (north): its east gap faced the barracks' wall, one way in. Cinder Shelf's rock stack moves 1" (to 17,10): it touched the redoubt's parapet and was reached by a 1" step, not only climbed (the shelf-to-stack span for MOVE-17 is now 5"). Crossing Saps' command post is reached by ladders from the trench floor (the cross-saps ring it). Cinder Shelf's L-shaped rubble is named "Rubble corner" (a "Rubble heap" shares its Spanish name with the "Spoil heap"). Longest open lanes on the Trench Lines tables: 23" (Forward Saps), 22" (Crossing Saps), within P1's 20"-23", so no cover added.
- **Tests:** `MapsTest.everyWalkableCellIsReachableWithoutClimbing` and `PlacementScanTest` (p.19) take ladders as a way up and leave out climbed-only blocks of raised ground (a rock stack: Christian, 2026-12-20).

## Amendment (2026-12-21, code, P3)
- **Removed:** the 14 hand-built layouts, the 5 `nml-*` presets and the re-centred legacy No Man's Land, with their 42 `map.*` keys and 19 Spanish names. `Maps.all` is the three generated boards (43x37, 36, 48) and the six new tables. `Maps.noMansLandObjectives` is the book's five spots (`Maps.BOOK_OBJECTIVES`) placed on Gallows Redoubt. A setup or quick match naming a removed id shows the scenario's own table (`Setup.ownMap`, `QuickMatch`; fallback Shattered Abbey).
- **Tests moved to a bare 36" table** (`Scenario.I.withMap(MapLayout("bare", ...))`), same seeds, because they check movement or the log, not a table: `SplitMoveSessionTest`, `GhostPathSessionTest` x2, the first `DragSessionTest`, `LogEntryTest`, `ExplainTest` x2, `InfiltratorObjectiveTest`'s first test. On the new tables the zone parapet blocks sight at the start and the zone is all trench (no open line); the path test also met a jump cost below the leg's length (finding MOVE-19). `InfiltratorObjectiveTest` on Gallows Redoubt: the term lands the infiltrator farther (194 summed inches with it, 180 without), the cover round each objective pulls both; P5 weighs the term on the new tables.
- **Re-seeded or changed:** `DefuseMinePromptTest` seed 3 to 4 (seed 3 no longer walks onto the mine on Shattered Abbey). The bound-Dash test walks the pilgrim out of the trench once before it looks for a Dash. `DeploymentTest`, `TerrainTest` IX, `NoMansLandTest`, `ZoneTrenchTest`, `ScenarioZonesTest`, `DashCellsTest`, `MapsTest` and `MapGeneratorTest` now name the new tables (Forward Saps for IX's sections, 12 of them, 6 raided per side).

## Amendment (2026-12-21, SCENARIOS-9)
Nothing left to do for the tables: P2 and P3 keep every zone free of pieces, so the zone trench runs on every row, and their exit checks use the hard `zone-exit` rule. SCENARIOS-5, 6, 10, 11 and 12 are done, so P4 and P5 wait for nothing. P4's generated tables follow the same rule: no piece in a zone, except small scatter (at most 2" x 2", 2" high).

## Amendment (2026-12-21, SCENARIOS-8)
Written against 40e3855. P4 is also the fix for the generator that lost its presets when the zones became 6":
- It works on `MapProfile.SQUARE_36` (`MapGenerator.kt` 11-53): the 24" strip between the zones, with SCENARIOS-6's pieces sized for that strip, and `strictTables = true`. `build` (121-302) places nothing in a zone.
- First count how many of 60 seeds pass today and which check fails most, then tune that (piece count, spacing, protections), not the checks.
- The new presets come back to the map picker only if at least 50 of 60 seeds pass within the attempts allowed. If tuning does not get there, leave the generator out of the picker, say so in the Outcome and stop: the six hand-built tables are enough.
- The old No Man's Land and its objective half an inch off the middle are gone (P2, P3).
- Run SCENARIOS-13 (finding, `[QUICK]`) first: until then the footprint score counts the zone trenches and reads high.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (secondary account, cloud thread) | 2026-12-21T06:09-05:00 | 2026-12-21T06:30-05:00 | 21m | (this docs commit) | P1 done; stopped at the gate; stale check: drift expected from SCENARIOS-5 and SCENARIOS-6 (both waited on) |
| 1 (continued) | 2026-12-21T06:30-05:00 | 2026-12-21T06:40-05:00 | 10m | (this docs commit) | gate feedback: combat-strip trenches underground in the rules (zone trenches unchanged); finding SCENARIOS-10; paused (⚠ in 03) |
| 1 (continued) | 2026-12-21T06:37-05:00 | 2026-12-21T06:40-05:00 | 3m | (this docs commit) | gate approved ("OK", 6:37 AM); P2 waits for SCENARIOS-10 |
| 2 (secondary account, cloud thread) | 2026-12-21T11:15-05:00 | 2026-12-21T11:50-05:00 | 35m | f941a36, (this docs commit) | part: P2; amended; stale check: small drift |
| 3 (secondary account, cloud thread) | 2026-12-21T12:28-05:00 | 2026-12-21T12:56-05:00 | 28m | 32392af, (this docs commit) | part: P3; amended; finding MOVE-19; stale check: no drift |
| 3 (continued) | 2026-12-21T13:11-05:00 | 2026-12-21T13:14-05:00 | 3m | d0092d3, (this docs commit) | CI fix: run 480 failed `HudRouteTest.actOpensTheSpellSheetAndFoldingItClosesIt` (no target for Laying on of Hands on the new default table) |
