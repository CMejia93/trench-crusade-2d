# RULES-10: Choking Gas staggers models caught in the BLAST away from the target point (plan)

Written against commit 5bb2c2b (2026-12-18, Claude Code project, planning conversation). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 20-30 min (one branch shared with the Infernal Bomb's, one test).

## The finding
`GameAttacks.kt` ~937: a model hit by Gas Bombs (Artillery Witch, Knights of Avarice) and not taken Out of Action staggers D3" straight away from the Witch (`blowBack(t, a, d, rng)`), whichever model it is.

## The rule (Heretic Legions p.16, Choking Gas, checked)
The model that was the target, or the model the target point scatters onto, staggers directly away from the Artillery Witch; a model caught in the BLAST staggers directly away from the target point. D3" rolled for each model, even if Down, no Climb. That is exactly Mighty Explosion's split (Infernal Bomb, RULES-6), the branch right below it: `blastPoint` and `infernoDirect` are set by both `blast()` (the target) and the point attack (the model under the landing point) for every BLAST weapon, Gas Bombs included.

## Steps
1. **Failing test first** in the test class that holds RULES-6's Infernal Bomb blow-back test (grep `mighty_explosion` / `RULES-6` under `engine/src/test`): an Artillery Witch with Gas Bombs hits a target; a second enemy caught in the BLAST on the far side of the target point from the Witch's line is pushed away from the point (its distance to the point grows and its direction differs from "away from the Witch"); the target itself moves away from the Witch. `ScriptedRng` for the hit, the injuries (no Out of Action) and the D3s.
2. Merge the two branches: one `if ((w.id == INFERNAL_BOMB || w.id == "gas-bombs") && ...)` with the `blastPoint` / `infernoDirect` choice, keeping each weapon's own log line (`choking_gas_staggers`, `mighty_explosion_is_blown_away`). Update the comment to cite both pages.
3. Nothing else changes: `cannotBeMoved` is still asked, and Down models still stagger (the rule says "even if it is Down", so no `staysDown`).

## Tests
The new test, `HereticLegionsVariantsV11Test`, the RULES-6 test. `quicktest.py --run`, then the quick suite and the slow classes (main code changed).

Commit: `RULES: RULES-10 Choking Gas staggers BLAST victims away from the point (Heretic Legions p.16)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T03:21:58-05:00 | 2026-12-19T03:27:33-05:00 | 6m | df34390 (PR 69) | done; stale check: small drift (line numbers) |

Started 2026-12-19T03:21:58-05:00 · Resolved 2026-12-19T03:27:33-05:00 · Elapsed 6m · Active 6m

## Outcome (2026-12-19)
**Intent:** a model caught in the BLAST of a Gas Bomb staggers away from the target point, not from the Artillery Witch (Heretic Legions p.16).

**Applied solution** (df34390, PR 69): one branch in `GameAttacks.kt` for the Infernal Bomb and the Gas Bombs, each with its own log line. Tests in `InfernalBombTest`: a hit, and a scatter onto another model.

**Differences from the plan:** the quick suite and the slow classes were not run locally, as `CLAUDE.md` now says (only what the change touches): the quicktest set ran, and no slow class uses Gas Bombs.

**Left out:** nothing.

**Phone test:** none.
