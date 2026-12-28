# BUILD-41: installing and updating the app with no security warnings (plan)

Written against 71041ed2 (planning conversation, 2026-12-27). No code changed. Google's rules are quoted as read that day; they are changing now, so step 1 of each part checks them again.

**Lane, model, size:** [THREAD] [Opus], 2 to 3 h Active in two parts (compare BUILD-3c, 24 min, for the banner; the Play upload is new here). Christian's own part: about an hour, then Google's identity check, whose length was not found.
**Gate:** passed: Christian chose option A on 2026-12-27 (US$25, his ID, a Play Console account). P1 can start now; P2 waits for P0.
**Collisions checked (71041ed2):** BUILD-3b: the same signing and `release` build type, so P1 here does that half and 3b keeps only R8 (amendment in its plan). APP-246 and the other 03 items, the findings of 06, open PRs 146 and 147: no shared file. Unmerged branches that touch `release.yml`, `ci.yml` or `UpdateCheck.kt` are of 2026-12-18 to 23, for items already closed. Uncommitted work in other worktrees cannot be seen.

## Christian's request (2026-12-27)
No security notice when the APK is downloaded from GitHub Releases, and no scan or confirmation when it is installed on the phone.

## Answer
**An APK downloaded from GitHub cannot be made free of warnings.** No signature, certificate or change in the app removes them all, because they come from where the file came from and from the file being new. The app itself has no known fault that causes them: it asks for one permission (INTERNET), targets Android 16 and has one fixed key. **Installing the same app from Google Play does remove them**, and a private test track there needs no public listing.

| Notice | Comes from | For a GitHub APK |
|---|---|---|
| "File might be harmful" on download | The browser: Chrome was reported to show it for any APK, whoever made it | Cannot be removed by us. A change that would skip it for files Play Protect knows was reported in 2024; not confirmed as shipped |
| "Install unknown apps" permission | Android, once for each app that opens APKs | Allowed once for the browser, it does not come back |
| "Do you want to install / update this app?" | Android's installer | Cannot be removed for a file opened by hand |
| "App scan recommended" | Play Protect, for an app it has not seen before. Every release is a new file, so it can come back at each one | Cannot be removed by us; Google says appeals do not remove it |
| **New in 2027:** unregistered app blocked | Android developer verification: Brazil, Indonesia, Singapore and Thailand since 2026-09-30, **all countries from January 2027, over several months** | Removed by registering `tc.sim` and its key |

**The last row matters most.** Once it reaches Peru, an unregistered app can be neither installed **nor updated** on Android 8 or later, except over USB (ADB) or after the phone's owner turns on the "advanced flow" (developer mode, a restart, a one-day wait). So doing nothing makes today's situation worse. No date for Peru was found.

## Options
| | Notices left | Cost to Christian | Limits |
|---|---|---|---|
| **A. Google Play, internal testing (recommended)** | None of the above: Play downloads, installs and updates it | US$25 once; government ID, legal name and card; about an hour | Up to 100 testers, each added by Google account email. The app is on his developer account, under Google's policies |
| **B. The web page on the home screen** | None: there is no APK | Nothing; it works today at https://tc-web.trench2d.workers.dev | Needs a connection to open. Warbands and saves on the phone's app do not move over by themselves |
| **C. USB or wireless ADB from the PC** | No download notice, no installer question, exempt from developer verification. Play Protect may still check it | Nothing; developer options on the phone, and the PC on | His own phones only. Not tried here |
| **D. Register for GitHub only** (Android Developer Console) | The first four stay; only the 2027 block goes | US$25 and ID for unlimited phones. The free account takes 50 phones and no ID, but only app names never used on Android, so `tc.sim` may be refused | Does not do what he asked |

Not recommended:
- **Turning Play Protect off.** It stops the scan question, but for every app on the phone. "Improve harmful app detection" is safer, but a Samsung owner reported it did not stop the question.
- **The app installing its own updates.** Android allows silent updates this way, but in October and November 2026 another project's tests had Play Protect class every build with that permission as harmful and block it; without it the same build was safe. It would make things worse.
- **Buying a signing certificate.** Android does not use them.

**Why A:** it is the only one that keeps the Android app and removes every notice. The Play account also covers developer verification, for the GitHub copies too once the app is registered with the same key.

**Risks of A**
- "Trench Crusade" belongs to its publisher. A test track is not listed in Play's search, but Google can still act on a complaint. A public listing would need the publisher's permission and, for a new personal account, 12 testers for 14 days first; neither is part of this plan.
- Google says internal tests "might not" be reviewed. A first review can delay the first install.

## P0: Christian (P1 does not wait for it)
1. Find the file of the stable key (`*.jks`) and its passwords, and keep a second copy. GitHub never shows a secret again, so **if the file is lost, stop and say so**: the phones would then need one uninstall to change to the Play version, which deletes their warbands and saves.
2. Open a **personal** account at https://play.google.com/console, pay the US$25, pass the identity check, and confirm a phone with the Play Console app.
3. Create the app: "Trench Crusade 2D Alpha", game, free.
4. Tell the thread when it is done. The testers' emails go into the Console only, never into the repo or a thread.

