# SIM-52, SIM-51: the AI's charge odds, and Dashes that gain nothing (plan)

Written against 226c755 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** one thread for both, [THREAD] [Opus], SIM-52 first. About 1 h of code and 3-4 h of games (compare SIM-45: 4 h 44 m, SIM-47: 4 h 39 m). In one thread SIM-52's last run is SIM-51's starting point, which saves a whole run. After SIM-53, and never beside another item that measures the AI.

## Limit, for both
As `2026-12-21-sim-44-47-ai-actions.md`, "Limit, for every item" and its Amendment (SIM-51): `MechanicsProbe`, before and after, `-PtemplateReport=120 -PtradeOnly=11+12:<ids>`, both sides with the change; **no list may lose more than 18 of 240**. Lists: the ten of SIM-47's table, plus `sultanate-fidai-800-elite-killing-cabal`, `sultanate-fidai-900-horde-acolyte-swarm` (Thunderbolt), `procession-700-elite-gods-chosen` (Millstone) and `na-800-elite-antioch-veterans` (Shock Troopers and Machine Armour). Past the limit: one smaller version, then drop it. The table goes in the Outcome.

Commit before measuring and give the commit in the Outcome. If main moved under `engine/` between the two items, measure SIM-51's start again.

## SIM-52: the AI's charge odds are the game's own
**Wrong today** (read in the code): `reachProb` (`Ai.kt:75`) uses the printed Movement, plus 3 for the Wind Amulet, and one D6. The game uses `moveStat` and `chargeBonuses` (`GameMovement.kt:80`). So the AI misses more than the finding says:
- Movement: Thunderbolt of Alamut (+2"), the freed Millstone (+2"), the Sandstorm (-1").
- Charge Bonus: Shock Charge (the higher of two D6), Machine Armour's half die, Starving Masses' D3, and Charge of Hatred (a flat 12", which the AI counts as the Movement plus one D6).
- Standing up after a Dash: `dashChargeSetups` passes `standing = false`; `chargeChance` reads it from the Activation.

1. Tests first, in a new `AiChargeOddsTest`: for a model of each kind above, the odds the AI uses for a legal Charge equal `g.chargeOdds(m, t, plan)`; and a model with the Thunderbolt charges an enemy that only the extra 2" reach, where today it does not. Make the function under test `internal`.
2. Where there is a plan (`Ai.kt:444`, `:740`, `:813`), call `g.chargeOdds(m, t, plan)` in place of `g.evadeOdds(m, t) ?: reachProb(...)`.
3. Where there is none (`potentialAt`, `threat`), `reachProb` stays, built from `g.moveStat(m)`, `g.chargeBonuses(m)` and Charge of Hatred's 12"; the cap of 12" and the halving when standing up stay.
4. `dashChargeSetups`: `ideal` is `moveStat + 3` (12 for Charge of Hatred).
5. The same slip outside the AI, a commit of its own, after reading the rule's page: Lotus Eater's forced charge (`GameSpecials.kt:627`) and `allMovePlansFor` (`GameMovement.kt:877`) use the printed Movement; so do the two route pictures that show where the Charge Bonus starts (`InteractiveSession.kt:1941`, `:2141`). Use `moveStat` where the book says "Movement", with a test each. Where the book means the printed number, leave it and say so in the Outcome.
6. Measure. The opponent of every measured list fields Shock Troopers, so all lists move, not only those with the kit. Time 100 games before and after: under 3% slower.

## SIM-51: no Dash that gains nothing
**Today:** 29% of the Dashes taken before the Move score 0; the tiny random part of a score (`Ai.kt`, `pickAction`, `noisy`) lifts one above End, and a third of them fail, which ends the Activation. This is not SIM-47's rule A, which also barred useful Dashes to squares the Move reaches.

7. Test first: a model with nothing to gain anywhere never picks a Dash, over 50 seeds; `DashTest` stays green (a Dash that sets up a Charge is still taken).
8. In `pickAction`, a Dash whose score before the random part is under 0.1 (the threshold `sure` uses) is not an option. Still draw its random number, so the dice of the rest of the game do not shift.
9. Measure on top of SIM-52. Smaller version if a list goes past the limit: only while the Move is unspent.
10. Report the probe's count of Dashes that gained nothing, and of those that failed, before and after. Keep it when no list passes the limit, even if the total does not rise: the aim is that units stop falling over for nothing.

## Tests and docs
`python tools/quicktest.py --run` plus the slow AI classes in `docs/testing.md`. Seeded games change: update the golden values in the same commit and say so. Commits: `SIM: SIM-52 <what>`, `SIM: SIM-51 <what>`. **Phone test:** none.

## Execution log (SIM-52)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T04:51:57-05:00 | 2026-12-23T06:31-05:00 (about) | 1h 39m | (rebased, see session 2) | wait: the session was cut off; stale check: small drift |
| 2 | 2026-12-23T23:09:50-05:00 | 2026-12-24T00:28:32-05:00 | 1h 20m | fc54afc5, 3612e907, 6faa560e | wait: paused by Christian, handed over; one list past the limit, not decided |
| 3 | 2026-12-24T00:31:30-05:00 | 2026-12-24T01:15-05:00 (about) | 44m | 26ff56fe, a533ba8d | done; the smaller version kept (mostly games) |

Started 2026-12-23T04:51:57-05:00 · Resolved 2026-12-24T01:15-05:00 · Elapsed 20h 23m · Active 3h 43m.

## Execution log (SIM-51)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T06:00-05:00 (about) | 2026-12-23T06:04-05:00 | 4m | dbbd310c (WIP) | wait: paused by Christian, handed over; only the test is written |
| 2 | 2026-12-24T01:15-05:00 (about) | 2026-12-24T02:12:22-05:00 | 57m | 4abf8b1c, 7a87d64c | done (mostly games) |

Started 2026-12-23T06:00-05:00 · Resolved 2026-12-24T02:12:22-05:00 · Elapsed 20h 12m · Active 1h 1m.

## Outcome (2026-12-24)
**Intent.** The AI judges a Charge by the odds the game itself plays, and no unit risks falling over in a Dash that gains nothing.

**Applied solution, SIM-52** (26ff56fe, a533ba8d).
- The first version was the plan's steps 2 to 4 whole. `grail-800-elite-plague-knights` lost 19 of 240, one past the limit, so it was not kept.
- **The smaller version, named before it was measured, is kept:** wherever there is a route (a Charge, a Dash that sets one up, what a Risky roll forfeits) the AI uses `chargeOdds` (`chargeReach` in `Ai.kt`); `potentialAt` and `threat`, which have no route, keep the old `reachProb` (printed Movement and one D6). So step 3 is not done. No list lost more than 6.
- Step 5: no place in the books means the printed Movement, so all four use it as it stands: Lotus Eater (Court p.42), Slavemaster's Move Command (Court p.9) and the two route pictures (Rulebook p.18; the split is at 12" with Charge of Hatred, Court p.37).
- Added to the plan: the charge odds and their explanation no longer halve a Desecrated Saint that stands up, whose Charge never was (Relentless, Court p.15); the AI's Lotus Eater estimate uses the target's Movement as it stands.

**Applied solution, SIM-51** (4abf8b1c, 7a87d64c). In `pickAction` a Dash worth under 0.1 (`DASH_KEEP`) is not an option; its random number is still drawn. No list lost more than 12, so the smaller version was not needed.

**Measured** with `MechanicsProbe`, wins on seed 11 + seed 12, 120 games each, both sides with the same AI. "First version" was played on the PC, the rest in the cloud; the cloud gave the PC's numbers exactly on the list played on both. "SIM-51" is against SIM-52 as kept.
| List | Before | First version | SIM-52 as kept | SIM-51 |
|---|---|---|---|---|
| tp-cavalcade-700-elite-anointed | 89 | +1 | 47 + 40 = 87 (-2) | 43 + 41 = 84 (-3) |
| naval-choir-800-elite-of-the-deep | 46 | 0 | 18 + 30 = 48 (+2) | 25 + 28 = 53 (+5) |
| tp-cavalcade-700-horde-blood-procession | 46 | +17 | 22 + 25 = 47 (+1) | 25 + 22 = 47 (+0) |
| naval-choir-800-horde-congregation | 39 | +5 | 21 + 23 = 44 (+5) | 29 + 26 = 55 (+11) |
| sultanate-800-elite-janissary-guard | 149 | +17 | 75 + 82 = 157 (+8) | 82 + 75 = 157 (+0) |
| sultanate-800-horde-azeb-levy | 151 | -8 | 68 + 84 = 152 (+1) | 73 + 85 = 158 (+6) |
| hl-800-elite-elite | 139 | -4 | 70 + 67 = 137 (-2) | 70 + 71 = 141 (+4) |
| hl-800-horde-horde | 187 | +6 | 90 + 94 = 184 (-3) | 94 + 86 = 180 (-4) |
| grail-800-elite-plague-knights | 148 | -19 | 68 + 74 = 142 (-6) | 69 + 74 = 143 (+1) |
| grail-800-horde-thrall-swarm | 99 | +10 | 50 + 58 = 108 (+9) | 60 + 56 = 116 (+8) |
| sultanate-fidai-800-elite-killing-cabal | 94 | -15 | 45 + 49 = 94 (+0) | 45 + 55 = 100 (+6) |
| sultanate-fidai-900-horde-acolyte-swarm | 66 | -4 | 39 + 40 = 79 (+13) | 33 + 34 = 67 (-12) |
| procession-700-elite-gods-chosen | 75 | +9 | 41 + 40 = 81 (+6) | 40 + 36 = 76 (-5) |
| na-800-elite-antioch-veterans | 130 | +13 | 69 + 62 = 131 (+1) | 68 + 75 = 143 (+12) |
| all, of 3360 | 1458 | +28 | 1491 (+33) | 1520 (+29) |

| Dashes, both sides, all games | SIM-52 as kept | SIM-51 |
|---|---|---|
| taken | 256,482 | 188,998 |
| failed | 106,860 | 80,988 |
| gained nothing | 68,269 | 0 |
| gained nothing and failed | 26,408 | 0 |
| failed with the Move unspent | 19,803 | 15,204 |

**Speed** of SIM-52 as kept: 100 games of `na-800-elite-antioch-veterans`, the versions in turn, twice: 74 and 68 s before, 68 and 68 s after. Not slower.

**Tests:** `AiChargeOddsTest`, `ChargeMovementTest`, `AiEmptyDashTest` (new); the quick tests `quicktest.py` picks and the slow classes of `docs/testing.md`. Two tests play seeded games that changed and got another seed: `SkirmisherPromptTest` (quick sample, seeds 4 to 6) and `TwoSeatSessionTest` (5). No golden value moved.

**Left out.** SIM-58 (finding): a halved Movement loses its half inch. **Phone test:** none.
