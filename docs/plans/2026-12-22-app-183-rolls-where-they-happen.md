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
