# TEST-6: the next cut from the quick suite (whole games and long waits in four more classes)

Written against commit e2e29a9 (Team account, read in a clone of the PC bundle). No code changed.

**Size:** about 1-1.5 hours on the PC, plus one CI run. **Model:** `[Sonnet]` (tests only, same pattern as TEST-4). **Lane:** `[CODE]`.

## Why
- **TEST-6 (finding):** after TEST-4/TEST-5 the quick suite takes 3m 40s on the PC (622 summed seconds), but CI's "Quick engine suite" step still takes 12-17 minutes (16m 04s in run 49405837722). GitHub's runner has 2 cores and each is about 3 times slower than the PC's, so every second of quick suite on the PC costs about 1.5 seconds of wall time in CI at `-PtestForks=2`. The only lever that leaves `ci.yml` alone is fewer quick-suite seconds.
- **Decision (Team account, 2026-12-14):** CI matters less from today: threads no longer wait for CI before the close-out (01 "CI check", same commit as this plan). CI time now decides how soon a red run is caught, when the APK is ready, and how many Actions minutes are used. So this item takes the clear whole-game and long-wait parts out of the quick suite and stops there. `ci.yml` and `-PtestForks=2` do not change (the finding says so too).

## Candidates (PC seconds from the TEST-4 Outcome, what the code shows)
- **BloodTest 53 s:** `games with spending keep marker counts legal and sometimes use bloodbath` plays **120 whole AI games** (`BloodTest.kt:148-161`). Expected to be most of the class.
- **SkirmisherPromptTest 52 s:** 11 whole interactive games (8 seeds with the evade option on, 3 with it off), each allowed 90 s (`SkirmisherPromptTest.kt:87-104`).
- **QuickMatchTest 55 s:** two `repeat(200)` loops (`rollsNeverMirror...`, `theTableAlwaysSuitsTheScenario`) and `everyScenarioBothEdgesAndBothSidesComeUp`. These draw matches and do not play games, so the cost may be the generation itself; step 0 says.
- **SimTest 58 s:** whole games at `games keep their invariants and always finish` and the 40-seed loop at line ~178. SimTest is already in the pre-commit slow-class list, but none of its methods is tagged slow, so all of it runs in the quick suite.
- **Not touched:** BuilderOptionsTest (80 s, an invariant, stays quick as decided in TEST-4); BareTest (30 s, cut by TEST-4 already).

## Steps
0. **Measure per method (10 min).** Quick suite once on a quiet PC; the five slowest methods of each candidate class from `engine/build/test-results/test/*.xml`. Record them in the Execution log. A class whose time is not in a whole-game or repeat loop is left alone (say so).
1. **BloodTest:** quick = the first 20 of the 120 games, checking marker counts stay legal. Slow (`@Tag("slow")`, new name without `.`) = all 120 with the "AI used a Bloodbath Roll at least once" check. If 20 games never give a Bloodbath, that check stays only in the slow test; say so in a comment.
2. **SkirmisherPromptTest:** quick = seeds 1-2 with the option on and seed 1 with it off. Slow = all of today's seeds. Keep the "no Skirmisher was charged" floor only where enough seeds run for it; if the quick seeds never get a charge, pick quick seeds that do (step 0's run shows which) rather than dropping the check.
3. **QuickMatchTest:** if step 0 shows the two `repeat(200)` loops take most of the time: quick = 40 draws each, slow = 200 each, same assertions. If the time is elsewhere, leave it.
4. **SimTest:** tag the whole-game methods slow, keeping one game of `games keep their invariants and always finish` quick (seed 1), as TEST-4 did for BareTest.
5. **Check.** The four classes pass with `:engine:testAll --tests ...` (both parts), then the full quick suite. Record quick-suite wall time and summed seconds before and after (target: under 500 summed seconds from 622). Push, record CI's "Quick engine suite" step. Because one CI run is noisy (TEST-4 Outcome), compare against the median of the last five runs, and say in the Outcome if the saving is lost in the noise.
6. **Docs.** CLAUDE.md and `docs/agent-reference.md` slow-class lists: add BloodTest, SkirmisherPromptTest and QuickMatchTest if they gained slow parts (SimTest is already listed). Close the item as 01 says.

## Not in this item (Christian's choice if CI is still too slow)
- **Split the quick suite across two CI jobs:** about half the wall time, coverage unchanged; costs about 1-2 more Actions minutes per run for the second job's setup.
- **A self-hosted runner on the PC:** about 4 minutes and no Actions minutes, but only while the PC is on, and its Gradle run competes with the thread's own work on the same machine.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
