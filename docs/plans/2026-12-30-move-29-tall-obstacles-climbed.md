# MOVE-29: no way over a tall obstacle without a climb, and no climb with nowhere to stand on top (plan)

Written against 5b8525b5 (planning conversation, 2026-12-30). Read in the code, not run: step 1's tests must fail first. No code changed.

**Model, size:** [Opus], 100-140 min (MOVE-23, the same functions with a count and games, took 3h 56m Active, much of it queued behind other builds). Two parts, a commit each.
**Waits:** ⛓ MOVE-28 (being built): its charges over obstacles use the same `dijkstra` climbs, and its tests climb over a wall that part B closes.
**Collisions checked (5b8525b5):** MOVE-28 (uncommitted in its worktree, read there): `GameMovement.kt`, `GamePreviews.kt`, `Ai.kt`, `InteractiveSession.kt`, `Protocol.kt`, `ChargeOverObstaclesTest`: locked. APP-288: `doCharge` and `onMotion`, other lines, no lock. RULES-40, APP-287: `openGuns`, none. MOVE-25 (finding, `[QUICK]`): `hazardNotes`, which part B shortens; whichever is second rebases. RULES-38 (finding, `[QUICK]`): `dangerousTo`, other lines. MOVE-27 (finding): flights, none. Open PRs 146 and 147: leftovers of finished items.

## Christian's request (2026-12-30)
"some obstacles that are taller than an inch are being vaulted without requiring a roll for climbing, also if a model trying to climb this tall obstacle is not able to end its movement on top of it then do not allow it to climb it in the first place"

## The rules (Rulebook V1.1)
- p.19: "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs" are Open terrain. A Climb goes "to a surface on which the model can be placed", with the movement to clear all of it and a Risky Success Roll.
- p.15, Model Placement: more than half of the base on the surface.
- p.30, Linear Terrain: more than 1" high "must be climbed using the rules for climbing sheer surfaces". Ruined buildings: their walls "can be climbed" the same way.

**Where the request follows the book:** the roll (p.19, p.30), and no climb to a top the model cannot be placed on (p.19).
**Where it differs from today's rule:** Climbing Over a thin piece in one go (MOVE-13, Christian 2026-12-17) is not in the book's words; this request replaces it. What can be stood on is the players' choice (p.19) and stays as it is (`Look.standable`, MOVE-3, MOVE-7).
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
   - no diagonal step between two 2" obstacles that touch at a corner; beside a single one it stays allowed.
   - unchanged: a sandbag bank from its low side, a wall's top from a firing step 1" lower, a zone parapet, a hill, stairs.
2. **One helper, `riseOf(from, to, m)`:** the height of `to` above where the model last could stand. When `to` is higher than `from` and `from` holds an obstacle that is not stood on (`!board.standableAt(from)`), it counts from `board.groundAt(from)`; otherwise it is `drop(to, from, m)`. `climbs`, `climbsAcross` and `heightCost` read it.
3. **`lineRate`:** after its own checks, no cell the line crosses (`cellsAlong` from centre to centre) may rise more than 1" above the run, `openStep` aside. Only on boards with such an obstacle, so that open tables lose no time.
4. **Corners:** a diagonal step is refused when both cells beside it rise more than 1" above the higher of its two ends (`openStep` aside). In `dijkstra`, where `deckBars` is asked, and in `ptLineRate`, `puppetLines`, `awayCells` and `pullToward`.
5. The oracle (`MovementCostOracleTest`, `climbsUp` and `costOf`): the same three rules, written on their own.

Commit: `MOVE: MOVE-29 every way over more than 1" is a climb (Rulebook p.19, p.30)`.

## Part B: no climb without room to stand on top
1. **Count first, before changing anything.** A throwaway probe over `Maps.all`, for 32, 40 and 60 mm bases, about a minute: cells reached today only by Climbing Over; whether each Deployment Zone, objective and standable top is still reached without it. The numbers go in the Outcome. If a zone, an objective or a whole area is cut off on a built-in table: stop and ask Christian, with the table's name and the place.
2. **Failing tests** (`ClimbRoomTest`): its Climb Over cases turn round, naming this decision: a 2" and a 3" stone wall, one or two cells thick, is not crossed; the model goes round or not at all. A crate stack and a ledge are still climbed, and left by Jumping Down on the far side (p.20).
3. Remove Climbing Over: `climbOversFrom`, `climbsOver`, `climbOver`, `Search.overs` and their uses in `GamePreviews.kt`, `Ai.kt`, `InteractiveSession.kt` (`hazardNotes`), `TerminalPlayer.kt` and MOVE-28's code; the texts `prompt.climb_over_to_risky` and `log.movement.climbs_over_to` (en, es).
4. `jumpsFrom`: a far side more than 1" higher is a Climb, so the base must fit there too (`fits`).
5. **Say why.** A climb refused for a top that is not stood on goes into `Search.blocked` with a new reason, `ClimbBlock.NO_TOP`: "Climb not allowed: a model cannot stand on top" (en, es). A tap on the piece shows it; it gets no crossed-out mark on the map, as every wall would be striped.
6. `guide.move_walk_up_to_your` (en, es): a taller surface can be climbed only where the base can stand on top.
7. **MOVE-28's tests:** the 2" wall of `ChargeOverObstaclesTest` becomes a crate stack; over a wall no Charge is offered.
8. **Custom tables:** `probeReach` with the climb rule, and in `MapValidator` a hint (not required) when ground can no longer be reached. `no-unreachable-cells` keeps its meaning.
9. **Saved matches:** `PROTOCOL` up by one. A record whose moves climbed over a wall can no longer be replayed: check that it is refused with the usual message and not a crash.

Commit: `MOVE: MOVE-29 no climb without room to stand on top (Christian; Rulebook p.19)`.

## Checks
- `python tools/quicktest.py --run` after each part; at the end `python tools/runtests.py --quick --focus` once and the slow `MovementCostOracleTest`, `HumanMoveStressTest`, `MapsTest`, `MapPickerTest`, `ScenarioTest` and `PlacementScanTest`. App compile, as engine texts and prompts change. Time one route search on a ruins table before and after: no more than 10% slower.
- **Balance:** the same 200 seeded AI games before and after, half on a table with ruins, split over parallel test forks within one Gradle run: wins by side, Turns, VP. A shift over 5 points becomes a finding.
- Docs: `sim-prototype.md`, "Raised ground". 07: smoke step 5 adds: a tap on a tall wall says why it cannot be climbed.

If Christian still sees a tall obstacle crossed with no roll after this: ask for the table, the model and the spot.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
