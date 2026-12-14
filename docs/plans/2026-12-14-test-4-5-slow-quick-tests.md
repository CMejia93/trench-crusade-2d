# TEST-4 + TEST-5: move the whole-game parts of four quick classes to the slow suite, and stop HumanMoveStressTest failing under load

Written against commit 2af9128 (Team account, read in a clone of the PC bundle). No code changed.

**Size:** 1.5-2 hours, on the PC (the timings need the real machine), plus one CI run. **Model:** `[Sonnet]` (tests only, clear steps). **Lane:** `[CODE]`.

## Why
- **TEST-4 (finding):** four quick classes take 530 of the quick suite's 1249 summed seconds on the PC (BUILD-12 step 0): BareTest 174 s, SkirmisherTest 150 s, HumanMoveStressTest 105 s, MapPickerTest 101 s. Most of that is whole simulated games, which CLAUDE.md says belong under `@Tag("slow")` ("more than a handful of whole games"). Every engine push pays for them in CI (Quick tests 12m 34s in run 49390123336, 2 at a time on 2 cores).
- **TEST-5 (finding):** `HumanMoveStressTest > every offered cell has a route and every move is accepted` failed twice on 2026-12-14 with "stalled IX/1/0 at PickAction after 39 prompts": once on the PC in a busy worktree, once in CI (3814d26, `-PtestForks=2`). It passed both times when re-run alone. The test plays 24 games one after another and gives each a fixed 20 s (`done.await(20, SECONDS)`, `HumanMoveStressTest.kt:44`). A game that is slow but still moving fails the same way as a game that is stuck. DOCS-3's CI took 36 minutes because of the re-run.

## Decision (Team account): what the quick suite and CI keep
The quick suite keeps **one small sample of every whole-game check**, so CI on every push still catches a crash or a stuck game in each area. The full sets move to `@Tag("slow")`, which runs in `:engine:testAll`, in the manual "Slow tests" workflow, and in the pre-commit slow-class list in CLAUDE.md (step 6). `BuilderOptionsTest` stays quick and untouched (an invariant). An item that changes sim, movement, maps or bare-unit code runs the matching slow tests before it delivers, as it already does for the classes in that list.

