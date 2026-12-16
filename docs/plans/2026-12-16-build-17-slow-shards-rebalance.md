# BUILD-17: re-balance the slow shards and try 4 forks in "Slow tests" (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 30-45 min active plus one manual "Slow tests" run (about 15 minutes of waiting).
**⛓ waits for TEST-11:** it changes the heaviest slow classes' times, which this balance is built on.

## The finding (BUILD-16 thread)
The repo is public, so the runners are 4 vCPU / 16 GB and free, but `.github/workflows/slow-tests.yml` (~56) still passes `-PtestForks=2`. Run 4 (49694815058) shard times: 11.5, 15.5, 18 and 10 minutes for shards 0-3. A re-balance with 4 forks could bring the run to about 10 minutes. The job logs do not say which fork ran what.

## What exists (3de5fee)
- `engine/slow-shards.txt`: `SimpleClassName shardIndex` per slow class; a class not listed goes to `abs(hashCode) % 4`; `SlowShardsTest` (quick suite) fails when a slow class is missing. Its header says how to refresh: run `testSlow`, then `testsum.py --slowest 30`, assign longest first to the lightest shard.
- `slow-tests.yml`: nightly at 02:23 local (skipped when main has not changed) and by hand (`workflow_dispatch`); a matrix of 4 shards; each uploads `test-report-slow-<sha>-shard-<n>` and writes `testsum.py --slowest 10` to the step summary.
- `engine/build.gradle.kts` `testForks` (~33-82); the local default and `ci.yml` are TEST-8's business, not this item's (TEST-8: "CI passes `-PtestForks=2` itself in both workflows"; after this item only `slow-tests.yml` passes 4).

## Steps
1. **Per-class times.** Take them from the JUnit XML in the four artifacts of the latest green run after TEST-11 (`gh run download <id>` if `gh` is set up on the PC; otherwise ask Christian to download the four artifacts from the run page). Sum `time` per test class (`testsum.py --slowest 30` reads the XML). Table in the Execution log.
2. **Re-balance** `slow-shards.txt`: longest class first onto the lightest shard, aiming for equal sums; keep each Court synergy part (`TemplateSynergy*`) on a different shard. Update the header's timing note (date, source run).
3. **4 forks.** Change only `slow-tests.yml` to `-PtestForks=4`. With 4 forks in one shard, classes run side by side, so a shard's time is about its longest class or a quarter of its sum, whichever is larger: re-check the balance with that in mind (a class longer than the others may deserve a shard to itself).
4. **Run it.** Start "Slow tests" by hand (`gh workflow run slow-tests.yml` or Christian from the Actions page). Keep 4 forks if the longest shard is shorter than run 4's 18 minutes and nothing timed out (the wall-clock checks: `HumanMoveStressTest`, the stuck checks in `FullGameStressTest`, the 25-minute hang guard); otherwise go back to 2 forks with the new balance and say so.
5. Shard times of the run in the Execution log. If it is green, tell Christian: it also counts as the second green "Slow tests" run that BUILD-15 (backlog) still waits for.

## Tests
`SlowShardsTest` (quick suite) and the run itself.

Commit: `Build: BUILD-17 slow shards re-balanced, 4 test forks in Slow tests`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
