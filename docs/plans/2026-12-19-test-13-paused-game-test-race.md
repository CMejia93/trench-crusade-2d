# TEST-13: the paused-game test races its own listener (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet]. A test-only fix with a known cause. About 10-15 min, plus repeated runs to show the flake is gone.

## The finding
CI run 50452298488 on main (APP-152, no engine change in it) timed out after 60 s at `ActivationEndSessionTest` line 148, "the opponent waits while the game is paused and carries on after". It passes locally.

## Cause (read in the test, b3a26bb)
Lines 133-149. The first `fxListener` sets `s.paused = true` on every AI effect. To resume, the test sets `s.paused = false` (147) and only then replaces the listener (148). The game thread is released by line 147. If its next AI effect reaches `fxListener` before line 148 runs, the old listener pauses the game again. Then nothing resumes it, and `over.await(60 s)` fails. `fxListener` and `paused` are `@Volatile` (`InteractiveSession.kt` ~638 and ~879), so it is ordering, not visibility.

## Steps
1. In the test, swap lines 147 and 148: install the plain listener (`{ f, _, _ -> s.skipFx(f.id) }`) first, then set `s.paused = false`.
2. Belt and braces: make the first listener pause only once (`val pausedOnce = AtomicBoolean()`; `if (f.byAi && pausedOnce.compareAndSet(false, true)) s.paused = true`). Then a late call through a reference the engine read before the swap cannot pause the game again either.
3. Run the class 20 times on the PC (`gradlew :engine:test --tests '*ActivationEndSessionTest' --rerun-tasks` in a loop, output to `build\test-run.log`, `testsum.py` after each). Write the count in the Outcome. No engine code changes, so no other classes.

Commit: `TEST: TEST-13 resume the paused-game test after replacing its listener`.

## Phone test
None.

## Amendment (2026-12-19, TEST-14)
TEST-14 (finding, a code thread, 2026-12-19) is the same failure: CI run 50517684742 attempt 1 on main a522740 (APP-96, app code only) timed out in the same test's 60 s wait, and the re-run passed. That finding guessed contention under two test forks or a missed wake. The race above fits both runs. TEST-14 is folded into this item and removed from 06. Step 3's 20 runs on the PC also tell the two causes apart: run the class alone, then 20 more times alongside a second class, as CI's two forks do. If it still fails once the race is fixed, write what the runs show as a new finding.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
