# BUILD-31, BUILD-33: Kotlin 2.4.21, then the new Wasm exceptions (plan)

Written against 35ce7211 (main, 2026-12-23, the planner). No code changed or run.

**Lane, model, size:** BUILD-31 [THREAD] [Opus], 1.5-2.5 h. BUILD-33 [CODE] [Sonnet], 45 min, ⛓ waits for BUILD-31.
**Collisions checked (35ce7211):** APP-175: `build.gradle.kts`, `app/build.gradle.kts`, waits for BUILD-31, amended; BUILD-32 (06): `ci.yml`'s cache key hashes `app/build.gradle.kts`, run it first; PR 222 (APP-211, APP-223): `Main.kt` of the web page only if the new compiler rejects a line there, change nothing else in it; APP-120: builds on the web target, after this is better. No unmerged branch of an open item changes a Gradle file or `kotlin-js-store/`.

## Which version, and why
| | Today | Kotlin 2.3.21 | **Kotlin 2.4.21** | Kotlin 2.5.0 |
|---|---|---|---|---|
| Gradle it supports | 8.14.3 used | 7.6.3-9.3.0 | **7.6.3-9.7.0** | 8.14-9.8.1 |
| Android plugin it supports | 8.13.0 used | 8.2.2-9.0.0 | **8.5.2-9.3.1** | 8.8.2-9.4.1 |
| Compose for the web it opens | 1.10.3 | up to 1.12.2 | **1.13.0 (needs 2.4.20)** | 1.13.0 |

2.4.21 is the smallest step that lets APP-175 work: the line that throws "Node N not found" is still in Compose 1.11.1, 1.12.0 and 1.12.2 and is gone in 1.13.0. Gradle and the Android plugin stay as they are. 2.5.0 only adds a warning about `androidTarget`. (Sources: kotlinlang.org, "Compatibility guide for Kotlin Multiplatform" and Compose's change log, read 2026-12-23.)

## BUILD-31: steps
1. **Before:** from main's last green runs note the quick suite's time, the site's size (Web run's summary) and the APK's size. On the web page time one Warband vs warband of 1000 games, twice.
2. `build.gradle.kts`: 2.2.20 to 2.4.21 in the `multiplatform`, `plugin.serialization` and `plugin.compose` lines. Remove the `org.jetbrains.kotlin.android` line: no module applies it. Compose stays 1.10.3 here.
3. Build the engine for the JVM and the web, then the app for Android and the web. Fix what the compiler refuses, with no change in behaviour. Known 2.3 and 2.4 changes to look for: `ExperimentalWasmDsl` moved or removed in both `build.gradle.kts`; Wasm DSL calls in `engine/build.gradle.kts` (`compilations.create`, `associateWith`); `return` in an expression body with no type; `readLine()` in `Cli.kt` (a warning only). Leave other new warnings.
4. If the web build says the lock is out of date: `gradlew kotlinWasmUpgradeYarnLock`, and commit `kotlin-js-store/wasm/yarn.lock`.
5. `kotlinx-serialization-json` stays 1.7.3 unless the build or a test fails on it; then the newest that needs no newer Kotlin, in both modules.
6. **The game must play the same:** the whole quick suite, `wasmJsNodeTest`, `webHostTest`, the app's tests, and the "Slow tests" workflow by hand on the branch. No golden value may change. One that does: find the cause (2.3 changed `Iterable.intersect` and `subtract`), do not update the value.
7. The coverage map still works: `python -m unittest tools/test_quicktest.py`, and one `:engine:testMap` shard writes its files.
8. **After:** the same numbers as in step 1. Keep it if the web batch and the quick suite are at most 10% slower and the site stays under Cloudflare's 25 MiB a file. Otherwise report the numbers and stop before merging.
9. Look at the menu, a match in 2D and 3D on the APK and the web page.

**Stop and report** if it needs another Gradle, Android plugin or Compose version: that is a change of plan. The fallback is 2.3.21, which does not unblock APP-175.

**Docs:** the version in `docs/agent-reference.md` ("JDK") and `docs/hd2d-spike.md` (Kotlin no longer holds Filament at 1.75.1; do not raise Filament here). Propose the new line for `CLAUDE.md` in the final report. The version in `check.bat` is a comment: leave the file alone, the watcher runs it.

Commit: `BUILD: BUILD-31 Kotlin 2.4.21`. **Phone test:** none of its own; the smoke check on the next APK covers it.

## BUILD-33: the Wasm instruction Firefox calls deprecated
The compiler can already write the new one: `-Xwasm-use-new-exception-proposal`, off by default for the web. The price is newer browsers:

| | Today | With it |
|---|---|---|
| Chrome, Edge | 119 | 137 |
| Firefox | 120 | 131 |
| Safari, iPhone | 18.2 | 18.4 |

1. After BUILD-31, add the option to `wasmJs { compilerOptions }` in `engine/build.gradle.kts` and `app/build.gradle.kts`: the page and the engine's Worker must both have it.
2. The page's check for a browser that is too old (`index.html`, `WebAssembly.validate`) must test a small module with `try_table`, so an older browser gets the message and not an error. `tooOld` in `tools/test_web_browsers.mjs` covers it.
3. `web.yml` green in its three browsers, with no warning about `try` in Firefox's console. Compare the site's size and the time of a 1000-game batch: keep it if neither is over 5% worse.
4. If the optimizer refuses the option or a browser fails: take it out, write what failed in the Outcome, and close the item until Kotlin makes it the default.

