# BUILD-14: run the app tests in CI at the same time as the engine tests

Written against commit 7cfbd00 (Team account, read in a clone of the PC bundle). No code changed.

**Size:** about 45 minutes, plus two CI runs to check it. **Model:** `[Sonnet]` (a well-specified CI change). **Lane:** `[CODE]`.

## Why
CI run #65 (APP-51, ddfe7f3, a UI-only change) took 22m 30s: "Quick tests" 19m 11s, then "Debug APK" 3m 13s. The APK job waits for the engine suite, so the run takes the two jobs back to back, but the app tests and the APK build do not need the engine tests' result to start. They only decide whether the APK gets published.

Two changes Christian pushed on 2026-12-14 already cut the engine side: a9fa639 turns on the Gradle build cache (`org.gradle.caching=true`), so `:engine:test` comes back FROM-CACHE when nothing it reads has changed, and 7cfbd00 runs the quick suite 2 at a time (`-PtestForks=2`). This item removes the remaining wait. Expected: an app-only push takes about 3-4 minutes (it was about 6 with the cache alone, and 22 before), and an engine push saves the APK job's ~3 minutes.

## What there is
- `.github/workflows/ci.yml`: job `tests` (name "Quick tests": calculator drift check, `:engine:test --continue -PtestForks=2`, summary, report on failure), then job `apk` (name "Debug APK", `needs: tests`: `:app:testDebugUnitTest`, `:app:assembleDebug`, version name from `appVersionMinor` and `git rev-list --count HEAD` (needs `fetch-depth: 0`), upload as `trench-crusade-sim-debug-<sha>`, 30 days).
- `app` depends on `project(":engine")`, so the app job compiles the engine itself. That is fine: it does not run the engine tests.
- `tools/get-apk.ps1` downloads the artifact matching `trench-crusade-sim-debug-*` from a run. Any new artifact must **not** match that pattern.
- The rule to keep (ci.yml header, BUILD-8): a failing test means no APK for that commit.

## Steps
1. **Split the APK job into a build job and a publish job** in `ci.yml`:
   - `tests` ("Quick tests"): unchanged.
   - New `app` ("App tests and APK"), **no `needs`**, so it starts with `tests`: checkout with `fetch-depth: 0`, Java 17, `setup-gradle`, `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug`, then compute the name as the "Name the APK" step does now (`trench-crusade-sim-debug-<version>-<sha7>.apk`) and copy the APK to `out/`. Upload `out/*.apk` as the artifact `apk-build-${{ github.sha }}` with `retention-days: 1` (a name `get-apk.ps1` will not pick). Pass the file name to the next job as a job output.
   - `apk` ("Debug APK"), `needs: [tests, app]`: no checkout, no Java, no Gradle. `actions/download-artifact@v5` the `apk-build-<sha>` artifact into `out/`, write the same "### Debug APK" lines to the step summary, upload `out/*.apk` as `trench-crusade-sim-debug-${{ github.sha }}` (30 days), as today. This job runs only when both test jobs passed, so the published artifact keeps the rule above.
   - Keep `concurrency` and `paths-ignore` as they are. Update the header comment: three jobs, the first two side by side, and the `apk-build-*` artifact is internal (unchecked by the engine tests, expires in a day, not for the phone).
   - If BUILD-10 (Robolectric jar cache) has not run yet, its cache step goes in the new `app` job, before `:app:testDebugUnitTest`.
2. **Check a green run:** push, then on the run page: the graph shows "Quick tests" and "App tests and APK" side by side and "Debug APK" after both; the artifact list has `trench-crusade-sim-debug-<sha>` with the same file name format as before; `powershell -ExecutionPolicy Bypass -File tools\get-apk.ps1 <run id>` puts that APK in `build\apk\` (not the `apk-build-*` one). Note the run's total time next to #65's 22m 30s in the commit message or Outcome.
3. **Check the failing case:** on a throwaway branch, add one engine test that fails (`assertTrue(false)`), open a draft pull request (CI runs on `pull_request`), and confirm "Debug APK" is skipped and the run has no `trench-crusade-sim-debug-*` artifact. Close the PR and delete the branch without merging.
4. **Docs:** in 01 "CI check", change "(quick tests, then a debug APK; BUILD-8)" to say the engine tests and the app build run side by side and the APK is published only when both pass, and change "about 20 minutes" to the time measured in step 2. That is a working-thread doc: one line, in this item's delivery.

## Not in this item
- Splitting the engine suite across several jobs (only worth it if engine pushes are still too slow after the cache and 2-at-a-time; uses more Actions minutes on a private repo).
- Tagging the slowest quick classes slow: TEST-4 (finding).
- Fixing the history APK name in `publish-apk.ps1`: BUILD-13 (finding). Step 1 keeps the APK file name unchanged, so it neither helps nor breaks BUILD-13.

**Cost:** one more job per run (the publish job, under a minute), so about one extra billed Actions minute per run on a private repo.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T12:53:27-05:00 | 2026-12-14T13:34:00-05:00 | 41m | 19b857a | done (Sonnet) |

Started 2026-12-14T12:53:27-05:00 · Resolved 2026-12-14T13:34:00-05:00 · Elapsed 41m · Active 41m

## Outcome (2026-12-14)
- **Intent:** the app tests and the APK build no longer wait for the engine tests; the APK is still published only when both pass.
- **Applied solution (19b857a):** `ci.yml` has three jobs: `tests` (unchanged), `app` ("App tests and APK", no `needs`: app tests, assemble, name the APK, internal artifact `apk-build-<sha>` for 1 day, file name passed as a job output) and `apk` ("Debug APK", `needs: [tests, app]`: downloads that artifact and uploads `trench-crusade-sim-debug-<sha>` for 30 days, same file name as before). Header comment updated. Doc line in 01 "CI check" updated.
- **Checks:** green run 49353486227 (on 19b857a): "Quick tests" 17m 17s and "App tests and APK" 4m 19s side by side, "Debug APK" 7 s after both; total 17m 48s against 22m 30s for run #65 (this run's engine tests were not cached, since ci.yml was the changed file's run and the engine suite ran in full; an app-only push now takes about 4-5 minutes when the engine tests come from cache). Artifacts: `trench-crusade-sim-debug-<sha>` (23 MB) and `apk-build-<sha>`. Failing case: draft PR with `assertTrue(false)` (run 49357246001): "Quick tests" failed, "App tests and APK" passed, "Debug APK" skipped, no `trench-crusade-sim-debug-*` artifact; PR closed and branch deleted. `tools/get-apk.ps1` was not run (no APK needed on the PC); it matches `trench-crusade-sim-debug-*`, which `apk-build-*` does not.
- **Left out:** splitting the engine suite across jobs; TEST-4, BUILD-13 (findings), as in the plan.
- **Phone test:** none.