## P1: a release build that Play accepts (code, about 1 h)
1. `androidApp/build.gradle.kts`: the `release` build type signs with `stable` when the key is there, `isMinifyEnabled = false` (R8 stays in BUILD-3b). Play refuses debuggable builds, and today's releases are debug builds. Same `applicationId` and key, so it installs over the current app.
2. `release.yml`: `:androidApp:assembleRelease :androidApp:bundleRelease`; the release publishes `outputs/apk/release`. The `.aab` goes up as a run artifact, not as a release asset. `ci.yml` stays on debug.
3. `UpdateCheck.kt`: when the app was installed by Play (`getInstallSourceInfo` from API 30, `getInstallerPackageName` below, equal to `com.android.vending`), the banner's Download opens `market://details?id=tc.sim`, and the Play web page if that fails. Any other install opens the GitHub page as today.
4. Tests: `UpdateCheckTest`: a Play install gives the Play address; a browser install and an unknown one give GitHub's. In the run: `apksigner verify --print-certs` shows the same SHA-256 as the last release, and `aapt2 dump badging` has no `application-debuggable`.
5. On the emulator: install the last GitHub release, save a warband, install the new APK over it: the warband is there, and a match opens in 2D and 3D.

Commit: `BUILD: BUILD-41 P1 releases are release builds, ready for Play`.

## P2: Google Play's internal test (with Christian, 1 to 2 h)
1. **Before the first release goes out:** Play Console > Play app signing > Change key > provide a copy of the existing key. Christian does it himself; the key never passes through a thread. Without this step Play signs with its own key and cannot update the installed app. Check that the key is RSA of 2048 bits or more, as Play asks.
2. Christian uploads P1's `.aab` to Internal testing, adds the testers' emails and opens the opt-in link on his phone.
3. Android developer verification in the Console: `tc.sim` with the stable key shows as registered.
4. **Gate: Christian's phone.** Step 6. Automatic uploads start only after it passes.
5. `release.yml`: after the GitHub release, send the same `.aab` to the `internal` track with a service account limited to this app (secret `PLAY_SERVICE_ACCOUNT_JSON`, created by Christian). No secret: the step is skipped with a note. A failed upload is a warning and never undoes the GitHub release. A third-party action is pinned to a commit.
6. 07, new test BUILD-41: (a) with the GitHub version installed and a warband saved, install from the opt-in link: no download notice, no scan, no unknown-app question, and the warband is still there; (b) after the next release, the update arrives through Play and the banner's Download opens Play; (c) on a second phone with nothing installed, the same as (a).

Commit: `BUILD: BUILD-41 P2 releases go to Play's internal test`.

**Left as it is:** GitHub Releases go on for anyone without an invitation, with the notices in the table.

## If he says no to A
Use B now, and C for the Android app on his own phones. Look at D again when a date for Peru is known.

## Sources (read 2026-12-27)
- Developer verification: https://developer.android.com/blog/posts/android-developer-verification-2027 , https://developer.android.com/developer-verification/guides/faq , https://support.google.com/android-developer-console/answer/16640817 , https://support.google.com/android-developer-console/answer/17131204
- The advanced flow: https://android-developers.googleblog.com/2026/03/android-developer-verification.html
- Play Protect: https://developers.google.com/android/play-protect/warning-dev-guidance , https://support.google.com/android/answer/2812853
- Reports by other projects, not Google: https://github.com/RDevNeo/harbor/issues/88 , https://github.com/Gr33ndev/OpenAmpere/issues/610
- Chrome's notice (press): https://tech.yahoo.com/general/articles/google-chrome-could-soon-stop-221143195.html
- Play: https://support.google.com/googleplay/android-developer/answer/9845334 (internal test), 14151465 (12 testers), 6112435 (fee, ID), 9842756 (own key)

## Amendment (2026-12-27, code)
- **P1, one step more:** Android plugin 9.3.1 brings an R8 with a known fault (https://issuetracker.google.com/issues/573664753), and with it a release build crashed every time a match opened (`VerifyError` in `GameScreenKt`). Debug builds are not affected. The root `build.gradle.kts` now asks for R8 9.3.38; remove that once the plugin's own R8 is 9.3.35 or later.
- **"One permission (INTERNET)" was wrong:** the QR scanner of Play online also brings CAMERA. Play asks for a privacy policy for an app with CAMERA, also for internal tests (reports by other developers, not tried here). So **P2 needs one more thing before the upload:** a short privacy policy on a public web page (the web app's site can hold it), its address entered in the Console by Christian.
- **P2 step 1, the key check, is done:** the stable key is RSA, 4096 bits. The native libraries are aligned for 16 KB pages, as Play asks.
- **P2 step 2, where the `.aab` is:** Actions > Release > the newest run that published > Artifacts > `play-bundle-<version>` (kept 30 days).

## Amendment (2026-12-27, Christian: no Google Play yet, undo P1)
- **P1 is reverted:** releases are debug builds again, signed with the same stable key, so they install over 0.2.1234 to 0.2.1254, which were release builds. The item is on hold until Christian says so.
- **To start again:** revert the commit "BUILD-41 P1 undone" (it brings PR 308 back whole), then repeat P1's checks. The R8 pin in the root `build.gradle.kts` belongs to it: without it a release build crashes as a match opens, unless the Android plugin is newer by then.
- **BUILD-42 (finding) is dropped with it:** only release builds need it. If P1 comes back, `release.yml` should also install the APK on an emulator before publishing, fail on `dex2oat64: Verification error` in logcat at the install, and open a match (about 3 minutes a release).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| P1 | 2026-12-27T10:22:35-05:00 | 2026-12-27T11:32:29-05:00 | 1h 09m | e09144e2 (PR 308) | part: P1; amended |
| P1 undone | 2026-12-27T21:40:56-05:00 | 2026-12-27T21:41:16-05:00 | 0h 00m | the commit "BUILD-41 P1 undone" | wait: Christian |

P1's checks, on GitHub's Android 14 emulator: the new APK has the same SHA-256 key as v0.2.1217 and is not debuggable; installed over v0.2.1217 the saved warband stayed; three matches opened, 2D and 3D switched, no crash; Android's verifier rejects no class (one with the old R8). Not checked: how the 3D table looks, since that emulator draws it white with the old APK too.
