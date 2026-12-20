# BUILD-9: every APK that lands in build/apk/ also reaches Google Drive, latest + last 5 (plan)

> Status (2026-12-14, DOCS-6): done (BUILD-9, de2e239) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit f91676b (2026-12-13, Team account). No code changed. Lane: BUILD (`tools/`, root `build.gradle.kts`; no game logic).
Runs on the personal account: `[CODE]`, Claude Code on the PC, about 1 hour.

## Goal
When a debug APK arrives in `build/apk/`, it is in Christian's Google Drive folder within a minute or two, with no step for him to do. A build arrives in one of two ways:
- `tools/get-apk.ps1` downloads the APK of the latest green CI run;
- `gradlew buildApk` builds it on the PC.

Drive keeps the newest APK under a fixed name plus the last 5 builds.

## Connection (set up by Christian, 2026-12-13; nothing to build)
- **Google Drive for desktop** is installed on the PC (`C:\Program Files\Google\Drive File Stream`). `build\apk` in the repo is added as a synced folder and linked to Christian's Drive folder. Its URL is not written here: the repo is on GitHub.
- Drive mirrors the folder. A file added or replaced in `build\apk` is uploaded (`.tmp.driveupload` appears while it uploads), and a file deleted there moves to Drive's trash (kept 30 days). **So the whole job is to keep the right files in `build\apk`; no Drive API, token or Claude connector is involved.** Nothing needs signing in from a thread, and it works while no chat is open.
- Checked 2026-12-13: `build/` is in `.gitignore`, so Drive's temporary files never show as untracked. The root project has no `clean` task, so `gradlew clean` only empties `engine/build` and `app/build`, never `build\apk`.
- Christian's one-time checks, in Drive for desktop > Preferences:
  - (a) the `apk` folder is set to **Sync with Google Drive**, not "Back up to Google Photos";
  - (b) "Launch Google Drive on system startup" is on;
  - (c) it is signed in to the Google account that owns the folder;
  - (d) the current `trench-crusade-sim-debug.apk` shows in the Drive folder.
- **Do not delete or rename `build\apk` by hand.** Drive for desktop then reports the folder as missing and stops syncing it until it is linked again. Delete files inside it instead.

## Design: what `build\apk` holds
| File | What it is |
|---|---|
| `trench-crusade-sim-debug.apk` | The newest build, fixed name (unchanged; phone installs and the docs use this name). Drive keeps it as one file with versions. |
| `trench-crusade-sim-debug.txt` | Where the newest came from: commit, CI run or "local", time, version (as `get-apk.ps1` writes today; `buildApk` now writes it too). |
| `history\trench-crusade-sim-<versionName>-debug-<commit7>[-dirty].apk` | The last 5 builds, newest included. `-dirty` marks a local build with uncommitted changes. The same commit again replaces its own file, so there are no duplicates. Older files are deleted, newest by write time kept. |

Every APK is written to `build\apk-staging\` first (outside the synced folder) and then **moved** into place: a rename on the same disk, so Drive never uploads a half-written file. Without it, a copy still being written could be uploaded and then uploaded again.

## Steps
1. **`tools/publish-apk.ps1`**, one script that does the whole job. Parameters: `-Apk <path> -Commit <sha> -Source <"ci <run url>" | "local">`, plus `-Version`; if `-Version` is missing, it reads `versionName` from `git show <commit>:app/build.gradle.kts` and uses `unknown` if that fails. It stages, moves the fixed-name APK and the `.txt` into place, puts the history copy in, and prunes `history\` to 5. Then it prints the file names, plus a warning when the `GoogleDriveFS` process is not running ("Drive for desktop is not running: the APK is in build\apk but will upload only when it starts"). The warning never fails the build.
2. **`tools/get-apk.ps1`**: replace its own copy and `.txt` writing with a call to `publish-apk.ps1` (`-Source "ci $($info.url)"`, commit from `headSha`). Behaviour and messages otherwise unchanged.
3. **Root `build.gradle.kts`, `buildApk`**: after the APK is built, on Windows only (`org.gradle.internal.os.OperatingSystem.current().isWindows`, or `System.getProperty("os.name")`), run `powershell -NoProfile -ExecutionPolicy Bypass -File tools/publish-apk.ps1`. Pass `-Apk` (the built file), `-Commit` (`git rev-parse HEAD`; add `-dirty` when `git status --porcelain` lists tracked changes), `-Version` (from `output-metadata.json`, already read there) and `-Source local`. On Linux (sandbox, CI) keep today's plain copy, so nothing there changes.
4. **Docs**: one paragraph in `docs/agent-reference.md` (tests and builds section): where APKs go, the Drive mirror, the "do not delete `build\apk`" rule. Update the `get-apk.ps1` header comment. Add the `fixed-bugs.md` entry when done.

## Checks (on the PC; no engine tests change)
- `powershell -File tools\get-apk.ps1` twice for the same run gives one history file, and the `.txt` names the run.
- Seven runs (alternate `get-apk.ps1 <run id>` over older runs, or `buildApk` on different commits) leave 5 history files. The Drive folder shows the same 5 within a few minutes, and the 2 removed are in Drive's trash.
- `buildApk` with an uncommitted change gives a `-dirty` name.
- Quit Drive for desktop, run `get-apk.ps1`: the warning prints and the files are in `build\apk`. Start Drive: they upload.
- In the sandbox, `gradle buildApk` behaves as before: no PowerShell call, no `history\`.
- Quick suite and app compile as for any build change (`buildApk` runs them itself).

## Later
- BUILD-3a (version from the commit count) changes only `<versionName>` in the names; nothing to do here.
- BUILD-3b (signed release): when a release APK exists, reuse `publish-apk.ps1` with a `release` kind (`trench-crusade-sim-release.apk`, `history\...-release-...`). Never put a keystore or `keystore.properties` in `build\apk`: it would be uploaded to Drive.
- Space: the repo is inside OneDrive, so `build\apk` (about 6 × 24 MB) is also synced to OneDrive. That is harmless; if space matters, Christian can mark `build` as "free up space" in OneDrive.

## Proposed backlog change
- **BUILD-9** [CODE] (personal account): `tools/publish-apk.ps1` keeps `build\apk` at the newest APK (fixed name) plus `history\` with the last 5. It writes outside the synced folder first and then moves the files in, and warns when Drive for desktop is not running. `get-apk.ps1` and `buildApk` (Windows only) call it. Drive for desktop mirrors the folder to Christian's Drive (set up 2026-12-13): `docs/plans/2026-12-13-build-9-apk-to-google-drive.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
