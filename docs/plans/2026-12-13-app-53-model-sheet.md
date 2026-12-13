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
- **APP-53** [CODE]: model sheet (stats, state, equipment, actions taken, its rolls) opened by long-press on the map or rail and ⓘ on the target card / action bar; enemy toggle on the rail. Plan: `docs/plans/2026-12-13-app-53-model-sheet.md`.
