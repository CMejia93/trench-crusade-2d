# Running the tests

This table is the place for the suites' test counts and times: update them here, and have other docs point to it (the pre-commit slow classes' time is in `docs/05-code-conventions.md`, "Essentials"). Last measured 2026-12-16 at 8ef06f3 on Christian's PC (20 logical cores, 4 test JVMs; since TEST-8 the default is 6, the quick suite about 4 min 10 s, warm Gradle daemon, everything re-run with `--rerun`). After a new measured run, update the figures and this line together.

| Command | What it runs | About |
|---|---|---|
| `./gradlew :engine:test` | everything except the tests tagged `slow` (1,599 tests: every rule, the builder, the play session) | about 4 minutes (3 min 50 s) |
| `./gradlew :engine:testAll` | all 1,636 tests, the 37 slow ones included | about 31 minutes (30 min 43 s); it runs nightly in CI |
| `./gradlew :engine:test --tests '*EnvyTest'` | one class | seconds |
| `./gradlew :engine:wasmJsNodeTest` | the browser build (BUILD-22), under Node: dice, number formats, map order and three whole AI games must equal the JVM's, which the task `parityLines` works out just before | under a minute |

Use one class while building a feature (or `python tools/quicktest.py --run`), and before a commit `python tools/quicktest.py --run` plus the slow classes that test the changed feature (list below, "The slow classes"). CI runs the whole quick suite on engine pull requests. The rule is in `docs/05-code-conventions.md` ("Essentials", Tests).

## The coverage map for `quicktest.py` (BUILD-18, 2026-12-17)
`python tools/quicktest.py --remap` (or `gradlew :engine:testMap`) runs the quick suite with the JaCoCo agent, one JVM per test class, and writes `engine/build/testmap/map.json`: which test classes run which lines of `engine/src/main/kotlin` (not committed; about 16 minutes on the PC, against about 4 for the quick suite, because every class starts its own JVM and loads the data again). With the map, `quicktest.py` picks the classes that ran the lines a change touches, also for `GameState.kt`, `GameData.kt` and the other core Kotlin files; the build files, `gradle/` and other resources still run the whole suite (no line coverage for resources; data JSON: below). It prints the map's age and asks for `--remap` after 30 commits on main code; `--no-map` picks by names as before. A change only to the text catalogs that rewords no English text outside the app's `ui.` keys runs the nine text classes (`I18N_TESTS`) plus the two app text tests it prints. Since 2026-12-18 the pick is also the local check before delivering; CI still runs the whole quick suite for engine changes. Its own tests: `python -m unittest tools/test_quicktest.py`.

**Data entries (BUILD-19, 2026-12-18).** The map also records which data JSON entries each class reads: `testMap` runs with `-Dtc.testmap.data=true`, which makes `tc.engine.data.DataReads` wrap the `GameData` maps and the info texts (`item-info`, `model-info`, `rule-info`) in views that record a lookup by id (a miss too) and record any walk over them as the whole file; `templates.json`, `faction-rules.json` and `model-info.es.json` are recorded as whole files when loaded. Off (every other run, the app) the maps are the plain ones. `map.json` gains `"data": {file: {id: [classes]}}`, `"*"` for the whole-file readers. A data JSON change is then compared entry by entry (top-level ids) and runs the classes that read a changed, removed or added id, the whole-file readers (about 40 for `weapons.json` and `rules.json`, 63 for `models.json`: the Builder and roster tests walk them) and the two tests that open the data files themselves (`NotSimulatedLabelsTest`, `CardTextEsTest`). A file the map has no reads of, an added or deleted file or JSON that does not parse still runs the whole suite. Over the last 25 commits that changed data, the data files alone picked 110 minutes of class time against 307 for the full suite each time; a deliberately broken weapon and rule failed only classes it picked (measured in the BUILD-19 plan's Outcome). An older map without the data section keeps the full suite for data changes: rebuild it with `--remap`.

## What is slow, and why
The tests tagged `@Tag("slow")` (count in the table above) play whole simulated games (hundreds of them, over every model, scenario and table) and check invariants. They find crashes and broken invariants in random play rather than a rule going wrong, so they are not needed after every edit. Tag a new test `slow` when it plays more than a handful of whole games.

## Settings worth knowing
- `-PtestForks=N` sets how many test JVMs run side by side (default: cores minus 2, at most 6, TEST-8; `-PtestForks=1` runs one at a time).
- `TestShared` (in the test sources) holds one `GameData` and one `OddsCache` for all classes in a JVM; the heavy classes use it, which saves about 10%. A test that needs its own data keeps `GameData.loadBundled()`.

## Play-session tests (TEST-2, 2026-12-13)
Every test that builds an `InteractiveSession` calls `.noPause()` (`engine/src/test/kotlin/tc/engine/play/TestSessions.kt`): it turns off the 1 s hold after each Activation (`endPauseMs`, APP-3), which `pace = 0` does not. Only `ActivationEndSessionTest` keeps the pause, since it tests it. `FullGameStressTest` fails a game only when no prompt arrives for 5 s (or after 2 minutes), and waits for each game thread to end (`stopAndWait`); 72/72 games finish, about 2 minutes with the other slow classes running beside it.

## `gradlew buildApk` on Windows (BUILD-2, 2026-12-13)
Ran on the PC at f43e3be with JDK 21 (`JAVA_HOME=C:\Program Files\Java\jdk-21`): quick suite, app compile and debug APK 0.2 (versionCode 2) in 5 min 9 s with a warm daemon, published to `build\apk\` by `tools\publish-apk.ps1`. Run it directly from a PC thread; the watcher (`check-watch.bat`) keeps its fixed commands. On Java 25 or later `buildApk` stops with a message naming JDK 17-24, when Gradle gets far enough to plan tasks.

## The slow classes
The slow classes to choose from, before a commit that changes `engine/` (moved here from `CLAUDE.md` on 2026-12-19): `:engine:testAll --tests '*CourtSinTest' --tests '*.SimTest' --tests '*CourtTest' --tests '*AntiochTest' --tests '*FullGameStressTest' --tests '*ScenarioTest' --tests '*HumanMoveStressTest' --tests '*BareTest' --tests '*SkirmisherTest' --tests '*MapPickerTest' --tests '*BloodTest' --tests '*SkirmisherPromptTest' --tests '*QuickMatchTest' --tests '*EngineEsSmokeTest'`. The last eight classes mix a quick sample and a slow full set (TEST-4). Run only those that test the changed feature.
