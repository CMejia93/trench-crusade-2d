# SIM-38: a forced move may Climb (and Yours to Take must) (plan)

Written against b3a26bb (main, 2026-12-19; the Team planning project, secondary planner). No code changed.

**Lane, model, size:** [CODE] [Opus]. Movement rules in three functions shared by four rules, plus the AI's line choice. About 1-1.5 h. Compare SIM-33 and SIM-32 (the forced-move work these functions came from), and MOVE-13 (climb room and climb cost).

## The finding
Every forced line stops at the foot of a Climb:
- `pullToward` (~1332, Dragged Forwards and Yours to Take) breaks on `climbs(here, next)`;
- `puppetLines` (~1180, Puppet Master and Terrifying Hallucinations) drops any line with a Climb on it;
- `forcedPath` (~1229) has no Climb step at all. Its KDoc and `pullToward`'s say "a Climb on the way is not simulated".

## The rules (checked)
- **Forced Moves** (Rulebook p.17): a move forced on a model "without the model taking a Move, Charge, Retreat, or Dash ACTION".
- **Climbing Sheer Surfaces** (Rulebook p.19): the model "must have enough movement to clear the entire surface it is climbing (i.e. it cannot finish the move halfway up a wall). You must take a Risky Success Roll for the model when it reaches the sheer surface. If the Risky Success Roll is a Success, you can move the model directly up or down ... and you can carry on with its move if it has any movement remaining. If the roll is a Failure, you cannot move the model any" further.
- **Dragged Forwards** (Tormentor Chain, Rulebook p.36): up to 12" in a straight line, "you must move it so that it finishes the move as close as possible to the attacking model. This move can be used to ... Climb, Jump, or Jump Down."
- **Puppet Master** (Heretic Legions p.8): up to D6" in a straight line in any direction; it "can be used to ... Climb, Jump, or Jump Down."
- **Terrifying Hallucinations** (Parasite Grenade, Black Grail p.8): up to 3", the same wording as Puppet Master.
- **Yours to Take** (Lance of Asmoday, Court p.27): up to D6" toward the attacker; "If the model must ... Climb, Jump, or Jump Down, to get as close to the attacking model as possible, then it must do so."

## Reading (planner, 2026-12-19; approved by Christian, 2026-12-19)
1. **Climb up only.** Jump Down is already in (`falls` in `forcedPath`: a Fall). Climbing down is not added: a drop on a forced line is taken as a Jump Down, as today. Jumping over a gap is left out too. Write it as a 06 finding in the Outcome if any map has a gap a forced line crosses.
2. **The two pulls climb when the climb gets the model closer and fits.** Both Dragged Forwards and Yours to Take must end "as close as possible", so if the line reaches a Climb and the distance left covers the vertical inches with room on top, it climbs. If it doesn't fit, the line stops at the foot, as today.
3. **Puppet Master and Terrifying Hallucinations offer the climbing lines.** The player (or the AI) picks the end cell from the lines, and lines that cross a Climb are now among them.
4. **The Risky roll is taken for the moved model**, with the dice a Climb gets in a walk (Boarding Axe +1, Blessing Markers as usual). It is rolled as `forcedPath` rolls Dangerous terrain (`testDice` and `SuccessRoll`, emitted as "RISKY CLIMB"), not with `riskySuccess`. That function counts toward Risk It All for the active model, and the moved model is not activating. A failure stops the move at the foot and ends no Activation: none of these four rules moves the active model.

## Design
- **Climb cost on a line:** the vertical inches of a Climb count against the line's length, as in a walk (p.19; MOVE-13 climb cost). In `puppetLines`, a line's length is its horizontal length plus every Climb's rise, and the climb must have room on top (`fits`, MOVE-13 `ClimbBlock.ROOM`). In `pullToward`, the loop over `1..dist` spends the rise of a Climb from the inches left, and stops when the rise does not fit or there is no room.
- **`forcedPath`:** at a step where `climbs(from, c)` and the model does not levitate, roll the Risky Climb. On a failure, stop at `from` (no `forcedStep` onto `c`). On a success, go on. Keep the order of the other checks (free strikes in `forcedStep`, Dangerous terrain, Fall, mines). `forcedPath` only climbs on a step that its caller's line builder let through. The blow-backs (`awayCells`, ~1289 and ~1322) keep stopping at a climb, because their rules allow none. The Grand Cannon's Unstoppable Object (SIM-25, Rulebook p.72: "a forced move D6” in a straight line directly away") names no Climb either, so it should build its line the same way. Add a test that a blow-back still stops at the foot.
- **AI:** `puppetWorth` needs no change for an enemy. A climbing line for a friend weighs the climb's failure chance: multiply the gain by the chance of success (`riskyChance`). For the pulls nothing is chosen.
- **Comments:** drop "a Climb on the way is not simulated" from `forcedPath`, `pullToward` and `puppetLines`, and cite p.19.

