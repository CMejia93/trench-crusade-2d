# SIM-58: a Movement halved by standing up keeps its half inch (plan)

Written against e4bf9ec6a (main, 2026-12-24, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], 1.5-2 h. A rules fix with the reading settled below. **Before SIM-46, SIM-44 and SIM-48:** it changes the games they measure, so they take their "before" numbers after it.

**Collisions checked (e4bf9ec6a):** PR 222 (APP-211, APP-223) changes `InteractiveSession.kt` and `GameTurns.kt` in other functions; APP-231 is drawing only; TEST-18 P2 adds tests of `Ai.kt`, which this plan does not touch. APP-209 waits for PR 222.

## The books
- **Halved:** a model that stands up has its Movement Characteristic halved for the rest of the Activation, the Charge Bonus included (Rulebook p.11, p.23).
- **Fractions** (p.15): a distance keeps its fraction; the example is a Movement of 9" halved to 4.5".
- **Charge** (p.18): Movement plus bonus is at most a Characteristic of 12", and that is what is halved. The order stays as it is today: 12" first, then the half.
- **Jump** (p.20): a gap no wider than half the Movement Characteristic. After standing up that is the halved one.
- **Othismos** (Sultanate, Brazen Bull): "up to its Movement Characteristic", so halved too.
- Not halved: Relentless (Court p.15) and Dignified Conduct, as today.

## What is wrong (read in the code)
| Place | Today | Right |
|---|---|---|
| `GameState.moveAllowance` | whole inches: 5" gives 2" | 2.5" |
| `chargeInches` (`GameMovement.kt` ~101) | 6 + 1 = 7" gives 3" | 3.5": this one concerns **every** model that stands up and charges |
| `chargeSplit` (~104), the route picture | the full Movement | the halved one |
| `jumpsFrom` (~380) | half of the full Movement | half of the halved one |
| `othismosEnd`, `othismos` (`GameSultanate.kt` ~122, ~139) | the full Movement | the halved one |

## Steps
1. **Failing tests first** (below).
2. **One source in hundredths.** `moveAllowanceH(m, standing)` in `GameState`: `hundredths(moveStat(m))`, through `Geometry.halve` for a model that stood up without `relentless`. It replaces `moveAllowance`: every caller already turns it into hundredths or can. In `dashBudgetH` Slow is `minOf(300, ...)`, in `dashLimit` `> 300`; `legalActions` and `InteractiveSession.preview` use `moveCellsH` and `retreatCellsH`; `dashCells` takes hundredths; `repositionSteps` counts whole steps up to the allowance and compares the distance with it in inches.
3. **Charge.** `chargeInches` becomes `chargeReachH` (hundredths), read by `chargeChance`, `explainCharge` and `doCharge`. `chargeSplit` gets the model's own standing state, as `chargeChance` works it out: `min(12", chargeMove)`, halved when it stood up.
4. **Jump and Othismos** use `moveAllowanceH` with `m.id == active?.id && act.standingUp`. A model moved by another one is not the active one, so nothing changes for it.
5. **What the player reads.** `PickAction.moveBudget` and `dashBudget` are whole inches and would say 2" for 2.5". The buttons (`HudActionBar.kt` ~87, `ModePills` in `Sidebar.kt` ~995) show the budgets of `p.reach`, which are in hundredths, with one decimal when they are not whole, in the player's own number format (as `GameState.inch` does). The camera keeps the whole numbers. No field of the protocol changes.
6. **Leave `reachProb` in `Ai.kt` as it is:** it compares whole cells, so the half inch changes nothing there, and SIM-52 measured that it must stay a rough estimate.

## Tests and docs
- New `StandUpMovementTest`: a 5" model (find one in `models.json`; there are three) that stood up has a budget of 250; it reaches a point 2.5" away and none beyond; its Dash and Retreat have 250 too; a 6" model still has 300; Relentless and Dignified Conduct are not halved; a Slow model that stood up keeps 250 with 5" and 300 with 8".
- `ChargeMovementTest`: a 6" model that stood up, with a route that needs 3.5": a bonus of 1 reaches it, and the odds are 6 of 6 (today 5 of 6). 12" is applied before the half. The route picture's split is at 3". The odds shown equal those played for bonuses 1 to 6.
- A gap of 2": a 6" model jumps it; after standing up it does not. A Bull that stood up pushes half as far, and the AI's `othismosEnd` ends in the same cell.
- `AiChargeOddsTest` and `SimTest` ("moves at half speed") stay green.
- `HudLayoutTest`: "🎲 2.5\"" fits its button.
- `python tools/quicktest.py --run`, the slow classes of `docs/testing.md` for movement and the AI, `:engine:wasmJsNodeTest`, app compile, `:app:testAndroidHostTest`. A seeded test whose game changed gets another seed or a new expected value only when the change is explained by this rule; name each in the Outcome.
- No measured limit: this is what the book says, not an AI change. SIM-46 plays its own "before" games on top of it.

**Phone test:** none.

Commit: `SIM: SIM-58 a halved Movement keeps its half inch`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-24T06:05:05-05:00 | 2026-12-24T06:31:44-05:00 | 27m | ca08dfd9 | done (Opus, tagged Sonnet); stale check: small drift |

Started 2026-12-24T06:05:05-05:00 · Resolved 2026-12-24T06:31:44-05:00 · Elapsed 27m · Active 27m.

## Outcome (2026-12-24)
**Intent.** A model that stands up has its Movement halved, and the Rulebook (p.15) keeps the fraction. The game dropped the half inch in Moves and Charges and did not halve jumps, Othismos or the Charge's route picture at all.

**Applied solution** (ca08dfd9).
- `GameState.moveAllowanceH` (hundredths) replaces `moveAllowance`; `standUpHalf` is the one place that halves, and leaves Relentless alone. Move, Dash, Retreat, Reposition! and the ranges on the map read it. Slow caps a Dash at 3" after the half.
- `chargeReachH` replaces `chargeInches`: 12" first, then the half. `chargeSplit` halves the Movement of a model that stood up.
- `jumpsFrom`, `othismosEnd` and `othismos` use the halved Movement.
- The Dash button and the Move and Dash pills show the budget with one decimal when it is not whole (`budgetInches`): 2.5", or 2,5" in Spanish. A split Move's rest shows its decimal too (1.6", before 1").

**Different from the plan.** `standsUp(m)` answers the question for a model that is not active as well: a Down model looked at before it is chosen shows the jumps it will have. The same change gives the Witchburner (Dignified Conduct) its whole Movement in that preview, as in play.

**Tests.** New `StandUpMovementTest` (9); 4 more in `ChargeMovementTest`; `HudLayoutTest` "halfAnInchFitsTheDashButton". With the old rounding put back, 5 of the engine ones fail. The whole quick suite (2,379 tests), the 15 slow classes for movement and the AI (27 tests) and `:engine:wasmJsNodeTest` pass. No seeded test or golden value had to change.

**For SIM-46, SIM-44 and SIM-48:** the "before" numbers in SIM-51's plan are older than this rule; play new ones.

**Left out:** nothing. **Phone test:** none.
