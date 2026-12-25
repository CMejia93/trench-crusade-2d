# SCENARIOS-22: a base for every rulebook scenario, then II Hunt for Heroes and XI The High Ground (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. It also holds what SCENARIOS-23 to 28 share: the book's numbers, the readings, the order.

**Lane, model, size:** [THREAD] [Opus]. 3-4 h active in three parts (compare SCENARIOS-7, 3 h 46 min; SIM-25, 1 h 12 min).
**Collisions checked (75af02ec):** SCENARIOS-20/21 (maps by place, being planned, not pushed yet): `Maps.kt`, `TerrainPieces.kt`, `Scenario.mapId`; split below. BUILD-1/RULES-37 (campaign, being planned): `Scenario` force data; split below. Other 03 items, open PRs (146, 147, both stale) and unmerged branches: none.

## What is missing
The book has twelve scenarios (Rulebook p.76). The app plays I, IX, XII and its own Elimination. Missing: **II, III, IV, V, VI, VII, VIII, X, XI** (nine).

| Item | Scenarios | New machinery |
|---|---|---|
| SCENARIOS-22 | II, XI | rules record, secret picks, control by height |
| SCENARIOS-23 | III, VII | reinforcements, scenario ACTIONS, markers that are attacked |
| SCENARIOS-24 | IV | attacker and defender, halved Force, mine markers, random last Turn |
| SCENARIOS-25 | V | 48" table, train, carried markers, a gun anyone can fire |
| SCENARIOS-26 | VI | a neutral model with a very big base |
| SCENARIOS-27 | VIII | ichor pits, samples (uses 25's carrying and 24's halving) |
| SCENARIOS-28 | X | gas mines, gas clouds, bunkers (uses 23's reinforcements and 24's mines) |

The order is that of the campaign tables (p.51): early games need II, III, VII and XI; then IV, V, VI; then VIII and X.

## Split with the other plans
- **SCENARIOS-20/21 own the places:** layouts, terrain pieces, ground drawing, and which place each scenario uses. These plans own rules, markers and table size. A scenario needs its mandatory pieces (table below) on its table. If the place is not in `main` when a scenario is built, the thread adds the mandatory pieces to `TerrainPieces` and a plain table holding them, and SCENARIOS-20/21 replace that table later. Order, not a lock.
- **BUILD-1 owns the campaign:** its Force picker reads `ScenarioRules.force`. The Victory or Death deed (campaign only) is BUILD-1's, in no scenario here.

## The book's numbers (text and maps of p.79-97, read on the PDF)
Table and zones in inches; x from the left edge, y from the top. "36/6" = 36" square, 6" zones, 24" between.

| | Table/zones | Markers and mandatory pieces | Archetype | Turns | Morale | Infiltrators |
|---|---|---|---|---|---|---|
| II p.80 | 36/6 | objectives (18,8) (18,28) (11,18) (25,18), each on a piece, ruined buildings if there are any | No Man's Land | 5 | yes | special, not within 8" of an objective |
| III p.81 | 36/6 | reliquaries 1 (12,6), 2 (24,30), 3 (24,6), 4 (12,30), 5 (18,15), 6 (18,21) | No Man's Land | 4 | no | normal |
| IV p.82-83 | 36/6 | three trench sections 8" x 4" in the defender's zone, 1" behind its front, centred near y 5, 18, 31; mines in the 12" before that zone; no other terrain in either zone | No Man's Land | 5, 6 on a D6 of 3+ | yes | special; the attacker's within 12" of its own zone |
| V p.84-85 | 48", 12" zones, 24" between | two embankments 12" x 20", 5" high, at x 18-30, y 0-20 and 28-48; a bridge between them; wagons 4" x 8" at x 22-26, y 6-14, 20-28, 34-42; the gun on the middle wagon | No Man's Land | 5 | yes | normal |
| VI p.86-88 | 40", 6" zones, 28" between | none; the Dragon arrives in Turn 2 | No Man's Land or Trench Lines | 4, 5 on a D6 of 3+ | yes | special |
| VII p.89-90 | 36/6 | six caches the players place | No Man's Land or Decimated Ruins | 4 | yes | special |
| VIII p.91-92 | 40", 6" zones, 28" between | three pits 4" across centred at (20,7) (20,20) (20,33); no terrain within 1" of one | any of the three | 5 | yes | special, not within 6" of a pit |
| X p.94-95 | 48": attacker 10", mines 20", defender 18" | six trench sections 8" x 4", centred near x 34 and 43, y 9, 26, 42; four bunkers centred near x 34 and 43, y 17 and 33; no other terrain in either zone | No Man's Land | 5, 6 on a D6 of 3+ | yes | special; the attacker's not within 8" of a bunker |
| XI p.96-97 | 36/6 | objectives (10,10) (26,10) (10,26) (26,26) (18,18), each on a piece 5" tall or more, 3" apart, the middle one tallest, sides crossed as Open terrain | No Man's Land or Decimated Ruins | 5 | yes | special, not within 3" of an objective |

## Readings (ours, where the book is silent or at odds; record each in `docs/rules-audit-v1.1.md`)
- **II, how many objectives (the book contradicts itself):** the text says the first three terrain pieces cover the objectives, the map has four white crosses. Four, as on the map (Christian, 2026-12-25).
- **V:** the printed distances leave 12" for each zone on a 48" table, though the drawing shows them narrower.
- **VI and VIII:** no table size is printed. 28" between the zones and 6" zones like the others make 40"; VIII's 12" + pit + 12" also gives a 4" pit.
- **Archetype by roll-off:** the player picks the table, as today.

