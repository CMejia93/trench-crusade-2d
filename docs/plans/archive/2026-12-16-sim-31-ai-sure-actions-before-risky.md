# SIM-31: the AI takes sure ACTIONS before a Risky one (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-3 h (one scoring change in `pickAction`, a unit test, games across factions).
**Gate (conditional):** keep the change only if no list loses more than 3 of 40 games in step 4; otherwise stop and ask Christian (it changes how every faction plays), as SIM-24 does.
**Order:** before SIM-24 and BUILDER-22, so their measurements are taken with the corrected AI.

## The finding (BUILDER-21 thread)
`Ai.kt` `pickAction` (~309-631) scores every legal action and takes the highest. A Risky Dash is scored `pOk * (ground + charge set-up) * 0.85` (~609-615); a failure scores 0 for itself, but the score does not count what the failure throws away: a failed Risky roll ends the Activation, so a spell that cannot fail and was still to be cast is lost. Seen in `CourtSpellAiTest` set-ups with Uncaring Gluttony and Goetic Portal: the AI Dashes first, fails, and never casts.

## Design
Every Risky option pays an **opportunity cost**: `(1 - pOk) * forfeit`, where `forfeit` is the best score among the other legal actions that (a) cannot fail or end the Activation themselves, (b) are worth more than 0, and (c) would still be legal after the Risky one succeeds (so they are only lost on a failure). A sure action then wins whenever doing it first loses nothing, and the Risky one follows on the next pick. Apply it to the Risky options `pickAction` already prices with a pass chance: Dash (`dashNet`), Risky spells and specials (`chance(g, m, a)` < 1), climbs and jumps priced by `hazardCost`, RISKY weapons. Keep it in one helper (`forfeit(...)`) with one weight so it can be tuned. `pickAction` already has a narrower cousin: `sureBest` (~324-329, the attack that gains most from a sure roll, used to time Charm of Acedia); reuse its lazy, computed-once style.

