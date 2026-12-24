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
| 1 | 2026-12-23T04:51:57-05:00 | 2026-12-23T06:31-05:00 (about) | 1h 39m | (rebased later, see Handoff) | wait: the session was cut off; stale check: small drift |
| 2 | 2026-12-23T23:09:50-05:00 | 2026-12-24T00:28:32-05:00 | 1h 20m | fc54afc5, 3612e907, 6faa560e | wait: paused by Christian, handed over; one list past the limit, not decided |

## Execution log (SIM-51)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T06:00-05:00 (about) | 2026-12-23T06:04-05:00 | 4m | dbbd310c (WIP) | wait: paused by Christian, handed over; only the test is written |

## Handoff (2026-12-24)
Paused by Christian and handed over. Everything is on branch `claude/project-thread-djo4ca`, based on 278fb023 (main). Nothing is merged and no pull request is open. Do not start SIM-51 before SIM-52 is decided.

**Where it stands: SIM-52 as written is past the limit.** `grail-800-elite-plague-knights` lost 19 of 240 and the limit is 18. By "Limit, for both" the next step is the one smaller version; if that is past the limit too, drop the change. The limit is not to be loosened.

**Commits, oldest first**
| Commit | What | State |
|---|---|---|
| fc54afc5 | SIM-52 step 5 and the Desecrated Saint odds, with `ChargeMovementTest` | done |
| 3612e907 | SIM-52 steps 1 to 4 and the AI's Lotus Eater estimate, with `AiChargeOddsTest` | done, past the limit |
| 6faa560e | `MechanicsProbe` counts the Dashes that gain nothing (score under 0.1) and those that failed (step 10); `HeuristicAi.onDash` changes no choice | done |
| dbbd310c | WIP: `AiEmptyDashTest` for SIM-51 | never compiled or run; the rule is not written |

**Tests run**
- Before the rebase (base 398fbe9b): the new tests failed on the old behaviour (14 of 17) and passed with the change (109 with the related classes).
- After the rebase (6faa560e): `ChargeMovementTest`, `AiChargeOddsTest`, `DashTest`, `AiSapperKitTest`: 42 passed.
- Not run since the rebase: `SlothTest`, `GluttonyTest`, `AiSureFirstTest`, `AiPlatformTest`. Never run: `quicktest.py --run`, the slow AI classes, the app compile, CI. Golden values have not been looked at.

**Step 5, the book read:** no place means the printed Movement, so all four use the Movement as it stands: Lotus Eater (Court p.42), Slavemaster's Move Command through `allMovePlansFor` (Court p.9), and the two route pictures (Rulebook p.18; the split is at 12" with Charge of Hatred, Court p.37).

**Added to the plan** (for the Outcome):
- The charge odds and their explanation no longer halve a Desecrated Saint that stands up; its Charge never was (Relentless, Court p.15).
- The AI's Lotus Eater estimate uses the target's Movement as it stands.

**Measured:** 278fb023 (before) against 6faa560e (after), wins on seed 11 + seed 12, 120 games each. Both sides of each game use the same AI. All 14 lists are complete and there is no partial run to discard.
| List | Before | After |
|---|---|---|
| tp-cavalcade-700-elite-anointed | 55 + 34 = 89 | 46 + 44 = 90 (+1) |
| naval-choir-800-elite-of-the-deep | 19 + 27 = 46 | 22 + 24 = 46 (0) |
| tp-cavalcade-700-horde-blood-procession | 21 + 25 = 46 | 30 + 33 = 63 (+17) |
| naval-choir-800-horde-congregation | 21 + 18 = 39 | 23 + 21 = 44 (+5) |
| sultanate-800-elite-janissary-guard | 70 + 79 = 149 | 85 + 81 = 166 (+17) |
| sultanate-800-horde-azeb-levy | 68 + 83 = 151 | 67 + 76 = 143 (-8) |
| hl-800-elite-elite | 72 + 67 = 139 | 69 + 66 = 135 (-4) |
| hl-800-horde-horde | 91 + 96 = 187 | 95 + 98 = 193 (+6) |
| grail-800-elite-plague-knights | 71 + 77 = 148 | 64 + 65 = 129 (**-19**) |
| grail-800-horde-thrall-swarm | 48 + 51 = 99 | 52 + 57 = 109 (+10) |
| sultanate-fidai-800-elite-killing-cabal | 54 + 40 = 94 | 50 + 29 = 79 (-15) |
| sultanate-fidai-900-horde-acolyte-swarm | 34 + 32 = 66 | 36 + 26 = 62 (-4) |
| procession-700-elite-gods-chosen | 40 + 35 = 75 | 44 + 40 = 84 (+9) |
| na-800-elite-antioch-veterans | 71 + 59 = 130 | 74 + 69 = 143 (+13) |
| all, of 3360 | 1458 | 1486 (+28) |

