# APP-260: one movement button: off, Move, Dash, off (plan)

Written against 1b344be9 (main, planning conversation, 2026-12-27). No code changed or run; today's behaviour was read in the code.

**Lane, model, size:** [CODE] [Sonnet], 1.5-2 h Active. No gate.
**Order:** one thread and one pull request with APP-259, this one first, a commit each: both rewrite the same functions. After APP-243, not beside SCENARIOS-33 (APP-259's `Board.kt`).
**Collisions checked (1b344be9):** APP-259: same functions, amended and ordered. APP-28 H7 (removes the Classic layout) and APP-103: `GameScreen.kt`, `HudActionBar.kt`, ordered. APP-243, being built: `Board.kt`, `MapBuilder.kt`, not touched here. Open PRs 146 and 147: leftovers of finished items. The rest: none. The plan on passing through floors and instant climbs was being written at the same time and could not be checked.

## Christian's finding (2026-12-27)
"Turn movement/dash into a toggle action, do not enable movement by default (the button should activate the movement action, then pressed again the dash action and again it turns off movement like how the unit started)."

This replaces his choice in APP-85 (no Move button, the Move range shown at once). No rule changes: it is only which ACTION a tap or drag means.

## What it does
| Press | Range on the map | Button |
|---|---|---|
| (unit just activated) | none; the map only pans and shows units | 👣 and the Move's inches, unlit |
| 1st | Move | 👣, lit blue |
| 2nd | Dash | ⚡ 🎲 and the Dash's inches, lit amber |
| 3rd | none | as at the start |

- A step that is not open is skipped: with the Move used it goes off, Dash, off. With neither open the button is grey if the unit has Dashed, else absent, as ⚡ is today.
- **In melee** Move and Dash are the ring round the enemy. Retreat stays a button of its own, on and off. Only one of Move, Dash and Retreat is on at a time (APP-259).

## Steps
1. **One state.** `enum class MoveCtl { OFF, MOVE, DASH, RETREAT }` in place of `dashMode`, `retreatMode` and `moveIntent` in `GameScreen.kt`. Pure functions beside `barButtons`: `next(p, now)` for the button and `open(p, mode)`, which falls back to OFF when the mode has no cells. `dashOn`, `retreatOn` and `moveMode` read it. Nothing turns on by itself any more, not even when only a Dash or a Retreat is left.
2. **When it resets.** OFF at each new prompt, with one exception: after a step of a Move or Dash that has inches left, that same mode stays on, so a split move goes on and a Dash step is never followed by a new Move by mistake (`lastDashFor` becomes the mode and unit of the last step). Opening Attacks, Charge or Act turns it OFF.
3. **OFF on the map.** No range, no hover route, no drag of the model: `rangeDraw0`, `hoverMode` and `dragCtl0` give nothing, so a drag pans. A tap on the active model or on open ground says `ui.map.note.pressMove`: en "Press 👣 to move", es "Pulsa 👣 para mover"; in melee `ui.map.note.inMelee` (APP-259). Taps on enemies and friends as now. Add the mode to the keys of `rangeDraw0`'s `remember`.
4. **Changing mode with a path laid.** Move to Dash keeps the ghosts, measured again, as now. To OFF or Retreat clears the path. Esc, ✕ and right click: first the path, then the held model, then the mode (`cancel()`).
5. **Before activation.** The range of a unit only looked at stays, as information. A tap in it no longer activates the unit and lays a move (`queued` goes): it says to activate first (`ui.map.note.activateFirst`, en "Activate the unit first", es "Activa primero la unidad").
6. **The button.** `barButtons`: `move` in `dash`'s place, same width, so the bar's layout does not change. The camera frames the range on Move and Dash, not on OFF.
7. **Keys.** M presses the button. D goes straight to Dash, or off. R is Retreat (new `Cmd.RETREAT`; it was on M). `barKey`, `ui.keys.*` in en and es.
8. **Classic layout:** unchanged; it starts on Move, since it has its own two chips and goes with APP-28 H7.

## Tests
- New `MoveCtlTest`: the cycle with both open, only Move, only Dash, none; in melee; a mode whose cells are gone is OFF; what stays after a split Move and a split Dash.
- `HudLayoutTest`: `move` in the order, its icon and label in each mode, "no Move button" turned round. `KeysTest`: M, D, R. `RangeDrawTest`: OFF draws nothing.
- Tests that tap or drag right after activating press the button first: check `HudRouteTest`, `CameraFirstTest`, `SelectionTest`, `PassAndPlayTest`, `TargetRowTest`, `SavesTest`.
- `:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, `LanguageTest`, CI.
- Once on the built web page with APP-259's look, 2D and 3D: activate (nothing lit, a drag pans), press three times, a split Move, a Dash in two steps, Esc.
- 07, smoke check: step 5 starts with the button; step 6: press it again for the Dash, again to turn it off. Reword the phone-only steps that drag a model with no press.

Commit: `APP: APP-260 one button turns on the Move, then the Dash, then neither`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Outcome (2026-12-28)
- **Intent:** movement is off when a unit is activated, and one button turns on the Move, then the Dash, then neither.
- **Applied:** `MoveCtl` (new, `app/.../MoveCtl.kt`) replaces the Dash and Retreat flags of `GameScreen.kt`; the bar's `move` button, M, D and R. One commit for this item and APP-259.
- **Beyond the plan:** the tactical HUD never showed tap notes during an Activation (seen on the built web page), so "Press 👣 to move" would have been silent; notes now show over the map.
- **Checked:** 581 app tests, 3,054 quick tests, app compile, the built web page in 2D and 3D (activate, a tap with movement off, three presses, a split Move, a Dash path and its ✕). Esc and Enter did not reach the page from the browser used, so they are covered by the code and not seen.

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Code thread | 2026-12-27 23:33 | 2026-12-28 00:10 | 37m | see 08 | done |
