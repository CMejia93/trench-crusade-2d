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

## Execution log (SIM-51)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
