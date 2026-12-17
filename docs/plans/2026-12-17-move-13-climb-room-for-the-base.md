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
