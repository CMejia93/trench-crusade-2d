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
- **APP-52** [CODE]: roll history sheet (all rolls, by Turn, filters), `InteractiveSession.rollHistory()` + `RollHistoryTest`. Plan: `docs/plans/archive/2026-12-13-app-52-roll-history.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Execution log

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T13:59:33-05:00 | 2026-12-14T14:39:00-05:00 | 39m | f14c03e, 6fe8000 | done |

Started 2026-12-14T13:59:33-05:00 · Resolved 2026-12-14T14:39:00-05:00 · Elapsed 39m · Active 39m

## Outcome (2026-12-14)
- **Intent:** there is a menu to review every roll made so far.
- **Applied solution (f14c03e, 6fe8000):** `InteractiveSession.rollHistory()` (a copy of the whole `rollLog`; after Undo the new session holds only the replayed rolls). New `HudRollHistory.kt`: `RollHistorySheet` (newest first, a sticky header per Turn, one line per roll with actor → target badges, title and outcome pill, a tap expands it to the full `RollCard` with its Explain; filters All / Mine / Opponent / the model it was opened from; read when opened and again when a newer roll arrives), a panel over the right half of the map in landscape and the whole screen in portrait, plus the pure helpers `filterRolls` and `rollsByTurn`. Entry points: the 🎲 turn chip at the top left (HUD), a "Dice" row under the ☰ drawer's header (HUD), an "All rolls…" link above the right panel's rolls (Classic) and an "All…" link in the model sheet's ROLLS (APP-53), which filters on that model.
- **Tests:** `RollHistoryTest` (engine: every roll in order, the snapshot is its tail; after Undo the history equals the reference game's at the earlier prompt, smaller, nothing doubled), `RollHistoryFilterTest` (app: filters and grouping); app compile, all app unit tests, quick suite and slow classes green except `WarbandRulesTest` (choir), which fails only because of Christian's uncommitted `Variants.kt` / `rules.json` work on the PC (CI, which has only committed code, is green).
- **Differences from the plan:** the 🎲 button is the turn chip itself (a separate button widened the top row over the calculation bars in portrait: `HudLayoutTest` failed in CI on f14c03e), so `HudLayout.CAMERA_WIDTH` went from 156 to 176 dp, which also narrows the portrait calculation bars by 20 dp.
- **Left out:** the per-filter tally (needs each roll's odds kept with it, as the plan said) and the per-Activation grouping of the model sheet's actions (APP-59, finding).
- **Phone test:** APP-54 (07), steps 21-25 for APP-52.
