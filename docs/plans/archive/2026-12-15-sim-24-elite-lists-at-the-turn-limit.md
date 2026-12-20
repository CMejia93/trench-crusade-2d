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

## Amendment (2026-12-20, code)
Steps 1 and 2 are done: `docs/template-review-v1.1.md`, "Why the small elite lists lose the ducat count (SIM-24, 2026-12-20)". The cause the plan expected (costly models thrown in, or a lead not protected) did not hold, and neither did SIM-35's Glory weighting.

**What changes, if Christian approves at the gate.** Step 3 is no longer the risk term. It is a "gun pull" in `HeuristicAi.potentialAt` (`Ai.kt`), with its own weight beside `Personality.caution`, 0.25 to start. For a ranged weapon `w` and enemy `e`, when from cell `pos` the gun is out of range, has no sight, or is HEAVY and the model moved:
`best = max(best, attackValue(g, m, w, e, pos, e.pos) * pull * (2 if in range and in sight, else 1) * max(0, 1 - inchesShort / 30))`.
Step 4 stays as written; the two lists and the two controls were already tried with it (the table in the review), so three other factions' templates and the slow classes are left. Its unit test becomes: a model with a gun out of range moves toward a cell it can fire from, and a HEAVY gun's model stops where it has a target next Turn. Whether the rule "keep only if the two lists gain" means wins or ducats taken is part of the question at the gate: wins rose by 0 to 2, inside the noise.

## Amendment (2026-12-20, code: the gate)
**Christian approved the AI change** (2026-12-20, decision card: "Approve, with the 3-faction check"). Step 3 is the "gun pull" of the amendment above, in place of the risk term for costly models.
- **The rule of step 4 is now:** test three other factions and drop the change if any list loses more than 3 wins of 40; keep it if the two elite lists take more ducats, even without clearly more wins.
- **The lists, picked before any result was seen:** the 800 elite and horde templates of the Sultanate, the Heretic Legions and the Black Grail (many guns, some, few), same games as before (seed 11, games 0-39, against the New Antioch horde). The four lists of steps 1 and 2 are played again with the delivered code.
- **The weight** is `Personality.gunPull` (0.25), so a test can switch it off.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| PC code thread | 2026-12-20T09:35:00-05:00 (about) | 2026-12-20T10:08:55-05:00 | 0h 33m | PR 135 (probe and docs) | part: steps 1 and 2; gate: approve the gun pull in the AI's moves in place of the risk term? Stopped here: no AI change is in the code |
| 2 (PC thread) | 2026-12-20T11:00:04-05:00 | 2026-12-20T11:20:30-05:00 | 0h 20m | DOCS commit of this Outcome | done; amended; the approved change failed its check and was dropped |

Started 2026-12-20T09:35 (about) · Resolved 2026-12-20T11:20:30-05:00 · Elapsed 1h 46m · Active 0h 53m

## Outcome (2026-12-20)
**Intent:** find out why small elite lists lose the ducat count at the Turn limit, and change the AI if that is the cause.

**Applied solution:** the cause is named in `docs/template-review-v1.1.md` ("SIM-24"): the lists rarely get to attack and are shot while they walk, partly because the AI gives a gun no value where it cannot fire yet. **No AI change is in the code.** Christian approved the gun pull on 2026-12-20 on the condition that it is dropped if any list loses more than 3 wins of 40, and both Black Grail lists did:

| List | Without it | Both sides have it | Change in wins |
|---|---|---|---|
| tp-cavalcade-700-elite-anointed | 9-0-31, taken 150 | 9-2-29, taken 167 | 0 |
| naval-choir-800-elite-of-the-deep | 2-0-38, taken 75 | 4-0-36, taken 134 | +2 |
| tp-cavalcade-700-horde-blood-procession | 12-1-27, taken 131 | 12-2-26, taken 136 | 0 |
| naval-choir-800-horde-congregation | 11-1-28, taken 154 | 14-0-26, taken 210 | +3 |
| sultanate-800-elite-janissary-guard | 30-0-10, taken 259 | 33-0-7, taken 263 | +3 |
| sultanate-800-horde-azeb-levy | 27-1-12, taken 258 | 27-1-12, taken 266 | 0 |
| hl-800-elite-elite | 27-1-12, taken 231 | 25-1-14, taken 271 | -2 |
| hl-800-horde-horde | 30-1-9, taken 274 | 34-0-6, taken 319 | +4 |
| **grail-800-elite-plague-knights** | 31-2-7, taken 197 | 24-2-14, taken 201 | **-7** |
| **grail-800-horde-thrall-swarm** | 26-0-14, taken 197 | 20-1-19, taken 200 | **-6** |

The four lists of steps 1 and 2 gave the same results as before with the code written for delivery, so the change was the one approved. It helps lists with guns; the Black Grail, with few, lost more models with it ("lost" went from 68 to 116 and from 117 to 135 ducats a game). Whether its own gunners walking up or the enemy's gunners using their guns better did that was not measured.

**Differs from the plan:** the risk term was not built (the measurements of step 2 ruled its cause out), so there is no unit test of it and no AI change.

**Left out:** a smaller version of the change: SIM-44 (finding). Both elite lists stay weak: BUILDER-22 looks at them next.

**Phone test:** none (nothing in the app changed).
