# SIM-40: Defuse Mine is the player's choice, and an attempt ends the move (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Opus]. A rule fix in the engine, an AI choice, and a yes/no prompt in the app built like Leave Mine's. About 1-1.25 h. Compare SIM-41 (a player choice mid-attack with its prompt), which is the same shape.

## The finding
`GameMovement.kt` `checkMines` (~1381): a Combat Engineer that moves into contact with a mine always tries to defuse it. If the Risky roll succeeds, the move goes on. A mine set by the same Engineer (`mine.setter == m.id`) is removed with no roll at all, and no rule backs that. `GamePreviews.kt` (~31) lists the "DEFUSE MINE" roll for every enemy mine on the route.

## The rules (checked)
- **Defuse Mine** (Prussia p.29, Combat Engineer): "When you move a Combat Engineer into contact with a Marker or terrain piece with the MINED Keyword, you can say the Combat Engineer will halt and try to defuse the mine. If you do so, take a Risky Success Roll for the model. If the roll is a Success or a Critical Success, the Marker or terrain piece loses the MINED Keyword."
- **The Combat Engineer** has NEGATE MINED (p.30; `models.json` `combat-engineer`). **MINED** (Rulebook p.26): a mine detonates "unless the model has the NEGATE MINED Keyword". **NEGATE** (p.26): the model "is not affected by the specified Keyword's Effect".
- **Risky Success Roll** (Rulebook p.9): "If you are taking a Risky Success Roll and you fail, the model's Activation is over."

## Reading (planner, 2026-12-19; approved by Christian, 2026-12-19)
1. **It is a choice.** Declining is safe: the Engineer has NEGATE MINED, so the mine stays and the move goes on.
2. **An attempt halts the move whatever the roll.** If it succeeds, the mine is gone, the move has ended there, and the Activation goes on (its other ACTIONs are still open). If it fails, the mine stays and the Activation ends (p.9).
3. **Own mines get no special case.** The book gives none, so the Engineer that set a mine gets the same choice. Declining is free for it too.
4. **Forced moves:** "When you move a Combat Engineer" covers the controlling player's own moves. In a forced move (`forcedPath`, `checkMines(..., forced = true)`) no attempt is offered. The Engineer passes the mine thanks to NEGATE MINED. This drops today's forced-move branch of the failed defuse.

## Design
- **Engine hook:** `BloodChooser.defuseMine(g, m, mineCells, ownMine): Boolean`, defaulting to `g.autoDefuse(m, ...)`.
- **The AI (`autoDefuse`):** attempt when the mine is not its own and (a) a friendly model without NEGATE MINED is within 6" of the mine, or (b) the move has 1" or less left anyway (halting costs nothing). Otherwise decline.
- **`checkMines`:** for a model with `defuse-mine`, outside a forced move, ask the chooser. On no, `continue` (NEGATE MINED). On yes, take the Risky roll (`riskySuccess(m, rng, 0, "DEFUSE MINE")`). A success removes the mine and returns false (the move stops, no `endAct`). A failure calls `endAct(RISKY_FAILED, "DEFUSE MINE")` and returns false. Check that the three walk callers (~1065, ~1082, ~1102) stop the move on `false` without ending the Activation. The Activation should end only through `endAct`.
- **Preview** (`GamePreviews.kt` ~31): list "DEFUSE MINE" only for the first mine on the route that the chooser would attempt. For a human side, that means none until the prompt; show nothing rather than guess. The preview line's text says the Engineer "may halt".
- **Session and app:** `Prompt.DefuseMine(m, mineCells, ownMine)` asked in `InteractiveSession` as `LeaveMine` is (`blessingPrompts` on; otherwise the AI default). The app shows a two-choice card where Leave Mine's is (`Sidebar.kt` ~1596, `HudPrompts.kt` ~41, the foot line ~1011): "Halt and defuse (Risky roll; a failure ends the Activation)" and "Walk past (NEGATE MINED)". The suggested choice comes from `autoDefuse`. Add the new `ui.` and `log.` texts in English and Spanish (`i18n/`).

## Steps
1. **Failing tests first** (in the class with today's mine tests: grep `defuses_the_mine` or `DEFUSE MINE` under `engine/src/test`), each citing Prussia p.29:
   - a chooser that declines: the Engineer walks through an enemy mine with no roll and ends where it was sent;
   - a chooser that attempts, with a scripted success: the mine is gone, the model stands at the contact point, and the Activation is still open;
   - a scripted failure: the mine stays and the Activation is over;
   - a forced move past a mine: no roll, no attempt;
   - its own mine: asked like any other (the old free removal is gone).
2. Hook, `autoDefuse`, `checkMines` and the preview, as in Design.
3. `Prompt.DefuseMine`, the session's answer, the app card, and the texts.
4. `python tools/quicktest.py --run`, `gradlew :app:compileDebugKotlin` and `:app:testDebugUnitTest`. Of the slow classes, `AntiochTest` (Combat Engineers) and `SimTest`.

Commit: `SIM: SIM-40 Defuse Mine is a choice and halts the move (Prussia p.29)`.

## Phone test
None. The prompt is an ordinary two-choice card like Leave Mine, which the 07 smoke check already covers.

## Amendment (2026-12-19, SIM-40)
Christian approved the reading above on 2026-12-19 ("approve all"). The heading now says so; nothing else changes.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T15:54:07-05:00 | 2026-12-19T16:17:23-05:00 | 23m | 5c1421c | done; stale check: small drift |

Started 2026-12-19T15:54:07-05:00 · Resolved 2026-12-19T16:17:23-05:00 · Elapsed 23m · Active 23m

## Outcome (2026-12-19)
**Intent.** Defusing a mine is the player's choice, and an attempt ends the move whatever the roll (Prussia p.29; the Sultanate Sapper has the same text, Sultanate p.14).

**Applied solution.** `BloodChooser.defuseMine` with `autoDefuse` as its default; `checkMines` asks it, halts the move on yes (`ActivationFlags.halted`, which also closes what is left of a multi-step Move or Dash and the later legs of a ghost path) and ends the Activation only on a failed roll. A forced move offers no attempt and the Engineer's own mine is asked about like any other. `Prompt.DefuseMine` and its card in `Sidebar.kt`; card, log, preview and model card texts in English and Spanish. Commit 5c1421c (PR 96).

**Differences from the plan.**
- The hook also takes `left`, what is left of the move, which rule (b) of the AI choice needs (the route still to walk, not the unspent allowance).
- It is asked once, as the model moves into contact: not on each further step beside the same mine, nor when the move starts beside it.
- `BloodChooser.expectsDefuse` answers for the route preview, so a preview never opens the player's card.
- The Defuse Mine text of the Combat Engineer and Sapper cards said the setter defuses its own mine automatically; corrected.

**Tests.** New `DefuseMineTest` (10) and `DefuseMinePromptTest` (2); the forced-move test in `BlowBackTest` follows the new rule. Quick tests 1,819 passed; app compile, 149 app tests, and `AntiochTest` and `SimTest` (40) passed; CI of PR 96 green.

**Left out.** SIM-42 and SIM-43 (findings). **Phone test.** None (07 smoke check covers the cards).
