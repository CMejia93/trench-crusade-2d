# BUILD-44: fewer tokens and less waiting per code thread (plan)

Written against 95830653 (main, 2026-12-27, a planning conversation). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], 1 to 1.5 h Active (compare BUILD-12, 34 min, and the build part of BUILD-30, 11 min).
**Order:** no waits. In one sitting with BUILD-38 (finding, `[QUICK]`, same scripts), a commit each.
**Collisions checked (95830653):** the open 03 plans, the 06 findings and PRs 146, 147 and 318 (APP-255). BUILD-38: `quicktest.py` / `runtests.py`, one sitting. The rest: none.
**Gate:** none. Christian approved the rules on 2026-12-27, rule 5 in a safer form; they are in 05, "Fewer calls, less waiting" and "Tests".

## What was measured
The 73 Claude Code sessions kept on the PC that started from Dec 22 to 27 (4,553 model calls). Usage is weighted against a fresh input token: cache read 0.1, one-hour cache write 2, output 5; these weights are assumed to follow the published price ratios, and how the plan's limits count them is not known. Work done in the cloud (most of Dec 27) leaves no record here and is not counted.

| Where the usage goes | Share |
|---|---|
| Sending the conversation again on every call (cache reads) | 51% |
| Adding new text to it (cache writes) | 36% |
| Writing (output) | 13% |

- A thread starts at about 80,000 tokens before it does anything (system text, tools, `CLAUDE.md`). Carrying that through every call is 19% of all usage. Almost all of it is the app's, not the repo's.
- Six sessions of 73, those that filled their context and were compacted 4 to 9 times, used 37%.
- Calls that did one thing: a single read or search 8%, a single edit script 6%, a single build or test 4%, a turn's closing words 5%, a message or checklist by itself 2.5% (cache reads only, so the real cost is higher).
- Pictures: 641 read; about 6% with the calls that read them.
- What tests, builds and CI print is small now: under 3%. The quiet runner did its job.

| Where the time goes (hours added up over threads that ran side by side) | Hours |
|---|---|
| Waiting for a background job (tests, builds, CI, simulated games) | 114 |
| Waiting for Christian or the coordinator | 47 |
| Claude thinking and writing | 28.5 |

- The test runs that printed a time took 5.2 h in 239 runs. The background test jobs lasted 30 h. The gap is queueing, builds and runs that print no time; its split was not measured.
- 62 commands were wait loops for another thread's Gradle, 5.7 h. Each thread wrote its own. The Execution logs say the same: SCENARIOS-29 "about half of it waiting for the PC's one build slot", MOVE-23 "much of it queued behind other threads' builds".
- CI on a pull request: median 8 min (14 green runs), on GitHub's machines, so it never queues behind the PC.

**Already done, not planned again:** BUILD-12, 18, 19, 29, 30 (which tests run), BUILD-25 (closed, no gain), the quiet runner, targeted reads.

**Looked at and dropped:** compacting earlier. Replayed on these sessions, a limit of 250,000 to 300,000 tokens saves 0 to 2%, and 200,000 or less costs more.

## Steps
1. **`tools/runtests.py` queues by itself.** Before Gradle it takes a lock shared by every worktree (a file in the common git folder, `git rev-parse --git-common-dir`, holding the process id, folder and start time), first come first served, and prints one line when it has to wait and for whom. A lock whose process is gone is taken over. It also waits while a Gradle client started without the script runs (`java.exe` with `gradle-wrapper` in its command line). `--no-wait` exits with a message instead. The result line gains "waited N s", so the next measure can split queue from run.
2. Dropped (2026-12-27): `runtests.py` already returns Gradle's exit code, so `&&` chains tests, push and CI with no new option.
3. **`tools/sheet.py out.png a.png b.png ...`**: two to four screenshots side by side in one picture, each labelled with its file name. It never shrinks one, refuses more than four, and says to make two pictures when the result would pass the size at which pictures are shrunk for Claude (look that limit up when building). Check first that Pillow is on the PC (`tools/sprites` may already need it).
4. **`tools/usage.py [--since DATE]`**: this plan's measure as a script (tokens by kind, single-action calls, compactions, waits), so the result can be compared. It reads the session files in the user's `.claude/projects` folder and prints numbers only: no message text, names or paths, since the repo is public.
5. Docs: the commands in `docs/agent-reference.md`; `docs/known-pitfalls.md` line 7 points to the lock.

