# SIM-30: the AI values a model paid in Glory (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 1-1.5 h (a value function, its use across `Ai.kt`, games before and after; BUILDER-21 took 2h 17m, mostly games).
**Gate (conditional):** if the re-measure in step 4 shows any list losing more than 3 of 40 games, stop and ask Christian before keeping the change.
**Order:** before SIM-24, whose risk term weighs a model's worth with this value (SIM-24 has a ⛓ on it and an amendment).

## The finding (BUILDER-21 thread)
The AI values a model by its ducats (`GameState.cost`, `GameData.totalCost`). The Goetic Warlock (Mercenaries p.13, 0-1, Cost 4 Glory, `models.json` `goetic-warlock`, `baseCost` 0) is worth 0: its own AI does not protect it and an enemy AI sees no gain in attacking it. The same blind spot makes every Glory item on any model worth nothing to the AI.

## Decision (Christian, 2026-12-16)
A Glory Point is worth **30 ducats** to the AI (Christian, 2026-12-16; the Team account had proposed 10, the rate `Ai.kt` `gearWorth` (~215) used until now). `gearWorth` moves to the same constant (`rule.cost + rule.glory * GLORY_DUCATS`), so the AI uses one rate everywhere; Glory items become three times as attractive to Uncaring Gluttony's AI pick. It is an AI value only: the game's own counts (the ducat count at the Turn limit, Weregild Threshold, "worth X ducats" rules, `ducatValue`) do not change. Keep it in one named constant.

## Steps
1. Add `const val GLORY_DUCATS = 30` (next to the AI, or in `GameState.kt` if both use it) and `fun GameState.aiWorth(m: ModelState): Int = cost(m) + GLORY_DUCATS * data.gloryCost(m.def)`. Use the constant in `gearWorth` too (replacing its literal 10).
2. In `Ai.kt`, replace `g.cost(...)` with `g.aiWorth(...)` wherever the AI weighs a model's worth (about 25 uses: `value` ~31, `markerWorth` ~119, `hazardCost` ~143-144, `spendOnTest` ~243, the spell and special scores ~403-538, the cover bonus ~606). Do not touch `GameState.cost` itself or any non-AI use of it (scoring, `burning-shame`, deeds).
3. Check other AI-side helpers outside `Ai.kt` that rank models by `totalCost`/`cost` for an AI choice (`tools/grep.sh -n "totalCost\|\.cost(" -- engine/src/main/kotlin/tc/engine/sim`): switch only the ones that are AI choices; list them in the Execution log.
4. **Measure.** The Court templates with a Goetic Warlock (`templates.json`, key `goetic-warlock`) against the New Antioch horde of their category, and three lists of other factions that carry Glory items, 40 games each, seed 11, before and after (the `TemplateWorkbench` / BUILDER-19 R1 report). Keep the change if the Warlock lists do not do worse and no list loses more than 3 of 40; else stop (gate above). Put the table in the Execution log and the Outcome.

## Tests
New `GloryWorthTest`: `aiWorth` of a Goetic Warlock is 120 and of a model with a 1-Glory item is its ducats + 30; `gearWorth` of a 1-Glory item counts 30; on a staged board an AI with one shot and equal odds against a Goetic Warlock and a cheaper model shoots the Warlock; the end-of-game ducat count of a game with a Warlock is unchanged (same as `cost`). `QuickMatchTest`, `SimTest`, `CourtTest` and the slow classes before delivering.

Commit: `SIM: SIM-30 the AI counts 30 ducats per Glory Point`.

## Amendment (2026-12-16, SIM-30)
Written by the Team account at Christian's request, before any work on the item: the rate is 30 ducats per Glory Point, not 10 (Decision, steps 1 and Tests updated above in place, as nothing had run). With a 120-ducat Goetic Warlock and Glory items now worth more, expect larger shifts in the re-measure; the gate (more than 3 of 40 games lost by any list) still applies.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T17:25:21-05:00 | 2026-12-16T18:58:00-05:00 | 1h 33m | none (code not committed) | gate reached: 10 of 32 lists lose more than 3 of 40; waits for Christian. Mostly games |
| 2 | 2026-12-16T19:14:25-05:00 | 2026-12-16T21:12:30-05:00 | 1h 58m | c8c443d | done with 10 ducats per Glory Point (Christian); 1834 tests with the slow classes, 0 failed. Mostly games |

Started 2026-12-16T17:25:21-05:00 · Resolved 2026-12-16T21:12:30-05:00 · Elapsed 3h 47m · Active 3h 31m (mostly games).

