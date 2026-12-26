# SIM-60, SIM-61: the AI plays for the deeds and markers of II, III, VII and XI (plan)

Written against fbeaf927 (main, 2026-12-26, planning conversation). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], one sitting: SIM-60 1.5-2 h, SIM-61 1.5-2 h, plus games in the background.
**Order:** ⛓ both wait for SIM-63: `markerGoals` and III's measured sides. SIM-60 first; SIM-61 uses its helpers.
**Collisions checked (fbeaf927):** SIM-63: locked. SCENARIOS-24 to 28: `Ai.kt`, `ScenarioPlay.kt` `goals`, ordered; they add their own goals beside these. SCENARIOS-29: its even-sides games in II and XI use this AI, so it runs after SIM-60. PRs 146, 147 and the other branches: none.

**Today:** the AI weighs a kill by the model's worth (`HeuristicAi.value`) and a place by `goals`. A Victory Point is 12 in both. Nothing adds what a kill or a place scores in these scenarios, so only Kill their Leaders and Back to the Mud were ever scored in 60 games each.

## SIM-60: II Hunt for Heroes and XI The High Ground (Rulebook p.80, p.97)
1. **What a kill scores:** `GameState.sceneKillWorth(a, w, t, dive): Double` in `ScenarioPlay.kt`, beside `sceneKill` and with its conditions: 12 for each VP. II: a Mark (`markVp`), the Asset killing a Mark (High Risk, High Reward). XI: a Diving Charge (`diveVp`), Down with You, Castle Raider. Death From Above and Sharpshooter where the scenario has them. A deed the side has already counts 0. `HeuristicAi.attackValue` adds it times the chance of Out of Action.
   Do not count a Mark twice: first find where its worth comes from today and move it here.
