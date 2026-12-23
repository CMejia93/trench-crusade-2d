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
| 1 | 2026-12-23T06:56:00-05:00 | 2026-12-23T11:14:56-05:00 | 4h 18m | `BUILDER: BUILDER-25, BUILDER-26` | done; stale check: small drift |

Started 2026-12-23T06:56:00-05:00 · Resolved 2026-12-23T11:14:56-05:00 · Elapsed 4h 18m · Active 4h 18m (both items together; most of it games running)

BUILDER-26:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T06:56:00-05:00 | 2026-12-23T11:14:56-05:00 | 4h 18m | `BUILDER: BUILDER-25, BUILDER-26` | done; stale check: small drift |

Started 2026-12-23T06:56:00-05:00 · Resolved 2026-12-23T11:14:56-05:00 · Elapsed 4h 18m · Active 4h 18m (both items together; most of it games running)

## Outcome (2026-12-23): BUILDER-25, BUILDER-26
- **Intent:** the ready-made lists stop giving guns to models that can hardly hit, and the Cavalcade 700 elite list gets some shooting.
- **Applied solution** (`BUILDER: BUILDER-25, BUILDER-26`): `misplacedGuns` (`TemplateWorkbench.kt`) finds a gun that rolls to hit on a model with negative RANGED DICE when a better shot of the same list without a gun could carry it legally; `TemplatesTest` now fails on any. The generator weighs a gun by its bearer's hit chance, makes a list again while it has a misplaced gun, and takes `-PtemplateOnly=id,id` to make only some lists. 36 of 195 lists changed: 25 remade, 10 kept as they were with the guns handed over, and the Cavalcade list by hand.
- **Result:** 40 games each, seed 11: 515 wins of 1,520 before, 616 after; the Cavalcade 700 elite list 3 to 16. Table and lists: `docs/template-review-v1.1.md`, "Guns to the models that can shoot".
- **Differences from the plan:** (1) no exception list was needed: a list where nobody better may carry the gun passes the check by itself (among them the hand-made `court-700-horde-rabble`); (2) a remade list that lost more than 3 wins was replaced by the old one with its guns handed over (10 lists), or by the old one unchanged when the check allows it (2 lists); (3) `court-lust-800-horde-pleasure-host` ends 6 wins lower (32 to 26): the check rejects the old list and both tries were lower; (4) the tried Cavalcade version left 63 ducats unspent, so it has a fourth Pilgrim with a rifle.
- **Tests:** the classes `quicktest.py` picks, 412 passed; the four slow `TemplateSynergy` classes passed.
- **Left out:** nothing. Christian reviews the changed lists with BUILDER-19's R6. **Phone test:** none.
