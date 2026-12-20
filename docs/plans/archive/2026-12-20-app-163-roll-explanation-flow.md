# APP-163: a roll's explanation in the order it happens, with each roll's own dice (plan)

Written against 16edcb7 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. 45-60 min: one engine function rebuilt, one new field, one composable. No design choice: the order is the order the table plays it. Compare APP-142 (30 min) and APP-130 (18 min).

## The finding (Christian, 2026-12-20)
"Reorder and make the flow easier to understand in dice explanation calculation panel and it seems that injury rolls copy the dice graphic from success part."

## Today (16edcb7)
The panel is `ExplainDialog` / `ExplanationView` (`app/.../InfoUi.kt` ~87-140), opened from a roll's card (`RollCard`, `Sidebar.kt` ~227, `e.explain`). Its `Explanation` comes from `GameState.rollExplanation` (`engine/.../sim/GameState.kt` ~869):
1. **Order.** It lists every rolled step first ("Roll: to hit", "Roll: injury", each with "rolled 5, (2), 6"), then appends the whole calculation behind the odds (`base()`: Situation, To hit, Injury dice, Armour and modifier, Result), each title prefixed with the explanation's title. The player reads the injury roll before the to-hit calculation that led to it, and reads "to hit" twice.
2. **The injury dice copy the success dice.** Every rolled step gets `pool = DicePool(2, s.netDice)` and `SectionKind.OTHER`. `DicePoolRow` (`DiceUi.kt` ~90) draws `pool.base` dice from a fixed face list (5, 3, 6, 2 ...), so an Injury step shows the same two generic dice, in the success colour, as the hit step, with a "keep the highest" line, whatever was rolled. A DEADLY roll (3 base dice) or a Bloodbath also gets base 2. The faces actually rolled are only in the text line.
3. The calculation's own "Injury dice" section (`Explain.attack`, `rules/Explain.kt` ~118) has the right base (`Injury.base`), but `DicePoolRow` draws it in the success colours too.

## Steps
1. **Engine: the rolled dice on a section.** Add to `ExplainSection` (`rules/Explain.kt` ~44) `val rolled: List<Int> = emptyList(), val kept: List<Boolean> = emptyList(), val injury: Boolean = false`. Defaults keep every other caller unchanged.
2. **Engine: one flow.** Rewrite `rollExplanation` so the sections follow the table:
   - Situation (from `base()`, if any).
   - For each phase that has a calculation section and a rolled step, the calculation section first, then the rolled step right under it: To hit, then "Rolled" (the hit step's dice, `kind = HIT`); Injury dice, then Armour and modifier, then "Rolled" (the injury or bloodbath step's dice, `kind = INJURY`, `injury = true`, `rolled`/`kept` from the `DiceStep`, `result` = total and verdict).
   - Result last (the odds before rolling, kept as the calculation's "Result" section, retitled "Before rolling").
   - Steps with no matching calculation (a test of an ACTION, a Defuse, a Morale Check) stay as today, one section each, but with their real dice (`rolled`/`kept`) and `pool = DicePool(dice - |net|, net)` so a 3-dice base draws 3.
   - The notes made at the table (`rollNotes`: Black Heart, Blessing, Blood Markers spent) go in the step they changed, as today (`i == 0` puts them on the first step; keep that, but on the first rolled step of the new order).
   - Drop the "Title: " prefix on the merged sections; the dialog's title already names the roll.
   The match between a step and a calculation section is by kind: `DiceStep.injury` (and label `INJURY`/`BLOODBATH`) to `SectionKind.INJURY`/`ARMOUR`, the rest to `HIT`. When `base` is null (no calculation), only the rolled steps show.
3. **App: draw what was rolled.** In `ExplanationView`, a section with `rolled` draws the dice as `RollCard` does (`Sidebar.kt` `Die`, ~60-75: kept dice framed, dropped dice faint), coloured with `diceFill(side = null, injury = sec.injury)` (`DiceUi.kt` ~70, `P.injury` for injury), then its `result`. `DicePoolRow` takes an `injury: Boolean` (default false) and, for a section of kind `INJURY`, draws its dice in `P.injury` with the injury keep text ("roll 3D6, add the 2 highest" style from `Explain.rollText`, which already takes the base).
4. Update `GameState.kt`'s KDoc of `rollExplanation` and `ExplainSection`'s KDoc.

## Tests
- Engine, new `RollExplanationTest` (or in an existing roll-event test): a scripted attack (`ScriptedRng`) that hits and rolls an Injury Roll gives sections in the order Situation?, To hit, Rolled (hit, `rolled` = the hit dice), Injury dice, Armour and modifier, Rolled (injury, `injury = true`, `rolled` = the injury dice, not the hit dice), Before rolling. A DEADLY injury step has 3 `rolled` dice and a pool base of 3. A test of an ACTION keeps one section with its real dice.
- App: `:app:testDebugUnitTest` and the app compile.
- `python tools/quicktest.py --run`.

Commit: `APP: APP-163 roll explanations in table order, each roll with its own dice`.

## Phone test
None new: 07's smoke check opens a roll's card; reword that line to "open a roll's explanation: to hit, then its dice, then the injury and its red dice".

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-20T16:55:00-05:00 | 2026-12-20T17:10:00-05:00 | 15m | see PR 145 | stale check: small drift (GameState.kt KDoc and imports; app files moved to `commonMain` by APP-118); done (Sonnet, tagged Sonnet) |

Started 2026-12-20T16:55:00-05:00 · Resolved 2026-12-20T17:10:00-05:00 · Elapsed 15m · Active 15m

## Outcome (2026-12-20)
**Intent.** A roll's explanation reads in the order the table plays it, and each roll shows its own dice (the Injury Roll no longer copies the to-hit dice).

**Applied solution.** PR 145. `GameState.rollExplanation` merges the calculation (`base`) with the rolled steps by kind: Situation, To hit, Rolled, Injury dice, Armour and modifier, Rolled (injury), "Before rolling" (the odds) last; no "Title: " prefix; a BLAST victim's Injury Roll (no to-hit roll of its own) shows no to-hit calculation; steps without a calculation (an ACTION's test) keep one section each. `ExplainSection` gets `rolled`, `kept`, `injury`; a step's `pool` base is now `dice - |net|` (a DEADLY roll draws 3). `ExplanationView` draws the real faces through a new `RolledDice` (dropped dice faint, Injury dice in `P.injury`); `DicePoolRow(injury)` colours the calculation's Injury pool. New strings `explain.rolled` and `explain.before_rolling` (en, es). Tests: `RollExplanationOrderTest` (order, own dice, DEADLY); `SinPaymentTest` assertion moved to the new order. Differences from the plan: none.

**Left out.** Nothing.

**Phone test.** None; 07's smoke check has no line about the explanation to reword.
