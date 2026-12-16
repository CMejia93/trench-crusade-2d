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
