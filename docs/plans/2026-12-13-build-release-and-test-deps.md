# BUILD-2, BUILD-3, BUILD-7: Windows one-command build, versions, signed release, update check, app test dependencies (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: BUILD (Gradle files, CI workflows; no game logic).
Keystore rule from the project: **Christian creates and holds any signing keystore; never stored or committed** (`.gitignore` already
excludes `*.jks`, `*.keystore`, `keystore.properties`).

## Today
- `app/build.gradle.kts`: `applicationId "tc.sim"`, `versionCode 2`, `versionName "0.2"`; test deps `junit 4.13.2`, `robolectric 4.14.1`;
  no release signing.
- `gradlew buildApk` (root `build.gradle.kts:10-20`): quick suite + app compile + debug APK copied to `build/apk/`. Ran in the sandbox
  (baa6cca), **not yet on Windows** (needs JAVA_HOME = JDK 17-24; Java 25 breaks this Gradle).
- CI (BUILD-8): `ci.yml` builds a debug APK on every non-docs push to main; `slow-tests.yml` on demand; `tools/get-apk.ps1` fetches the
  latest green APK on the PC.
- 01-conventions: an old working copy had `isIncludeAndroidResources = true` plus `ui-test-junit4` / `ui-test-manifest`; the PC copy lacks
  them; ask before adding (BUILD-7).

## BUILD-2: run `buildApk` on Windows (30 min, `[CODE]` via the PC watcher)
1. Add an `app` / `apk` request to the watcher if not there (check `check-watch.bat`), which runs `gradlew.bat buildApk` with the JDK the
   watcher already uses for compiles.
2. Make `buildApk` fail early with a clear message on Java 25+: `if (JavaVersion.current() >= JavaVersion.VERSION_25) throw GradleException(
   "Use JDK 17-24 (JAVA_HOME); Java 25 breaks this Gradle")`.
3. Record the run (commit, test count, APK version, time) in `docs/testing.md`; close BUILD-2. Since CI already builds APKs, `buildApk` is the
   offline / quick-local path.

## BUILD-3a: automatic version numbers (1 hour, `[CODE]`)
- `versionCode` = the git commit count (`git rev-list --count HEAD`), `versionName` = `0.<minor>.<count>` with `<minor>` kept in
  `gradle.properties` (`appVersionMinor=2`), so every CI APK has a higher code than the last and installs over it.
- Fall back to `versionCode 2` when git is not available (sandbox bundles without history: the bundle has history, so it works there too).
- Show the version in Options (bottom line) and in the crash/feedback text.
- CI artifact name adds the version: `trench-crusade-sim-debug-0.2.<count>-<commit>`.

## BUILD-3b: signed release APK (half a day, `[THREAD]`, Christian present)
- `signingConfigs.release` reads **only** from environment variables or `~/.gradle/gradle.properties` on Christian's PC
  (`TC_KEYSTORE`, `TC_KEYSTORE_PASSWORD`, `TC_KEY_ALIAS`, `TC_KEY_PASSWORD`); when absent, `assembleRelease` builds unsigned and says so.
- Christian creates the keystore himself (`keytool -genkeypair -v -keystore tc-release.jks -alias tc -keyalg RSA -keysize 4096 -validity
  10000`), keeps it outside the repo, and backs it up: losing it means users must uninstall to update.
- `gradlew buildRelease`: quick suite + `assembleRelease` with R8 (`isMinifyEnabled = true`, keep rules for kotlinx.serialization and
  Filament), copied to `build/apk/trench-crusade-sim-<version>.apk`.
- CI: release builds stay **local** (no secrets in GitHub) unless Christian later adds encrypted secrets; then a manual `release.yml`.
- Note: a release APK has a different key from debug ones; installing it over a debug install needs an uninstall first.

## BUILD-3c: in-app update check (half a day, `[CODE]`, after 3a)
- Source: GitHub Releases of the repo (if public) via `https://api.github.com/repos/<owner>/<repo>/releases/latest`, or a small JSON in the
  repo (`docs/latest.json`: version code, name, download URL, notes) if the repo is private. **Decided 2026-12-13: GitHub Releases.**
  The repo must then be public, or the check needs a token (never shipped in the APK): confirm the repo's visibility before building it.
  The release workflow (3b) attaches the APK to a GitHub Release whose tag is the version (`v0.2.<count>`).
