# Running the tests

| Command | What it runs | About |
|---|---|---|
| `./gradlew :engine:test` | everything except the tests tagged `slow` (1,204 tests on 2026-12-13: every rule, the builder, the play session) | about 4-7 minutes |
| `./gradlew :engine:testAll` | all 1,157 tests, the slow ones included | longest; before a commit the slow classes below are enough |
| `./gradlew :engine:test --tests '*EnvyTest'` | one class | seconds |

Use one class while building a feature, and before a commit `test` plus the slow classes: `./gradlew :engine:testAll --tests '*CourtSinTest' --tests '*.SimTest' --tests '*CourtTest' --tests '*AntiochTest' --tests '*FullGameStressTest' --tests '*ScenarioTest'` (107 tests, 15 of them tagged `slow`; about 7-8 minutes).

## What is slow, and why
The 17 tests tagged `@Tag("slow")` play whole simulated games (hundreds of them, over every model, scenario and table) and check invariants. They find crashes and broken invariants in random play rather than a rule going wrong, so they are not needed after every edit. Tag a new test `slow` when it plays more than a handful of whole games.

## Settings worth knowing
- `-PtestForks=N` sets how many test JVMs run side by side (default: half the cores, at most 4; `-PtestForks=1` runs one at a time).
- `TestShared` (in the test sources) holds one `GameData` and one `OddsCache` for all classes in a JVM; the heavy classes use it, which saves about 10%. A test that needs its own data keeps `GameData.loadBundled()`.

## Play-session tests (TEST-2, 2026-12-13)
Every test that builds an `InteractiveSession` calls `.noPause()` (`engine/src/test/kotlin/tc/engine/play/TestSessions.kt`): it turns off the 1 s hold after each Activation (`endPauseMs`, APP-3), which `pace = 0` does not. Only `ActivationEndSessionTest` keeps the pause, since it tests it. `FullGameStressTest` fails a game only when no prompt arrives for 5 s (or after 2 minutes), and waits for each game thread to end (`stopAndWait`); 72/72 games finish, about 2 minutes with the other slow classes running beside it.

## `gradlew buildApk` on Windows (BUILD-2, 2026-12-13)
Ran on the PC at f43e3be with JDK 21 (`JAVA_HOME=C:\Program Files\Java\jdk-21`): quick suite, app compile and debug APK 0.2 (versionCode 2) in 5 min 9 s with a warm daemon, published to `build\apk\` by `tools\publish-apk.ps1`. Run it directly from a PC thread; the watcher (`check-watch.bat`) keeps its fixed commands. On Java 25 or later `buildApk` stops with a message naming JDK 17-24, when Gradle gets far enough to plan tasks.
