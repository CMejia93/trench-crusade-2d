# APP-95 and APP-96: deployment camera, a row of models to drag onto the table (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** APP-95 [CODE] [Opus], 20-40 min (a camera shot). APP-96 [THREAD] [Opus], 2-3 h (drag from the HUD onto the 3D and 2D table). After the APP-80 plan (status panel, sliding helper): ordered, not locked.

**Decided (Christian, 2026-12-17, Match screen review):**
- In the placement phase the camera starts behind the active player's deployment zone, looking across at the opponent's side, at a medium zoom.
- The roster menu is replaced by a row along the bottom with the available models side by side, each with a button under it that opens its status panel.
- A model is placed by dragging it into the deployment zone; a marker over it confirms the placement.

## Today (3fbf1b8)
`Prompt.Deploy(remaining, zones, redeploy)`: the drawer lists the models (`Sidebar.kt` ~418) with "Deploy the rest" (~970); a tap on a zone cell places the selected one (`GameScreen.tap` ~350, overlays ~454, ~509). Drag of a move ghost: `Drag.kt` (`DragCtl`, `dragGhost`). Camera: `HdBoardPane.frame(shot)`.

## Steps
1. **APP-95** A deployment shot: yaw from the centre of your zone to the centre of the enemy's, the eye behind your zone's back edge, zoom halfway between the closest and the whole-table zoom. Used when the first `Deploy` prompt of each side arrives and as the "reset" of APP-87.
2. **APP-96** `HudDeployRow` at the bottom (slides in): one token per model in `remaining` (picture, name, base size), with ⓘ under each opening its status panel (APP-83). "Deploy the rest" at the row's end.
3. Drag: a long press on a token starts a ghost (the `dragGhost` pattern, base-sized); over the table it snaps to the zone cells only (`prompt.zoneOf(m)`; cells outside are not offered, with a short note); release places it (`s.deploy(...)`, the same call the tap makes). Release outside the zone puts the token back.
4. A placed model shows a ✔ marker over it until the Deploy prompt ends; the token leaves the row. If the engine allows moving it again before the end of deployment, a drag of the model on the table moves it; otherwise the marker is the confirmation and nothing more.
5. The drawer's deploy list stays only for the old layout (APP-28 H7 removes it).

## Tests
`HudLayoutTest`: the row never meets the force counter (APP-80) or the camera row. A unit test of the deployment shot (eye behind your zone, looking at theirs, for both sides and both table orientations). App compile and app tests; the quick suite. 07: smoke check step for deployment rewritten (drag from the row).

Commits: `APP: APP-95 deployment camera`, `APP: APP-96 drag models from a row to deploy`.

## Execution log (APP-95)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

## Execution log (APP-96)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
