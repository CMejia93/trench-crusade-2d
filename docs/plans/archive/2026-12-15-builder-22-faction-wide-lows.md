# BUILDER-22: faction-wide lows that better kit did not cure (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 3-5 h over two or three sessions (replays and causes for four factions; fixes become new findings, not part of this item).
**Waits for:** SIM-24 (it changes how elite lists play; two lists are in both) and BUILDER-21 (AI changes move the baseline). If Christian's BUILDER-19 R6 review drops or changes any of these templates, follow it.

## The lists (BUILDER-19 R5, 40 games against the New Antioch horde, seed 11, games 0-39; wins of 40)
Naval Raiders: `naval-choir-800-elite-of-the-deep` 2, `naval-choir-700-elite-of-the-deep` 4, `naval-700-horde-crew` 8. Procession: `procession-flock-800-elite-shepherds` 9, `procession-flock-800-horde-of-lambs` 9. Trench Pilgrims: `tp-cavalcade-700-elite-anointed` 7, `tp-700-elite-zealots` 9. Fida'i: `sultanate-fidai-700-horde-acolyte-swarm` 9.

## Steps (per faction, one session can do two)
1. **Re-run** the list's 40 games on the current main (after SIM-24 and BUILDER-21): if it is now over 10 wins, note it and move on.
2. **Replay three lost games** model by model (the step-1 log from SIM-24's tool): for each model, did it use its faction mechanics (Naval: boarding, the Leviathan bell, Choir; Procession: Affliction markers, the flock's rules; Pilgrims: Cavalcade, Blessing use; Fida'i: the swarm rules)? List the rules it had and how often the AI used each.
3. **Check what is not simulated** for the faction: `not-simulated-flags-v1.1.md` and the variant's `notSimulated` list. A list built around an unsimulated rule is weak for that reason; say so.
4. **Name the cause** per faction in `docs/template-review-v1.1.md` ("BUILDER-22" section): AI not using a mechanic (which one, where in `Ai.kt`), a rule not simulated (which), or the list itself (then a template change for Christian's review, as R6 does).
5. **Findings:** each cause that needs code becomes one 06 finding with the next free ID (re-read 06 first). This item fixes nothing itself, so the fixes get planned and ranked with everything else.

## Done when
Each of the eight lists has a named cause (or "now above 10 wins") in the review doc, and the findings are in 06.

Commit: `Docs: BUILDER-22 causes of the faction-wide lows (Naval, Procession, Pilgrims, Fida'i)` with the 06 lines.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). No session yet. BUILDER-21 is done (08, 2d391ef): the only wait left is SIM-24 (03). Christian's BUILDER-19 R6 review still decides any template change.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC thread) | 2026-12-20T11:21:10-05:00 | 2026-12-20T11:39:40-05:00 | 18m | `TEST: BUILDER-22 causes of the faction-wide lows` | done |

Started 2026-12-20T11:21:10-05:00 · Resolved 2026-12-20T11:39:40-05:00 · Elapsed 18m · Active 18m

## Outcome (2026-12-20)
**Intent:** name why whole factions' lists stayed weak after better kit, so the fixes can be planned.

**Applied solution:** `docs/template-review-v1.1.md`, "Why some factions' lists are weak (BUILDER-22)". Three of the eight lists are now above 10 wins. Three are weak because of their kit, tested by playing the same games with the kit changed. For the Choir 700 and Fida'i lists only likely causes are named. The games come from a new test-side tool, `MechanicsProbe` (never in a suite): for every model, how often each ACTION could be taken and was, and the rules that changed its attacks.

**Differs from the plan:** nine changed lists were played as well, since the replays alone could not tell a cause from a coincidence.

**Left out (findings):** BUILDER-25 (guns on poor shooters, 38 templates), BUILDER-26 (the Cavalcade list), SIM-45 (ACTIONS the AI never uses), SIM-46 (Unholy Hymns), SIM-47 (a Dash before the Move). This item changes no list and no AI.

**Phone test:** none (nothing in the app changed).
