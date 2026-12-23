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

## Execution log (BUILD-33)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
