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
