# APP-258: an action never shows its end before its dice (plan)

Written against fe7a16d3 (main, planning conversation, 2026-12-27). No code changed or run: the cause was read in the code, so step 1 proves it first.

**Lane, model, size:** [CODE] [Sonnet], 30-45 min Active, one commit. No gate.
**Order:** after APP-260 and APP-259 (`Board.kt`, being changed now). One thread with APP-256 (`[QUICK]`, 06) and TEST-25. Not beside SCENARIOS-33 (`Board.kt`).
**Collisions checked (fe7a16d3):** APP-260 (being built, uncommitted work seen in its worktree) and APP-259: `Board.kt`, ordered. APP-245, APP-227: `TableRenderer.kt`, not touched here. APP-261: `FxPose.kt`, no shared file. TEST-25: `CameraFollowTest`, ordered: after this one. PRs 146 and 147: leftovers of finished items. The rest: none.

## Cause
`BoardPane` (`Board.kt` ~1311) keeps one `progress` for every action. It rests at 1 when an action ends. When the next `fx` arrives, the first frame is drawn before the `LaunchedEffect` (~1323) sets it back, so `actionT(1, ...)` puts the token at the end of an action that has not started. `fxProgress` in `HdBoard.kt` (~205) is made the same way and drives the marks, rings and icons drawn over the 3D table (the figures have their own clock, `renderer.setMotion`).

## Steps
1. **Failing test** (new `FxClockTest`, clock moved by hand as in `CameraFollowTest`): play an action to its end, give a second one with another id, and read the progress on every frame from the first composition: it never shows more than what has elapsed. Same for a pane made in the middle of an action and for `fxStart` moved by a tap (APP-73).
2. **One class for both views**, `internal class FxClock` beside `BoardPane`:
   - `at(fx, start): Float`: 1 with no `fx`; the running value when it belongs to this `fx.id` and `start`; otherwise what the clock says, `FxTiming.resume(fx.ms, elapsed) ?: 1f`.
   - `suspend fun play(fx, start)`: today's effect; it takes over the new id and start only after `snapTo`.
3. `Board.kt`: use it in the drawing, `still`, `playing` (its `remember` also needs `fxStart`) and `centreNow`. `centreNow` is called from effects that outlive a composition: read the start through `rememberUpdatedState`, as `latestFx` is.
4. `HdBoard.kt`: the same in place of `fxProgress`.

## Checks
`:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. Once on the built web page, 2D and 3D: a Dash and a Charge with dice; the token stays where it stands until the dice land.
**Phone test:** none.

Commit: `APP: APP-258 an action with dice no longer shows its end for a frame`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T07:54-05:00 | 2026-12-28T10:15-05:00 | 2h 21m (shared with TEST-25 and APP-256, with CI waits) | PR 343 | done |

## Outcome (2026-12-28)
- **Intent:** an action with dice never shows its token where it will end before the dice land.
- **Applied solution:** `FxClock` (`app/src/commonMain/kotlin/tc/app/FxClock.kt`): the running value counts only for the action and start it was started for; `Board.kt` and `HdBoard.kt` use it. `FxClockTest` failed first (the first frame read 1.0). On the built web page actions play in 2D and in 3D; a single frame cannot be seen there, so the test is the proof.
- **Left out:** nothing. **Phone test:** none.
