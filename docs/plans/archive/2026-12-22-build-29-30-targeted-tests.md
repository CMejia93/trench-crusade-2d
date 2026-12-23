# BUILD-29, BUILD-30: run only the tests a change affects (plan)

Written against 24dc83a5 (main, 2026-12-22, the planner). No code changed. Christian's goal (2026-12-22): map the tests to what they affect, to keep testing time as low as possible while the tests still catch what breaks.

**Lane, model, size:** BUILD-29 [THREAD] [Sonnet], 2.5-3.5 h in three parts, plus waiting on CI. BUILD-30 [THREAD] [Opus], 2-3 h, about 1 h of it replays.

## Today (24dc83a5)
- The map (`engine/build/testmap/map.json`, BUILD-18, BUILD-19) is built only by hand (`--remap`, about 16 min on the PC) and is git-ignored, so a new worktree has none and picks by names.
- `load_map` drops a map whose commit is not an ancestor of HEAD. `map_pick` without `--commit` diffs the map's commit against the working tree, so everything merged since the map counts as part of the change.
- A test class committed after the map was built is picked only when the names rule runs. 63 test files were added between 6587e578 (BUILD-19) and 24dc83a5.
- CI never uses the map: an engine pull request runs the whole quick suite, and so does the push to main. Runs 51184811615 and 51144992764: the suite took 1,016 s and 1,110 s of 21 and 23 min.
- BUILD-18 measured about 15% less test time over 25 commits; most simulator changes picked 90 to 190 of 224 classes.

## BUILD-29: a map that is always current, used on pull requests

**P1, `tools/quicktest.py` (failing tests first, in `tools/test_quicktest.py`).**
1. With a map, also pick every quick test class added or edited since the map's commit (`git diff --name-only <map commit>` under `engine/src/test`, plus untracked), reason "newer than the map". Deleted classes are left out; classes tagged slow as a whole are named in a note, not run.
2. The change is what differs from `--base` only. Take its hunks from the base and move the old lines to the map's commit with `translate`, as `--commit` does. Do the same for data files in `data_pick`.
3. `load_map` accepts any map whose commit is in the local history, ancestor or not. When the commit is missing, say so and pick by names.
4. `--base main` compares with the merge base, so a branch can be checked after its commits.
5. Tests: a new class committed after the map; an edited one; a commit on main after the map that is not part of the change; a map from a sibling commit; a missing commit.

Commit: `BUILD: BUILD-29 quicktest runs tests newer than the map and only the change's lines`.

**P2, the nightly map.**
1. `testMap` takes `-PmapShard=i/n` (by class name hash, as `slowShardOf` does for unlisted classes). `testMapReport` can run alone on a folder of merged `.exec` and `.data` files.
2. New workflow `.github/workflows/test-map.yml`: nightly at 03:00 Lima (08:00 UTC) and by hand; skipped when `engine/` has not changed since the published map. Four shard jobs upload their files; a last job merges them and writes `map.json`. All jobs check out the same commit.
3. Publish only when every shard finished and the map has every quick test class; otherwise keep the last map and turn the run red. The report must also list the classes with a failed test, because their coverage is incomplete: quicktest always picks those.
4. Publish as the asset `map.json` of one fixed **pre-release** tagged `test-map`, replaced each time. It must stay a pre-release: the app's update check (`UpdateCheck.kt`) and `release.yml` read the latest full release. Check after the first run that `releases/latest` still gives the APK. Only the publishing job gets `contents: write`.
5. `quicktest.py` downloads the map when it has none or a newer one exists, at most once every 6 hours, and keeps it with its download time under `engine/build/testmap/`. Offline: use the local map, with a note. `--remap` still builds locally; the newer of the two wins. The "over 30 commits" note now points at the workflow.
6. **Measure:** the minutes of each shard. The repo is public, so the runs cost no Actions minutes, but they take runners from CI: if a shard passes 30 min, use more shards.

Commit: `BUILD: BUILD-29 the test map is rebuilt every night and downloaded`.

**P3, pull requests use it.**
1. `ci.yml`, "Pick the engine tests": keep the UI-only rule. Otherwise use quicktest's picks for `HEAD^1..HEAD`, with `fetch-depth: 0`. `changed_files(--commit)` returns nothing for a merge commit and `main` drops the test files, so call the functions with the two commits instead.
2. **The whole quick suite still runs** on every push to main, and on a pull request when: there is no map, the map is over 7 days old, quicktest says "full", or `tools/quicktest.py`, `.github/`, or a build file changed. An error in the pick step also means the whole suite.
3. The run's summary says how many classes were picked, out of how many, and the map's date.
4. Run `python -m unittest tools/test_quicktest.py` in CI: the picks now decide what a pull request checks.
5. **Check the picks:** break five rules on purpose in a throwaway branch (movement, an attack, a faction ability, a data entry, the Builder); every quick class that fails in the whole suite must be among the picks. Never merge that branch.
6. **Measure:** the picks and their class time for the last 25 commits on main code, against the whole suite, and the real time of the first engine pull request.

