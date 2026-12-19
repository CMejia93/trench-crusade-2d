# MOVE-13: a climb only where the base will fit, and climbing over thin pieces (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 3-5 h (route search, Risky rolls, both overlays). After MOVE-11 (same cost code): ordered, not locked.

**Decided (Christian, 2026-12-17, Match screen review):** a unit may only try a climb if it can finish with more than 50% of its base on the new surface (a building ledge, say); otherwise the climb is not allowed at all, so models never stop partway up. Thin walls and obstacles can be climbed over when the move ends on a legal surface. A blocked climb still shows in the legal-move overlay, marked not allowed, with the reason. It depends on base size.

## What the books say (checked 2026-12-17)
- Rulebook p.15, MODEL PLACEMENT: a model may be set up or moved with part of its base "in the air" as long as more than half of its base is on the battlefield or in terrain. This holds for every base size, not only 60mm.
- Rulebook p.19, Climbing Sheer Surfaces: the model climbs to a surface on which it can be placed, must have enough movement to clear the entire surface (it cannot finish halfway up a wall), takes a Risky Success Roll on reaching the surface; the movement to place it stably on top is free.

**Reading taken (tell Christian):** climbing over a thin piece (up one side, down the other in the same move, nowhere to stand on top) is one climb: one Risky Success Roll, cost = height up + thickness + height down, and the move must reach a legal surface beyond. A failed roll ends the Activation where the model started the climb.

## Today (3fbf1b8)
`Board.standableAt` (`Look.standable`: stone walls, hedges, sandbags, barrels, pillars are not standable, MOVE-3); `climbs()` and `stepCost` (`GameMovement.kt` ~100-135); jumps ~216-221; placement of larger bases: `Geometry.place` (MOVE-4), with the 60mm exceptions MOVE-6 (backlog) will remove; the climb prompt text `prompt.climb_up_at_risky_roll` (`InteractiveSession.kt` ~848).

## Steps
1. Tests first for today's behaviour: can a 25mm, a 40mm and a 60mm model climb onto a 1-cell ledge, a 2-cell ledge, a non-standable wall; can a route cross a non-standable obstacle.
2. A climb's destination must pass `Geometry.place` for the mover's base (more than half on the surface); the route search refuses the climb edge otherwise, and refuses one whose cost would not leave the model on a legal surface (no stopping halfway).
3. Climbing over: an edge across a non-standable obstacle (one or two cells thick, height over 1") to a legal cell beyond, cost as in the reading, one Risky roll, no Fall on the way down (the climb places it).
4. The overlay: cells reached only by a refused climb come back from the engine as `PickAction.blockedClimbs: Map<Pos, String>` (the reason: "not enough room for the base", "not enough movement to finish the climb"); both views draw them with a struck-through style, and a tap shows the reason.
5. The AI uses the same edges (`Ai.kt` route risk: one Risky roll per climb over).

## Tests
`ClimbRoomTest` (new): the cases of step 1 with the new results, citing p.15 and p.19; `PlacementScanTest` unchanged; `HumanMoveStressTest`, the movement classes, the quick suite and the slow classes. App compile and app tests. 07: no new test.

Commit: `MOVE: MOVE-13 climbs need room for the base, climbing over thin pieces (Rulebook p.15, p.19)`.

## Amendment (2026-12-17, MOVE-13)
Christian corrected the reading (2026-12-17): climbing over a thin piece costs the height up plus the thickness; **the height down is never counted**. Step 3's cost is height up + thickness; still one Risky Success Roll, no Fall on the way down, and the move must reach a legal surface beyond. The reading in the plan's header no longer holds where it adds the height down.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T11:13:32-05:00 | 2026-12-18T11:46:00-05:00 | 33m | a5b80e5 | done (cloud-only thread, PR 38) |

Started 2026-12-18T11:13:32-05:00 · Resolved 2026-12-18T11:46:00-05:00 · Elapsed 33m · Active 33m.

## Outcome (2026-12-18)
- **Intent:** a model only climbs where its base will end with more than half on the new surface, never stopping partway up; thin walls and obstacles can be climbed over; a refused climb shows on the move overlay with its reason (Rulebook p.15, p.19; Christian, 2026-12-17).
- **Found (step 1):** a cell the base does not fit was already never a destination (`fits`, MOVE-4), and a climb over budget was already refused (MOVE-11). Two things were wrong: a route could climb into a cell the base does not fit and walk on along the top (a 40mm base along a 1" ledge), and a thin wall was crossed as a climb up plus a walk down, so a 3" wall also cost a Fall.
- **Applied solution:** `GameMovement.kt`: with a `climber` (Move, Dash, Retreat searches), `dijkstra` refuses a climb onto a cell where the base does not fit and records it (`ClimbBlock.ROOM`, only for surfaces that can be stood on, so walls and barrels are not marked) and a climb over budget (`ClimbBlock.MOVEMENT`). `climbOversFrom` adds a climb-over step: up onto a piece the base cannot stand on, one or two cells thick, down to the first cell where the base fits (a big base may take up to two more cells of lower ground), cost = each step's cost with the way down counted as length only (height up + thickness, the amendment), one Risky roll, no Fall. `climbsOver(from, to)` tells it from a jump; `walkSteps` takes the roll (`climbRoll`, the same bonuses as a climb) and on a failure ends the Activation at the foot of the piece. Route notes (`prompt.climb_over_to_risky`), route tests, the terminal player and the AI's `hazardCost` count a climb over as one climb. `blockedClimbsH(m, allowance)` returns the refused cells not reached another way; `Prompt.PickAction.blockedClimbs` and `dashBlockedClimbs` carry them with the reason in words (en, es). App: `Overlay.BLOCKED`, crimson with a diagonal bar in the 2D board and in the 3D table (`TableRenderer.Mark.strike`), a legend row, and a tap on one shows the reason.
- **Tests:** `ClimbRoomTest` (8 tests, p.15 and p.19), a case in `ReachOverlaysTest` (app). Engine quick suite 1,698 tests and the 14 slow classes (165 tests) green; app compile and app tests green in CI run 50338976842.
- **Differences from the plan:** two maps, not one (`dashBlockedClimbs` for the Dash area, which is larger); pieces that are never stood on are not marked as refused, only climbed over; the AI needed no change beyond the hazard cost, as it uses the same search.
- **Left out:** nothing. **Phone test:** none (07: no new test).
