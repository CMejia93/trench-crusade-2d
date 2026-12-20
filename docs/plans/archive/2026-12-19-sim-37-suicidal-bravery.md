# SIM-37: Suicidal Bravery is scored when a charge ends within 1" of the target and another enemy (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. One deed trigger, the scenario's deed list, and a small AI weight, all with clear steps. About 20-30 min. Compare SCENARIOS-4 (deed rows) and RULES-10 (6 min).

## The finding
Scenario I's Glorious Deed Suicidal Bravery (Rulebook p.79) is listed as `unscoredDeeds` in `Scenario.kt` (~86), greyed as "not in this app". The comment says "a charge engages one model". That is not so: the engine already lets a charge go on past contact to finish near other enemies (`chargeWrapsH`, `WrapOption.touching`, `GameMovement.kt` ~980, Rulebook p.18).

## The rules (checked)
- **Suicidal Bravery** (Rulebook p.79, Scenario I): "A friendly model successfully charges two models with the same charge move."
- **Charge Bonus** (p.18): "If after completing the move the charging model is within 1” of the target, the charging model is considered to have successfully completed the charge."
- **Charge Moves** (p.18): "The model must stop as soon as it moves into base contact with the target, unless carrying on with its move would allow it to stay in contact with the target and optionally finish within 1” of any other enemy models." A charge has one target (p.18, Declare Charge), but its move may end within 1" of others.

## Reading (planner, 2026-12-19; approved by Christian, 2026-12-19)
A charge that is completed successfully (within 1" of its target) and ends within 1" of at least one other enemy model on the table has charged two models with the same charge move. That other model may be Standing or Down: p.18's charge text covers "all enemy models, including those that are down". This covers a wrap (`WrapOption.touching`) and also a contact cell that is already within 1" of a second enemy. A Diving Charge counts the same way, because it is a charge.

## Design
- In the charge in `GameMovement.kt` (after `reached` is known and the final position is set, next to `No Escape`): if `reached` and another enemy model `e` (alive, on the table, not `t`) is within 1" of the charger (`near(m, e)`), call `deed(m.side, "Suicidal Bravery")`. `deed` already ignores a deed that the scenario does not list or that this side already has.
- `Scenario.kt` I: move "Suicidal Bravery" from `unscoredDeeds` to `deedVp` at 1 VP (p.79), remove the comment's "cannot happen here", and leave `unscoredDeeds` empty. Keep the field: other scenarios may need it.
- **AI** (`Ai.chargeWrap`, ~245): when the scenario lists Suicidal Bravery and the side has not scored it yet, add a small bonus (`+ 0.5 * p.aggression`) to options with `touching` non-empty. Do the same in `chargeWrap`'s "stay" comparison when the contact cell already touches another enemy, so the AI does not walk away from it. No other AI change.
- The deed's text (`deed.suicidal-bravery.how`, English and Spanish) already reads right. `ScenarioBrief` then shows the row as scored without any change.

## Steps
1. **Failing tests first** (in `ScenarioBriefTest` for the row, and the class with the No Escape deed test for the trigger: grep `No Escape` under `engine/src/test`):
   - Scenario I: a charge whose contact cell is within 1" of a second enemy gives the charging side "Suicidal Bravery" (1 VP at the end);
   - a charge that reaches only its target gives nothing;
   - a charge that falls short, ending within 1" of a different enemy only, gives nothing;
   - in `ScenarioBriefTest`, Scenario I's deed rows have Suicidal Bravery scored at 1 VP and no greyed row.
2. The trigger, the scenario list and the AI weight.
3. `python tools/quicktest.py --run`. Of the slow classes, `ScenarioTest`.

Commit: `SIM: SIM-37 Suicidal Bravery scored for a charge that ends within 1" of two enemies (Rulebook p.79, p.18)`.

## Phone test
None.

## Amendment (2026-12-19, SIM-37)
Christian approved the reading above on 2026-12-19 ("approve all"). The heading now says so; nothing else changes.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC) | 2026-12-20T05:37:00-05:00 | 2026-12-20T05:50:00-05:00 | 13m | see 08 | done (stale check: small drift) |

Started 2026-12-20T05:37:00-05:00 · Resolved 2026-12-20T05:50:00-05:00 · Elapsed 13m · Active 13m

## Outcome (2026-12-20, SIM-37)
**Intent.** Scenario I's Glorious Deed Suicidal Bravery (Rulebook p.79) was greyed as "not in this app"; a charge that ends within 1" of its target and another enemy charges two models with one move (p.18).

**Applied solution.** `GameMovement.kt` (the charge, next to No Escape): when the charge succeeds and the charger ends within 1" of another enemy model on the table (Standing or Down), `deed(m.side, "Suicidal Bravery")`. `Scenario.I`: the deed moved from `unscoredDeeds` to `deedVp` at 1 VP (`unscoredDeeds` is now empty, the field stays). `Ai.chargeWrap`: while the scenario lists the deed and the side has not scored it, `+ 0.5 * aggression` for wrap options that touch another enemy, and the same for staying when the contact cell already touches one. Tests: `SuicidalBraveryTest` (a charge that ends within 1" of two enemies scores it, iff; a charge that reaches only its target does not; a short charge does not; a scenario without the deed does not), `ScenarioBriefTest` (five scored rows, none greyed). Quick suite and `ScenarioTest` pass.

**Differs from the plan.** The plan's "falls short ending within 1" of a different enemy" case is not reachable in the engine: a route that passes within 1" of another enemy stops there as an engagement, so the charge is then not legal; the test checks a short charge with nothing near instead.

**Left out.** Nothing.

**Phone test.** None.
