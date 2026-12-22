# APP-186, APP-187, APP-188: the stat panel on selection, your turn starts on a model, confirmed deployment (plan)

Written against 3503bb7 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** one thread, [THREAD] [Sonnet]. APP-186 45-60 min, APP-187 15-20 min, APP-188 45-60 min.

## Christian's asks (2026-12-22)
- "When a unit is being selected for activation always display the stat menu of the selected unit, but mind that the stats panel won't cover the selected unit."
- "When the opponent's turn ends center the camera and select the nearest not activated ally unit."
- "Deployment phase does not allow to confirm placement, put both information and a check to confirm placement at the action bar."

## Today (3503bb7)
- A tap on a candidate sets `previewId` (reach, targets, ⓘ and ▶ in the bar); the stats open only with ⓘ (`sheetId`, `ModelSheet`: up to 55% of a portrait screen).
- APP-98 moves the camera to the candidate nearest where it looks (`CameraFocus.focusOf`) when the turn passes to you, but selects nothing.
- A lift or a tap in the zone calls `s.deploy(...)` at once; only Undo takes it back.

## APP-186
1. While `Prompt.PickModel` has a previewed model, a compact stat panel shows by itself: name, Movement, Ranged, Melee, Armour, state and markers, weapons with their ranges. "ⓘ" opens the full `ModelSheet` in its place. It closes on ▶ Activate, on a tap that deselects, or with its ✕ (it comes back at the next selection).
2. `HudLayout.panelSide(unit, wide, now)`, pure, from the unit's place on screen (`FocusCtl.project`): landscape, the side (left or right) away from the unit; portrait, the top (under the scoreboard) when the unit is in the lower half, else the bottom above the bar. It keeps its side while the unit stays clear of it, so it does not jump about. The camera's insets include it, so centring puts the unit in the free part.
3. A tapped enemy still opens the full sheet.

## APP-187
4. In the effect that handles APP-98: when the turn passes to you, set `previewId` and `tappedPreview` to `focusOf`'s model after the per-prompt reset, then centre on it. "Nearest" is nearest to where the camera looks, which is where the opponent's last action was. With "Camera follows the action" off it selects without moving the camera. The first pick of each turn does the same. It never activates: ▶ or a second tap does.
5. A tap on another candidate changes the selection as today. Pass and play: after the curtain.

## APP-188
6. A lift or a tap in the zone leaves the ghost standing and `placing` set (model, `DragSnap`), local to the screen: the engine hears nothing. The deployment row gives way to the bar: ⓘ with the model's name and base (opens its panel), what the spot is (in cover, trench floor, distance to the zone's front), ✕ and ✔.
7. ✔ calls `s.deploy(m, g.to, g.at)`; ✕ puts the token back in the row. The ghost can be dragged, or moved by a tap on another cell, before ✔. A tap on another spot off the zone keeps the ghost and says why.
8. The same bar confirms a gun battery, the Altar of Torment (`DeployAltar`) and Rapid Redeployment. "Deploy the rest" is only offered with nothing waiting. Enter and Esc are ✔ and ✕.
9. The ✔ mark over placed models stays (APP-96).

## Tests
`HudLayoutTest`: at the four phone sizes, with the unit in each corner, the panel never covers it. `CameraFocusTest`: the candidate chosen. A `GameScreen` test: after the opponent's last action the nearest candidate is previewed and not activated; a drop sends no `deploy` until ✔, ✕ returns the token, battery and altar too. App compile and `:app:testDebugUnitTest`.
07: smoke steps 3, 4 and 16 reworded.

Commits: one per ID.

## Amendment (2026-12-22, APP-191)
Written against 114cf16 by the planner, after APP-184 and APP-185 were done.
- **APP-186:** the compact panel is its own `HudPanel.STATS`. Its edge is not a row of `edgeOf`: it follows `panelSide` (step 2), and `sheetCovers` never counts it, so it and the bar with ▶ show together. "ⓘ" opens the full `ModelSheet` in its place; in portrait that sheet covers the bar (`sheetCovers`), so it closes with its ✕ or with a tap on the table, which only closes it, and the compact panel and ▶ come back with the same unit selected. Test: ⓘ, close, ▶ is there and activates that unit.
- **APP-187:** Christian put the notification in the bar's place (APP-185, "Change after the Outcome"): it goes when a model you pick brings the bar. A model selected automatically must not wipe it at once: the camera and the selection happen immediately, and the note keeps the place for 2 s or until a tap, then the bar comes in. A tap in those 2 s only ends the note. Test: right after the opponent's last action the note shows with no bar, then the bar with no note.
- **APP-188:** the row to give way is `HudPanel.DEPLOY` (a column at the left in landscape).

## Execution log (APP-186)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-187)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-188)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