**Tests:** `tools/test_runtests.py`: two runs with a stand-in for Gradle do not overlap; a dead lock is taken over; `sheet.py` keeps every screenshot's pixels and refuses a fifth. No engine tests.
**Phone test:** none. **Commit:** `BUILD: BUILD-44 the test runner queues, a contact sheet and a usage report`.

## Rules (as proposed; approved 2026-12-27, the text that counts is in 05)
1. **One call per step of work.** An edit script ends with the compile or test that checks it; independent reads and searches go in one call; a checklist update goes in the same call as the next step.
2. **One background job per delivery:** test, push and CI in one chain (step 2), not three.
3. **A gate ends the thread.** When an item stops at a gate, or after a second compaction, the thread writes its Execution log and "Progress" and ends; a new thread goes on from the plan. Small follow-ups that need no gate still go back to the thread that built the feature.
4. **At most two code threads that build on the PC at a time.** Others wait, or are docs or planning.
5. **Screens:** checked once at the end, and again only for what a fix changed; a shared picture only for overview checks, at most four, none shrunk (Christian's question on misreading; 05 has the full text).
6. **Engine changes:** locally `runtests.py --quick --focus`; the pull request's CI runs the full pick. Replayed in BUILD-30 it caught 40 of 41 changes in 32% of the class time; the rest shows up red in CI about 8 min later. This replaces Christian's choice of Dec 23 (the local default stays the full pick).

## Expected result (guesses, not measured)
Rules 1 and 2: 8 to 12% of usage. Rule 3: 5 to 8%. Rule 5: 2 to 3% as first proposed, a little less in the safer form. Together about 15 to 20%. Time: rule 4 and step 1 should remove most of the waiting for the build slot; how much of the 114 h that is, step 1's "waited" figure will show.

**Check:** a week after the rules are in, run `tools/usage.py` and compare the usage per merged pull request and the hours waited with this plan's. Keep what helped, drop the rest.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-27T21:29:53-05:00 | 2026-12-27T21:37:54-05:00 | 8m | 7f90aaad, 3b6c624f (BUILD-38) | done |

Started 2026-12-27T21:29:53-05:00 · Resolved 2026-12-27T21:37:54-05:00 · Elapsed 8m · Active 8m

## Outcome (2026-12-27)
**Intent:** threads should spend fewer tokens and less time waiting, above all for the PC's one build slot.

**Applied solution:** `tools/runtests.py` queues by itself (a lock and a queue folder in the common git folder; `--no-wait`; "waited N s"); `tools/sheet.py` puts two to four screenshots in one picture, none shrunk; `tools/usage.py` prints this plan's measure. Tests: `tools/test_runtests.py` (7). BUILD-38 went in the same sitting, in its own commit. No Gradle build was run, so the queue has not yet held a real one.

**Differs from the plan:** the sheet's limit is 2576 px on the long edge and 4784 patches of 28 px (the vision docs; the sizes in the session files agree), and four that do not fit a row go two by two. Pillow is only in Python 3.12 here, so the sheet runs with `py -3.12`. Two tall phone screenshots do not fit at full size, so the sheet is for smaller shots.

**First run of `tools/usage.py --since 2026-12-22`** (87 sessions, to the evening of Dec 27): cache reads 51%, cache writes 36%, output 13%; starting context 80,697 tokens, 20% of usage; 66 pull requests linked, 3.3 M weighted tokens each. These agree with the table above. Its counts of single-action calls and of waits follow simple patterns and differ from the hand counts, so the check a week from now compares the script with itself.

**Left out:** CI does not run `tools/test_runtests.py` (the plan did not ask; `ci.yml` is unchanged).

**Phone test:** none.
