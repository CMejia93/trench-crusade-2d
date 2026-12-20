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
| 1 | 2026-12-20T02:06:48-05:00 | 2026-12-20T02:09:30-05:00 | 3m | PR @PR@ | done |

Started 2026-12-20T02:06:48-05:00 · Resolved 2026-12-20T02:09:30-05:00 · Elapsed 3m · Active 3m

## Execution log (APP-96)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T12:19:25-05:00 | 2026-12-19T12:31:33-05:00 | 12m | 3d3ee05, fab5aea (squashed as a522740, PR 88) | done; stale check: small drift |

Started 2026-12-19T12:19:25-05:00 · Resolved 2026-12-19T12:31:33-05:00 · Elapsed 12m · Active 12m

## Outcome (2026-12-19, APP-96)
**Intent.** In the placement phase, place models by dragging them from a row along the bottom into the deployment zone instead of picking them in a menu, with a status button under each and a marker confirming each placement.

**Applied solution.** PR 88 (a522740, from 3d3ee05 and fab5aea). `HudDeployRow.kt`: in the tactical HUD, `Prompt.Deploy` now routes to `HudRoute.ROW` instead of the prompt sheet; the row (`HudLayout.DEPLOY_ROW_H` 136 dp, full width, slides up) holds one token per model in `remaining` (sprite, or its token badge, name, base size in mm) with ⓘ under it (opens the status panel), a note line (the new `ui.game.deploy.drag`, EN and ES, or why a drop was refused) and "Deploy the rest" at its end. A tap on a token still picks it for the tap-a-green-cell flow. A long press picks it up: both panes publish `FocusCtl.toTable` (window point to table inches); over a cell of the model's zone the ghost settles with `deploySnap`, over another cell there is no ghost and the note says "Not a free green cell", over the row nothing, and a token badge follows the finger while there is no ghost. The lift calls `s.deploy(...)`, the same call as the tap. Each of your models placed in this deployment shows a ✔ (`placedMark`) in 2D and 3D. In landscape the force counter sits above the row (`counterBottom`); the roll strip, the model sheet and the camera framing keep clear of it. Tests: `HudLayoutTest` (row only while deploying, no overlaps in landscape and portrait, one token and ⓘ per model, ⓘ opens the sheet, Deploy the rest clears the row, counter lift), `HudRouteTest` (Deploy is ROW). CI run 50517379212: quick tests and app tests (144 passed) green.

**Differences from the plan.** Step 4: the engine has no move-again for a placed model (Undo in the pause menu takes back the last placement, as before), so the ✔ is the confirmation and nothing more. The drag goes from a long press on the token, so the row still scrolls with a plain swipe. Built in a cloud thread: the app compile and app tests ran in CI, not on the PC.

**Left out.** Nothing. APP-95 (the deployment camera) is a separate item still in 03.

**Phone test.** 07 smoke check step 3 rewritten (drag from the row).

## Outcome (2026-12-20, APP-95)
**Intent.** In the placement phase the camera starts behind your Deployment Zone, looking across at the opponent's side, at a medium zoom.

**Applied solution.** `TableCamera.deployment` (engine): the turn that faces the opponent's side, the eye behind your zone's back edge, the zone's whole length along the bottom of what the HUD leaves free. `HdBoardPane` takes it when the first Deploy prompt arrives, and ⟲ (the "reset" of APP-87) glides back to it at any time. Tests: `CameraDirectorTest` (both sides, three table shapes, two screens).

**Differs from the plan.** Halfway between the closest and the whole-table zoom is 3.0, but on the usual tables the zone's 3" strip does not fit across the screen that close, so the view stands back until it does. On a portrait screen it goes out to the whole-table zoom and the zone's ends can still be off the sides. With automatic deployment there is no placement phase: the match starts on the old view, and ⟲ shows the deployment view. The 2D map is unchanged (the whole field).

**Left out.** Nothing. Not checked on a device.

**Phone test.** 07 smoke steps 3 and 16 reworded.
