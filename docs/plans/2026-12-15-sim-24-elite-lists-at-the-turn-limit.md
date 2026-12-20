# SIM-24: small elite lists lose the ducat count at the Turn limit (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-4 h (an investigation, then at most one AI change measured in games).
**Gate:** after step 2, Christian approves the AI change before it is made (it changes how every faction plays). No roster or template change in this item.
**Order:** before BUILDER-22, which re-measures two of the same lists.

## The finding (BUILDER-19 R5)
In the weak lists looked at model by model, every game ran to the Turn limit; the elite side took 70 to 150 ducats of enemies and lost 200 to 350 (`tp-cavalcade-700-elite-anointed`, `naval-choir-800-elite-of-the-deep`; seed 11, games 0-39 against the New Antioch horde). The question: should the AI hold costly models back when it is ahead, or when it cannot trade well, instead of throwing them in?

## Steps
1. **Measure (no code change).** For the two lists, 40 games each as in R5. Log per game: who won and how (VP, ducats, elimination), the Turn each elite model went Down/Out, who it was fighting, and the trade (ducats it took versus its cost). Write a small test-side tool (in `engine/src/test`, not shipped) if `TemplateWorkbench` does not log this already. Also run two horde lists of the same factions as a control.
2. **Name the cause** in `docs/template-review-v1.1.md` (a "SIM-24" section): e.g. elites charge into several enemies; the AI does not value "staying alive" near the Turn limit; objectives pull them into the open; the game-end score counts ducats and the AI does not know it. Propose one AI change with its expected effect, and **stop for Christian's go** (Approvals in 01: a short plain-text summary ending with the question).
3. **Change (after the go).** Likely in `Ai.kt`'s move and charge scoring: a risk term = the model's cost x its chance to be taken Down or Out where it ends, weighed up when the side is ahead on the score or in the last two Turns. Keep it in one function with a profile weight (`p.caution`) so it can be tuned.
4. **Re-measure** the two lists, the two controls and three other factions' templates (40 games each, same seeds). Keep the change only if the two lists gain and no list loses more than 3 wins; put the table in the Outcome.

## Tests
A unit test of the risk term on a staged board (an elite next to three enemies holds back when ahead in the last Turn, charges when behind). `QuickMatchTest`, `SimTest` and the slow classes before delivering.

Commits: `Docs: SIM-24 measurements and cause` (step 2), then `SIM: SIM-24 AI weighs the risk to costly models` (step 3).

## Amendment (2026-12-16, SIM-30)
Written against commit 3de5fee by the Team account, when SIM-30 (backlog) was planned and placed above this item.

**What changes.** SIM-30 gives the AI one worth per model, `GameState.aiWorth(m)` = ducats + 30 per Glory Point (Christian, 2026-12-16). Step 3's risk term weighs "the model's cost" with `aiWorth`, not `cost`, so a model paid in Glory (the Goetic Warlock) or carrying Glory items is held back by its real worth. Step 1's measurements are taken after SIM-30 and SIM-31 (both placed above this item), so the baseline already has both AI fixes. Nothing else changes; the gate after step 2 stays.

## Amendment (2026-12-16, SIM-30 done)
Written by the SIM-30 thread. `aiWorth` counts 10 ducats per Glory Point, not 30 (Christian, 2026-12-16, after measuring both). See also SIM-35 (finding).

## Amendment (2026-12-18, SIM-35)
Written against commit 48b0027 by the planner, clearing SIM-35 (finding, `Affects: SIM-24`), which is folded into this item and removed from 06.

**What changes.** SIM-35 found that nearly every Skirmish game between AIs ends at the Turn limit on the ducat count, where a model paid in Glory counts 0, while `aiWorth` (SIM-30) weighs it at 10 ducats per Glory Point to the end. That is one of the causes step 2 is looking for, so:
- Step 1 also logs, per game, the ducat count at the end and how much of each side's `aiWorth` was Glory.
- Step 2 names whether the Glory weighting in the last Turns is part of the cause. If it is, the proposal Christian approves may be (or include) SIM-35's change: `aiWorth` counts Glory early and only ducats in the last Turns (`GameState.aiWorth(m)` gains the Turn, or a second function for the end-game score), measured as step 4 says.
- Step 3's risk term then weighs the model with the same Turn-aware worth.
- The ⛓ wait for SIM-30 is removed from the 03 entry: SIM-30 is done (08, c8c443d). The gate after step 2 stays. Size: 2-4 h stays (the extra logging is small).

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). No session yet. Step 2's "Approvals in 01" is in 05 ("Approvals"). Step 3's `p.caution` already exists (`Personality.caution`, `Ai.kt` ~11, used by `exposureAt`): add the risk term's weight beside it rather than reusing it, so the term can be tuned alone. Nothing else changes; the gate after step 2 stays.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
