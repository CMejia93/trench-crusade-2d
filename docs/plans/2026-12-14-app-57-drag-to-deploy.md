# APP-57: drag a model onto its deployment point

Written against commit 5ea5428 (Team account, read in a clone of the PC bundle). No code changed.

**Finding.** APP-57 [CODE] (06): MOVE-2 made the engine accept an exact ¼" point for a deployment (`InteractiveSession.deploy(model, at, pt)`, `DeployChoice.Place(model, at, pt)`), but the app deploys by tap on a cell (GameScreen.kt:297), so the base always lands on the cell's best spot. A drag-to-deploy ghost, like the Move drag, would use the point.

## Found while reading (a gap this item must close first)
The session accepts a deployment point when it is in an allowed cell and `canStandAt` passes (InteractiveSession.kt, the `Prompt.Deploy` validity check). `canStandAt` checks the lattice, the base's fit and other bases, but not that the base is **wholly** inside the Deployment Zone (Rulebook p.77). `Deployment.allowedCells` checks that per cell (`whollyIn(cell, m, zone)`), but a ¼" point near the inner edge of the zone's last column moves a 32mm or 40mm base past the line. The app never sends such points today; the drag would.

## Steps
1. **E0 engine: a deployment point must keep the base in the zone.** `Deployment.pointOk(g, m, pt)`: `canStandAt(m, pt)`, and, when `pt.cell` is a zone cell, the base circle at `pt` lies inside the union of the zone's cells (the same test `whollyIn` makes for a cell, done for a point). Use it in both `Prompt.Deploy` checks in `InteractiveSession.start()` (deploy and redeploy). Test in `SpecialDeploymentTest` or a new `DeployPointTest` (cite Rulebook p.77): a 40mm base at the zone's inner-edge ¼" point is refused, at its cell's best spot it is accepted; an Infiltrator's point outside the zone is still checked only by its own rule.
2. **E1 engine: `InteractiveSession.deploySnap(model, x, y): DragSnap?`.** Only while a `Prompt.Deploy` is open. Of the model's allowed cells (`prompt.zoneOf(model)`), the one whose best spot is nearest the finger; then the nearest point of that cell or the cell under the finger that passes `pointOk` (the second half of `dragTo`, without routes). `inches` and `of` are 0: no ruler. Test `DeploySnapTest`: the snap never returns a point `pointOk` refuses, and a finger in the middle of a free zone cell snaps into that cell.
3. **A1 app: the drag.** In GameScreen.kt, a `DragCtl` for `Prompt.Deploy` too: `from` = the model being deployed (the selected one, else the first remaining), its ghost from `deploySnap`. The model is not on the table, so the "drag starts on its base" test cannot apply and `held = true` would take every pan: add an optional `startOk: (Offset) -> Boolean` to `DragCtl`, used by `dragGhost` in place of `baseAt` when set, true when the touch starts on one of the model's green cells. Lifting the finger deploys at once (`s.deploy(m, snap.to, snap.at)`), as a tap does now; Undo takes it back. Both boards use `dragGhost` (Board.kt:845, HdBoard.kt:261): check that the ghost drawing does not need the model's table position (it has none yet) and draws no route line for a deployment. The Rapid Redeployment prompt (`Prompt.Deploy` with `redeploy = true`) gets the same drag. Status line (Sidebar.kt:875): "📍 Tap or drag onto a green cell".
4. Quick suite, slow classes (`ScenarioTest` covers deployment), app compile; phone test in 07: drag a model from its green zone to a spot between two cells, Expect the base to settle on the ¼" point under the finger and stay inside the zone line; a drag that starts outside the zone pans the map; a tap still deploys on the cell.

**Order:** after the HUD chain (APP-48 to APP-53 all edit `GameScreen.kt`).
**Size:** E0 + E1 about 2 h, A1 2-3 h. `[CODE]`.

## Proposed backlog item
- **APP-57** [CODE] (after the HUD chain): E0 deployment points kept wholly inside the zone (`Deployment.pointOk`), E1 `deploySnap`, A1 drag-to-deploy ghost in 2D and 3D. Plan: this file.