- Dashes at 6faa560e, both sides, all games: 256,281; gained nothing 69,429, of which 26,988 failed; failed in all 106,791. With the Move unspent: 19,089 failed, 18,071 moved, 7,933 charged, 441 neither. This is SIM-51's start only if SIM-52 is kept exactly as measured. 278fb023 lacks the new counter.
- Discard the run at 398fbe9b: complete, but on an old base and never compared.

**Speed (under 3% slower): still open.** The runs above took 1787 s before and 1807 s after (+1.1%), the two versions in turn. Single lists differ from -28% to +49% and the games are not the same games, so this is a hint, not a pass. An earlier pair (206 s with the change, 140 s without) was timed while another build was running: do not use it.

**How to measure**
- Two clean worktrees, one per version, each with `local.properties` copied from the main folder. Both versions must share one base; if main changed under `engine/`, measure both again.
- One list at a time, in the repo root of each worktree, copying `engine/build/mechanics-probe.md` away after each run (the next one overwrites it):
  `python tools/runtests.py :engine:test --rerun --tests '*MechanicsProbe' -PtemplateReport=120 "-PtradeOnly=11+12:<list id>" -PtestHeap=4g`
- About 1 to 4 minutes per list and version, about an hour for all 14 before and after. Before each run check that no other Gradle build is running (`gradlew --status` shows no BUSY).
- The time of a run is the `time` of the test case in `engine/build/test-results/test/TEST-*MechanicsProbe.xml`. For the speed check use `-PtemplateReport=100` on one list, the versions in turn, several times, with no other build or emulator running.

**Left, SIM-52**
1. Choose the one smaller version and write down what it is before measuring it; the plan does not name one. A candidate, not tried: keep `chargeOdds` where there is a route (step 2) and leave `potentialAt` and `threat` on the old `reachProb`.
2. Measure it on all 14 lists. No list past 18 of 240: keep it. Otherwise drop the AI change and say so in the Outcome. fc54afc5 corrects rules and pictures outside the AI; whether it stays when the AI change is dropped is to be decided then, and it needs `chargeInches` and `chargeMove`, which are in it.
3. The speed check, if a version is kept.
4. `python tools/quicktest.py --run`, then the slow AI classes (`docs/testing.md`); update golden values that moved in the same commit and list them.
5. A pull request without the WIP commit, merge on green CI, close-out.
6. A finding for 06, not written yet: a halved Movement is rounded down to a whole inch (`moveAllowance`, `chargeInches`: 5" becomes 2"), but Rulebook p.15 keeps the fraction of a distance. The route pictures do not halve the split of a model that stood up either.

**Left, SIM-51** (after SIM-52 is merged or dropped)
1. Run `AiEmptyDashTest` and see it fail. In `pickAction`, right after `val noisy = ...`, skip a Dash whose score `s` is under 0.1; the random number stays drawn. `DashTest` stays green.
2. Its start is SIM-52's kept run, if main has not changed under `engine/`; otherwise measure the start again. Same limit of 18 of 240. The smaller version is in step 9.
3. Report the Dash counts before and after (step 10), then tests, pull request and close-out as above. TEST-18 P2 waits for this item.

**Only on the PC:** the worktrees `../tcsim-sim-52` (branch `claude/sim-52`, 6faa560e), `../tcsim-sim-51` (branch `claude/sim-51`, the same commits as the pushed branch) and `../tcsim-sim-52-base` (278fb023), and the raw probe files per list in a temporary folder. Nothing in them is needed: the code is pushed and the numbers are above.
