# MOVE-29: no way over a tall obstacle without a climb, and no climb that cannot end on top or on the other side (plan)

Written against 5b8525b5 (planning conversation, 2026-12-30). Read in the code, not run: step 1's tests must fail first. No code changed.

**Model, size:** [Opus], 75-110 min (MOVE-23, the same functions with a count and games, took 3h 56m Active, much of it queued behind other builds). Two parts, a commit each.
**Waits:** none; MOVE-28 is on main (1a6fc983), start from it: its charges over obstacles use the same `climbs` and `dijkstra` lines that part A changes.
**Collisions checked (5b8525b5):** MOVE-28 (uncommitted in its worktree, read there): `GameMovement.kt`, `GamePreviews.kt`, `Ai.kt`, `InteractiveSession.kt`, `Protocol.kt`, `ChargeOverObstaclesTest`: locked. APP-288: `doCharge` and `onMotion`, other lines, no lock. RULES-40, APP-287: `openGuns`, none. MOVE-25 (finding, `[QUICK]`): `hazardNotes`, not touched here. RULES-38 (finding, `[QUICK]`): `dangerousTo`, other lines. MOVE-27 (finding): flights, none. Open PRs 146 and 147: leftovers of finished items.

## Christian's request (2026-12-30)
"some obstacles that are taller than an inch are being vaulted without requiring a roll for climbing, also if a model trying to climb this tall obstacle is not able to end its movement on top of it then do not allow it to climb it in the first place"

**His answer on thin walls over 1" (2026-12-30):** "climb over it only if the movement allows it to end at the other side", "or if the model can legally stand on the top of the wall". So a climb is allowed when the Move can end it on top, where the base can stand, or, over a thin piece nobody stands on, on the other side. Otherwise it is not offered.

## The rules (Rulebook V1.1)
- p.19: "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs" are Open terrain. A Climb goes "to a surface on which the model can be placed", with the movement to clear all of it and a Risky Success Roll.
- p.15, Model Placement: more than half of the base on the surface.
- p.30, Linear Terrain: more than 1" high "must be climbed using the rules for climbing sheer surfaces". Ruined buildings: their walls "can be climbed" the same way.

**Where the request follows the book:** the roll (p.19, p.30), and no climb to a top the model cannot be placed on (p.19).
**Where it goes beyond the book's words:** Climbing Over a thin piece in one go (MOVE-13, Christian 2026-12-17) is not in p.19, which speaks of a surface the model can be placed on; p.30 has walls climbed. It stays, on his answer. Its price stays too: the height up plus the thickness, one roll, the way down free. What can be stood on is the players' choice (p.19) and stays as it is (`Look.standable`, MOVE-3, MOVE-7).
**Still no roll, by the book:** trench walls and banks up to 3", ladders and stairs, the sides of scenario V's embankments (p.84) and XI's objectives (p.97), Levitate, FLYING.

## Causes (`engine/src/main/kotlin/tc/engine/sim/GameMovement.kt`)
1. **A low part of a wall works as a step.** `climbs` (~246) compares each cell only with the one before. Broken walls have 1" sills and gaps beside 2" to 4" parts (`masonryWall`, `wallRun` "4211", "443113"). Ground to sill is 1", sill to the 2" part is 1", and so on: no step is a climb, though nobody can stand on the sill. Moves, Dashes, Retreats, Charges and forced moves all read `climbs`.
2. **A straight run cuts through the end of a tall piece.** `lineRate` (~536) checks the cells of `lineFrom`, one per inch, not every cell the line crosses, and `lineClear` looks at Impassable cells only. `ptLineRate` (~824) does check all of them (`cellsAlong`).
3. **A diagonal step slips between two tall pieces that touch at a corner.** For Impassable cells `passesBetween` refuses it (MOVE-3); for climbed obstacles nothing does.

## Part A: every way over more than 1" is a climb (causes 1 to 3)
1. **Failing tests** (`ClimbCostTest`, each citing p.19 or p.30), for a Move, a Dash and a Charge:
   - ground, a 1" sill, a 2" wall cell, ground: no way over without a roll; the sill itself is still crossed freely.
   - a 1" sill beside a 2" crate stack (stood on): a Climb of 2", with its roll and 2" of movement.
   - a straight run past the end of a 4" wall goes round it, not through the corner.
   - a wall reached over its own sill or over sandbags: one roll and the wall's full height; on a Failure the model stands where its base fits, not on the sill.
   - no diagonal step between two 2" obstacles that touch at a corner; beside a single one it stays allowed.
   - unchanged: a sandbag bank from its low side, a wall's top from a firing step 1" lower, a zone parapet, a hill, stairs.
2. **One helper, `riseOf(from, to, m)`:** the height of `to` above where the model last could stand. When `to` is higher than `from` and `from` holds an obstacle that is not stood on (`!board.standableAt(from)`), it counts from `board.groundAt(from)`; otherwise it is `drop(to, from, m)`. `climbs`, `climbsAcross` and `heightCost` read it.
3. **`lineRate`:** after its own checks, no cell the line crosses (`cellsAlong` from centre to centre) may rise more than 1" above the run, `openStep` aside. Only on boards with such an obstacle, so that open tables lose no time.
4. **Corners:** a diagonal step is refused when both cells beside it rise more than 1" above the higher of its two ends (`openStep` aside). In `dijkstra`, where `deckBars` is asked, and in `ptLineRate`, `puppetLines`, `awayCells` and `pullToward`.
5. The oracle (`MovementCostOracleTest`, `climbsUp` and `costOf`): the same three rules, written on their own.
6. **Saved matches:** `PROTOCOL` up by one. A record with a move that part A changes may not replay: check that it is refused with the usual message and not a crash.
7. **Count,** a throwaway probe over `Maps.all` for a 32 mm base, about a minute: the steps and runs that now need a roll, and whether each Deployment Zone and objective is still reached. One cut off: stop and report. The numbers go in the Outcome.