Commit: `BUILD: BUILD-29 pull requests run the mapped engine tests`.

**Docs:** `docs/testing.md` (the map's section), `ci.yml`'s header, `quicktest.py`'s docstring. Any wording for 05 or `CLAUDE.md` goes in the final report. **Phone test:** none.

**Accepted risk:** a wrong pick shows as a red run on main after the merge instead of on the pull request. No release is made from it: `release.yml` publishes only code whose push run passed.

## BUILD-30: focused tests first for simulator changes
Almost every test that plays a game runs the movement, turn and AI code, so the map alone picks most classes for those files. Find the few that are aimed at the change, and leave the rest to CI.

**P1, the replay (nothing changes for anyone yet).**
1. Take the last 30 commits on main that changed simulator code and a test. For each, undo only its main-code change in a scratch worktree and run the whole quick suite: the classes that fail are the ones that catch that bug. Skip a commit that does not compile and take the next. Then add ten deliberate breaks in shared code (movement, turns, the AI), so the sample is not only new tests catching their own feature.
2. Score the mapped classes for each change in two ways: (a) those that also name a declaration the change touches, or one declared in the same file; (b) those that run the fewest main lines in all, so the changed lines are a large part of what they do. Always add the changed test classes and those newer than the map.
3. Report for (a), (b) and both together: how many of the 40 changes had at least one failing class in the focused set, and the class time against the map's full pick.

**Gate:** go on only if a set catches at least 38 of the 40 in half the time or less. Otherwise close the item with the numbers in the Outcome and change nothing.

**P2, use it.**
1. `quicktest.py --focus` runs the chosen set and says how many mapped classes it left to CI. The default stays the map's full pick; making `--focus` the local rule is a change to 05 and `CLAUDE.md`, for Christian to approve from the P1 numbers.
2. CI never uses `--focus`: pull requests run the full mapped pick, main the whole quick suite.
3. Tests in `test_quicktest.py`; `docs/testing.md`.

Commit: `BUILD: BUILD-30 quicktest --focus`. **Phone test:** none.

## Left out
- The slow tests: they play whole games and reach most of the engine, so a map would pick them for almost every change. They stay nightly, plus the ones for the changed feature.
- App tests: `:app:testDebugUnitTest` takes under 3 min in CI.
- Fewer classes for one data edit: BUILD-25.

## Amendment (2026-12-23, code)
BUILD-30 P1, how the replay was run (no design choice changed):
- The classes of a change ran with the fewest main lines first, and a break stopped at the first failing class that is also in set (a), instead of the whole suite each time (10 min here): that is enough to score every set. The two past commits none of whose changed tests failed ran the whole suite.
- A past commit was undone in its Kotlin main code only, and its unchanged tests ran only up to half the class time. A failure counted only when it repeated and the same class passed on the undamaged code.
- A break or commit that no quick test catches cannot score a set, so the next one took its place: 23 breaks were tried for 11, 32 commits for 30.
- The changed classes and those newer than the map are outside the percentages below; the time column counts them.

## Amendment (2026-12-23, Christian)
BUILD-30 P2: Christian chose to build `--focus` as an option (the local default stays the full pick) and asked for a check that a feature has a test. Added to P2: `quicktest.py` notes engine code added or edited without a test (`untested`), as notes only. The cutoff is 60% of the class count instead of 25% of the class time: the map holds no times, and it catches the same 40 of 41 in 32% of the time.

## Execution log (BUILD-29)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-22 18:39 | 2026-12-22 20:30 | 1h 51m | PR 194, PR 196 | done |

Started 2026-12-22 18:39 · Resolved 2026-12-22 20:30 · Elapsed 1h 51m · Active 1h 51m

## Execution log (BUILD-30)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Opus) | 2026-12-23 06:55 | 2026-12-23 11:30 | 4h 35m | docs only | part: P1; amended; gate: go on to P2 with `--focus`? |
| 2 (Opus) | 2026-12-23 11:54 | 2026-12-23 12:05 | 11m | `BUILD: BUILD-30 quicktest --focus` | amended; done |

Started 2026-12-23 06:55 · Resolved 2026-12-23 12:05 · Elapsed 5h 10m · Active 4h 46m

## Outcome (BUILD-29, 2026-12-22)
**Intent:** a test map that is always current, used on pull requests, so they run only the tests their change affects.

**Applied:** P1 and P2 in PR 194, P3 in PR 196. `quicktest.py` picks tests newer than the map and only the change's lines; the "Test map" workflow rebuilds the map nightly in 4 shards and publishes it as the `test-map` pre-release (`releases/latest` still gives the app); `ci.yml` runs the picks on pull requests.

**Differences from the plan:** all classes of a test file are picked, not only the one named like the file (a file can hold several); CI always adds the text tests; a change to an app asset or to a non-Kotlin engine file also runs the whole suite; the publish step runs only on main; the pick check was done on the PR branch with temporary commits, reverted.

**Measured:**
- Shards: 6 to 18 min on the trial run, 6 to 23 min on the first run on main. Under 30, so 4 stay.
- Picks checked: two rounds of breaks against the whole suite; 5 of 5 and 7 of 7 failing classes were picked. In round 1 the Bolt-Action Rifle range, the Desecrated Saint's hands and Starving Masses failed no test of their own.
- Last 25 commits on main code (288 quick classes, 1,638 s of class time): 6 would run the whole suite; the other 19 pick a median of 25 classes and 21% of the class time (8% to 99%, 10 of them under 25%). All 25 together: 57% of the time of running everything.
- A change to movement code still picks about 200 classes and nearly all the time (BUILD-30's subject).

**Left out:** the real time of the first engine pull request (none has run since the merge). Phone test: none. Found: TEST-16.

## P1 result (BUILD-30, 2026-12-23)
Replayed at 22c7f04e with the map of a56aba6d: 30 past commits (12-12 to 12-23) and 11 deliberate breaks (5 movement, 4 turns, 2 AI), 41 changes with at least one failing quick class. Baseline: 297 classes, all green, 2,082 s of class time. Time is class time summed over the 41 changes, against the map's full pick.

| Set (always with the changed and newer classes) | Caught | Breaks caught | Time |
|---|---|---|---|
| the map's full pick | 41 of 41 | 11 of 11 | 100% |
| only the changed and newer classes | 30 of 41 | 0 of 11 | 14% |
| (a) names a declaration of the changed file | 41 of 41 | 11 of 11 | 75% |
| (a) narrowed to the touched declaration | 37 of 41 | 7 of 11 | 53% |
| (b) fewest main lines, first 10% of the class time | 38 of 41 | 8 of 11 | 21% |
| (b) first 20% / 25% | 40 of 41 | 10 of 11 | 29% / 33% |
| (b) first 40% | 40 of 41 | 10 of 11 | 46% |
| (a) and (b) both, first 10% / 20% / 25% | 40 of 41 | 10 of 11 | 21% / 29% / 33% |
| (a) and (b) both, first 40% | 41 of 41 | 11 of 11 | 45% |
| (a) or (b) at 50% | 41 of 41 | 11 of 11 | 88% |

**Gate:** met by (b) alone from 20% to 40%, and by (a) and (b) both from 10% to 40%; (a) alone is too slow. Suggested for P2: (b) at 25%, which needs no name search.

**How far to trust it:**
- All 30 past commits were caught by the tests changed in the same commit, which every set holds. No unchanged test caught one (two only failed on texts or data left behind by the undo). So the sets are told apart by the 11 breaks only.
- The cutoffs were tried on the same 11 breaks they are scored on. The one miss is "reserves arrive a turn late" (first caught by `Sim12Test`, 41% into the list).
- 12 of the 23 breaks failed no quick class of the map's full pick, 7 of the 9 AI ones among them (TEST-18, finding).

## Outcome (BUILD-30, 2026-12-23)
**Intent:** after a change to simulator code, run the few tests aimed at it first and leave the rest to CI.

**Applied:** `quicktest.py --focus` (`focus`), `untested?` notes on every run and in a pull request's summary (`untested`, `functions`), `runtests.py --quick` prints both. Tests: `Focus` and `Untested` in `tools/test_quicktest.py` (52 in all pass). `docs/testing.md`.

**Differences from the plan:** the two amendments of 2026-12-23. The real `focus` was run on the replay's 41 changes: 40 caught, "reserves arrive a turn late" missed.

**Left out:** making `--focus` the local rule (Christian kept it an option); the breaks no test catches (TEST-18). Phone test: none.
