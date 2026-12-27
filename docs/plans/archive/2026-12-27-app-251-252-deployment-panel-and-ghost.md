# APP-251, APP-252: the deployment cards, and the model's ghost while placing (plan)

Written against 77a43ee (planning conversation). No code changed.

**Lane, model, size:** a pull request each, no gate. APP-251 [CODE] [Sonnet], 40-50 min. APP-252 [CODE] [Opus], 60-90 min.
**Waits:** APP-250, then in number order. No `PROTOCOL` change.
**Collisions checked (77a43ee):** all six items of 2026-12-27 (APP-250 to 255) touch `GameScreen.kt`, so they run one at a time, in number order. APP-248 (PR 311, in progress): `UnitFigure.kt`, `Platform.web.kt`, `Table3d.web.kt`; start after it is merged. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `HudCamera.kt`, `Board.kt`, `HdBoard.kt`, `InteractiveSession.kt`; they rebase on this work.

## Christian's findings (2026-12-27)
- "When deploying, turn the deploying rest button into "auto" make it the same shape as the unit cards on the deployment panel but always showing at the end"
- "Remove the info button under every model card in the deploy panel"
- "Move the number of each unit to the bottom left corner of each cell in the deploy panel (it's drawn over the model sprite)"
- "When selecting a deployment position also show a ghost sprite of the model on the table"

## APP-251: the deployment cards
Files: `HudDeployRow.kt`, `HudCamera.kt` (`HudLayout` numbers), `GameScreen.kt`, `en.json`, `es.json`, `HudLayoutTest`, `SelectionTest`.
1. **Auto card.** `RowButton` becomes a card with the size, frame and padding of `RowToken`: ⚡ where the figure is, "Auto" in both languages where the name is. Tag `hud-deploy-rest` and what it does stay. In a redeploy (`prompt.redeploy`) the same card says "Keep" / "Dejar".
2. **Always showing.** It stands outside the scrolling list: fixed at the right end in portrait, fixed at the bottom of the column in landscape, while the units scroll beside or above it. (APP-254 turns the landscape column into the same row as portrait, so spend nothing extra on the column.) The list ends where the card begins, so no unit is under it.
3. **No ⓘ** under the cards; `hud-deploy-info` goes. The status stays reachable: the bar shown after a unit is placed has its own ⓘ. The panel to choose a unit to activate uses the same card and loses it too; its summary panel has "Full status".
4. **The number** (`TokenBadge`) is drawn after the figure, in the bottom left corner of the figure's cell, about 18 dp, so it reads over the picture. Same in both panels and for guns (`GunToken`).
5. **Smaller cards:** lower `DEPLOY_ROW_H` by what the ⓘ took; `deployRoom()` and the insets follow. APP-254 needs that height.
6. **Tests:** with 12 units at 360x640 and 640x360, the Auto card is on the screen before and after scrolling, has the units' size, and no unit is under it; no `hud-deploy-info`; the number's box is inside the cell's bottom left corner. Texts fit in Spanish.

**07:** reword the deployment and activation lines that name the ⓘ and "Deploy rest".
Commit: `APP: APP-251 the deployment panel's Auto card, no info buttons, numbers in the corner`.

## APP-252: a ghost of the model where it will stand
Files: `HdBoard.kt`, `TableRenderer.kt`, `Board.kt`, `GameScreen.kt`, tests with `FakeGpu`.
Today the place is a gold disc only: `drawGhost` in 2D, a circle in 3D, both from `DragCtl.ghost` with `startOk`.
1. **What is shown:** the model, half faded, standing in the disc, while a finger or the mouse chooses the place and until ✔ or ✕. On a place it cannot take, the ghost and the disc are red, as a Move's are.
2. **3D:** `TableRenderer.setGhosts` already draws faded figures for a Move, but only for models on the table (`sprites[id]`, filled by `setModels`). Add a way to load the sheet of one model that is not deployed (`sheetFor`, `cutTex`, the stand-in figure while it comes) and draw it with `setGhosts`. On the web the sheet can come later: the stand-in shows until then. It is let go when the placing ends, and becomes the real figure without a flash when ✔ is pressed.
3. **2D:** `ghostToken` (`MoveDraw.kt`) in place of the plain disc. Guns and models with several bases keep their outline.
4. **Eye view and camera:** no change. The ghost takes no taps.
5. **Tests:** with `FakeGpu`, a ghost with the model's own sheet stands at the chosen place, moves with it, is red on a place not allowed, and is gone after ✔ and after ✕; the table's own models are as before.

**07:** add to the deployment line: "the unit's faded figure stands where you touch".
Commit: `APP: APP-252 a ghost of the model while a place is chosen`.

## Execution log
**APP-251**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Sonnet) | 2026-12-27T17:51:00-05:00 | 2026-12-27T18:17:50-05:00 | 26 min | 3a2b8ea, PR 313 | done |

**APP-252**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Opus) | 2026-12-27T18:18:25-05:00 | 2026-12-27T18:51:20-05:00 | 32 min | ce27a52, PR 314 | done |

## Outcome APP-251 (2026-12-27)
- **Intent:** the deploy-the-rest button becomes an "Auto" card that always shows; no ⓘ under the cards; each unit's number off its figure.
- **Applied:** `HudDeployRow.kt` (`AutoCard`, `CardFoot`), `DEPLOY_ROW_H` 136 to 114 dp, texts `ui.hud.deploy.auto` and `.keep`. Commit 3a2b8ea, PR 313. Tests: `HudLayoutTest` (12 units at 360x640 and 640x360).
- **Differs:** the number is in the card's bottom left corner beside the base size, not in the figure's cell, where it still covered the figure. A gun battery's count is there too. The old sidebar (classic layout) keeps "Deploy rest".
- **Left out:** nothing. **Phone test:** none (smoke check, steps 3 and 4).

## Outcome APP-252 (2026-12-27)
- **Intent:** while a place is chosen for a model, show the model itself standing there, not only a disc.
- **Applied:** `PlaceDraw` (`MoveDraw.kt`) carries the model, the place and whether it is refused to both views. 3D: `TableRenderer.setGhosts` takes a model that is not on the table yet and gives its ghost its own sheet, or the stand-in figure until the sheet comes; it idles and faces the middle of the table as the placed model will. 2D: `ghostToken` over the disc. ✔ keeps the ghost until the table has the model. Commit ce27a52, PR 314. Tests: `TableRendererTest` (two), `SelectionTest` (one).
- **Differs:** 30% faded, not half, with a stronger red than a Move's, and a ring without its fill in 3D: at the deployment zoom the half-faded figure could hardly be seen. In 2D the disc stays under the token for the same reason. A model carried over a place it cannot take now shows red there (before: no ghost, a token under the finger); gun batteries and the Altar are as before.
- **Left out:** nothing. **Phone test:** none (smoke check, step 3).
