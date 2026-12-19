# Chain: findings batch 2 (2026-12-14)

Written against commit 5ea5428 (Team account). The order of execution for the six findings planned on 2026-12-14. Steps 0 and 1 run **before** the two active chains (HUD batch, findings batch) (Christian, 2026-12-14): BUILD-12 shortens every later test run, and it needs Python on the PC, so BUILD-11 moves ahead with it. Steps 2-5 run after the active chains.

SIM-20 (campaign rules) stays in 06: it is the BUILD-1 decision (whether to plan a campaign mode), not a plan. APP-45 is done; MOVE-4, MOVE-5, APP-46 and APP-47 already have their plan (`2026-12-13-movement-and-screen-fixes.md`) and are handled by DOCS-5 (backlog).

| Step | Item | Plan | Lane | Waits for | Gate |
|---|---|---|---|---|---|
| 0 | BUILD-11 (backlog, moved here from the findings-batch chain step 3) | `2026-12-13-findings-batch-plans.md`, P1 | CODE | Christian installs Python 3.12 (`winget install Python.Python.3.12`, then `python --version`) | none (approved 2026-12-13) |
| 1 | BUILD-12 | `2026-12-14-build-12-changed-tests-only.md` | CODE | step 0 | the 01 sentence |
| 2 | BUILDER-17 + BUILDER-18 (one session) | `2026-12-14-builder-17-court-kit-warning.md`, `2026-12-14-builder-18-no-leader-warning.md` | CODE | the active chains | none (D1 answered: yes) |
| 3 | SIM-22 | `2026-12-14-sim-22-broken-on-the-wheel-screen.md` | CODE | the active chains | none (card approved; D1 answered: yes) |
| 4 | APP-57 | `2026-12-14-app-57-drag-to-deploy.md` | CODE | the HUD chain (same `GameScreen.kt`) | none |
| 5 | BUILDER-19 | `2026-12-14-builder-19-template-review.md` | THREAD | step 2 | none (R6 answered) |

Steps 2 and 3 touch different files and can run in either order; step 3 and 4 both touch the pre-deployment screens, so run them one after the other.

## Decisions (Christian, 2026-12-14)
1. BUILD-12 is a Python script, run after BUILD-11 puts Python on the PC.
2. BUILDER-18 D1: yes, the Wisdom and Envy templates with Glory buy a Troop Flag.
3. SIM-22: the card is approved, and it (with the Pain Engine card) is asked with automatic deployment too.
4. BUILDER-19 R6: Christian reviews the 21 weak templates (the 0-1/10 rows of the BUILDER-20 report), after the R5 rerun.
5. BUILD-11 and BUILD-12 run before the active chains (steps 0 and 1 above). 03 changes accordingly: BUILD-11 leaves the findings-batch chain's step 3 (BUILD-10 and APP-41 stay there; APP-41's generator run is then unblocked as soon as step 0 is done).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
