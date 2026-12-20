# TEST-7, TEST-8, BUILD-15, DOCS-8: faster tests per backlog item

Written 2026-12-15 by the Team account against `610c9bf`. Asked by Christian (2026-12-15): cut test time per item without losing coverage; fixed seeds and smaller iteration counts in tests; a fork trial; the slow suite on GitHub on every code push (decided 2026-12-15: every code push, slow-tagged tests only); then a trimmed local rule.

| ID | Lane | Model | Size | Waits for |
|---|---|---|---|---|
| TEST-7 | [CODE] | [Sonnet] | 1.5-2 h | - |
| TEST-8 | [CODE] | [Sonnet] | about 1.5 h (mostly waiting on Gradle) | TEST-7 |
| BUILD-15 | [CODE] | [Sonnet] | about 1 h plus two pushes | - |
| DOCS-8 | [TEAM] | [Opus] | 30 min | BUILD-15 green on two code pushes in a row |

## Where the time goes (testAll run on the PC, 2026-12-15 14:55 UTC, the 13 pre-commit slow classes)
Class times add up to about 2,040 s (about 17 min of wall time at 2 forks). Largest: ScenarioTest 431 s, FullGameStressTest 255, HumanMoveStressTest 198, SimTest 187, SkirmisherTest 164, QuickMatchTest 163, BareTest 163, MapPickerTest 114, BloodTest 94, CourtTest 82, SkirmisherPromptTest 82, CourtSinTest 55, AntiochTest 55.

**Seeds are already fixed.** Every slow class already seeds its randomness (`SeededRng(n)`, `Simulator.runBatch(..., seed = n)`, `java.util.Random(n)`, `kotlin.random.Random(n)`), so the runs are deterministic. TEST-7 therefore works on how many games and samples a test plays, and on games played twice.

## TEST-7: fewer games where the check does not need them `[CODE] [Sonnet]`
Each step keeps what the test proves. Run only the touched class while working (`gradlew :engine:testAll --tests '*ScenarioTest'`), then the usual pre-delivery runs.
0. Confirm no slow class uses an unseeded `Random()` or the clock as a seed (`tools/grep.sh -n "Random()" -- engine/src/test`). Any that does gets a fixed seed.
1. **ScenarioTest: the same games are played twice** (`play(sc, i)` is deterministic: `SeededRng(77L * 1_000_003 + i)`).
   - `scenario XII never ends by fleeing and scores ceil of cost over ten per enemy taken` (games 0-149) and `scenario XII winner is the side with more VP unless one is wiped out` (games 0-99) become one test over games 0-149 that makes both checks. Name it so both checks are clear, for example `scenario XII never ends by fleeing, scores per enemy taken and the side with more VP wins`.
   - `scenario I games respect length and objective VP accounting` (0-149) and `a deed is only awarded once per warband` (0-99) are merged the same way.
   - Do not share games across test methods through a field: JUnit makes a new instance for each method, so a `lazy` field would not be shared. Merging is the simple way. Saves about 120 s.
2. **SimTest `batch results do not depend on thread scheduling`:** an equality check (parallel and serial runs of the same seed give the same result), not a statistical one. Drop 200 games to 40 a side (still several games per worker thread). Saves about 50 s.
3. **SkirmisherTest `the charge odds shown to players and AI match what happens`:** 1,000 seeds, tolerance 0.05 at p = 5/6. Use n = 250 and tolerance 0.095. That is 4 standard errors (`4 * sqrt(p(1-p)/n)` ≈ 0.094), and a real bug moves the odds by a whole D6 face (1/6 ≈ 0.167), so it still fails. Put the formula in a comment. The exact-odds test above it (Rulebook p.18) stays as it is. Saves about 120 s.
4. **QuickMatchTest `everyScenarioBothEdgesAndBothSidesComeUp`:** roll with the same `Random(7)` until every scenario, both human sides and every sample as mine and as theirs have come up, at most 2,000 rolls; fail as now if the cap is reached first. Same sequence, so pass or fail is unchanged. Print the roll count once in the Execution log. Saves most of 104 s.
5. **Optional, SimTest `the stronger warband wins more often`** (300 games, gap > 0.2): print the two rates once. Cut to 100 games only if the observed gap minus 0.2 is still more than `4 * sqrt((w0 + w1) / 100)`. Otherwise leave it.
6. **Leave alone:** FullGameStressTest (its three variants cover seat and manual deploy), HumanMoveStressTest's full matrix, MapPickerTest (every map once), BareTest, `a mirror match is fair` (800 games are what give 0.09), and any test that cites a book page. If a cut would weaken one of these, stop and ask Christian.
7. Re-time the 13 classes (`python3 tools/testsum.py --slowest 15`) and put the before/after table in the Execution log. Expected: about 340 s less class time (about 3 min of wall time at 2 forks).

