# BUILDER-25, BUILDER-26: template guns go to models that can shoot (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** both [THREAD] [Opus], one thread, half a day with the runs.

## Today
38 of the 195 templates give a gun that must roll to hit to a model with negative RANGED DICE (Choristers -2, Communicants -3, Wretched -1). Trials in `docs/template-review-v1.1.md` ("What was tried"), wins of 40: the Choir 800 elite list from 2 to 8, the Flock 800 elite list from 7 to 16, and `tp-cavalcade-700-elite-anointed` from 9 to 16 with two Nuns replaced by three Pilgrims with rifles, for 63 ducats less.

## Steps
1. A failing check in `TemplatesTest` (data only, no games): no template gives a roll-to-hit gun to a model with negative RANGED DICE while a model of the same list with better dice may carry it and has no gun. Weapons that do not roll to hit stay allowed. A list where nobody better may carry it goes in a named exception list with its reason.
2. **BUILDER-25**, `TemplateWorkbench` (engine tests): the kit choice weighs a gun by the model's own RANGED DICE (its hit chance), so the generator stops making them. Regenerate only the 38 lists, merge with `tools/merge-templates.cjs`.
3. **BUILDER-26:** put the tried version of the Cavalcade list in.
4. Measure each changed list, 40 games, seed 11, against the New Antioch horde of its category, before and after. A list that loses more than 3 of 40 keeps its old version, unless step 1 rejects it: then try one other swap.
5. Add the changed lists to `docs/template-review-v1.1.md` in the R6 table's form (list, note, wins before and after). `python tools/quicktest.py --run`.

**Christian's review:** the changed lists join BUILDER-19's R6. They ship meanwhile, since every one can be put back from the table.

**Order:** after SIM-47 and SIM-45, whose changes move the results (not locked). Commit: `BUILDER: BUILDER-25, BUILDER-26 guns to the models that can shoot`. **Phone test:** none.

## Execution log
BUILDER-25:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

BUILDER-26:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