## Part 1: the base (about 1.5 h)
1. `ScenarioRules` (new file `sim/ScenarioRules.kt`): one `@Serializable data class` with defaults, held as `Scenario.rules` and sent whole in `ScenarioDto`, so later items add a field in one place. Fields now: `force` (roles or not; all ELITE models first; who halves; Field Strength), `infiltratorGap` (inches from an objective), `nearVp`, `controlByHeight`, `secretPicks`. `Scenario`'s copies (`withMap`, `onOneTable`) pass it on.
2. State that a scenario needs goes in one holder, `GameState.scene` (`SceneState`), not in loose fields. Rules go in `sim/ScenarioPlay.kt` as extensions, called from `Deployment.run` (after deployment), `startOfTurnTasks`, `endActivation`, `endTurn` and `endOfGame`.
3. Table size from the scenario: `misfit` also refuses a table of another size or zone depth, with its text in both languages.
4. `AppState.SCENARIOS` becomes `Scenario.all`, in the book's order. `ScenarioBrief` gets lines for the new fields and pages for the new deeds. `PROTOCOL` goes up by one.
5. AI: `aiObjectiveValue` asks `scene` for its goals (cells and their worth), so each scenario only lists goals.

## Part 2: II Hunt for Heroes (about 1 h)
- After deployment each side picks in secret up to three enemy ELITE models as Marks and one friendly ELITE as its Asset: a `ChoiceCard` for a player; the AI takes the three worth most and, as Asset, its ELITE model that is safest. A side sees only its own picks until they are revealed, online too (as `hiddenCharges`).
- Each Turn: 1 VP for each objective within 1" of one of its models, and 1 VP for each it controls. At the end: 2 VP for each Mark Out of Action, 3 VP if its Asset is not.
- Deeds (1 VP each): Death From Above, High Risk High Reward, Kill their Leaders, Linebreaker, Sharpshooter (its code is in `GameAttacks`). The app reveals a pick when its deed is met.

## Part 3: XI The High Ground (about 1 h)
- After deployment each side picks its top priority objective in secret. 2 VP a Turn for each objective controlled; 1 VP for each enemy taken Out of Action with a Diving Charge; at the end 3 VP for controlling its own top priority and 3 for the opponent's.
- Control: with both sides on a piece, the side with the higher model holds it, whatever the numbers; at equal height, the greater number.
- The five pieces' sides are crossed as Open terrain: a cell flag read by `climbs` and `falls`, only for these pieces.
- Deeds: Back to the Mud, Castle Raider, Death From Above, Down with You, King of the Hill.

## Tests
`ScenarioTest`: one test for each rule above, citing its page. `ScenarioBriefTest`, `TwoLanguagesTest`, the protocol round trip, and the slow whole-game classes over II and XI. App compile and `:app:testAndroidHostTest`. Then `:engine:compileKotlinWasmJs`.
Smoke line (07, replacing one if A is full): start II and XI, make the secret picks, see them kept from the opponent and scored at the end.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Thread, Opus | 2026-12-25T16:57:00-05:00 | 2026-12-25T17:52:00-05:00 | 55m | 84194556, 54cb874d (PR 255) | done, all three parts |

## Outcome (2026-12-25)
- **Intent:** a base every rulebook scenario can use, and the first two of the nine missing ones, II Hunt for Heroes and XI The High Ground.
- **Applied solution** (PR 255: 84194556, 54cb874d):
  - Base: `sim/ScenarioRules.kt` (`Scenario.rules`, sent in `ScenarioDto`; protocol 14, matches from 8 on still open) and `sim/ScenarioPlay.kt` (`SceneState` in `GameState.scene`, the secret picks, near-objective and end-of-game VP, the deeds, and `goals`, what the AI wants to stand on). `misfit` refuses a table of another size or without the pieces a scenario asks for, and the setup screen now gives that reason. `force` is recorded for BUILD-1; no match reads it yet.
  - II and XI in `Scenario.all`, each on a plain table with its mandatory pieces (`Maps.brokenManors`, `Maps.fiveSummits`, in `Maps.scenarioTables`), as the plan's split says; SCENARIOS-21 gives them places.
  - Secret picks: `ViewState.picks` and `picksTheirs`. A side sees its Marks (◎) and Asset (★) on the models and in the Glorious Deeds window; the opponent only what was revealed.
  - Tests: `HuntAndHighGroundTest` (one per rule, with its page), whole games of both in `ScenarioTest` (slow), both over the line in `LoopbackMatchTest` (slow), `DeedsTableTest`.
- **Differences from the plan:** the tests of the rules are in their own class, not in `ScenarioTest`. Handholds cost the movement of their height, like a ladder, so more than `climbs` and `falls` reads them. Death From Above no longer scores when the Fall, not the attack, took the enemy out (p.78), which changes IX too. A saved table that is not 36" with 6" zones now plays Elimination only.
- **Left out:** SIM-60 (finding), the AI does not try for the deeds of II and XI. Victory or Death is BUILD-1's.
- **Phone test:** smoke check, step 2.
