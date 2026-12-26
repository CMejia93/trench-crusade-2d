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

## Execution log: SIM-60
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log: SIM-61
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
