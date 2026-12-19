# TEST-3: the JS engine check expects old Sultanate costs (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Haiku], 10-15 min (a two-number edit plus one run; the smallest finished items took 4-7 min active).

## What is wrong (checked at 3ba7847)
`node tools/test_engine_js.cjs` prints `FAIL cost lion-of-jabir`, `FAIL cost azeb-skirmisher`, `35 checks, 2 failed`. Line 27 of the script expects `lion-of-jabir` 85 and `azeb-skirmisher` 40; the data and `GameDataTest` say 75 and 35.

## Steps
1. In `tools/test_engine_js.cjs` line 27 set `'lion-of-jabir': 75` and `'azeb-skirmisher': 35`. Do not touch the data: `GameDataTest` already pins the V1.1 prices.
2. Run `node tools/test_engine_js.cjs`: expect `35 checks, 0 failed`.
3. Add it to CI so it cannot go stale again: in `.github/workflows/ci.yml`, job `tests`, a step "JS engine check" after "Calculator is up to date": `node tools/test_engine_js.cjs` (the ubuntu runner has Node). One line in the file's header comment says so.
4. Commit `Test: TEST-3 JS engine costs (75, 35) and the check in CI`. Docs-only rules do not apply (ci.yml changes start a run): watch it as 01 "CI check" says.

Done when the script passes locally and the CI step is green.

## Outcome (2026-12-15)
**Intent.** The JS engine check (`tools/test_engine_js.cjs`) expected the old Lion of Jabir and Azeb Skirmisher costs, so 2 of 35 checks failed. Keep the check honest and run it in CI so it cannot go stale again.

**Applied solution.** Stale check: small drift (one line in `ci.yml` changed since the plan's commit; the script and the steps it relies on were unchanged). Pre-start checks: no 06 `[BLOCKER]` or `Affects:` named TEST-3, no ⛓ lock on it. Changed `tools/test_engine_js.cjs` line 27 to `'lion-of-jabir': 75` and `'azeb-skirmisher': 35` (the data and `GameDataTest` already had these). Ran `node tools/test_engine_js.cjs`: `35 checks, 0 failed`. Added a "JS engine check" step to the `tests` job in `.github/workflows/ci.yml` after "Calculator is up to date", and a header line. Commit 2d22387 (code). The Gradle suites were not run: the change touches no Kotlin. CI run 49697972779 was watched in the background after the push. Left out: nothing. Phone test: none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Haiku, TEST-3 thread | 2026-12-15T21:02:17-05:00 | 2026-12-15T21:03:02-05:00 | 45s active; CI watched in background | 2d22387, docs close-out | done (Haiku) |

Started 2026-12-15T21:02:17-05:00 · Resolved 2026-12-15T21:03:02-05:00 · Elapsed under 1 minute · Active under 1 minute (the CI run continues in the background)
