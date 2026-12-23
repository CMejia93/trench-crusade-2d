# TEST-18: tests for the breaks no quick test caught (plan)

Written against 35ce7211 (main, 2026-12-23, the planner). No code changed or run.

**Lane, model, size:** [THREAD] [Sonnet]. P1 (turns and movement) 45 min; P2 (the AI) 1-1.5 h, ⛓ waits for SIM-51 (and so SIM-52): they rewrite the odds and the scoring P2 tests.
**Collisions checked (35ce7211):** SIM-52, SIM-51 (branches `claude/sim-52`, `claude/sim-51`): `Ai.kt`, `GameMovement.kt`, `ChargeMovementTest`, P2 waits and the charge odds from Down are left to them; SIM-46, SIM-44, SIM-48: `Ai.kt`, ordered (P2 adds tests only); PR 222: `GameTurns.kt` near line 560, not a line tested here, none.

Only tests are added. If one fails on today's code, the code is wrong: stop on that case and write a finding. Each test cites its page, and is proved: make the break in the table by hand, see it fail, undo it. The line numbers are main's; find the code by the words.

## P1: turns and movement (can start now)
| Break | Test to add |
|---|---|
| `gunsReady` (`GameTurns.kt:403`): Slothful at `>= 3` | `SlothTest` (Court p.39): a `yoke-fiend+pistol` with `slothful` and `act.taken = 2` has no gun ready, with `taken = 1` it has; without the ability it still has at 2. Leave `act.shot` false, or that hides the rule. |
| Amass Wealth (`:166`) at `>= 4` | `GreedTest` (Court p.20): a model within 8" of its own Saint with `amass-wealth` Activates with exactly 3 markers, made of Blood, Blessing and Sin: 1 more Blessing. With 2: none. With an enemy Saint only: none. |
| Pin (`:208`) at `< 40` | `ActivationEndTest` (Sultanate p.15), beside "Pin keeps a Down model Down": a Down `hell-knight` (40mm) next to the Lion of Jabir stays Down; a Down `praetor` (50mm) stands up. Assert both `baseMm` first. |
| `deckBars` (`GameMovement.kt:147`): `<= 2` | `DeckMoveTest` (Rulebook p.19): a deck with its top at 2" (`TerrainPieces.bridge(top = 2)` alone on the table) bars the step up at its open edge; one at 1" does not. |

The fifth, the odds of a charge from Down (`GameMovement.kt:94`), has its test on SIM-52's branch (`ChargeMovementTest`, "that stands up": the Yoke Fiend's odds are 0). Add nothing here. When SIM-52 is merged, P2 makes that break once to see it caught.

Commit: `TEST: TEST-18 P1 turns and movement`.

## P2: the AI (after SIM-51)
A new `AiValueTest`. Call the function itself where it can be called; make it `internal` if it is private. No whole games.

| Break in `Ai.kt` | Test to add |
|---|---|
| `reachProb` (76): 0 steps gives 0 | 0 steps is 1.0; more steps than 12 is 0.0. |
| `injuryValue` (243, 244): Down at 8, Out of Action at 10 | For a plain model, no extra dice: its worth times the weights in `value`, with the chances counted over the 36 rolls of 2D6 in the test (Down 21/36, Out 10/36; Rulebook's Injury table). A second case for a TOUGH model, where Out counts as Down. |
| `castBlackHeart` (286): 0.1 raised to 0.3 | At 0 DICE it is cast (the chance rises by over 0.1 and under 0.3: assert that too); at +4 DICE it is not. |
| `mineWorth` (196): one Move in place of two | An enemy between one and two Moves from the piece, heading across it: worth more than 0. Beyond two Moves: 0. |
| `chargeWrap` (371): keeps the worse places | One place in reach of a second, weak enemy and one that only adds danger: it takes the first. With only the second: null. |
| `moveScore` (494): avoids cover | Two equal cells, one in cover, nobody in sight or reach: `pickAction` ends in the cover for a cautious personality, over 20 seeds. |

If a break changes no choice a game can show (likely only for the last), say so in the Outcome and add no test for it.

Commit: `TEST: TEST-18 P2 the AI's values`. Both parts: `python tools/quicktest.py --run`. **Phone test:** none.

## Execution log (P1)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (Sonnet) | 2026-12-23 13:04 | 2026-12-23 13:10 | 6m | c1ec6424 | done |

Started 2026-12-23 13:04 · Resolved 2026-12-23 13:10 · Elapsed 6m · Active 6m. Each of the four breaks was made by hand and failed its new test; the four classes pass on the unbroken code.

## Execution log (P2)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
