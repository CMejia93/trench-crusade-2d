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

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