## Steps
1. **Failing tests first** in `ForcedMovesTest`, each citing its page:
   - Dragged Forwards toward an attacker standing 2" up a sheer side, 5" away: the target climbs (one Risky roll in the log) and ends next to it. With a scripted failure, it ends at the foot.
   - Yours to Take with D6 = 2 against a 3" side: the climb does not fit, so the target stops at the foot with no roll.
   - Puppet Master: the options include a cell on top of a 2" ledge within D6 when the line's length plus the rise is within D6, and not when it is over.
   - A model on a base too big for the ledge top (`fits` false): no climbing line.
2. `forcedPath`, `pullToward` and `puppetLines` as in Design. `puppetWorth`'s chance weighting.
3. `python tools/quicktest.py --run`. Of the slow classes, `CourtTest` (Lance of Asmoday), `SimTest` and `HumanMoveStressTest`.

Commit: `SIM: SIM-38 forced moves can Climb (Rulebook p.19, p.36; Heretic Legions p.8; Black Grail p.8; Court p.27)`.

## Phone test
None.

## Amendment (2026-12-19, SIM-38)
Christian approved the reading above on 2026-12-19 ("approve all"). The heading now says so; nothing else changes.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). SIM-38 has no session yet. Model tag and size unchanged.
- **MOVE-16 came after this plan** (ae92b82, Rulebook p.30): a side of raised ground that rises no more than 3" is Open terrain (`GameState.raisedSide`, `openStep`), so `climbs(from, to)` is false there and a forced line walks it with no Risky roll. Step 1's boards (an attacker 2" up a sheer side, a 3" side for Yours to Take, a 2" ledge for Puppet Master) must use a surface that is still a Climb: a wall, building or blocker standing on the ground, or a raised-ground side over 3". Assert `climbs(from, to)` on the test board before the move, so a later terrain rule cannot turn the case into a walk unseen.
- **Add one case:** a forced line up a raised-ground side of 3" or less walks it, with no Risky roll (MOVE-16, p.30).
- **Line numbers at f8a83db:** `puppetLines` ~1198, `forcedPath` ~1247, `awayCells` ~1311, `pullToward` ~1350 (`GameMovement.kt`).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-20T02:09:26-05:00 | 2026-12-20T02:23:00-05:00 | 14m | PR @PR@ | done; stale check: small drift |

Started 2026-12-20T02:09:26-05:00 · Resolved 2026-12-20T02:23:00-05:00 · Elapsed 14m · Active 14m

## Outcome (2026-12-20, SIM-38)
**Intent.** A forced move may Climb, and a pull that must end as close as possible does (Rulebook p.19).

**Applied solution.** `GameMovement.kt`: `forcedPath` takes a Risky roll to Climb for the moved model (`forcedClimb`: the dice of a walked climb, Blood and Blessing Markers as usual; no Activation ends and no Deed counts); a Failure stops it at the foot. `pullToward` (Dragged Forwards, Yours to Take) climbs when the inches left cover the rise and the base has room; `puppetLines` (Puppet Master, Terrifying Hallucinations) offers the lines that fit; `puppetWorth` weighs a friend's gain by the climb's odds. Blow-backs still stop at a climb. Tests: `ForcedMovesTest` (six cases; the quick suite, `CourtTest`, `SimTest` and `HumanMoveStressTest` pass).

**Differs from the plan.** A climb's rise is added to the length of the line, as the Design says; a walked climb costs the larger of the two, so a forced climb costs up to 1" more than the same climb walked. FLYING and Levitate models climb without a roll.

**Left out.** Jumping over a gap and climbing down on a forced line, as the plan's reading says.

**Phone test.** None.
