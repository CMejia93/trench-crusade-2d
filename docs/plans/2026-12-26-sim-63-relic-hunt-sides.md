# SIM-63: Relic Hunt leans to the left side (plan)

Written against fbeaf927 (main, 2026-12-26, planning conversation). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], 1.5-2 h Active, plus about 1-2 h of games in the background (compare SIM-59: 1h 38m).
**Collisions checked (fbeaf927):** SIM-60, SIM-61: `ScenarioTasks.kt`, `markerGoals`: they wait for this one. SCENARIOS-24, 25, 27, 28: same file, new markers use what step 2 makes (their amendments say so). SCENARIOS-29: builds no table for III, none. PRs 146, 147 and the other branches: none. No item is being built.

**The lean** (right minus left, 1,200 games, same lists): Burnt Convoy -8.6% though its halves match, Crossroads -13.3%, Villa -22.7%, an empty table -2.3% (chance).

**Likely cause (from the code, not proven).** A Reliquary stands on a corner of four cells (12,6 is the corner of cells 11 and 12), but three places in `ScenarioTasks.kt` use `k.at.cell`, always the cell to its right and below:
- `markerGap`: its height is that cell's. Turned half way round it is another cell, so on a table with terrain one side's Reliquary can be out of reach where its twin is not. On an empty table all four are 0", which fits the -2.3%.
- `markerGoals`: the steps to it are counted to that cell, one fewer from the right than from the left.
- `markerGoals`, `kept`: a friend on a base of 50mm or more counts as "there" on one side only (`cheb(...) <= 2`).

## Steps
1. **Failing tests first**, in `TurnedTableTest`, on `Maps.generated.take(3)` and the Burnt Convoy with `Scenario.III` (1 and 2, 3 and 4, 5 and 6 are twins): (a) each Reliquary's height, and `markerGap` from every standing cell for bases of 25, 40 and 60 mm, equal its twin's from the turned cell; (b) the same for the steps of `markerGoals`, with a friend near and without; (c) the AI's first choice from the same place turned, as the test for Scenario I does, in Turns 1, 2 and 4; (d) `reinforcementSpots` and `aiReinforcement` turned. Write down which fail before any change.
2. **Fix in `ScenarioTasks.kt`:** `SceneMarker` gets the cells it touches (four on a corner, two on an edge, one inside a cell). Its height is the highest of them, worked out once when it is set up; `markerGap`, `MarkerView` (`InteractiveSession.kt` ~1840) and the 3D view (`HdBoard.kt` ~748) read that one height. Steps are to the nearest of its cells. `kept` is `byMarker` alone. A cache stands in the middle of one cell and does not change.
3. `relicMisfit`: also refuse a table where the four cells differ by more than 1" in height, if no table III is offered on is lost by it; else leave it and say so in the Outcome.
4. **Measure** with `build/scenarios-21/lean.sh` and `ZzLean.kt` on the PC (not in git): 1,200 games each on the Burnt Convoy and the Crossroads, new seeds. Under 5% on the Burnt Convoy: done. The Crossroads and Villa are not twins and were not built for III: report them, move no terrain.
5. **If the Burnt Convoy still leans 5% or more**, switch off one part at a time, 400 games each, run side by side: reinforcements (`deployCap` 0), the Turns 1 and 2 removals (`lasts` 0), To the Death (Morale on). Fix what the part that evens it shows, with a turned test. Nothing found after these three: stop and write a finding with the numbers. Never a bonus for one side.

Seeded games of III change; re-seed only tests of III. Other scenarios' games must not change.

**Tests:** `TurnedTableTest`, `RelicAndRaidTest`, `ReinforcementsTest`, `python tools/quicktest.py --run`, slow `ScenarioTest`, app compile. `PROTOCOL` up by one if `MarkerView` changes shape.
Commit: `SIM: SIM-63 a Reliquary is as near and as high from both sides (Rulebook p.81)`. **Phone test:** none.

## Amendment (2026-12-26, code)
Step 2's height is the **lowest** of the cells a marker touches, not the highest. On the Burnt Convoy, III's own table, Reliquaries 5 and 6 stand on the edge of a 4" wall: on top of it no base under 60 mm can come within 1" of either, at any spot the game puts it on, and these two are the only ones left in Turns 3 and 4. The lowest cell is as even for both sides and keeps what `relicMisfit` asks for, that a model can walk up to it. The book gives no height (Rulebook p.81).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
