# MOVE-9: the Dash grid shows only some of the cells a model can reach (plan)

Written against commit 480762f (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 45-90 min (reproduce first, cause unknown; SIM-26's placement bugs took 28 min plus SIM-27's 48 min).

## The report
Christian (2026-12-16): the Dash grid shows only some of the cells the model can move to. Model, table and whether it had already moved were not given; he thinks it was not a PILGRIM or an Envious Yoke Fiend.

## What the code does (480762f)
- Move and Dash both come from the same route search: `moveCells(m, allowance)` (`moveSearch`). The Dash budget is `dashBudgetH` (`GameMovement.kt` ~46): what is left of a Dash already begun (`multiStep && act.dashOpen`), else the model's Movement (3" for `slow` / `slow-and-creeping`), else 0 (already dashed, or the Book of Battle Prayers).
- `dashCells` (`GameMovement.kt` ~30) narrows the cells only for PILGRIM models without ELITE and Envious Yoke Fiends (to the cells nearest a visible enemy, as their rules ask).
- Drawing (`GameScreen.kt` ~424-445) has three places that can hide Dash cells. Check each:
  1. `Prompt.PickAction`: `(dashCells as DASH) + retreatCells as RETREAT`: a `Map` plus, so every Dash cell that is also a Retreat cell is drawn as Retreat. A model next to an enemy (or one that has just left combat) shows a Dash area with the Retreat cells cut out of it. **First suspect.**
  2. `Prompt.PickModel` preview: only `dashCells - moveCells` is drawn as DASH, the rest as MOVE (by design: "the Dash reaches further"). If Christian read the preview's green Move cells as "not Dash", the grid is right and only the legend is unclear.
  3. While an action plays the Move, Dash and Retreat areas are hidden (APP-25); after a Move the Dash area is drawn only from the next prompt.

## Steps
1. **Reproduce in the engine** with a new `DashCellsTest` (cite the Rulebook's Move and Dash ACTIONs; find the page with `tools/book.py --dir rules` before writing it): for every model of one template per faction, deployed on two tables (an open one and Village), compare `dashCells` with `moveCells` at the same allowance, before and after a Move. Expect equal sets for models that are not bound; list every model where they differ. Also check `dashBudgetH` against the Movement printed on the profile.
2. **Reproduce the drawing:** extract the overlay choice in `GameScreen` (the `overlays0` `when`) into a pure function in the engine or an app helper with a unit test (`HudLayoutTest` style), and test case 1 above: a model in base contact with an enemy shows every Dash cell as DASH, with Retreat cells drawn on top only where the Dash cannot reach (or as a separate outline: pick the one that keeps both readable; no design choice for Christian unless both are unreadable).
3. **Fix what step 1 or 2 finds.** If the engine (step 1) is wrong and the fix needs a rules reading, stop and write a `[BLOCKER]` finding (01, case 2).
4. **Say why the area is narrowed** when `dashCells` filters it (the bound case): the Dash button's caption or the map legend reads "Dash: must end as close as possible to an enemy (rule name)". Text in both catalogs (APP-64: `i18n/en.json`, `es.json`).
5. If nothing reproduces, write what was tested in the Outcome and add a phone check to 07 asking Christian for the model and table (07 "For agents": numbers a plan needs).

## Tests
`DashCellsTest` (new, quick: one template per faction, two tables), the overlay test, `HumanMoveStressTest` and `SkirmisherTest` stay green. `quicktest.py --run`, then the quick suite and the slow classes before delivering (`GameMovement.kt` is main code).

Commit: `MOVE: MOVE-9 Dash grid shows every reachable cell (Rulebook)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T12:38:22-05:00 | 2026-12-16T12:55:09-05:00 | 17m | eda06e2 | done |

Started 2026-12-16T12:38:22-05:00 · Resolved 2026-12-16T12:55:09-05:00 · Elapsed 17m · Active 17m

## Outcome (2026-12-16)
**Intent.** Find out why the Dash grid showed only some of the cells a model can move to, fix it, and say on the map when a rule narrows the Dash.

**What was found.**
- **Engine:** for every model of every template, on an open table and the Village, before and after a Move, the Dash area is the whole Move area unless a rule of the model narrows it. The rules that do: PILGRIM without ELITE and Envious (Rulebook p.26, Court p.28), and Slow (Scripture Guardian, Mercenaries p.11) and Slow and Creeping (every Trench Ghost, Heretic Legions p.14), which Dash as Movement 3": 28 cells against 112 in the open. The plan did not list the two Slow rules as suspects; they give the reported symptom on a model that is neither a PILGRIM nor Envious. The grid was right and nothing on the map said why it was small. Which model Christian saw is not known, so this is the likely explanation, not a confirmed one.
- **Drawing:** the first suspect (Retreat cells over Dash cells) cannot happen: a Dash is offered only out of combat and a Retreat only in it, and a test now holds that.

**Applied solution** (eda06e2).
- `GameState.dashLimit` names the rule; `Prompt.PickAction.dashLimit` carries it; the map shows it under the top bars while Dash is on ("Dash counts as Movement 3\" (Slow and Creeping)"), in English and Spanish.
- `reachOverlays` (`Board.kt`) draws the whole Dash or Move area, with Retreat only where it does not reach, as a tap reads the cell.
- Tests: `DashCellsTest` (all templates' subfactions, two tables), `ReachOverlaysTest` (app). Quick suite, app compile and slow classes green.

**Differs from the plan.** The caption is on the map, not on the Dash button. No phone check was added: the symptom has an explanation, and Christian is asked for the model in the report.

**Left out.** MOVE-10 (finding): a bound Dash offers only the cells nearest the closest visible enemy, though the rule says "an enemy model".

**Phone test:** none (07 smoke check, step 6).
