# APP-52: Roll history (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account):
"There is no menu to review every roll made so far."

Lane: APP, `[CODE]`, about 1 day. Files: Engine `play/InteractiveSession.kt` (`rollHistory()`); app `GameScreen.kt` (🎲 button), new `HudRollHistory.kt` (`RollHistorySheet`), `Sidebar.kt` (drawer row, Classic link).

## What the game does today
`GameState` reports a `RollEvent` through `rollListener` while it resolves the attack, before the `Motion.Strike` is emitted, so the
toast shows the final dice the moment the animation starts. Your own Strike lasts `1100` (ranged) or `950` (melee) × 1.1 × 1.25 × pace, about
1.5 s / 1.3 s at pace 1; the AI's lasts 2400 × 1.375 ≈ 3.3 s (`InteractiveSession.kt` ~705-715). The snapshot carries only the last 30 rolls
(`rolls = rollLog.takeLast(30)`, ~878); there is no screen that lists them all (the drawer's log tab is the text log).

## Plan
- Engine: `InteractiveSession.rollHistory(): List<RollEvent>`, a copy of the whole `rollLog` (snapshots keep the last 30 so they stay cheap).
  `RollHistoryTest`: after a scripted game the history holds every roll in order with rising ids; after Undo the undone action's rolls are gone
  and none is doubled (the replay re-records them through `rollListener`).
- App: a 🎲 button in the top-left block (next to the turn chip) and a "Dice" row in the ☰ drawer open `RollHistorySheet`: a panel over the
  right half of the map in landscape, full screen in portrait.
  - Newest first, a sticky header per Turn ("Turn 3"), and inside it one line per roll: actor → target badges, title, outcome pill in its tone.
    A tap expands the line to the full `RollCard` with its Explain.
  - Filters: All · Mine · Opponent · one model (set when it is opened from a model sheet, APP-53).
  - Read once on open (`rollHistory()`), refreshed when `view.rolls.size` changes while it is open.
- Classic layout: under the right panel's last rolls, an "All rolls…" link opens the same sheet.
- Later, not in this item: a per-filter tally ("hit 7 of 12, expected 54%") needs each roll's odds kept with it.

## Order and links
Independent. The 🎲 button sits in APP-48's top-left block (if APP-48 is not done yet, put it next to the turn chip). APP-53's sheet opens it filtered on one model.
Checks: PC app compile; engine tests for any engine piece; phone check APP-54 (reserved for 07, shared by APP-48 to APP-53).

## Proposed backlog item
- **APP-52** [CODE]: roll history sheet (all rolls, by Turn, filters), `InteractiveSession.rollHistory()` + `RollHistoryTest`. Plan: `docs/plans/2026-12-13-app-52-roll-history.md`.
