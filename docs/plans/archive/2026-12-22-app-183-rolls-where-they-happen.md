# APP-183: a move's Success Rolls happen where the model reaches them (plan)

Written against 3503bb7 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [CODE] [Opus]. 1-1.5 h Active.
**Decided (Christian, decision card, 2026-12-22):** a roll happens at the point in the move that needs it; Dash still rolls first; attacks and spells roll after the player confirms, as today. No gate.

## Christian's ask (2026-12-22)
"Success rolls are always calculated before an action has taken place, make them only resolve when taking the action/effect."

## The rules
- Dash: the Risky roll comes first, before moving (Rulebook p.9, p.17). Unchanged.
- Climb: "when it reaches the sheer surface" (p.19). Jump: "Move the model up to the gap and then take a Risky Success Roll" (p.20). DANGEROUS TERRAIN: when the model moves into it (p.25).

## Today (3503bb7)
`GameMovement.walkSteps` rolls at the right step, but `walk` sends one `Motion.Travel` at the end, and `InteractiveSession.onMotion` puts every roll made since the last animation before it (APP-93). So the dice of a climb 5" away play while the model stands at its start.

## Steps
1. Failing tests first (`DiceTimelineTest`): a Move of 3" then a Climb sends two motions, the first ending at the wall with no dice, the second starting there with the climb's dice; a failed Climb ends at the wall, its dice after the walk; the same for a jump and for wire (the dice after the step into it); a Dash with a climb: Dash dice, walk, climb dice, climb.
2. `walkSteps` and `walkPath`: before a climb, jump or DANGEROUS TERRAIN roll, send the trail walked so far as its own `Travel` (nothing when it is empty) and start a new trail there. `Travel` gets `part: Boolean` (more of the same move follows). The trimming in `walkTrail` (a stopped model steps back to where its base fits) may reach into a part already shown: then it is sent as a short motion back.
3. `onMotion`: parts of one move are one entry in the history and the log, with all its rolls; no pause between parts; a part followed by a roll keeps its full wait, so the dice never start while the model still glides (the 250 ms shortcut of APP-39 L2 applies only to the last part).
4. The same for charges, retreats, forced moves (`forcedClimb`, ~1397) and the AI's moves, which share `walk`.
5. Attacks, spells and other ACTIONs already roll only after the player confirms, dice before the blow (Christian, 2026-12-17): unchanged.

## Tests
Above, plus `FxPoseTest`, `SessionTest`, `UndoTest`, `ProtocolRoundTripTest` (`part`). Engine seeds do not move: the order of rolls is the same. `quicktest.py --run` and the slow session classes (`docs/testing.md`). 07: smoke step 5 gains "a climb's dice roll when the model reaches the wall".

Commit: `APP: APP-183 climb, jump and wire rolls where the model reaches them (Rulebook p.19, p.20, p.25)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T10:33:00-05:00 | 2026-12-22T11:24:00-05:00 | 51m | PR 179 | done; stale check: no drift |

Started 2026-12-22T10:33:00-05:00 · Resolved 2026-12-22T11:24:00-05:00 · Elapsed 51m · Active 51m

## Outcome (2026-12-22)
**Intent.** The dice of a climb, a jump or Dangerous terrain roll when the model reaches them, not before it sets off.

**Applied solution.** `Walk` (GameMovement.kt) sends the way walked so far as its own `Motion.Travel` (`part = true`) just before a Risky Climb, Jump or Wire roll; `walk` and `walkPath` (so Moves, Dashes, Retreats and the AI's moves) use it, and `forcedPath` does the same. After a part one more motion always comes, even with no way left, so the screen and the log know the move is over; a stopped model that must step back does so in a motion marked `back`. `onMotion` writes one history entry for all the parts, with all their inches and rolls. A roll with nothing left to walk (a failed climb, a failed wire roll) lands on its own, as a failed Dash's does; an Injury Roll after it rolls over the model standing still. `GameScreen` waits out a part in full.
**Tests.** `DiceTimelineTest` (climb, failed climb, jump, wire, Dash with a climb, a step back, no roll), `GhostScreenTest` (a path through a ghost up a wall), `ForcedMovesTest`, `BlowBackTest`. CI on PR 179: the quick suite, the app tests and the APK build pass; on the PC `FullGameStressTest`, `HumanMoveStressTest` and `SkirmisherPromptTest` pass.

**Differences from the plan.**
- `Travel` also gets `back`, so the inches of a step back are taken off the entry's.
- `PROTOCOL` is 5: a motion changed shape. A match saved by an older build does not resume.
- Charges are unchanged: `walkCharge` takes no climb, jump or wire roll, and a Diving Charge already rolls after the move.

**Left out.** APP-192 (finding): the Defuse Mine roll in the middle of a move still plays before the walk.
**Phone test.** Smoke step 5 gains a line.