Commit: `BUILD: BUILD-33 the new Wasm exceptions`. **Phone test:** none.

## Execution log (BUILD-31)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T13:09:43-05:00 | 2026-12-23T15:09:38-05:00 | 1h 59m | c944abd4 | done |

Started 2026-12-23T13:09:43-05:00 · Resolved 2026-12-23T15:09:38-05:00 · Elapsed 1h 59m · Active 1h 59m

## Execution log (BUILD-33)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Opus) | 2026-12-23T18:28:02-05:00 | 2026-12-23T19:09:25-05:00 | 41m | 1cc9df7c | done; stale check: small drift |

Started 2026-12-23T18:28:02-05:00 · Resolved 2026-12-23T19:09:25-05:00 · Elapsed 41m · Active 41m

## Outcome (2026-12-23), BUILD-31
**Intent:** a Kotlin new enough for Compose 1.13.0, which ends the web page's "Node not found" error (APP-175), with the game playing exactly the same.

**Applied solution (c944abd4):** 2.4.21 in the three Kotlin lines of `build.gradle.kts`; the unused `org.jetbrains.kotlin.android` line is gone. No source line had to change, `yarn.lock` is the same, and Gradle 8.14.3, the Android plugin 8.13.0, Compose 1.10.3 and `kotlinx-serialization-json` 1.7.3 stay. Checked in a cloud machine (4 cores), the old and the new Kotlin side by side:

| | 2.2.20 | 2.4.21 |
|---|---|---|
| Quick suite (2 forks each, at the same time) | 32 min 37 s | 31 min 57 s |
| 60 games of 700 on the JVM (two runs) | 66.6 s, 68.8 s | 70.0 s, 67.7 s |
| The same 60 games, 4 Workers in Chrome (two runs) | 52.4 s, 45.0 s | 45.7 s, 42.1 s |
| 16 games, one Worker in Node (two runs) | 51.7 s, 50.7 s | 54.8 s, 54.5 s |
| The engine's Worker (.wasm) | 2.42 MB | 2.18 MB |
| Web site (largest file 9.4 MB) | 35.6 MB (Web run 17) | 34.4 MB |

- The games are the same, line by line, on the JVM and in the browser, and no golden value changed.
- Quick suite: one failure, `UndoTest` (TEST-21, a 2 s wait on a busy machine; it passes alone three times out of three). `wasmJsNodeTest`, `webHostTest` and the 396 app tests pass; the debug APK and the real site build.
- Slow tests, all of them, run here and not with the workflow on a branch (a cloud thread cannot push one): 42 pass, 1 fails on both Kotlins (BUILDER-28).
- `tools/test_quicktest.py` passes and one small `testMap` shard writes its files.
- The site's menu and a Quick match in 2D look as before. The web page has no 3D view.

**Different from the plan:** the web batch was 60 games, not 1000. The Android SDK was installed in the cloud machine, with Christian's approval. The APK's screens and its 3D view were not looked at on a device.

**New notices, left alone:** Gradle 8.14.3 is under what Kotlin 2.5.0 will ask for (8.14.4), and `useMocha` in `engine/build.gradle.kts` no longer does anything for the Wasm test, so its 120 s limit is gone (BUILD-34).

**Phone test:** none of its own; the smoke check on the next APK covers it, 3D included.

## Outcome (2026-12-23), BUILD-33
**Intent:** the web build no longer uses the Wasm exception instruction Firefox calls deprecated.

**Applied solution (1cc9df7c):** `-Xwasm-use-new-exception-proposal` in `wasmJs { compilerOptions }` of both modules. `index.html` validates a small module with a GC struct type and a function with a `try_table`, so an older browser gets "Your browser is not supported"; `tooOld` in `tools/test_web_browsers.mjs` now stands for a browser that has WebAssembly GC and refuses `try_table`. The oldest browsers that work are Chrome and Edge 137, Firefox 131, Safari and iPhone 18.4. Checked in a cloud machine, main built with and without the option:

| | Without | With |
|---|---|---|
| Web site | 34,472,169 bytes | 34,481,558 bytes (+0.03%) |
| The engine's Worker (.wasm) | 2,190,507 bytes | 2,191,314 bytes |
| 60 games, 4 Workers in Chrome (three runs) | 45.8 s, 41.4 s, 46.3 s | 43.7 s, 45.4 s, 44.2 s |
| `try` warnings in Firefox 162, the engine's Worker | 1 | 0 |
| `try` warnings in Firefox 162, the site | 2 | 1 (Skiko's) |

- The 60 games are the same, line by line. `wasmJsNodeTest`, `tools/test_web_host.mjs` and `tools/test_web_browsers.mjs` in Chromium pass; Firefox 162 plays the Worker's match and shows the menu.

**Different from the plan:** one warning about `try` is left in Firefox's console. It comes from `skiko.wasm`, the drawing library Compose brings already built, not from our code; Compose 1.13.0's Skiko (0.156.1) still has the old instruction, so APP-175 does not end it. The batch was 60 games, not 1000. The JVM tests were not run: the option is only read by the web build.

**Left out:** Skiko's warning, BUILD-35 (finding).

**Phone test:** none; the iOS version in the online test (07) is now 18.4.
