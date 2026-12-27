# MOVE-24: a jump onto Dangerous ground takes its roll (plan)

Written against 2778d1ad (main, 2026-12-27, the planner). No code changed. The cause was found by reading the code, not by running it: step 1's tests must fail first. Christian, 2026-12-27: "plan MOVE-24".

**Lane, model, size:** [CODE] [Sonnet], 25-40 min Active, one part, one commit. The reading is settled below; no design choice is left.
**Collisions checked (2778d1ad):** SCENARIOS-25 part 1 (PR 279): `GameMovement.kt` (`deckBars`, `overhead`), other functions, ordered: whoever merges second rebases. RULES-38 (finding, `[QUICK]`): `dangerousTo`, another function, runs in the same batch. SCENARIOS-29 (PR 291), SCENARIOS-35 (PR 287), PR 264 and the other plans and findings: none. Uncommitted work in other worktrees was not seen.

## The rules (Rulebook V1.1)
- p.25, DANGEROUS TERRAIN: "if you move a model into terrain with this Keyword during a move, you must take a Risky Success Roll for the model". One roll per move; on a Failure, an Injury Roll and the Activation ends.
- p.20: a Jump is part of the move. Jumping Down 3" or more takes its Injury Roll "before carrying on with its movement".

**Readings.** The jump's own roll comes first, at the near side; the Dangerous ground's roll comes on landing, after the Fall if it Jumped Down 3" or more, and only if the model is still standing. Stepping across a narrow gap, or climbing across one, is a move too: the same roll. A failed jump stays as it is: the model Falls into the gap and its Activation has ended, so Dangerous ground at the bottom is rolled when it next Activates (p.25, `GameTurns.kt` ~306).

## Cause (`engine/src/main/kotlin/tc/engine/sim/`)
- `walkSteps` (`GameMovement.kt` ~1501): after a step of two or more cells the wire roll is behind `if (climbOver && ...)`, so a jump and a step across a narrow gap skip it. `routeTests` lists it.
- `jumpsFrom` (~470): the risk counts the jump and the Fall, not the Dangerous landing; `climbOversFrom` (~423) and `stepRisk` do. So `walkOrJump` can choose a jump onto wire as if it had fewer risks than walking.
- `failChance` (`Ai.kt` ~963) counts one roll for a hazard that is both a jump or climb and a Dangerous landing. `hazardCost` (~350) already counts both.

## Steps
1. **Failing tests** (`JumpTest`; its `board` gets a `terrain` parameter, all Open by default). Rulebook p.25 cited in each:
   - a 2" gap with Dangerous ground on the far side, dice 6 6 6 6: lands there, one RISKY JUMP, then one RISKY WIRE, the same two and order as `routeTests`;
   - the same, the jump passed and the wire failed: an Injury Roll, it stays on the landing cell, the Activation ends with `RISKY WIRE`;
   - the jump failed: in the gap, no RISKY WIRE;
   - the 1" gap of `narrow(0)` with a Dangerous far side: one RISKY WIRE and no other roll; `narrow(3)`: RISKY CLIMB, then RISKY WIRE;
   - a model that levitates: no RISKY JUMP, one RISKY WIRE;
   - it starts on Dangerous ground, or crosses some before the gap: no second roll in the same move;
   - a far side 3" lower and Dangerous: the Fall first, then the roll; none if the Fall takes it Down;
   - `jumpsFrom` called directly, landing Dangerous: risk 2 for a wide gap, 1 for a narrow level one; from Dangerous ground, 1 and 0;
   - a cell of Dangerous ground reached both on foot and by a jump: the plan walks.
2. `walkSteps`: drop `climbOver &&` from the condition. The order that follows (roll, then mines) stays.
3. `jumpsFrom`: add 1 to the risk when `dangerousTo(c, m) && !dangerousTo(from, m)`. Its KDoc and `Jump`'s ("the Risky roll, a fall on landing") say so.
4. `failChance`: sum the rolls instead of counting hazards: 1 for a jump or climb, as now, plus 1 for the Dangerous landing. One test, or an existing AI test extended, for a move with both.
5. No app code and no in-app text changes.

Commit: `MOVE: MOVE-24 a jump onto Dangerous ground takes its roll (Rulebook p.25)`.

## Checks
`python tools/quicktest.py --run` once (if Windows refuses the command's length, BUILD-38 (finding): run the whole `:engine:test`), then the slow `HumanMoveStressTest` and `FullGameStressTest`. Values fixed by a seed may move, since jumps onto wire now use dice: new seeds go in the same commit, each with its reason. `MovementCostOracleTest` checks costs, which do not change: if it fails, stop and look.

**Left out.** The route notes (`hazardNotes`) name one hazard per step, so a jump onto wire reads as the jump only; the odds beside them list both rolls. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-27T01:02:17-05:00 | 2026-12-27T01:30:00-05:00 | 28m | 23270cc1 | done |

Started 2026-12-27T01:02:17-05:00 · Resolved 2026-12-27T01:30:00-05:00 · Elapsed 28m · Active 28m

## Outcome (2026-12-27)

**Intent.** A model that jumps or steps across a gap onto Dangerous ground takes its Risky roll, and routes and the AI count it.

**Applied solution.** `walkSteps` rolls after any step of two or more cells, `jumpsFrom` counts the Dangerous landing in its risk, and the AI's `failChance` adds both rolls (commit 23270cc1, tests in `JumpTest`). One difference from step 4: `failChance` also stops counting a roll for a step across a narrow gap that takes none, since adding the landing to it would have counted two rolls where there is one (`failChance` is now `internal` for its test). Checks: the quicktest selection (1,133 tests), then `HumanMoveStressTest` and `FullGameStressTest`, all passed with no seed changed.

**Left out.** MOVE-25 (finding), the route notes. **Phone test:** none.