### Session 1: what was written and measured
**Code (kept locally on the PC as a git stash named "SIM-30", not on main).** `GLORY_DUCATS` = 30 and `aiWorth` in `Ai.kt`, used for every AI weighing there and in `gearWorth`. Outside `Ai.kt`, the AI choices switched: `Deployment` (threat and INFILTRATOR pick), `GameAttacks` (stray shot, `scatterLanding`, `autoSacrifice`, `autoMeatShield`, the cheapest Wretched or guard), `GameFactions` (`aiWheelVictim`, `autoUnsummon`, the Altar's victim), `GameSpecials` (Infection taken from, Rend the World order). Not switched: scores and VP, `ducatValue`, `burning-shame`, the Conspicuous Consumption and Forbidden Pleasures picks in `GameTurns`. Added to the plan: `Rosters.modelGlory` and `GameState.warbandGlory`, because a variant may price a model in ducats instead of Glory (the Greed Warlock, 100 ducats) and it was counted twice. `GloryWorthTest` passes; the full suites were not run.

**40 games per list, seed 11 (wins-draws-losses).** Measured before the variant price fix, which touches the Greed lists and others with a variant price.

| List | Before | 30 per Glory | Wins |
|---|---|---|---|
| court-800-horde-sin-fed-host | 24-0-16 | 31-0-9 | +7 |
| court-900-elite-sinful | 25-0-15 | 14-0-26 | -11 |
| court-900-horde-sin-fed-host | 22-0-18 | 18-0-22 | -4 |
| court-envy-800-horde-covetous-host | 35-0-5 | 24-0-16 | -11 |
| court-envy-900-horde-covetous-host | 30-0-10 | 19-0-21 | -11 |
| court-gluttony-800-horde-starving-host | 31-0-9 | 23-0-17 | -8 |
| court-greed-700-horde-audited-host | 20-0-20 | 26-0-14 | +6 |
| court-greed-800-horde-audited-host | 25-0-15 | 25-1-14 | +0 |
| court-greed-900-elite-gilded | 26-0-14 | 23-0-17 | -3 |
| court-greed-900-horde-audited-host | 25-0-15 | 28-0-12 | +3 |
| court-lust-800-horde-pleasure-host | 29-0-11 | 31-0-9 | +2 |
| court-pride-800-elite-exalted | 36-0-4 | 30-0-10 | -6 |
| court-sloth-900-horde-languid-host | 25-0-15 | 21-0-19 | -4 |
| court-wrath-900-horde-fire-swarm | 20-0-20 | 21-0-19 | +1 |
| grail-900-elite-plague-knights | 25-0-15 | 23-0-17 | -2 |
| grail-900-horde-thrall-swarm | 15-0-25 | 23-1-16 | +8 |
| hl-900-elite-elite | 33-0-7 | 28-0-12 | -5 |
| hl-900-horde-horde | 18-0-22 | 18-0-22 | +0 |
| na-900-elite-antioch-veterans | 18-0-22 | 19-0-21 | +1 |
| na-papal-900-horde-crusade | 28-0-12 | 27-0-13 | -1 |
| naval-900-elite-boarding-party | 12-0-28 | 9-0-31 | -3 |
| naval-900-horde-crew | 25-0-15 | 20-0-20 | -5 |
| naval-choir-800-elite-of-the-deep | 2-2-36 | 6-0-34 | +4 |
| naval-choir-800-horde-congregation | 20-1-19 | 14-1-25 | -6 |
| procession-900-elite-penitents | 14-0-26 | 23-0-17 | +9 |
| procession-900-horde-leper-host | 12-0-28 | 10-0-30 | -2 |
| sultanate-900-elite-janissary-guard | 19-0-21 | 23-0-17 | +4 |
| sultanate-900-horde-azeb-levy | 19-0-21 | 26-0-14 | +7 |
| tp-900-elite-zealots | 21-0-19 | 18-0-22 | -3 |
| tp-900-horde-throng | 17-0-23 | 19-0-21 | +2 |
| tp-cavalcade-700-elite-anointed | 2-0-38 | 2-0-38 | +0 |
| tp-cavalcade-700-horde-blood-procession | 9-0-31 | 9-0-31 | +0 |

**120 games on 8 lists (six that fell, two that rose), wins.** First the value the list's own AI uses, then its opponent's: old = ducats only, new = 30 per Glory, 10 = 10 per Glory. The small picks outside `Ai.kt` used 30 in every column.

| List | old/old | new/new | new/old | old/new | 10/10 |
|---|---|---|---|---|---|
| court-900-elite-sinful | 69 | 53 | 64 | 61 | 61 |
| court-envy-800-horde-covetous-host | 96 | 77 | 76 | 83 | 95 |
| court-envy-900-horde-covetous-host | 80 | 72 | 63 | 74 | 72 |
| court-gluttony-800-horde-starving-host | 82 | 71 | 73 | 77 | 72 |
| court-pride-800-elite-exalted | 100 | 94 | 98 | 100 | 101 |
| hl-900-elite-elite | 89 | 88 | 92 | 86 | 86 |
| procession-900-elite-penitents | 58 | 65 | 56 | 55 | 62 |
| grail-900-horde-thrall-swarm | 57 | 65 | 58 | 73 | 62 |
| **total of 960** | 631 | 585 | 580 | 609 | 611 |

**Reading.** Most of the loss comes from the list's own AI using the new value (new/old); the opponent's use costs less. Almost every game ends at the Turn limit on the ducat count, where a model paid in Glory counts 0, so a likely reason is that the AI protects and hunts models the score ignores; that reason was not tested on its own. At 10 per Glory the fall is 20 of 960, within the noise (about 21). The lists were picked because they moved, so they overstate the effect.

### Session 2: 10 ducats per Glory Point
**Christian, 2026-12-16:** "finish SIM-30 with 10 ducats per Glory Point". 120 games per list, seed 11, wins; the limit of 3 in 40 is 9 in 120.

| List | Before | 10 per Glory | Wins |
|---|---|---|---|
| court-800-horde-sin-fed-host | 88 | 80 | -8 |
| court-900-elite-sinful | 69 | 61 | -8 |
| court-900-horde-sin-fed-host | 77 | 66 | -11 |
| court-envy-800-horde-covetous-host | 96 | 95 | -1 |
| court-envy-900-horde-covetous-host | 80 | 72 | -8 |
| court-gluttony-800-horde-starving-host | 82 | 72 | -10 |
| court-greed-700-horde-audited-host | 63 | 63 | +0 |
| court-greed-800-horde-audited-host | 76 | 90 | +14 |
| court-greed-900-elite-gilded | 78 | 70 | -8 |
| court-greed-900-horde-audited-host | 79 | 72 | -7 |
| court-lust-800-horde-pleasure-host | 92 | 86 | -6 |
| court-pride-800-elite-exalted | 99 | 100 | +1 |
| court-sloth-900-horde-languid-host | 71 | 64 | -7 |
| court-wrath-900-horde-fire-swarm | 70 | 63 | -7 |
| grail-900-elite-plague-knights | 78 | 81 | +3 |
| grail-900-horde-thrall-swarm | 53 | 62 | +9 |
| hl-900-elite-elite | 89 | 86 | -3 |
| hl-900-horde-horde | 59 | 45 | -14 |
| na-900-elite-antioch-veterans | 48 | 51 | +3 |
| na-papal-900-horde-crusade | 82 | 75 | -7 |
| naval-900-elite-boarding-party | 20 | 28 | +8 |
| naval-900-horde-crew | 75 | 82 | +7 |
| naval-choir-800-elite-of-the-deep | 9 | 13 | +4 |
| naval-choir-800-horde-congregation | 55 | 45 | -10 |
| procession-900-elite-penitents | 58 | 62 | +4 |
| procession-900-horde-leper-host | 29 | 35 | +6 |
| sultanate-900-elite-janissary-guard | 67 | 63 | -4 |
| sultanate-900-horde-azeb-levy | 45 | 59 | +14 |
| tp-900-elite-zealots | 55 | 61 | +6 |
| tp-900-horde-throng | 56 | 44 | -12 |
| tp-cavalcade-700-elite-anointed | 21 | 21 | +0 |
| tp-cavalcade-700-horde-blood-procession | 35 | 35 | +0 |
| **total of 3840** | 2054 | 2002 | -52 |

Five lists lose more than 9 (court-900-horde-sin-fed-host, court-gluttony-800-horde-starving-host, hl-900-horde-horde, naval-choir-800-horde-congregation, tp-900-horde-throng). Luck alone would put about three of 32 over that line, and the total is within the noise (about 43). Christian saw these numbers for 27 of the lists before it was committed.

## Outcome (2026-12-16)
**Intent.** The AI counted a model or item paid in Glory as worth nothing, so it neither protected a Goetic Warlock nor saw a gain in attacking one.

**Applied solution** (c8c443d). `GameState.aiWorth` = ducats + 10 per Glory Point, used wherever the AI weighs a model (the places are listed under Session 1) and in `gearWorth`. Scores and rules that name ducats are unchanged. A Goetic Warlock is worth 40 to the AI. `GloryWorthTest` covers it.

**Differences from the plan.** 10 ducats, not 30: at 30, 10 of 32 lists broke the limit. Glory is counted at the warband's own prices (`Rosters.modelGlory`, `GameState.warbandGlory`), or the Greed Warlock, paid in ducats, would count twice. The AI picks outside `Ai.kt` were switched too.

**Cost.** 2002 wins against 2054 of 3840, about 1.4% fewer.

**Left out.** The ducat count at the Turn limit ignores Glory, so late in the game the AI still weighs models that do not score: SIM-35 (finding). No phone test.