2. **Linebreaker (II):** in the last two Turns `goals` gives the Asset, if it did not infiltrate, the enemy Deployment Zone as a goal: 12 for the deed, less `assetVp` x 12 x the chance to lose it there (the AI's own `exposureAt` over its worth, at most 1). Not when it cannot get there in the Turns left.
3. **XI:** a shooter on an objective needs no new goal: step 1's Down with You draws the shot.
4. **Secrets:** the AI reads only its own side's `marks`, `asset` and `priority`, and what the other has revealed. A test: changing the player's picks changes none of the AI's choices.

## SIM-61: III Relic Hunt and VII Supply Raid (Rulebook p.81, p.89-90)
1. **III, kills:** `sceneKillWorth` also counts Protect the Relic (the target within 1" of a Reliquary) and Blood Sacrifice (the attacker has two kills).
2. **III, claims:** Relic Hunter adds 12 to another Reliquary for a model that has claimed one. Implacable Control adds 12 to staying by 5 or 6 for a model with one or two Turns running, if Turns are left for three. Past `claimMax` in Turns 1 to 3 a further claim is worth only what it denies: 6.
3. **III, more models claiming:** first print, for 60 games, how many models a side end each Turn within 1" of a Reliquary, and what the others do. If shooters hang back with no target, give a model with nothing better the nearest unclaimed Reliquary; else leave it.
4. **VII, the attacker:** a HEAVY gun's cache goal counts from any cell in range that sees the cache, not only beside it, so it goes where it can fire; its shot at a cache already competes by `markerWorth`.
5. **VII, the defender:** each cache still standing wants one defender, the nearest free one, at 12 x (`cacheKeptVp` + `cacheVp`), more when an attacker can reach it next Turn. With exactly three left add 12 for Save the Supplies!. Stop Them! goes into `sceneKillWorth`.

## Measure (each item)
`HeuristicAi` gets a switch, as `heightPull` has, off only for comparison. 400 games a scenario, new AI against old, sides and lists balanced, the scenarios run side by side: the new one wins at least 48% in each scenario it changes, and each deed named here is scored by it at least five times in 400. Below 48%: halve the weight that costs it, twice at most, then leave that part out and say so. Time a Turn before and after: at most 5% slower.

**Tests:** `ScenarioDeedAiTest`, one position for each part, failing first (the Asset walks into the zone; the shot at the Mark over the dearer model; the defender goes to the bare cache); step 4 of SIM-60; `HuntAndHighGroundTest`, `RelicAndRaidTest`, `TurnedTableTest`; `python tools/quicktest.py --run`, slow `ScenarioTest`. Games of I, IX, XII and Elimination must come out as before, dice included (IX has Death From Above: leave IX out).
Commits: `SIM: SIM-60 the AI plays for the Marks, the Asset and the deeds of II and XI (Rulebook p.80, p.97)`, `SIM: SIM-61 the AI plays for the relics and caches of III and VII (Rulebook p.81, p.90)`. **Phone test:** none.

## Amendment (2026-12-26, code)
- **Linebreaker (SIM-60, step 2):** the risk in the enemy's zone counts only as far as it is greater than where the Asset stands now. With the full risk the goal was almost never worth anything.
- **Secrets (SIM-60, step 4):** `goals` read the enemy's top priority before it was revealed; it no longer does.
- **Reliquaries (SIM-61, steps 2 and 3):** the AI wants only those its base can come near, from the cells it can claim them on. On the Burnt Convoy it went to the floor 3" above a Reliquary, and models on 40 mm bases went to gaps too narrow for them.
- **Step 3's idle models: left as they are.** See the Outcome.
- The goals are worked out once for each choice, not once for each place.

## Execution log: SIM-60
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Claude Code (PC) | 2026-12-26T07:18:08-05:00 | 2026-12-26T08:24:13-05:00 | 1h 6m | e3320750 (PR 269) | done; amended |

## Execution log: SIM-61
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Claude Code (PC) | 2026-12-26T07:48:00-05:00 | 2026-12-26T08:36:30-05:00 | 48m | 025adaac (PR 271) | done; amended |

The two overlap: SIM-61 was written while SIM-60's checks ran. Part of both was waiting for other threads' builds.

## Outcome (2026-12-26)
**Intent.** The AI should play for what scores in II, III, VII and XI, not only for the dearest target.

**Applied solution** (e3320750, PR 269; 025adaac, PR 271). `sceneKillWorth` adds 12 for each Victory Point a kill would score, times the chance of Out of Action; `breakThrough` is Linebreaker; `markerGoals` and `markerWorth` hold what the Reliquaries, caches and their deeds are worth. `HeuristicAi(sceneDeeds = false)` is the AI as it was, for comparison only.

**Measured**, new AI against old, 400 games a row, sides and lists balanced:

| Scenario | New won | Old won | Draws | New, draws half | Time per Turn |
|---|---|---|---|---|---|
| II | 197 | 189 | 14 | 51.0% (52.9% before Linebreaker's change) | -7.3% |
| XI | 182 | 171 | 47 | 51.4% | +1.2% |
| III | 167 | 142 | 91 | 53.1% (49.9% before the claim cells) | -19.0% |
| VII | 194 | 197 | 9 | 49.6% | -12.1% |

All are above 48%, so no weight was halved. The standard deviation of 400 games is about 2.5 points, so none of these is a proven gain: the new AI is as strong as the old one and scores most of these deeds more often.

**Deeds scored in 400 games, new and old AI:**
- II: High Risk, High Reward 72 and 61; Kill their Leaders 72 and 57; Sharpshooter 8 and 2; Linebreaker 3 and 0; Death From Above 0 and 0.
- XI: Back to the Mud 83 and 73; Down with You 29 and 24; Castle Raider, Death From Above and King of the Hill 0 and 0.
- III: Protect the Relic 70 and 63; Implacable Control 23 and 11; Relic Hunter 16 and 7; Blood Sacrifice 3 and 7.
- VII: Save the Supplies! 173 and 162; Rampage 64 and 51; Daring Raid 17 and 31; Stop Them! 6 and 7.

**Below the plan's five in 400:** Linebreaker, Blood Sacrifice (3 each), Castle Raider and Death From Above (none). The positions hardly come up: in 26 games of XI a Diving Charge was open for 12 of 3,725 actions, always beside a plain Charge at the same enemy, and no fight was with an enemy in cover on an objective. The Asset's way into the zone seldom beats an objective. The tests show the AI takes these when they are there. Daring Raid is scored less than before. The rare deeds are mostly chance: in earlier runs of 400, before the last changes, Sharpshooter was 3 and 12, Blood Sacrifice 7 and 10.

**Step 3, not done:** over 60 games of III a side ends Turns 1 to 4 with 0.87, 0.38, 0.06 and 0.09 models by a Reliquary, and only 0.3 to 0.45 shooters with no target. Shooters do not hang back, so by the plan nothing was added. Reliquaries 5 and 6 are hardly claimable on the Burnt Convoy: SCENARIOS-31 (finding).

**Same games as before:** I, IX, XII and Elimination, 12 each, dice included.

**Tests:** 12 in `ScenarioDeedAiTest`; 2,343 quick tests; slow `ScenarioTest` 11 passed; CI green. **Phone test:** none.
