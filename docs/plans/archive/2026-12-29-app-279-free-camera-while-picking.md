# APP-279: the camera is free while you pick a unit to activate (plan)

Written against 3aa95977 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 45 to 60 min, one pull request, no gate.
**Collisions checked (3aa95977):** APP-278 (finding, being built in `.worktrees/app-278`, uncommitted): `HdBoard.kt` ~690 and ~1203, other lines, and `docs/07-phone-tests.md`; start after it is merged. TEST-27 (finding): the same test in `SelectionTest`, see Tests. APP-262, APP-263 (findings): other functions. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `Board.kt`, `HdBoard.kt`; they rebase on this work.

## Asked (Christian, 2026-12-29)
"remove the lock camera on activation phase". Read as: the choice of the unit to activate (`Prompt.PickModel`), the only choice of yours in which a drag still does not move the map. It changes APP-237, which held the camera there.

## Today (`lockOn`, `GameScreen.kt` ~91)
- Picking a unit: held on the selected one. This goes.
- During your Activation (a route, a target, a point): free since 2026-12-25. No change.
- While an Activation's start or a Move, Dash, Retreat or Evade plays, yours or the opponent's, and in the wait after it: held. No change.

## Decided
- Selecting a unit (a tap on it, its card in the row, Tab or the arrows, and the one selected as your turn starts) brings the camera to it once. Then drag, zoom and turn are free, and the camera does not go back by itself while that unit stays selected.
- The zoom stays, unless the whole field shows (under `LOCK_ZOOM`): then it comes closer, as the lock did.
- ▶ Activate brings the camera back to the unit if you had moved away, at your zoom.
- With "Camera follows the action" off, a tap, a card or Tab still centres the unit at the zoom there is, and the start of your turn and ▶ Activate move nothing, as today.

## Steps
1. **`lockOn`**: remove the `PickModel` case and the `previewId` parameter; its KDoc says when the camera is held now. At its call the `LaunchedEffect` that clears `cam.freed` stays.
2. **`CameraCtl.pick(m: ModelView)`** (`Board.kt` ~1253): a new command "pick", in `GAME_CAMERA`, which carries the model. Both panes, in `LaunchedEffect(cam.n)`: centre the model with their `centring` inside the HUD's `latestInsets()`, in `LOCK_MS`; the zoom is the present one, or that of `forPrompt(m)` when it is under `LOCK_ZOOM`. In 3D it waits for a unit that still walks, as "show" does (`ride[0]?.done?.await()`), and the turn stays.
3. **Who calls it** (`GameScreen.kt`), with `Settings.cameraFollow` on (off: `cam.centre`, as now, and nothing in the last two): `nextModel` (~1143); the row's `onPick` (~1772); `tapMap` (~1280) when the prompt is `PickModel` and the unit is one of its candidates, any other tap keeps `cam.centre`; the unit selected as your turn starts (~1014), which calls nothing today and relied on the lock.
4. **▶ Activate** (~1002): keep the question before this one (`asked[0]`) before it is overwritten; when `starts` is true and that question was a `PickModel`, call `cam.pick`, not `show(forPrompt)`, so the zoom stays. The other starts (APP-253) and a spell's landing (APP-268) keep `show`.
5. **Texts:** `ui.options.camera.note` in `en.json` and `es.json`: no longer "stays centred on the model you are picking"; it goes to the model you pick, and stays only on a model while it walks. The end about ⤢ and ⟲ loses "or the next model you pick". Fix the KDocs that say the camera is held while picking (`CameraCtl.locked`).

## Tests
- `SelectionTest.theCameraIsLockedWhileYouPickAndWhileAUnitWalks`: a `PickModel` gives null, also with a unit it stood on before; the other cases stay.
- `SelectionTest.theCameraStaysOnTheUnitYouPickAndIsFreeOnceItIsActive`, rewritten: your turn starts with the selected unit in the middle; a drag pans and it stays there; a card of the row brings the other unit to the middle; after a drag, ▶ Activate brings the active unit back; then a drag pans. Before each drag wait until nothing plays and `focus.moving` is false: a drag sent while the start still plays is probably what TEST-27 saw. If it was, close TEST-27 with this item.
- `CameraFollowTest` (2D pane): "pick" from the whole field comes closer; from a closer zoom it keeps the zoom; a drag afterwards stays.
- `CameraFirstTest.aRollWithNoAnimationWaitsForTheCameraToo` counts on the lock it was on: run it, and change it only if it started from a pick.
- The 3D pane has no such test: look at it once, landscape and portrait: pick, drag, turn, pick another, Activate.
- App only: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI. No engine suite (only i18n texts change there).

**07:** smoke step 4: "a tap on a token brings that unit to the middle, once; then a drag, a pinch and a turn are free". Smoke step 16: the camera is held only while a unit walks; ⤢ and ⟲ there as before.

Commit: `APP: APP-279 the camera is free while you pick a unit`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 29 7:18 PM | 8:02 PM | 44m | 324aa0cb | done; about 10 min of it waiting for APP-278 and the build slot |

## Outcome (2026-12-29)

**Intent:** Christian asked to remove the camera lock while picking the unit to activate. **Applied:** `lockOn` holds the camera only while an action plays; a new "pick" camera command (both panes) brings the selected unit to the middle once, at the zoom there is unless the whole field shows.
**Differences:** the 2D map stops at the table's edge (as any tap does), so a unit near the edge is not exactly in the middle; the lock ignored the edge. A unit tapped while the last action played is also brought to the middle as your turn starts.
**Tests:** app tests; 3D looked at on the emulator, portrait and landscape.
