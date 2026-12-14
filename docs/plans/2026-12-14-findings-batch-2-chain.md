# Chain: findings batch 2 (2026-12-14)

Written against commit 5ea5428 (Team account). The order of execution for the six findings planned on 2026-12-14. Proposed to run after the two active chains (HUD batch, findings batch), except step 1, which Christian may move ahead because it shortens every later test run.

SIM-20 (campaign rules) stays in 06: it is the BUILD-1 decision (whether to plan a campaign mode), not a plan. APP-45 is done; MOVE-4, MOVE-5, APP-46 and APP-47 already have their plan (`2026-12-13-movement-and-screen-fixes.md`) and are handled by DOCS-5 (backlog).

| Step | Item | Plan | Lane | Waits for | Gate |
|---|---|---|---|---|---|
| 1 | BUILD-12 | `2026-12-14-build-12-changed-tests-only.md` | CODE | BUILD-11 (Python on the PC), unless D1 = Gradle | D1 Python or Gradle; 01 sentence |
| 2 | BUILDER-17 + BUILDER-18 (one session) | `2026-12-14-builder-17-court-kit-warning.md`, `2026-12-14-builder-18-no-leader-warning.md` | CODE | none | BUILDER-18 D1: Troop Flag in Wisdom and Envy recipes |
| 3 | SIM-22 | `2026-12-14-sim-22-broken-on-the-wheel-screen.md` | CODE | none | OK for the card; D1 ask with automatic deployment too |
| 4 | APP-57 | `2026-12-14-app-57-drag-to-deploy.md` | CODE | the HUD chain (same `GameScreen.kt`) | none |
| 5 | BUILDER-19 | `2026-12-14-builder-19-template-review.md` | THREAD | step 2 | R6: reduced human review |

Steps 2 and 3 touch different files and can run in either order; step 3 and 4 both touch the pre-deployment screens, so run them one after the other.

## Questions for Christian (one message)
1. BUILD-12: Python script after BUILD-11 (recommended), or a Gradle property now?
2. BUILDER-18: Wisdom and Envy templates with Glory buy a Troop Flag for the +1 Morale DICE (recommended yes)?
3. SIM-22: OK for a Broken on the Wheel card before deployment, and ask it (and the Pain Engine) with automatic deployment too (recommended yes)?
4. BUILDER-19: review only the flagged templates plus one per faction (about 15) instead of all 183?
5. Run step 1 before the active chains?
