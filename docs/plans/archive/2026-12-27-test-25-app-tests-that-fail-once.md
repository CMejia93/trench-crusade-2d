# TEST-25: three app tests that fail once in CI (plan)

Written against fe7a16d3 (main, planning conversation, 2026-12-27). No code changed or run; the three CI logs were read.

**Lane, model, size:** [CODE] [Sonnet], 45-75 min Active, one commit, tests only. No gate.
**Order:** after APP-260 and APP-259 (they edit `TargetRowTest` and `SavesTest`) and after APP-258, in the same thread.
**Collisions checked (fe7a16d3):** APP-260, APP-259: the two test files, ordered. APP-258: `CameraFollowTest` stays as it is there. The rest: none.

## What the logs say
| Test | Failure | Reading |
|---|---|---|
| `CameraFollowTest.theWholeFieldFreesTheCamera` (run 52217490162) | "back on the model": 9.5, 15.0, not 5.5, 5.5 | The camera had not moved at all: the second ⤢ had not reached the screen when the 500 ms were counted |
| `TargetRowTest.tapeAt360x640` (run 52219338253) | "✕": the tape's line still shows | The same: one fixed 600 ms after the tap |
| `SavesTest.undoAndRestartLeaveOneAutosave` (run 52213744371) | Compose not idle after 73,075 attempts in 60 s | Not a slow machine: about 1,200 attempts a second. Something asked for frames without end |

The first two count a fixed time on a clock moved by hand. The third lets the clock run by itself; `TargetRowTest` (~101) already says that the 2D map's ring round the active model pulses without end then, and moves the clock by hand for it. That ring is the first suspect; the second is the loop in `HdBoard.kt` ~194, which waits for the graphics card.

## Steps
1. **A shared wait** in the app tests, `Waits.kt`: `until(what, ok)`: idle, move the clock 100 ms, idle, a short real pause, until `ok()`; at most 5 s of the test's clock and 20 s of real time; then it fails with `what` and the last value. `TargetRowTest.until` and `SavesTest.wait` become this one.
2. **`CameraFollowTest`:** after each command wait until the camera is where the test expects, then keep the exact assertion. Where the test says that nothing moves, keep the fixed time.
3. **`TargetRowTest.checkTape`:** each tap on 📏 or ✕ waits for its result.
4. **`SavesTest`:** `autoAdvance = false` in `play` and wherever `AppRoot` is shown with a match; its waits already move the clock. First find what was endless: with the clock by hand, print what still asks for a frame after Undo and after Restart. If it is an endless loop in the app that a player would have too (heat, battery), it goes in 06 with what was seen.
5. **Prove it on CI's machine.** On the branch only, a temporary step runs the three classes 15 times (`--rerun-tasks` on the test task alone, or a repeat rule). All pass: take the step out before the merge. One fails: read it and go on; do not raise a timeout to hide it.

No test gets weaker: every assertion stays, and none is ignored or retried.

## Checks
`:app:testAndroidHostTest` whole, once, and its time before and after; CI.
**Phone test:** none.

Commit: `TEST: TEST-25 three app tests wait for what they check, not for a fixed time`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T07:54-05:00 | 2026-12-28T10:15-05:00 | 2h 21m (shared with APP-258 and APP-256, with CI waits) | PR 343 | done |

## Outcome (2026-12-28)
- **Intent:** three app tests that each failed once in CI wait for what they check, not for a fixed time.
- **Applied solution:** `Waits.kt` (`until`), used by `CameraFollowTest`, `TargetRowTest` and `SavesTest`; `SavesTest` moves the clock by hand while a match shows. Repeating the three classes on CI then showed a fourth fixed wait, after the double tap on 🎯 (`fireOnTheTableAt411x891`), fixed the same way; the last 40 rounds all passed. `:app:testAndroidHostTest` took 277 s here with the compiles.
- **What was endless in `SavesTest`:** not found. With the clock by hand nothing was still changing after Undo, after Restart or during the Activation (the 3D table does not start under Robolectric, so it was not covered).
- **One failure without a name:** the first repeat run failed once in round 4 with its test hidden by `-q`; the 135 rounds after it showed only the 🎯 one.
- **Left out:** nothing. **Phone test:** none.
