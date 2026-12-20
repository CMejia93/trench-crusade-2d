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

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
