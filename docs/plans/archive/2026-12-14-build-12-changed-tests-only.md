# BUILD-12: a quick check that runs only the tests for what changed

Written against commit 5ea5428 (Team account, read in a clone of the PC bundle). No code changed.

**Finding.** BUILD-12 [CODE] (06): `gradlew :engine:test` runs the whole quick suite (about 3-4 minutes) whatever changed. Proposal: map the changed files to their test classes and pass them to Gradle as `--tests` filters; core and data changes fall back to the full quick suite; the full suite stays the pre-commit and CI gate.

## What there is
- About 160 test classes (files ending `Test.kt`), most in `sim`, `roster` and `play`. Main code in the same six packages.
- `tasks.test` excludes `@Tag("slow")`; `testAll` runs everything (engine/build.gradle.kts:36-57). Gradle has no built-in test selection (Develocity's predictive selection is a paid service).
- CI (`.github/workflows/ci.yml`) runs the quick suite on every push; it does not change.

## Steps
0. **Measure first** (10 min): one full quick run on the PC, then `python tools/testsum.py --slowest 25`. If a handful of classes take most of the 3-4 minutes (whole-game tests not tagged slow), tagging or splitting them is a cheaper win than selection, or a second one. Put the numbers in the commit message.
1. **Script `tools/quicktest.py`** (`--base REF`, default `HEAD`; `--run` to start Gradle; read-only otherwise). Changed files = `git diff --name-only REF` plus untracked files under `engine/` and `app/`. Rules, first match wins:
   - only `docs/`, `*.md`, `sprites/`, `web/`: "no engine tests needed".
   - any of `engine/build.gradle.kts`, `settings.gradle.kts`, `gradle/`, `engine/src/main/resources/data/`, `data/GameData.kt`, `data/Defs.kt`, `sim/GameState.kt`, `dice/`, `rules/Resolver.kt`: the full quick suite (these feed nearly every test).
   - otherwise: changed test files are run themselves; for each changed main file, the test classes that name one of its top-level declarations (names from `tools/codemap.py`, searched with `git grep -l -w` under `engine/src/test`); for any `roster/` change add `BuilderOptionsTest`, `WarbandRulesTest`, `ModelProfileTest`. If that comes to more than 40 classes, the full quick suite.
   - `app/` changed: print the app compile command as well (`gradlew :app:compileDebugKotlin`).
   It prints the Gradle command (`gradlew :engine:test --tests '*SimTest' ...`) with one line per class saying why it was picked, and a note when a picked class is tagged slow (it needs `testAll`).
2. **Check the mapping on history.** For the last 10 commits that added or changed a test together with main code, run the script on the main-code part of the diff and confirm it picks that test. Report hits and misses; fix the rules for any miss.
3. **Docs.** One line under Commands in `CLAUDE.md` (`python tools/quicktest.py --run`: the tests for what changed, while working); one sentence in 01 "Tests" (approved by Christian, 2026-12-14, as worded here): while working, `tools/quicktest.py`; before delivering, the full quick suite and the slow classes, as now. Watcher scripts (`check.bat`, `check-watch.bat`) do not change.

**D1, decided (Christian, 2026-12-14): Python, after BUILD-11.** The options were: Python fits the other tools but needs Python on the PC (BUILD-11, findings chain step 3, not done yet). The alternative is a Gradle property (`gradlew :engine:test -PchangedOnly`) that runs the same rules inside `engine/build.gradle.kts` with `providers.exec { git diff }`: no Python, but harder to read and test. Python was chosen; BUILD-11 runs just before this item (chain step 0).

**Size:** 1.5-2 h, `[CODE]` (PC: timing needs the real machine).

## Proposed backlog item
- **BUILD-12** [CODE] (after BUILD-11; both ahead of the active chains): measure the slowest classes, `tools/quicktest.py` (changed files to test classes, full-suite fallback for core and data), check it on recent history, one CLAUDE.md line and one 01 sentence (OK needed). Plan: this file.

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.

## Execution log

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T08:28:17-05:00 | 2026-12-14T09:02:21-05:00 | 34m | 20611b6 | done |

Started 2026-12-14T08:28:17-05:00 · Resolved 2026-12-14T09:02:21-05:00 · Elapsed 34m · Active 34m

## Outcome (2026-12-14)
- **Intent:** a quick check while working that runs only the tests for what changed, instead of the whole 3-4 minute quick suite; the full suite stays the gate before delivering and in CI.
- **Applied solution (20611b6):** `tools/quicktest.py` with the plan's rules (no tests for docs/tools/web; the full quick suite for build files, resources, `GameData.kt`, `Defs.kt`, `GameState.kt`, `dice/`, `Resolver.kt`; otherwise changed test classes plus the classes naming a top-level declaration of a changed file, the three roster invariants for `roster/`, full suite above 40 classes; an app compile note for `app/`). Additions: a class whose tests are all tagged slow goes to `:engine:testAll` in the same command; `--commit SHA` replays a past commit (used for step 2); `--run` writes `engine/build/quicktest.log` and runs `testsum.py` on the tasks it ran. One line in `CLAUDE.md` (Commands) and the approved sentence in 01 (Essentials, Tests).
- **Step 0 (measure):** quick suite on the PC 10m 24s wall in a fresh worktree (compile included), 183 classes, 1249 s summed; the top 5 classes take 614 s (BareTest 174, SkirmisherTest 150, HumanMoveStressTest 105, MapPickerTest 101, BuilderOptionsTest 84), the top 10 897 s.
- **Step 2 (history):** the last 10 commits with a test and main code: 0 misses. 8 of the 10 fall back to the full quick suite (the commit touches `GameState.kt` or data, or its files are named by over 40 test classes); 6433883 picks 1 class, be3108f 32. An experiment that kept only the declarations around the changed lines still picked about 63 classes on average over 20 commits, with 2 misses, so it was not adopted. The script saves most for leaf files (`play/`, single features); for sim changes the bigger win is the slow classes: TEST-4 (finding).
- **Tests:** no engine code changed; the quick suite and slow classes passed on this engine code in BUILD-11 (1459 tests, 0 failed); `--run` checked on a probe change (ProjectilesTest, 0 failed); CI run 49298684264 green.
- **Left out:** tagging or splitting the slowest quick classes (step 0 suggests it): TEST-4 (finding).
- **Phone test:** none.