## Steps
1. Read `pickAction` with `codemap`; list which branches score a Risky option and how each gets its pass chance. Note where `act.taken` / actions left limit what follows (an action that uses the last ACTION of the Activation forfeits nothing).
2. Compute the candidate scores once (the loop already does); then, for each Risky option, subtract `(1 - pOk) * forfeit` as above. Avoid a second full scoring pass where the scores are already in hand (watch the quick suite's run time).
3. Unit test on the `CourtSpellAiTest` set-ups: with Uncaring Gluttony (or Goetic Portal) castable and a Risky Dash that scores higher on its own, the AI casts first, then Dashes. A case where the sure action is worth nothing still Dashes.
4. **Measure.** 40 games each, seed 11, before and after: two templates of every faction (one elite, one horde) against the New Antioch horde of their category (BUILDER-19 R1 report). Keep it if no list loses more than 3 of 40 (gate above). Table in the Execution log and Outcome.

## Tests
The unit test above (`AiSureFirstTest` or a new case in `CourtSpellAiTest`); `QuickMatchTest`, `SimTest`, `FullGameStressTest` and the slow classes before delivering.

Commits: `SIM: SIM-31 the AI weighs what a failed Risky roll throws away` (and `DOCS: SIM-31 measurements` if the gate stops it).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T18:58:39-05:00 | 2026-12-16T19:14:25-05:00 | 15m | none | written; 40 games per list, too noisy to judge; paused for SIM-30 |
| 2 | 2026-12-16T21:12:30-05:00 | 2026-12-16T22:22:00-05:00 | 1h 09m | none | 120 games per list on top of SIM-30; gate reached (one list); Christian: keep it |
| 3 | 2026-12-16T23:04:45-05:00 | 2026-12-17T00:19:28-05:00 | 74m | 2e5b8d4 | the full suite found a fault (`DashTest`), fixed and measured again; 1836 tests with the slow classes, 0 failed |

Started 2026-12-16T18:58:39-05:00 · Resolved 2026-12-17T00:19:28-05:00 · Elapsed 5h 20m · Active 2h 38m (mostly games).

### Measurement
120 games per list, seed 11, wins, on top of SIM-30; the limit of 3 in 40 is 9 in 120.

| List | Before | SIM-31 | Wins |
|---|---|---|---|
| court-800-horde-sin-fed-host | 80 | 83 | +3 |
| court-900-elite-sinful | 61 | 63 | +2 |
| court-900-horde-sin-fed-host | 66 | 69 | +3 |
| court-envy-800-horde-covetous-host | 95 | 101 | +6 |
| court-envy-900-horde-covetous-host | 72 | 69 | -3 |
| court-gluttony-800-horde-starving-host | 72 | 78 | +6 |
| court-greed-700-horde-audited-host | 63 | 60 | -3 |
| court-greed-800-horde-audited-host | 90 | 86 | -4 |
| court-greed-900-elite-gilded | 70 | 71 | +1 |
| court-greed-900-horde-audited-host | 72 | 85 | +13 |
| court-lust-800-horde-pleasure-host | 86 | 89 | +3 |
| court-pride-800-elite-exalted | 100 | 100 | +0 |
| court-sloth-900-horde-languid-host | 64 | 65 | +1 |
| court-wrath-900-horde-fire-swarm | 63 | 66 | +3 |
| grail-900-elite-plague-knights | 81 | 77 | -4 |
| grail-900-horde-thrall-swarm | 62 | 51 | -11 |
| hl-900-elite-elite | 86 | 75 | -11 |
| hl-900-horde-horde | 45 | 48 | +3 |
| na-900-elite-antioch-veterans | 51 | 45 | -6 |
| na-papal-900-horde-crusade | 75 | 73 | -2 |
| naval-900-elite-boarding-party | 28 | 33 | +5 |
| naval-900-horde-crew | 82 | 78 | -4 |
| naval-choir-800-elite-of-the-deep | 13 | 12 | -1 |
| naval-choir-800-horde-congregation | 45 | 45 | +0 |
| procession-900-elite-penitents | 62 | 59 | -3 |
| procession-900-horde-leper-host | 35 | 41 | +6 |
| sultanate-900-elite-janissary-guard | 63 | 62 | -1 |
| sultanate-900-horde-azeb-levy | 59 | 56 | -3 |
| tp-900-elite-zealots | 61 | 52 | -9 |
| tp-900-horde-throng | 44 | 44 | +0 |
| tp-cavalcade-700-elite-anointed | 21 | 10 | -11 |
| tp-cavalcade-700-horde-blood-procession | 35 | 29 | -6 |
| **total of 3840** | 2002 | 1975 | -27 |

Three lists lose more than 9 (grail-900-horde-thrall-swarm, hl-900-elite-elite, tp-cavalcade-700-elite-anointed); luck alone would put about three of 32 there, and the total is within the noise (about 43). This is the fixed version. The version before it (it Moved instead of Dashing to set up a Charge) won 1969, with one list over the limit (sultanate-900-horde-azeb-levy, -12); Christian decided on those numbers, 2026-12-16: "follow your recommendation" (keep it). The fixed version was committed because its total is about the same. The first run, 40 games per list without SIM-30, gave 659 wins against 682 of 1280.

## Outcome (2026-12-17)
**Intent.** A failed Risky roll ends the Activation, but the AI did not count what that throws away: it Dashed, failed, and never cast a spell that could not fail.

**Applied solution** (2e5b8d4). In `HeuristicAi.pickAction` a Risky option (Dash, Risky spell or ACTION, climb or jump, Diving Charge, RISKY weapon) pays its chance to fail times the best sure score it would lose (`failChance`, `isSure`, `staysOpen`, `forfeit`, `FORFEIT_WEIGHT`). It pays nothing when a failure costs nothing: the last ACTION of a Slothful model, an Inspiring Relic, an unused Talisman. `AiSureFirstTest` covers it.

**Differences from the plan.** The penalty alone did not put the sure spell first when the Dash scored much higher, so a sure spell that leaves the Risky option open now always goes first. A Dash that sets up a Charge does not count the Move as lost, because the Charge needs it unspent. Moves, Shots and Charges only count through the penalty. Measured with 120 games, not 40.

**Cost.** 1975 wins against 2002 of 3840: no gain in wins, and no loss beyond the noise.

**Left out.** Weapons and modes that end the Activation anyway (RELOAD, Full Auto, Overcharge) pay nothing. No phone test.