## Steps
0. **Measure per test method (10 min).** Run the quick suite once on the PC and list the five slowest **methods** in each of the four classes from `engine/build/test-results/test/*.xml` (`testcase` `time` attributes; a few lines of Python, or `testsum.py` if it can show methods). The finding only has class totals. Put the numbers in the Execution log, and change steps 3 and 4 if the time is somewhere else than this plan expects.
1. **HumanMoveStressTest: wait on progress, not total time (TEST-5).** Keep a timestamp updated in the listener on every prompt. Replace `done.await(20, SECONDS)` with a loop that waits 1 s at a time and fails only when **no new prompt has arrived for 15 s**, or when a game passes **120 s** in total (a real hang still fails). Keep the "stalled <scenario>/<side>/<set> at <prompt> after N prompts" message, and add how many seconds it went without a prompt. A busy machine then slows the test down instead of failing it.
2. **HumanMoveStressTest: split it (TEST-4).** Move the body into a private function that takes the scenarios and sides. Quick test: `Scenario.SKIRMISH`, side 0, all three warband sets (3 games). New slow test (`@Tag("slow")`, own name, no `.`): the full matrix as today (4 scenarios × 2 sides × 3 sets = 24 games). The quick test keeps `moves.get() > 20` only if 3 games reach it; otherwise lower it for the quick test and say so in a comment.
3. **BareTest.bareGamesRun: one game per faction quick.** Quick: game 0 for each of the 8 factions. Slow (`@Tag("slow")`): games 1 and 2 for each faction (the rest of today's `repeat(3)`). `bareUnitsKeepOnlyInnateKit` stays quick.
4. **SkirmisherTest and MapPickerTest: move the heavy method, keep the exact checks quick.**
   - SkirmisherTest: expected heavy method `the charge odds shown to players and AI match what happens` (1000 seeded charges). Split it: the exact checks (`chargeChance` 1.0, `chargeOdds` 5/6, "working out the odds moves nobody") stay in a quick test; the 1000-seed sampling loop becomes a slow test. If step 0 shows the time is elsewhere, tag that method instead, or leave the class alone and say so.
   - MapPickerTest (in `MapsTest.kt`): expected heavy method `aGameCanBePlayedOnEveryFittingMap` (every map × every fitting scenario). Quick: each map once, with its first fitting scenario. Slow: every map × scenario pair, as today.
5. **Check.** Run the four classes alone with `:engine:testAll --tests ...` (quick and slow parts both pass), then the full quick suite. Record the quick-suite wall time and summed seconds before (step 0) and after. Then push and record CI's "Quick engine suite" time against 12m 34s. Expected: roughly 3-4 minutes off CI. If it saves under a minute, say so in the Outcome; the TEST-5 fix alone still justifies the item.
6. **Docs (working-thread docs, in this item's delivery).** CLAUDE.md "Before a commit": add the new slow tests to the slow-class list, or, if the four classes now mix quick and slow methods, list them by class (`--tests '*HumanMoveStressTest' --tests '*BareTest' --tests '*SkirmisherTest' --tests '*MapPickerTest'` under `:engine:testAll` runs both parts). Nothing to remove from 06: the planning commit already moved TEST-4 and TEST-5 to 03. Close the item as 01 says.

## Not in this item
- A scheduled (weekly) run of the "Slow tests" workflow. It would catch a slow-test break that no thread ran locally, but it costs Actions minutes on a private repo. Christian's call; not planned.
- Changing `-PtestForks=2` in `ci.yml`. Step 1 removes the only failure it has caused so far.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T16:56:24-05:00 | 2026-12-14T17:30:00-05:00 | 34m | 4d9e1b9 (code), docs commit | done |

Started 2026-12-14T16:56:24-05:00 · Resolved 2026-12-14T17:30:00-05:00 · Elapsed 34m · Active 34m

## Outcome (2026-12-14)
**Intent.** Stop `HumanMoveStressTest` failing under load (TEST-5) and take the whole-game parts of four quick classes out of the quick suite, keeping a small sample of each in CI (TEST-4).

**Applied solution** (4d9e1b9, tests only, plus the CLAUDE.md and `docs/agent-reference.md` slow-class lists).
- Step 0, per-method timings (quiet PC, quick suite once): `HumanMoveStressTest` 78 s (one method), `BareTest.bareGamesRun` 84 s, `SkirmisherTest` charge-odds method 103 s, `MapPickerTest.aGameCanBePlayedOnEveryFittingMap` 35 s. The time was where the plan expected, so steps 3 and 4 went ahead unchanged. Whole suite: 7m 18s wall (includes compile), 831 summed seconds.
- Step 1 (TEST-5): the listener stamps every prompt; the test waits 1 s at a time and fails only after 15 s without a prompt or 120 s for one game. The message keeps "stalled <scenario>/<side>/<set> at <prompt> after N prompts" and adds seconds without a prompt and in total.
- Step 2: quick = `Scenario.SKIRMISH`, side 0, three sets (3 games; the `moves` floor is lowered from 20 to 5 for the quick test, commented); slow = the 24-game matrix with the old floor of 20.
- Step 3: `bareGamesRun` plays game 0 of each faction; `bareGamesRunMoreSeeds` (slow) plays games 1 and 2.
- Step 4: `SkirmisherTest`: the exact checks stay quick (`the charge odds shown to players and AI are exact`), the 1000-seed loop is slow under the old name. `MapPickerTest`: quick = every map with its first fitting scenario; slow `aGameCanBePlayedOnEveryFittingMapAndScenario` = every pair as before.
- Step 5, local: the four classes pass with `:engine:testAll` (both parts); the full quick suite passes at 3m 40s wall, 622 summed seconds (the four classes went from 300 s to 53 s).
- Step 6: both slow-class lists now end with the four classes (`:engine:testAll` runs both parts of each).
- **CI (run 49405837722, 4d9e1b9, green):** Quick engine suite step 16m 04s, whole run 16m 49s. The log shows `:engine:compileKotlin FROM-CACHE` but **`:engine:test` ran** (no FROM-CACHE; expected, the test sources changed). This is **not** the 3-4 minute saving the plan expected: earlier runs the same day took 12m 01s, 14m 51s, 16m 20s and 17m 01s for the same step, so the runner noise (2 cores, `-PtestForks=2`) is larger than the saving, and CI can't show it in one run. No test failed or timed out. See TEST-6 (finding).

**Left out.** TEST-6 (finding): CI Quick suite time is still 12-17 min; the classes that now dominate the quick suite are listed there.

**Phone test.** None.
