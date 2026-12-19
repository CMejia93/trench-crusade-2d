# BUILD-18: pick the quick tests from a coverage map, not the whole suite (plan)

Written against commit 480762f (2026-12-16, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2h-3h30 over one or two sessions (a Gradle task, a JUnit listener, `quicktest.py`, a replay measure; BUILD-12 took 34m, BUILD-14 41m).

**Decided (Christian, 2026-12-16):** go as far as a coverage map (which tests reach which lines), kept fresh. The text-file mapping comes first as a cheap win.

## The problem (480762f)
`tools/quicktest.py` falls back to the full quick suite (3m50s, `docs/testing.md`) for any change to resources, `GameState.kt`, `GameData.kt`, `Defs.kt`, `dice/`, `Resolver.kt` and the build files, and above 40 classes. Replayed on the last 25 commits touching main code, 23 ran everything (BUILD-12 tried picking by changed lines without coverage: about 63 classes, 2 misses).

## Phases
**C1. Text files (cheap).** A change only to `engine/src/main/resources/i18n/*.json` runs the text tests (the catalog tests, `EngineEsSmokeTest`, `ModelProfileTest`: grep for the classes that load `i18n`), not the full suite. Measure on the 25 commits again (the finding counted 8 of 23).

**C2. Record the map.** A Gradle task `:engine:testMap` runs the quick suite (not slow tests: CI runs those) with the JaCoCo agent (the newest JaCoCo that supports the PC's JDK 17-24; check first, and stop with a finding if none does). A JUnit 5 `TestExecutionListener` registered only for that task (`META-INF/services` in a test-only source set, or a system property the listener checks) dumps and resets the agent's execution data after each test class (`org.jacoco.agent.rt.RT.getAgent().getExecutionData(true)`), one `.exec` per class, under `engine/build/testmap/`. A small script (`tools/testmap.py`, using the JaCoCo CLI's `report --xml` per class or reading the exec with the JaCoCo core API in the Gradle task) writes `engine/build/testmap/map.json`: for each main source file, line ranges covered → test classes, plus the commit it was built at. It is not committed (it lives in `build/`); about the time of a quick run with the agent, measured in the Outcome.

**C3. Use the map.** `quicktest.py`: when `map.json` exists, take `git diff -U0 <map commit>` over `engine/src/main/kotlin`, map each hunk's old-side lines (for a pure insertion, the lines on each side) to the test classes that covered them, plus changed test classes and the roster rule (`ROSTER_ALWAYS`). Rule 2 then covers only the build files, `gradle/` and data JSON (no line coverage for resources); `GameState.kt` and the other core Kotlin files go through the map. Keep the 40-class cap but measure it again. Print the map's age (commits on main code since it was built) and ask for `--remap` when over 30; with no map, today's rules.

**C4. Measure and document.** Replay the 25 commits (`--commit`): classes picked per commit with C1-C3, against today's rules, in the Outcome. Docs: `docs/testing.md` (how to build the map, `--remap`), the docstring. 05's Essentials line on tests changes only through the Team account: put the proposed wording in the final report. The full quick suite and the slow classes before delivering, and CI, stay as they are.

## Tests
`quicktest.py` has no test suite today; add `tools/test_quicktest.py` (plain `python -m unittest`, no Gradle) for the hunk-to-lines mapping and the text rule, with a tiny hand-written `map.json`. The engine suite must be unchanged by `:engine:testMap` (the listener does nothing outside that task): run the quick suite once normally to check.

Commits: one per phase, `BUILD: BUILD-18 C1 text files run the text tests` and so on.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T19:17:50-05:00 | 2026-12-17T19:51:00-05:00 | 33m | a54246b, f370daa, 64b7f37 | done (Opus); stale check: no drift (quicktest.py one-line change since) |

Started 2026-12-17T19:17:50-05:00 · Resolved 2026-12-17T19:51:00-05:00 · Elapsed 33m · Active 33m, mostly the map build and test runs

## Outcome (2026-12-17)
**Intent.** `quicktest.py` ran the whole quick suite for most changes (any resource or core Kotlin file, or over 40 classes). The plan: a map of which tests run which lines, so a change runs only the tests that reach it.

**Applied solution.**
- C1 (a54246b, refined in 64b7f37): text catalog changes that reword no English text add the nine classes that load the catalogs (`I18N_TESTS`) and print the two app text tests; a reworded English value stays the full suite (any test may read it). Mixed with code, the catalogs add the text tests to what the code picks instead of forcing the full suite (found by the C4 replay: most catalog changes come with code).
- C2 (f370daa): `gradlew :engine:testMap` (`engine/build.gradle.kts`) runs the quick suite with the JaCoCo 0.8.15 agent (supports up to Java 26) and **one JVM per test class** (`forkEvery = 1`), so each class also gets the lines run once per JVM (data loading, `TestShared` caches) that a shared JVM would credit to the first class only. **Differs from the plan:** the plan reset the agent per class in a shared JVM; that would miss exactly the data-loading lines. `tc.testmap.DumpPerClass` (a JUnit listener in a new `testmap` source set, registered in its `META-INF/services`, so only on this task's classpath) dumps one `.exec` per class; `tc.testmap.MapReport` (JaCoCo core API, Java) writes `engine/build/testmap/map.json` with line ranges per main file and the commit. First map at a54246b: 224 test classes, 73 of 74 main files (`Cli.kt` has no tests), 1 MB, **16 min 28 s** on the PC (the quick suite is about 4 min).
- C3 (64b7f37): with the map, `quicktest.py` diffs each changed main Kotlin file against the map's commit (`git diff -U0`; a pure insertion takes the lines on each side; for `--commit`, the commit's own hunks moved to the map's commit through the diff between them) and picks the classes that ran those lines. A hunk of code on lines no test ran (a `const`, a new declaration) or a file the map lacks falls back to the names rule for that file; comment-only hunks pick nothing. Rule 2 keeps only the build files, `gradle/` and resources. The map's age is printed, `--remap` rebuilds it (asked for after 30 commits on main code), `--no-map` ignores it. **The 40-class cap applies only without the map** (measured below).
- C4: `tools/test_quicktest.py` (11 tests, `python -m unittest`); `docs/testing.md` has a section on the map. The normal quick suite is unchanged by the new source set (run with `--rerun` before the commit).

**Measured on the last 25 commits on main code** (test time summed over classes from the last quick run, the full quick suite = 10.9 min of class time): today's rules 190 min, with C1-C3 162 min (**about 15% less**). The map takes 4 commits off the full suite outright (APP-93: 9 classes, 0.5 min instead of 10.9; APP-59: 45 classes, 5.3 min). Most simulator changes still run 90 to 190 of the 224 classes, because almost every test that plays a game runs the movement, turn and AI code: the map is right that those classes reach the change. It is also more thorough than the names rule: for SIM-31 the names rule picked 29 classes, the map 58 that actually run the changed lines. With the 40 cap the map's large picks would have gone back to the full suite for no gain (a 150-class pick still takes less time), so the cap is dropped with the map. Three commits still go full because they change data JSON (`weapons.json`, `item-info.json`, `model-info.es.json`) and one because it rewords English text.

**Left out.** Picking by data JSON entries (which tests read which models, weapons, rules) and making the map smaller for simulator code: BUILD-19 (finding). 05's Essentials line on tests is unchanged (Team account): wording proposed in the report.

**Phone test.** None.