Commit: `MOVE: MOVE-29 every way over more than 1" is a climb (Rulebook p.19, p.30)`.

## Part B: a climb only when it can end on top or on the other side
By reading, `dijkstra` and `climbOversFrom` already refuse a climb onto a top without room or without the movement, and a climb over that does not reach a cell beyond where the base fits. This part proves it for every kind of move and says why.
1. **Tests** (`ClimbRoomTest`; fix what fails), for a Move, a Dash, a split Move, a drag with ghosts and MOVE-28's Charge:
   - a 2" wall, 1" thick, one inch away: crossed with 4" of movement left (1" to it, 2" up, 1" across), not offered with 3.99".
   - the only landing beyond is taken by a friend, within 1" of an enemy, or too small for the base: not offered, unless the Move goes on from there to a place where it can end.
   - a Charge whose Charge Bonus does not pay for the whole climb over stops at the foot, with no roll.
   - no model ever ends or stops on top of a piece that is not stood on.
2. **Say why.** A tap on a tall piece that is not stood on, when it cannot be climbed over, shows the reason. `Search.blocked` takes it from `climbOversFrom`: `ClimbBlock.MOVEMENT` as now, and a new `ClimbBlock.NO_LANDING`: "Climb not allowed: a model cannot stand on top, nor end on the other side" (en, es). No crossed-out mark on the map for these: every wall would be striped.
3. `guide.move_walk_up_to_your` (en, es): a taller surface is climbed only if the move can end on top or, over a thin wall, on the other side.

Commit: `MOVE: MOVE-29 a climb must end on top or on the other side, and says why not (Christian; Rulebook p.19)`.

## Checks
- `python tools/quicktest.py --run` after each part; at the end `python tools/runtests.py --quick --focus` once and the slow `MovementCostOracleTest`, `HumanMoveStressTest`, `MapsTest`, `MapPickerTest`, `ScenarioTest` and `PlacementScanTest`. App compile, as engine texts and prompts change. Time one route search on a ruins table before and after: no more than 10% slower.
- **Balance:** the same 200 seeded AI games before and after, half on a table with ruins, split over parallel test forks within one Gradle run: wins by side, Turns, VP. A shift over 5 points becomes a finding.
- Docs: `sim-prototype.md`, "Raised ground". 07: smoke step 5 adds: a tap on a tall wall says why it cannot be climbed.

If Christian still sees a tall obstacle crossed with no roll after this: ask for the table, the model and the spot.

## Amendment (2026-12-30, Christian)
Corrected in place before the first session. The plan had taken his request to mean that thin walls are never climbed over, and removed Climbing Over (MOVE-13). His answer keeps it when the movement lets the model end on the other side: part B is rewritten, its hint for custom tables is gone, the saved-match step and the count moved to part A, and the size goes down.

## Amendment (2026-12-30, Christian, second)
He added the second case, a top the model can legally stand on; part B already had it, and now quotes him. "Legally" is read as the list of today (`Look.standable`): ledges, crate stacks and platforms, not the tops of walls, which nobody stands on (MOVE-3, SCENARIOS-6). MOVE-28 is on main, so the wait is gone; re-read its `roughSearch` before part A.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T11:47:30-05:00 | 2026-12-30T12:51:56-05:00 | 1h 4m | 611413d2, 8f797b57 | done; stale check: small drift |

Started 11:47 · Resolved 12:51 · Elapsed 1h 4m · Active 1h 4m

## Outcome (2026-12-30)
**Intent.** No model goes over an obstacle of more than 1" without the Climb and its Risky roll, and no climb is offered that cannot end on top or on the other side (Christian; Rulebook p.19, p.30).

**Applied solution.** Part A (611413d2): `riseOf` counts a rise from the ground when the model steps up off a piece nobody stands on, and `climbs`, the costs, jumps, pulls and drags read it; `pinched` closes the diagonal between two tall cells that touch at a corner; `cutsCorner` refuses a straight run over the corner of a tall piece; a climb over a piece that gets higher pays the whole height. `PROTOCOL` 41, version 40 still read, and a saved Move the rules no longer allow is refused with no crash. Part B (8f797b57): `ClimbBlock.NO_LANDING`, `thinBlocks` and the text of a tap on a piece that cannot be climbed over; no mark on the map for these; `guide.move_walk_up_to_your`. Movement refused no wrong climb before part B: its tests prove it for a Move, a Dash, a split Move, a drag with ghosts and a Charge over obstacles. Tests: `ClimbCostTest`, `ClimbRoomTest`, `MovementCostOracleTest`, `SavedMatchTest`, `RangeDrawTest`; `PointTargetSessionTest` got new seeds, and `BloodFrenzyPromptTest` reads the markers when it is asked, as the AI games changed.

**Measured.** 98,497 sampled routes on the 23 tables (32 mm base, 6" Move): 94,373 the same, 3,150 dearer, 123 cheaper, 165 with a roll more, 16 with one less, 670 no longer reached, none new; every zone and objective is still reached. 200 seeded AI games, half on Town Square: side 0 wins 29% (30% before), Turns 4.98 (4.96), so no finding. A route search is about 5% faster than before.

**Differences.** Where a way over fails for want of movement one way and of a landing another, the tap says movement. Near the table's edge a wall can be refused for movement while its middle can be crossed.

**Left out.** Nothing. **Phone test:** none (smoke step 5).