## TEST-8: fork trial on the PC `[CODE] [Sonnet]` (after TEST-7)
The default today is half the cores, at most 4 (`engine/build.gradle.kts`, `testForks`); CI passes `-PtestForks=2` itself in both workflows, so a new local default does not change CI.
1. Note the PC's cores and RAM. Each fork is a test JVM with a 512 MB heap unless `-PtestHeap` is set; forks × heap must fit in free RAM with the IDE open.
2. Run the quick suite (`:engine:test --rerun-tasks`, output to a file, `testsum.py`) twice each at `-PtestForks=2`, `4`, `6`, and `8` if there are 8 or more cores. Note the wall time, failures and timeouts. Watch the wall-clock tests (HumanMoveStressTest, FullGameStressTest stuck checks, the interactive session waits): a timeout under load is a fail for that count.
3. Take the fastest count with no failures in both runs, then run the 13 slow classes once at it to confirm.
4. If it beats today's default, change the formula (for example `availableProcessors() - 2`, capped at the count chosen) and its comment. Keep `-PtestForks=N` working.
5. Timing table and chosen value in the Execution log. If 2 and 4 come out the same, change nothing and say so.

## BUILD-15: slow tests on every code push `[CODE] [Sonnet]`
1. `engine/build.gradle.kts`: add a `testSlow` task (like `testAll`, with `useJUnitPlatform { includeTags("slow") }` and the same `maxParallelForks`). The quick suite runs in CI already, so the slow workflow runs only what CI does not.
2. `.github/workflows/slow-tests.yml`: trigger `push` to `main` with the same `paths-ignore` as `ci.yml`, keep `workflow_dispatch`, add `concurrency` with `cancel-in-progress: true` (group `slow-${{ github.ref }}`), run `./gradlew :engine:testSlow --continue -PtestForks=2`, and point the report upload at `testSlow`. Update the header comment and the "(manual)" note in `ci.yml`'s header.
3. `tools/testsum.py` reads every folder under `engine/build/test-results`, so `testSlow` needs no change; check that the summary step shows it.
4. Check the job time on the first run (expected about 10-14 min on the 2-core runner; the 90-minute timeout stays). If the repository is private, note this month's Actions minutes from GitHub's billing page in the Execution log.
5. Done when the "Slow tests" run is green on two code pushes in a row. A red run becomes a 06 finding and keeps DOCS-8 waiting.

## DOCS-8: trimmed local rule `[TEAM] [Opus]` (after BUILD-15)
Christian asked for this change on 2026-12-15; the Team account writes it once BUILD-15 is green twice. In 42 of the last 68 code commits the diff touched `engine/src/main/`, so the local slow run would be skipped on roughly 4 items in 10 (app, web, tools, CI and test-only changes); the slow tests still run on GitHub for every code push.
- **Rule:** before delivering, run the quick suite. Also run the 13 slow classes when `git diff --name-only origin/main...HEAD` lists anything under `engine/src/main/` (code or data). After pushing, watch both GitHub runs for the code commit ("CI" and "Slow tests"); a red run in either comes first.
- **Where it is written:**
  - Project `claude/04-starter-prompts.md`, E1: "run the single classes while working and the quick suite plus the slow classes once before delivering" becomes "run the single classes while working; before delivering, the quick suite, plus the slow classes if the diff touches `engine/src/main/`"; "watch the code commit's CI run" becomes "watch the code commit's CI and Slow tests runs".
  - Repo `docs/01-conventions.md`, "Tests" (line 74, "before delivering, the full quick suite and the slow classes, as now") and "CI check" (add the "Slow tests" run: `gh run list -c <commit> -w "Slow tests" -L 1`, then `gh run watch <id> --exit-status`).
  - `CLAUDE.md` "Before a commit" line and `docs/testing.md` line 9: the same condition.
- One docs commit; tell the executing account the rule changed.

## Amendment (2026-12-16, conventions split)
Written by the Team account when the conventions were split into 00 (Team), 01 (shared) and 05 (code) at Christian's request. For DOCS-8: the rules it edits, "Tests" (before delivering, the quick suite and the slow classes) and "CI check", are now in `docs/05-code-conventions.md` ("Essentials" and "Committing and pushing"), not in `docs/01-conventions.md`. Edit them there; the rest of DOCS-8 is unchanged.

## Amendment (2026-12-19, plans audit)
DOCS-8 is dropped at Christian's request (2026-12-19, `docs/plans/2026-12-19-plans-audit.md`). Its rule (the slow classes before delivering only when the diff touches `engine/src/main/`) was overtaken by 05's "Tests" rule (Christian, 2026-12-18): engine changes run `tools/quicktest.py --run` once, plus only the slow classes that test the changed feature; CI runs the quick suite on the pull request, and the nightly "Slow tests" run every slow test. The files it named moved too (01 "Tests" is now in 05; `claude/04-starter-prompts.md` is `docs/04-starter-prompts.md`). DOCS-8 is removed from 03 without an 08 entry. TEST-7, TEST-8 and BUILD-15 are done (08), so the plan moves to `docs/plans/archive/`.

