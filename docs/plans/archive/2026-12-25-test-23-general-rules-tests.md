# TEST-23: a test for the 13 general rules that have none (plan)

Written against 4fb08465 (main, 2026-12-25, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], cloud or PC, one commit, about 1 h. No book needed.
**Order:** any time; tests only, no game changes.
**Collisions checked (4fb08465):** SIM-59 and MOVE-22 touch other test classes; RULES-30 to 35 add to `tools/rule-tests.json` later and rebase.

A general rule counts as tested only when `tools/rule-tests.json` names its test: `"general/<name>": "Class.test name"`. New tests go in a new class `GeneralRulesTest` (`engine/src/test/kotlin/tc/engine/sim/`), the deeds in `DeedsTest` with its helpers (`game`, `shoot`, `strike`, `sixes`). Test names carry the page. If the engine turns out wrong, do not change it: a finding in 06, and the test stays out.

| Rule | Where the engine has it | What to test |
|---|---|---|
| Determining the Initiative (p.16) | `startTurn`, `initiative = when` | fewer ACTIVE models hold it (Down ones do not count); equal numbers: the higher D6, and a tied roll is rolled again. `RulebookV11Test.theSideWithTheInitiativeCanLetTheOpponentActivateFirst` has only the first half |
| FEAR (p.25) | `Resolver.kt:170` | -1 DICE on a Melee Attack against it; none if the attacker has FEAR or NEGATE FEAR; none on a Ranged Attack |
| FUMBLE (p.25) | `GameAttacks.kt:447, 724` | two 1s with such a weapon: the FUMBLE result and what follows it there; the same dice with another weapon: a plain miss |
| GAS (p.25) | `GameAttacks.kt:964` on | a hit whose Injury Roll has no effect still places 1 Blood Marker; none with NEGATE GAS |
| SHOTGUN (p.27) | `Resolver.kt:148` | no -1 DICE at Long Range; a rifle has it; the rest of what the block does with `shotgun` |
| Equal Victory Points Are a Draw (p.78) | `endOfGame` | last Turn, equal VP: `over`, `winner` -1 |
| Bloodletting (p.79) | `GameAttacks.kt:1018` | the attack that brings an enemy to 6 Blood Markers; not at 5, not one already at 6 |
| Hold Your Ground (p.79) | `GameTurns.kt:822` | the first side to pass a Morale Check; the second side does not get it |
| Lord of War (p.79) | `GameAttacks.kt:933` | 2 enemies Out of Action in melee in one Turn; not over two Turns |
| Resist and Bite (p.79) | `GameAttacks.kt:932` | a model that began its Activation Down takes an enemy Out of Action |
| Elite Hunter (p.93) | `GameAttacks.kt:934` | the second ELITE one model takes Out of Action, not the first |
| No Escape (p.93) | `GameMovement.kt:1271` | a charge that arrives at an enemy it had no Line of Sight to; not one it saw |
| Reaper (p.93) | `GameAttacks.kt:935` | the third enemy one model takes Out of Action, not the second |

For the deeds use `Scenario.I` (the four of p.79) and `Scenario.IX` (the three of p.93), never `SKIRMISH`: Elimination loses its deeds with SCENARIOS-19.

**Check:** `python3 tools/rule_tests.py --no-map` says 0 none; the two classes pass; `python tools/test_rule_tests.py`.
Commit: `TEST: TEST-23 the 13 general rules without a test have one`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| code thread (cloud, with BUILDER-31) | 2026-12-25 00:02 Lima | 2026-12-25 00:20 Lima | 18m | a814166 | done |

## Outcome
The 13 rules have their tests in `GeneralRulesTest` (deeds too, in Scenario.I and IX rather than `DeedsTest`, as SCENARIOS-19 takes them out of Elimination); no rule turned out wrong. `tools/rule_tests.py --no-map`: 808 rules, 0 none. Full quick suite: 2,560 tests.
