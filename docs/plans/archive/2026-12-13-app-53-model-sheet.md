# APP-53: Model sheet: a model's state now (plan)

Written against commit 36692bf (2026-12-13). No code changed. Requested by Christian on 2026-12-13 (Team account):
"There is no menu to view a model's state now (stats, equipment, actions taken)."

Lane: APP, `[CODE]`, about 1 day. Files: App `GameScreen.kt`, new `HudModelSheet.kt`, `HudActionBar.kt` (ⓘ on the target card and action bar, enemy toggle on the rail), `Board.kt` / `HdBoard.kt` (long-press). No engine change.

## What the screen does today
`UnitSheet` (stats, state pills, weapons, equipment, abilities with their rules) and `ActionHistory` exist (`Sidebar.kt`
1002-1087), but in the HUD they are reachable only through ☰ → Units tab → tap a row. Nothing opens them from the map, the rail or the target
card, and enemy models are not on the rail.

## Plan
- `ModelSheet` (new `HudModelSheet.kt`): a panel 300 dp wide on the right in landscape (the map stays visible on the left), a bottom sheet in
  portrait, with ✕. It holds, top to bottom:
  - `UnitSheet` as it is (name, entry, cost, Move / Ranged / Melee / Armour, Down/Out, markers, Tough, Flying, acted, this Activation's
    Stood up / Moved / Dashed / Shot / Fought; weapons, equipment and abilities, each tap opening its rules);
  - "Actions": `view.history` for this model grouped by Turn, the current Activation first and highlighted;
  - "Rolls": the last 5 rolls with this model as actor or target, as one-line rows, and "All…" opening APP-52's roll history filtered on it.
- Opened by:
  - a long-press on any model on the 2D or 3D map (a tap keeps its meaning: preview, target, lift-to-move);
  - a long-press on a roster rail token;
  - an ⓘ on the target card (the target) and on the action bar (the active model);
  - a tap on the AI caption during its turn (the acting model).
- The roster rail gets the toggle at its top that APP-28 H5 planned (yours / the opponent's models), so an enemy's sheet is reachable without
  finding it on the map.
- No engine change; `HistoryEntry` already has the turn and the actor. (Optional: an activation counter in `HistoryEntry` to group by
  Activation instead of Turn.)
- Long-press check: the active model's drag (`DragCtl`) starts on a drag, not a long-press, and lift-to-move is a tap, so a long-press is free;
  confirm the 3D pointer handler (`HdBoard.kt` ~199) does not treat a still finger as the start of a pan.

## Order and links
Independent. The rolls part links to APP-52 (until it is built, leave out "All…"). The enemy toggle is the one APP-28 (backlog) H5 planned and did not build.
Checks: PC app compile; engine tests for any engine piece; phone check APP-54 (reserved for 07, shared by APP-48 to APP-53).

## Proposed backlog item
- **APP-53** [CODE]: model sheet (stats, state, equipment, actions taken, its rolls) opened by long-press on the map or rail and ⓘ on the target card / action bar; enemy toggle on the rail. Plan: `docs/plans/archive/2026-12-13-app-53-model-sheet.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Execution log

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T13:46:09-05:00 | 2026-12-14T13:49:51-05:00 | 4m | b147ca4 | done |

Started 2026-12-14T13:46:09-05:00 · Resolved 2026-12-14T13:49:51-05:00 · Elapsed 4m · Active 4m

## Outcome (2026-12-14)
- **Intent:** a model's state now (stats, equipment, actions taken, its rolls) is one long-press or ⓘ away from the map, the rail, the target card and the action bar, enemy models included.
- **Applied solution (b147ca4):** new `HudModelSheet.kt` with `ModelSheet` (✕; `UnitSheet` as it is; "Actions" from `view.history` grouped by Turn, newest first, this Turn highlighted "now" while the model is the active one; "Rolls": the last 5 in `view.rolls` where it is actor or target, one line each) and the pure helpers `actionsByTurn` / `rollsOf`. `GameScreen` holds `sheetId`: 300 dp panel right of the rail in landscape (`HudLayout.SHEET_WIDTH`), bottom sheet of at most 55% of the height in portrait; it is a reserved rect for the roll strip's placement. Opened by `detectTapGestures(onLongPress)` on the 2D and 3D boards (`onLong`; a tap and the drags keep their meaning, the 3D pan and `dragGhost` only start after touch slop), a long-press on a rail token, ⓘ on the target card and on the action bar, and a tap on the AI caption (`onCaption`) while it acts. The rail has the ⚑ / ☠ toggle at its top (yours / the opponent's models); a tap on an opponent's token opens its sheet. `ViewState.model` in `Sidebar.kt` is now `internal`.
- **Tests:** `ModelSheetTest` (2 tests: actions grouped by Turn, rolls filtered to the model and capped at 5, newest first); app compile and `:app:testDebugUnitTest` green. No engine change.
- **Differences from the plan:** "All…" is left out (APP-52 is not built yet); the current Activation is approximated by the current Turn because `HistoryEntry` has no Activation counter (the plan's optional piece).
- **Left out:** the "All…" link and a per-Activation grouping (APP-59, finding).
- **Phone test:** APP-54 (07), steps 14-20 for APP-53.
