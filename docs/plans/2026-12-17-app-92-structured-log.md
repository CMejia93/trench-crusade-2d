# APP-92: a structured, detailed log with links to every roll (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-4 h (engine history entries in English and Spanish, the log panel). After the APP-80 plan (APP-91 puts the log in the game menu's left panel): ordered, not locked. APP-64 (Spanish, started) is not locked: the catalog test catches missing strings.

**Decided (Christian, 2026-12-17, Match screen review):** log entries more structured and detailed, with links to every roll calculation behind them.

## Today (3fbf1b8)
`HistoryEntry` (`InteractiveSession.kt` ~212) one line per event; rolls are `RollEvent`s with `Explanation`s (`rollHistory()`, `HudRollHistory.kt`); a model sheet groups actions by activation (`actionsByActivation`, `HudModelSheet.kt` ~61-75).

## Steps
1. Entry shape (engine, `play/LogEntry.kt`): turn and activation header; then per action: actor → ACTION → target, the weapon or spell, the modifiers named (cover, long range, +DICE/-DICE and why), the result (hit, Injury result, Down, Out of Action, markers gained), and `rollIds` of every roll behind it. Built from the history and roll events, no new game state.
2. Text through `Tr` with keys in both catalogs (English and Spanish; CAPS keywords stay English, APP-64's rule).
3. The log panel (APP-91): grouped by turn and activation, collapsible; each roll id is a link opening that roll's full calculation (the `RollStrip` with its `Explanation` and `OutcomeBars`).
4. Filters as the roll history has (mine, theirs, one model).

## Tests
`LogEntryTest`: a scripted shot and a fight give entries with every roll id and the modifiers; the translation catalog test. App compile and app tests; the quick suite. 07: no new test.

Commit: `APP: APP-92 structured log with roll links`.

## Amendment (2026-12-18, APP-136)
APP-136 (backlog, `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`) turns the roll history into a panel pulled down from a handle at the top centre, and removes the 🎲 turn chip. Step 3's roll links open that panel scrolled to the roll, with its card open, instead of opening a `RollStrip` of their own. If APP-92 runs before APP-136, keep step 3 as written; APP-136 then points the links at its panel.

## Amendment (2026-12-18, APP-140)
APP-140 (backlog, same plan file as APP-136) replaces the APP-91 game menu with a full-screen pause screen whose Log button shows the log at full height. Step 3's log panel is that view, not the menu's left panel. If APP-92 runs before APP-140, keep step 3 as written; APP-140 moves the log with it.

## Amendment (2026-12-18, APP-142)
APP-142 (backlog, `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`) adds `rollIds` to `HistoryEntry`, set when the action's entry is made. Step 1's `rollIds` come from there instead of being matched afterwards. If APP-92 runs first, it adds that field itself as APP-142 step 1 describes, and APP-142 skips that step.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
