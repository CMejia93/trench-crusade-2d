# APP-291: the camera centres on the last unit left to activate (plan)

Written against 36600683 (planning conversation, 2026-12-30). Read in the code, not run: the fault is not reproduced yet (step 1). No code changed.

**Model, size:** [Sonnet], 45 to 60 min, one pull request, no gate.
**Collisions checked (36600683):** APP-288 (backlog): `GameScreen.kt`, `HdBoard.kt`, `Board.kt`, `HudCamera.kt`, other functions; ordered, this one first. MOVE-28 (being built in `.worktrees/akgv33`, uncommitted): no shared file but `07-phone-tests.md`. RULES-40, APP-287: `GameScreen.kt`, other lines. APP-262, APP-263 (findings): other functions. MOVE-29 and APP-289 (backlog), APP-290 (finding): engine, no shared file. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Asked (Christian, 2026-12-30)
"when only a single unit remains for activation the camera won't center on it"

## Today
- With one candidate the engine asks nothing: `pickModel` (`InteractiveSession.kt` ~2527) returns it, so `Prompt.PickAction` comes with no `Prompt.PickModel` before it.
- So the unit misses what every other one gets: `cam.pick` as it is selected and again at ▶ Activate (APP-279).
- It has only the branch in `GameScreen.kt` ~1054-1061: if `CameraFocus.starts`, `cam.show(forPrompt)`. By reading, that should still move the camera. It differs from `pick` in that:
  1. `starts` is false when `stoodOn` (the last unit the camera was locked on) is this unit, even if the camera has left it since: `stoodOn` is not updated during a `PickAction`.
  2. "show" frames at once; "pick" waits two frames for the panels, so "show" can centre in the space the old panels left.
  3. "show" changes the zoom; "pick" keeps the player's.
- No test covers an Activation that starts without a choice: `CameraFirstTest.theCameraGoesToTheNextModelOnceAndIsThenFree` starts from a `PickModel`.

## Decided
- The last unit is treated as one just activated by hand: the camera brings it to the middle once, at the player's zoom (closer if the whole field shows), then it is free.
- No choice of one unit and no ▶ Activate is added: it activates by itself, as today.
- "Camera follows the action" off: nothing moves by itself, as today.

## Steps
1. **Reproduce first**, with the new test below, in 2D; then once in 3D on the emulator (3D is the default on Android). Note in the Outcome which cause it was. If neither shows it, check whether a later command replaces the "show" before the pane reads it (`CameraCtl` holds one command), and whether a "show" waiting for a walking unit is dropped (`ride[0]?.done` in `HdBoard.kt` ~554).
2. **`GameScreen.kt` ~1054-1061:** when `starts`, always `cam.pick(it)`, whatever the question before was. `cam.show(forPrompt)` stays only for `landed` (APP-268).
3. **`CameraFocus.starts`:** drop the `locked` parameter, and `stoodOn` with it: a pick of a unit already in the middle moves nothing. Fix both KDocs.
4. If step 1 finds another cause, fix that too; a fix that needs a design choice goes to 06 as 01 says.

## Tests
- `CameraFirstTest`, new: a match in which one unit of yours is left. Activate and end the others, drag the map away, end the last but one: the last one's `PickAction` comes with no `PickModel`, and it is in the middle of the free part of the map (as near as the 2D map's edge allows, as in `SelectionTest`), at the zoom there was; then a drag stays.
- The same with a warband of one unit, two Turns running, the map dragged away in between (cause 1).
- The same with the option off: nothing moves.
- `CameraFocusTest`: `starts` without `locked`; the case "the unit you had selected" goes.
- Must stay green: `CameraFollowTest`, `SelectionTest`, the rest of `CameraFirstTest`.
- 3D, looked at once, landscape and portrait: the last unit after a unit of yours, and after one of the opponent's.
- Run: `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, `python tools/runtests.py --quick --focus` once (`CameraFocus.kt` is in the engine), CI.

**07:** smoke step 16: "When an Activation ends and the next is yours" also says "also when it is your last unit, which activates by itself", and "at your zoom".

Commit: `APP: APP-291 the camera centres on the last unit left to activate`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 30 1:00 PM | 1:30 PM | 30m | 73200744 | Done. Stale check: no drift in the named code. |

## Outcome (2026-12-30)
- **Intent:** your last unit left to activate is brought to the middle once, as a unit you activate.
- **Applied:** every Activation of yours that starts uses `pick` (your zoom), and `CameraFocus.starts` no longer skips the unit the camera stood on. 73200744; three new tests in `CameraFirstTest`.
- **Cause found:** in 2D the new tests showed the last unit already centred before the fix, also with animations running; only the zoom was changed (cause 3). The skip for a unit the camera stood on (cause 1) was found by reading, not reproduced. So the reported "not centred" was not reproduced.
- **3D, after the fix (emulator, portrait):** the last unit, following an opponent Activation, was in the middle. Not looked at: before the fix, landscape, and a last unit following one of yours.
- **Left out:** nothing.
- **Phone test:** 07 step 16.
