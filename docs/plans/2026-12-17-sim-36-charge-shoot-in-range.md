# SIM-36: Charge and Shoot a model already in range without moving first (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 30-60 min (a rules bug: find the cause, one test; APP-73 took 21m). First of the Match screen review plans (Christian, 2026-12-17: these come first, for his debugging).

## The problem (Christian, Match screen review 2026-12-17)
At the start of an Activation a model with an enemy in Charge range, or in range and Line of Sight of a ranged weapon, is not offered the Charge or the Shoot ACTION; after a Move or a Dash it is. The Rulebook needs no move first: Charge is an ACTION of its own (p.17-18), and so is a Ranged Attack (p.20).

## Steps
1. **Reproduce in the engine first.** In an `InteractiveSession` test (`ScriptedRng`, `Board.open`), put a model with a pistol 6" from an enemy it sees and start its Activation: assert `Prompt.PickAction.shoots` and `.charges` are not empty before any move. Repeat after a Move to compare.
2. **If the engine lists them:** the cause is in the app. Check `HudActionBar` (it shows a button only when the count is above 0), the drawer's lists (`Sidebar.kt`), and the tap handling in `GameScreen.tap` for a mode that hides attacks until the move overlay is closed (`dashOn`, `moveMode`). Fix there.
3. **If the engine leaves them out:** find the filter (`tools/grep.sh -n "movedOrCharged\|fun legalActions\|fun options" -- engine/src/main/kotlin/tc/engine/sim`), likely a condition on `act.moved` or a range measured from a stale position. Fix it and check the AI's list (`Ai.kt`) uses the same function.
4. Tap test on the phone is Christian's: smoke check step for activating a model (07) gains "Charge and Shoot offered before moving".

## Tests
`ActionsBeforeMoveTest` (new, engine): Shoot and Charge offered at the start of the Activation, cites Rulebook p.17-18 and p.20; the quick suite and the slow classes. App compile and app tests if step 2.

Commit: `SIM: SIM-36 Charge and Shoot offered before moving (Rulebook p.17-18, p.20)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
