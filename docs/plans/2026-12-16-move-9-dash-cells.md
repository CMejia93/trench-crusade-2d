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