## Execution log

### TEST-7 and BUILD-15 (one thread)

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T10:33:17-05:00 | 2026-12-15T13:05:08-05:00 | 2h 32m | df333d3, defea41 | TEST-7 done; BUILD-15 part: task and workflow pushed, first Slow tests run red (SIM-26, MOVE-8 findings), needs two green runs |
| 2 | 2026-12-16T14:50:05-05:00 | 2026-12-16T14:50:24-05:00 | 1m | docs only | done: two green Slow tests runs (BUILD-15) |

BUILD-15: Started 2026-12-15T10:33:17-05:00 · Resolved 2026-12-16T14:50:24-05:00 · Elapsed 1d 4h · Active 2h 33m (session 1 shared with TEST-7)

stale check: no drift (plan 563db33 against HEAD, no engine, tools or workflow file changed). Optional step 5 skipped.

## Outcome (2026-12-15)

**TEST-7, done.** Intent: cut slow-test time without losing coverage. Applied: steps 1-4 as planned (see the 08 entry); QuickMatch took 544 rolls. Timings in 08. Step 5 not done.  
**BUILD-15, part.** `testSlow` in `engine/build.gradle.kts` and "Slow tests" on every code push (concurrency group `slow-${{ github.ref }}`; header comments in `slow-tests.yml` and `ci.yml` updated). Local `:engine:testSlow` runs 31 min on the PC (the whole slow set, not only the 13 classes); on the 2-core runner the first run was still going after 60 minutes (90-minute timeout; check its time on the next run). The first run found four failures in tests that had not run since the movement and Sultanate work: TEST-9 and BUILDER-23 (fixed, defea41), SIM-26 and MOVE-8 (engine bugs, 06). Left: fix SIM-26 and MOVE-8, then two green Slow tests runs; consider raising the timeout or splitting the job if the runner needs more than 90 minutes. DOCS-8 stays locked.

## Amendment (2026-12-15, BUILD-16)
Christian chose shards + nightly for the Slow tests run (BUILD-16, `docs/plans/2026-12-15-build-16-slow-tests-shards-nightly.md`). It no longer runs on every code push.
- **BUILD-15:** step 2's `push` trigger is replaced by BUILD-16 (nightly at 02:23 local, skipped when main has not changed, and `workflow_dispatch`). Step 5 now reads: done when two "Slow tests" runs in a row are green, manual or nightly, on a main that includes the SIM-26 and MOVE-8 fixes. Two manual runs back to back count.
- **DOCS-8:** the trimmed local rule stands (slow classes before delivering only when the diff touches `engine/src/main/`), but nothing runs the slow tests on GitHub for each push any more. So "watch both GitHub runs for the code commit" becomes: after pushing, watch the code commit's "CI" run. At the start of each session, check the last "Slow tests" run (`gh run list -w "Slow tests" -L 1`); a red run comes first, before any new item. If a commit skipped the local slow classes and touched `engine/src/test/` slow-tagged classes, start a Slow tests run by hand (`gh workflow run "Slow tests" --ref main`) and look at it before the next push. In the "Where it is written" list, E1's "watch the code commit's CI and Slow tests runs" becomes "watch the code commit's CI run; check the last Slow tests run at the start of the session", and the repo 01 "CI check" gets those two `gh` commands instead of `gh run list -c <commit> -w "Slow tests"`. The count "the slow tests still run on GitHub for every code push" in DOCS-8's first paragraph no longer holds: they run every night that main changed.

## Outcome (2026-12-16, BUILD-15)
**Done.** Two "Slow tests" runs in a row were green on a main with the SIM-26 and MOVE-8 fixes: 49694815058 (manual, 18 minutes) and 49867563404 (nightly, 22 minutes), four shards each. The run is nightly and by hand, as BUILD-16 amended it. DOCS-8 can start. No phone test.

### TEST-8 (2026-12-17)
Started 2026-12-17T20:25-05:00 · Resolved 2026-12-17T21:45-05:00 (the PC session dropped for about an hour in the middle; the runs finished on their own). stale check: no drift.
Quick suite, `:engine:test --rerun --no-build-cache`, wall seconds (run 1 / run 2; no failures, no timeouts):

| Forks | Run 1 | Run 2 |
|---|---|---|
| 2 | 382 | 363 |
| 4 | 327 | 353 |
| 6 | 252 | 253 |
| 8 | 284 | 292 |

Slow 13 classes at 6 forks: 468 s (7 min 48 s), 0 failures. Outcome: default changed to `availableProcessors() - 2` capped at 6 in `engine/build.gradle.kts`; CI still passes 2.