- On the menu screen, at most once a day: if the latest code > installed, a banner "Version 0.3.140 is out: Download". No auto-install.
- Needs the INTERNET permission (check the manifest) and a network-safe failure (no banner when offline).

## BUILD-7: app test dependencies (decision, then 1 hour)
- Options: **(a)** add Compose UI tests back (`ui-test-junit4`, `ui-test-manifest`, `isIncludeAndroidResources = true`) and write a few
  Robolectric screen tests (lobby, game screen, builder) to catch layout breaks the phone checks find today; **(b)** keep the app untested
  and rely on engine tests + phone checks (today).
- **Decided 2026-12-13: (a).** Reason: now that the HUD and landscape lobby plans add a lot of UI: start with 3 smoke tests (each screen composes with a
  sample warband without crashing) running in CI's test job.
- Plan for (a): add the deps, `testOptions.unitTests.isIncludeAndroidResources = true`, `app/src/test/.../SmokeTest.kt`; extend `ci.yml` to
  run `:app:testDebugUnitTest` after the engine tests; measure the CI time added (Robolectric's first run downloads an android-all jar).

## Proposed backlog changes
- **BUILD-2** [CODE]: run `buildApk` on Windows through the watcher, fail early on Java 25+, record it; then close.
- **BUILD-3** split: **BUILD-3a** [CODE] automatic version numbers from the commit count; **BUILD-3b** [THREAD] signed release with the
  keystore held by Christian (env vars only), `buildRelease`; **BUILD-3c** [CODE] update check from GitHub Releases (decided 2026-12-13).
- **BUILD-7** [CODE] (decided 2026-12-13): add the Compose UI test deps back and three Robolectric smoke tests in CI.
  Plan: `docs/plans/2026-12-13-build-release-and-test-deps.md`.

## Outcome (2026-12-13)
- **BUILD-2.** Intent: buildApk works on Windows and explains a too-new Java. Applied: buildApk runs on Windows; a clear message on Java 25+. Commits: cf05955. Left out: nothing. Phone test: none.
- **BUILD-3a.** Intent: every APK has a version you can read. Applied: the version code comes from the commit count and Options shows it. Commits: 9c7b40f. Left out: nothing. Phone test: BUILD-3a.
- **BUILD-7.** Intent: the app UI gets tests in CI. Applied: Compose UI test dependencies and three Robolectric smoke tests run in CI. Commits: 946a821. Left out: nothing. Phone test: none.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Outcome, BUILD-3c (2026-12-17)
- **BUILD-3c.** Intent: the app tells the player when a newer version is out. Applied: `UpdateCheck.kt` asks `api.github.com/repos/CMejia93/trench-crusade-2d/releases/latest` once a day when the app starts (8 s timeouts, background thread, the answer kept in the "update" preferences and shown at the next start); a tag whose last number (the commit count, BUILD-3a) is above the installed version code shows a banner on the menu, "Version 0.2.N is out" with Download, which opens the release page in the browser (nothing is installed by the app). Offline, no release yet, a draft or pre-release, a reply without a numbered tag or an http link: no banner and no message. INTERNET permission added to the manifest. Commits: 79225d1. Tests: `UpdateCheckTest` (7: tag to code, reply parsing, newer or not, once a day, offline leaves no banner, the menu shows the banner); app tests, text catalog test and the quick engine suite (3499 tests) green; the slow classes were not run (the change is the app, two catalog lines and a manifest line). Left out: **no GitHub Release exists and nothing creates one** (the plan assumed the 3b workflow), so the banner cannot show yet: BUILD-20 (done 2026-12-17, commit 19130bc): `.github/workflows/release.yml`, run by hand, builds the APK with the stable key and publishes release `v0.<minor>.<commit count>` with it attached; it was not run (a release is public). The CI APKs are signed with the stable key, so a release built from one installs over the phone's build. Phone test: BUILD-3c.

## Amendment (2026-12-27, BUILD-41)
BUILD-41 P1 makes the signed, non-debuggable `release` build and publishes it. If it runs first, BUILD-3b is only R8 (`isMinifyEnabled = true` with its keep rules) and `gradlew buildRelease`. The key stays the stable one the releases already use: no new keystore.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T21:34:09-05:00 | 2026-12-17T21:58:00-05:00 | 24m | 79225d1 | done (BUILD-3c) |

Started 2026-12-17T21:34:09-05:00 · Resolved 2026-12-17T21:58:00-05:00 · Elapsed 24m · Active 24m (BUILD-3c only; the other items of this plan closed on 2026-12-13 without a log)

