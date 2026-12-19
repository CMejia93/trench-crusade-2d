# BUILD-13: history APKs are named with a cut-off version (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 20-30 min (BUILD-10, a similar script-and-CI change, took 26 min).

## What is wrong
`tools/publish-apk.ps1` finds the version with the regex `versionName\s*=\s*"([^"]+)"` on `app/build.gradle.kts`. Since BUILD-3a the line is an expression (`versionName = "0.${providers.gradleProperty("appVersionMinor")...}" + ...`), so the match stops at the first inner quote and history files are named `trench-crusade-sim-0.${providers.gradleProperty(-debug-<commit>.apk`.
- Local builds are fine: `build.gradle.kts` passes `-Version apk["versionName"]`.
- CI builds are not: `tools/get-apk.ps1` line 30 calls `publish-apk.ps1` without `-Version`. The CI artifact's APK is already named `trench-crusade-sim-debug-<version>-<sha7>.apk` (`ci.yml` "Name the APK").

## Steps
1. `get-apk.ps1`: after finding `$apk`, take the version from its name (`^trench-crusade-sim-debug-(.+)-[0-9a-f]{7}\.apk$`) and pass `-Version` to `publish-apk.ps1`. If the name does not match (older runs), pass nothing.
2. `publish-apk.ps1` fallback (no `-Version`): compute it as `ci.yml` does instead of the regex: `0.<appVersionMinor from gradle.properties at <sha>, default 2>.<git rev-list --count <sha>>` (`git -C $repo show "${sha}:gradle.properties"`, `git -C $repo rev-list --count $sha`). Keep `unknown` if git fails.
3. Rename the badly named files already in `build/apk/history/`: no. They age out after 5 builds; say so in the Outcome.
4. Check on the PC: `powershell -ExecutionPolicy Bypass -File tools\get-apk.ps1 <a recent green run id>` and list `build\apk\history`: the new file is `trench-crusade-sim-0.2.<count>-debug-<sha7>.apk`, and `trench-crusade-sim-debug.txt` shows the same version.
5. Commit `Build: BUILD-13 APK version from the CI artifact name`. Scripts only: no CI run is needed beyond the usual.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T21:03:49-05:00 | 2026-12-15T21:04:24-05:00 | 35s | a4d60ae | done |

Started 2026-12-15T21:03:49-05:00 · Resolved 2026-12-15T21:04:24-05:00 · Elapsed 35s · Active 35s

Stale check: no drift (`tools/get-apk.ps1` and `tools/publish-apk.ps1` unchanged since the plan's commit).

## Outcome (2026-12-15)

**Intent.** History APKs from CI builds were named with a cut-off version (`0.${providers.gradleProperty(-debug-<sha>.apk`); they should carry the real version.

**Applied solution** (a4d60ae, scripts only, no CI run needed). `get-apk.ps1` reads the version from the CI artifact name (`trench-crusade-sim-debug-<version>-<sha7>.apk`) and passes `-Version` to `publish-apk.ps1` (nothing passed when the name does not match). `publish-apk.ps1` without `-Version` now computes `0.<appVersionMinor from gradle.properties at the commit, default 2>.<git rev-list --count>` like `ci.yml`, and keeps `unknown` if git fails. Checked on the PC with run 49674873901: history file `trench-crusade-sim-0.2.332-debug-a1a56f0.apk`, and `trench-crusade-sim-debug.txt` says `version 0.2.332`; the fallback path (no `-Version`) gives the same name. No differences from the plan.

**Left out.** The four badly named files already in `build\apk\history\` were not renamed (step 3): they age out after 5 builds (one went already). Phone test: none.
