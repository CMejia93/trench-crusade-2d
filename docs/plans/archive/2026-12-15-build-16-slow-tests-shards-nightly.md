# BUILD-16: Slow tests in parallel shards, nightly and on demand (plan)

Written against commit c4ca80a (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 60-90 min of active work. Most of that is the 31-minute local `testSlow` run for the timings and watching two sharded runs in the background. CI work with clear steps, so Sonnet ("Model" rule in 03).

**Decided (Christian, 2026-12-15): options B + C.** Split the slow job into parallel shards, and run it nightly and by hand instead of on every code push. Raising the timeout alone was turned down.

## Why
The first "Slow tests" run (49583078229, df333d3) was cancelled at the 90-minute timeout with `-PtestForks=2`. Locally `:engine:testSlow` takes 31 minutes with 4 forks, and the 2-core runner is about 3 times slower. 21 test classes carry `@Tag("slow")` (not only the 13 pre-delivery classes): BuilderOptionsTest, TemplateSynergyTest, CourtSinTest, MovementCostOracleTest, MapsTest, SkirmisherTest, ScenarioTest, AntiochTest, SkirmisherPromptTest, HumanMoveStressTest, QuickMatchTest, BareTest, PlacementScanTest, OffTurnActionTest, TerrainTest, MarkerRemovalTest, SimTest, BloodTest, CourtTest, SessionTimingTest, FullGameStressTest.

## What is there now (c4ca80a)
- `engine/build.gradle.kts` ~60-72: `testSlow` (`includeTags("slow")`, `maxParallelForks = testForks`).
- `.github/workflows/slow-tests.yml`: `push` to main (code only) and `workflow_dispatch`; concurrency `slow-${{ github.ref }}` with cancel-in-progress; one job, `timeout-minutes: 90`, `./gradlew :engine:testSlow --continue -PtestForks=2`, a `testsum.py --slowest 10` step summary, the report uploaded on failure.
- `ci.yml` header line 5 says the slow tests run on every code push.

## Steps
1. **Timings.** On the PC, run `gradlew :engine:testSlow --continue > build.log 2>&1`, then `python tools/testsum.py --slowest 25`. You need the time of every slow **class** (sum its tests). Write the table in the Execution log. If one class takes more than about 35% of the total, split it so that no shard is held up by it. For example, `TerrainTest`'s scenario-board games become one `@Test` per scenario (I, IX, XII), with the same seeds and the same `raids > 0` check on the Scenario IX one. Splitting must not change which games are played.
2. **The shard list.** Add `engine/slow-shards.txt`: one line per slow class, `SimpleClassName shardIndex` (0-based), with 4 shards. Assign them greedily, longest class first onto the shard with the least time so far, and write each shard's expected local minutes as a comment at the top. A class not in the file goes to `abs(simpleName.hashCode()) % n`, so a new slow test is never dropped. It just runs unbalanced until the file is refreshed (say so in the file's header comment).
3. **`-PslowShard=i/n` in `testSlow`.** When the property is set, exclude every test class file whose top-level class (the part of the file name before the first `$`) is not in shard `i`. Read the list from `slow-shards.txt` and fall back to the hash for classes not listed. Use `exclude { el -> ... }` on the task, matching `.class` files. Without the property, `testSlow` runs everything as before (local use is unchanged). Add a sanity test in the quick suite, `SlowShardsTest`: every line of `slow-shards.txt` names a class that exists and has `@Tag("slow")` somewhere in its file, the shard indices are in `0 until n`, and no class is listed twice. Use plain file reading, no reflection on tags.
4. **The workflow** (`slow-tests.yml`):
   - Triggers: drop `push`. Keep `workflow_dispatch`. Add `schedule: - cron: '23 7 * * *'` (07:23 UTC, 02:23 on Christian's clock, off the hour).
   - Skip a nightly run when nothing changed. A first small job, `changed`, always runs and sets an output `run`. On `workflow_dispatch` it is `true`. On `schedule` it uses `gh api` to read the head SHA of the last successful "Slow tests" run on main, and it is `false` when that equals `github.sha`. The shard job has `needs: changed` and `if: needs.changed.outputs.run == 'true'`. Keep `changed` always running: a job skipped by its own `if` would also skip the shards that need it. Give the job `permissions: actions: read`.
   - Matrix: `strategy: { fail-fast: false, matrix: { shard: [0, 1, 2, 3] } }`. Each shard runs `./gradlew :engine:testSlow --continue -PtestForks=2 -PslowShard=${{ matrix.shard }}/4` with `timeout-minutes: 45`.
   - Each shard's step summary is headed `### Slow engine tests, shard N`. The report artifact is named `test-report-slow-${{ github.sha }}-shard-${{ matrix.shard }}`.
   - Keep the concurrency group, so a manual run cancels an older one still going.
   - Header comment: what runs, when (nightly 02:23 local, skipped when main has not changed, and by hand), how to run one by hand (GitHub > Actions > "Slow tests" > Run workflow, or `gh workflow run "Slow tests"`), and how to refresh the shard list (step 1-2).
5. **Comments that say "every code push":** `ci.yml` line 5, the `testSlow` comment in `engine/build.gradle.kts`, and `docs/testing.md` wherever it describes the Slow tests run.
6. **Check it.** Commit and push. Then start a run by hand, `gh workflow run "Slow tests" --ref main`, and watch it in the background: `gh run list -w "Slow tests" -L 1`, then `gh run watch <id> --exit-status`. Write each shard's time in the Execution log. If a shard goes over 35 minutes, move classes between shards (or split one, as in step 1) and run again. If the repository is private, note the run's billed minutes (4 shards bill about 4 times the wall time).
7. **Done** when one manual run has every shard finished within its timeout. Failures in SIM-26 or MOVE-8 tests count as finished if those items are not done yet; any other failure becomes a 06 finding. Two green runs in a row stay BUILD-15's "Left" and are not part of this item.

## Tests
`SlowShardsTest` (quick suite). The workflow itself is checked by the manual run in step 6. Run locally once with `-PslowShard=0/4` and once with `-PslowShard=3/4`, and check with `testsum.py` that only that shard's classes ran.

Commit: `Build: BUILD-16 Slow tests in 4 shards, nightly and on demand`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| BUILD-16 thread (Sonnet) | 2026-12-15 15:59 | 2026-12-16 02:05 | about 10 h with waits | 71070e0, 19853ad, 4e39ddf, a1a56f0, ef6f283 | done. Stale check: no drift. Local class timings: TemplateSynergyTest 864s, BuilderOptionsTest 422s, OffTurnActionTest 241s, ScenarioTest 223s, FullGameStressTest 197s, TerrainTest 172s, HumanMoveStressTest 154s, SimTest 128s, MovementCostOracleTest 112s, the rest under 70s (3281s total, 29 min). The Court synergy test was split into 4 classes (more than the plan: it was over 35% of the total). Run 1 shards 37/36/15/25 min, run 2 24/over 45/12/25, run 3 22/21/over 45/25, run 4 11.5/15.5/18/10 (green, 49694815058, public repo, 4 vCPU runners). Fixes in the middle: 4e39ddf (split), ef6f283 (part D to shard 1), a1a56f0 (25-minute test timeout, STARTED events). Run 4 on the free public runners: no billed minutes. The private repo hit its spending limit between runs 3 and 4. |

## Outcome (2026-12-16, BUILD-16; written 2026-12-19 by the plans audit from the log above and the 08 entry)
- **Intent:** the "Slow tests" run fits its time limit and stops holding up every code push.
- **Applied solution** (71070e0, 19853ad, 4e39ddf, a1a56f0, ef6f283; closed in 721c470): `testSlow` takes `-PslowShard=i/n` and reads `engine/slow-shards.txt` (`SlowShardsTest` in the quick suite fails when a slow class is missing from it); the workflow runs 4 shards, nightly at 02:23 local (skipped when main has not changed) and by hand, no longer on every push; 45 minutes per shard; a hung slow test fails by name after 25 minutes, and `testSlow` logs STARTED events. The Court synergy test was split into 4 classes (`TemplateSynergyBase`), more than the plan asked. Run 4 was green on the free public runners (49694815058).
- **Left out:** two green runs in a row stayed BUILD-15's (done 2026-12-16, 08).
- **Phone test:** none.
