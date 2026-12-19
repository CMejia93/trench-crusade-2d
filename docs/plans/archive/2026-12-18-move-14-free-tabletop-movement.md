# MOVE-14: free tabletop movement, a shrinking reach circle, ghost waypoints, no movement cells (plan)

Written against commit 51f1a16 (2026-12-18, Claude Code project, planning conversation, cloud thread). No code changed.

**Lane / model / size:** [THREAD] [Opus], about 9-14 h Active over 3-4 sessions (engine M0-M2 about 4-6 h, app M3-M5 about 5-8 h). For scale: the P3a+P3b movement work of `docs/tabletop-movement-v1.1.md` was planned at 6-9 conversation-days and MOVE-13 at 3-5 h; this plan reuses the P1-P6 geometry and adds no new rules.

**Asked by Christian (2026-12-18, project thread "Plan free tabletop-style movement"):** drop the movement cells and move models as on a tabletop. The active model shows its Move / Dash range from its Movement and modifiers. Dragging the model or tapping a point in range draws a movement line and puts a semi-transparent ghost of the model there. The ghost can then be moved to change the trajectory: the range shrinks as movement is spent (nearer the model's real position it grows, further away it shrinks) until the model has no movement left. Christian also asked (same day) to prioritise this plan.

**Decided:**
- **Move and Dash stay separate ACTIONS** (Christian, 2026-12-18, correcting the card's first pick): a Move and a Dash are two ACTIONS, taken in either order, with any other ACTIONS in between unless a model or game rule says otherwise (the engine already allows this: `moveBudgetH` / `dashBudgetH` are separate, and only the unspent part of an open split Move or Dash is lost when another ACTION is taken). So a ghost path is always one ACTION: a Move, or a Dash when ⚡ is on (the toggle stays). The range drawn is the one for that ACTION, from where the model stands now: solid for a Move, dashed for a Dash. There is no combined Move + Dash range and no path that turns into two ACTIONS.
- **Reading taken (planner):** between two points the path is the engine's shortest legal route (it bends round walls by itself, as the route does today); the ghosts (waypoints) are how the player steers it, for example to go round the other side of a crate or keep out of a Dangerous patch. Each leg is measured from the exact point where the last one ended.
- **Reading taken (planner):** nothing moves until ✔ (as today: "a slip of the finger never moves a model by itself", P5b). The whole path is one Move ACTION (or one Move and one Dash), one log line each, walked leg by leg so mines, Dangerous terrain, climbs, jumps and falls happen in order.
- **Kept on cells, on purpose:** the terrain itself (`Board`, 1" cells), the AI's candidate destinations (one stand spot per cell, P6 "Weighing finer stand spots is left for later"), charges (tap an enemy), deployment (APP-96 has its own plan), forced moves (SIM-33). The speed budget of decision 9 (no worse than 2x the grid baseline) still holds: the AI's search is not made finer here.

## What the books say
From the Rulebook rows of `docs/tabletop-movement-v1.1.md` ("Rulebook (V1.1 Digital Rulebook) against the engine today"), checked on the page when that plan was written. A cloud planning thread has no `rules/`, so the code thread re-checks p.16-p.17 in `rules/` (`tools/book.py --dir rules`) before M0 and notes any difference in the Execution log:
- p.16: a player may pre-measure at any time (the ranges and the ruler are allowed information).
- p.17: a Move goes up to the Movement Characteristic by any path; no part of the base may end further from where it started than its Movement; a Move cannot go within 1" of an enemy; a model may move across a friend only with enough movement to clear it.
- p.15 (fractions are kept), p.19 (Difficult counts double, openings half the base, climbing), p.20 (jumps), p.25-26 (Dangerous, FLYING, Impassable, Mined): unchanged, the engine already measures them in hundredths (P3a-P3c, MOVE-11, MOVE-13).
- Dash: the same movement, a separate ACTION with a Risky Success Roll (`GameTurns.kt` `is Action.Dash`); Slow / Slow and Creeping (3"), bound Dashes (PILGRIM, Envious; MOVE-10) narrow it.

## Today (51f1a16)
- Models stand on any ¼" point (`ModelState.at: Pt`, P3a) and a Move / Dash / Retreat may end on one (`Action.Move(to, at)`, MOVE-2; `GameState.reachAt`). But the search is per cell: `dijkstra` (`GameMovement.kt` ~152) starts at the centre of the model's cell (`m.pos`), not at `m.at`, with any-angle straight runs (Theta\*) between cell centres; `reachAt` re-aims only the last step from the previous cell centre.
- The app shows cells: `PickAction.moveCells / dashCells / retreatCells` (`InteractiveSession.kt`), drawn as one filled area whose border follows cell sides (P5c, `Board.kt` `regionEdges` ~285 and ~440, `HdBoard.kt` ~527 `TableRenderer.Mark.edges`); the ghost is a base disc that snaps to the nearest reachable spot of two cells (`InteractiveSession.dragTo` ~809); the route line runs through cell centres (`RouteDraw`, `Board.kt` ~665); the walk animation runs cell centre to cell centre (`Motion.Travel(path: List<Pos>)`, `FxPose.travelHeight`).
- Split moves exist for the human seat (`GameState.multiStep`, `act.moveLeft / dashLeft` in hundredths, `SplitMoveSessionTest`, `SplitDashSessionTest`): after a Move that leaves inches unspent, the prompt comes back with the rest. Today the player gets the smaller range only after the model has walked; this plan shows it on the ghost before anything is committed. Split moves stay (they are how a Move is followed by another Move after the ghost path is confirmed).
- The Dash is a toggle (⚡, `GameScreen.dashOn`); its area is drawn from where the model stands, the same size as the Move's.

## Steps

### M0. Exact start and end points in the route search (engine)
1. **Tests first** (`FreeMoveTest`, new, quick; cite p.17): on an open table, a 25 mm model standing off its cell centre (at `(10.30, 10.70)`) with Move 6": every lattice point 5.95" away (straight line, centre to centre) is reachable at a cost within 0.02" of its distance, and no point 6.05" away is. The same from a point beside a wall, round a 3" pillar (the cost is the length of the path round it, within 0.05"), across Difficult ground (counted double), and up a 2" wall (MOVE-11: at least the height). These fail today by up to about 0.7" (the search starts at the cell centre).
2. `dijkstra` takes an optional start point (`from: Pt = m.at`): the first steps are measured from that point (the straight-run check `plainLine` from a `Pt`), so a route starts where the base stands. `planTo` keeps its cells and adds `Plan.pts: List<Pt>` (the start point, each corner of the straight runs, the end point) for drawing and the walk animation. `reachAt` re-aims the last leg from the route's last corner (not the previous cell centre) when the line is clear (`ClearanceMap.lineClear`), so on open ground the cost of a point is its straight distance.
3. `MovementCostOracleTest`, `DragSessionTest`, `SplitMoveSessionTest`, `SplitDashSessionTest`, `AllyMovementTest`, `JumpTest`, `ClimbRoomTest` (MOVE-13) stay green, or each changed number goes in "Changed expectations" of `docs/tabletop-movement-v1.1.md` with its page (expected: costs a little lower, never below the straight line). The AI uses the same search, so run the slow classes and the two speed runs of `docs/tabletop-movement-v1.1.md` ("Speed"): stay inside 2x the grid baseline.

### M1. The reach field and its outline (engine)
1. `ReachField` (new, `sim/ReachField.kt`): for a model, a start point, a budget (hundredths) and a mode (Move, Dash, Retreat), the movement each ¼" lattice point costs: the cell search (M0) gives each cell's cost and route; each lattice point of a reached cell (and of the cells beside them) takes the cheapest `reachAt`-style last leg from a neighbouring route corner. A point is legal where the base can stop (`canStandAt`), never within 1" of an enemy for a Move or Dash (more than 1" from every enemy at the end of a Retreat, `retreatPointOk`), and for a bound or Slow Dash only where the engine's Dash rules allow (`dashCells` today, its point form after MOVE-10).
2. `ReachField.outline(level)`: the border where the cost reaches `level`, as closed polygons in inches (marching squares over the lattice, interpolating the cost between points so an open table gives a circle, not a staircase), with holes (round an enemy's 1" zone, an Impassable piece). Cached per prompt and per start point; a new waypoint builds one more field from its point.
3. Move and Dash are separate fields (Decided), each from where the model stands with its own budget (`moveBudgetH`, `dashBudgetH`): Slow caps the Dash at 3"; a bound Dash shows only its allowed end points, drawn as small marks instead of an area.
4. `InteractiveSession`: `PickAction.reach: ReachView` (the Move, Dash and Retreat polygons in inches and the budgets), built from the same fields the app will query. `moveCells / dashCells / retreatCells` stay on the prompt for the AI-facing code and tests, but the app stops drawing them (M3).
5. Tests (`ReachFieldTest`, new, quick; cite p.17, p.19, p.25): the open-table circle has radius within 0.05" of the budget everywhere; a wall cuts it and the area behind is reached only round its end; a 1" zone round an enemy is a hole; Difficult ground pulls the border in by half; a field from a waypoint with 2.4" left is a 2.4" circle there; a Slow model's Dash field is a 3" circle; after a Move, other ACTIONS and then a Dash, the Dash field is drawn from where the model now stands. Time to build one 12" Move field on a 36x36 dense table, logged in the test output: target under 30 ms warm on the PC (the phone is about 3-5x slower; a wait over 100 ms on the phone becomes a finding, not a blocker).

### M2. A path through ghosts, committed as one ACTION (engine)
1. `Action.Move(to, at, via: List<Pt> = emptyList())`, and the same `via` on `Action.Dash` and `Action.Retreat`: the model walks to each point of `via` in order, then to `at`, each leg the M0 route from the end of the one before, with one budget for the whole path (its length is the sum of the legs). One log line ("moves 7.4" of 8" via 2 points"). A leg that cannot be walked (an illegal point, over budget) makes the action illegal, as an unreachable cell is today.
2. A Dash path (Decided: separate ACTIONS) takes its Risky Dash roll before the model moves, as today; on a Failure the model does not move and the Activation ends. A Move path and a Dash path never merge: the order of ACTIONS and anything taken between them stays as the engine has it (only the human seat's split remainder is lost when another ACTION is taken).
3. Session helpers (replacing `dragTo` / `routeFor` for the human's moves; `dragTo` stays for Retreat until M3 switches it):
   - `pathPreview(points: List<Pt>, dash: Boolean, retreat: Boolean): PathView`: the legal point nearest each requested one (snapped on the field of the leg it ends), the polyline (`Plan.pts` of each leg), each leg's length, the total, what is left ("2.4 of 8 left"), the hazards and Risky rolls with their chances (today's `routeNotes` / `routeTests`), and the action(s) to send.
   - `remainingField(points)`: the `ReachView` from the last point with what is left, for the ring round the last ghost.
4. Tests: `GhostPathTest` (new, quick): a path through two ghosts round a crate costs the sum of its legs and ends where the last ghost is; moving the first ghost nearer the model makes the last ring larger (Christian's "the closer to the actual position the movement range gets larger"); a path that would go within 1" of an enemy on any leg is refused; a mine on the second leg goes off there, not at the end; a Dangerous patch avoided by a ghost costs no Risky roll; a two-ghost Dash path takes one Risky roll before moving; a Move path, then a Shoot ACTION, then a Dash path all work in that order, and a Dash then a Move too (Christian, 2026-12-18). `HumanMoveStressTest` gets random two- and three-ghost paths (each one legal, each one walked to its end or stopped by its hazard). `SplitMoveSessionTest` still passes: a confirmed path that leaves inches opens the next prompt with them.

### M3. The 2D map: ranges, ghosts and the movement line (app)
1. No cell highlights for Move, Dash or Retreat: draw `ReachView`'s polygons, filled lightly with one border, solid for the Move range and dashed for the Dash range when ⚡ is on (the same colours as P5c), and the Retreat range when only that is open. The ⚡ Dash toggle stays (Decided); with it on, the ruler says "Dash (Risky)" with the roll's chance. Switching the toggle with a path laid keeps the ghosts that are still in the new range and turns the rest red.
2. The ghost is the model's own token drawn at about 50% alpha (not only a base disc), on the snapped point. The movement line is the path's polyline (`PathView`), from the model through each ghost, with each leg's length at its middle and the ruler "5.6 of 8" at the last ghost; a Dash path's line is dashed.
3. Round the last ghost, the remaining range: while the finger drags it, a plain circle of the remaining movement (cheap, every frame); when the finger lifts, the true `remainingField` outline replaces it (walls and enemies cut into it).
4. Gestures (they replace the cell taps for moves; `GameScreen.tap(p: Pos)` gets a table-point form for moves):
   - Drag the active model, or tap a point (lift-to-move, MOVE-1, still works): the first ghost.
   - Tap inside the remaining range round the last ghost: another ghost (waypoint) there, with its own smaller range.
   - Drag any ghost: its legs and every later ghost re-measure; a later ghost that can no longer be reached turns red and the ✔ greys out until it is moved or removed.
   - Tap the last ghost: remove it (the range of the one before comes back). ✕ (or a tap on the model): clear the path. ✔: commit (M2), and the model walks the line.
   - A tap on an enemy still targets it (charge, shoot) and clears the path, as a tap on an enemy drops a held model today.
5. Side panel / move bar: the path's total, what is left, the hazards and Risky rolls (today's notes and tests, per leg).

### M4. The 3D table (app)
1. `HdBoard` / `TableRenderer`: the ranges as outline loops laid on the table surface (following the ground height under each point, as the route line does), the fill as a light mesh; the ghost as the model's standee at about 50% alpha (a `TableSprites` draw with alpha); the movement line on the ground with the leg lengths; the same gestures through `TableCamera.pickPoint`.
2. Both views share one state holder for the path (the ghosts, the `PathView`), so switching 2D / 3D mid-path keeps it.

### M5. Walk the line, clean up, docs (app and engine)
1. `Motion.Travel` keeps `path: List<Pos>` (other code and APP-78 use it) and adds `pts: List<Pt>`; `FxDraw` and `FxPose.travelHeight` move the token / standee along `pts`, so the animation follows the drawn line exactly (no cell-centre zigzag at the start or end).
2. Remove the cell-based move drawing that is no longer used (`regionEdges` stays only for Deploy until APP-96 replaces it), and `dragTo`'s Move / Dash branches if nothing calls them (keep `deploySnap`).
3. Docs close-out: a "MOVE-14: free movement on the screens" section in `docs/tabletop-movement-v1.1.md`; 07 smoke check line 5 and line 6 reworded for ghosts, the line and the Move / Dash ranges; 07 "Touch: moving models" rewritten as the phone-only test for the new gestures (touch gestures qualify, 07 "For agents"), with the field build time noted on Christian's phone; the speed runs in the Outcome.

## Tests
New: `FreeMoveTest`, `ReachFieldTest`, `GhostPathTest` (each citing its page). Kept green or updated with reasons: `MovementCostOracleTest`, `DragSessionTest`, `SplitMoveSessionTest`, `SplitDashSessionTest`, `AllyMovementTest`, `JumpTest`, `ClimbRoomTest`, `DashCellsTest`, `BoundDashTest` (if MOVE-10 is done), `HumanMoveStressTest`, `MovePaceTest`. Each engine phase: `quicktest.py --run`, then the quick suite and the slow classes (engine code changed). M3-M5: the app compile and the app's unit tests.

Commits, one per phase: `MOVE: MOVE-14 M0 routes start and end at the base's exact point (Rulebook p.17)`, `... M1 reach field and outline`, `... M2 paths through ghosts`, `APP: MOVE-14 M3 2D ranges, ghosts and movement line`, `APP: MOVE-14 M4 3D ranges, ghosts and line`, `APP: MOVE-14 M5 walk the line, docs`.

## Risks
- **Phone speed of the field.** Built only when a ghost is put down or lifted, never per frame (the drag shows a plain circle), and only for the ACTION picked.
- **Two kinds of route.** The human's routes start at exact points (M0) and the AI's at the same points through the same search, so there is one geometry; `MovementCostOracleTest` guards it.
- **AI balance.** M0 makes routes a little shorter for everyone; if a balance test shifts, note it in "Changed expectations" (as P3a did) rather than retuning.

## Overlaps
- **MOVE-13** (in a code thread now, PR 38): same route search (`climbs`, climb edges) and the move overlay (`PickAction.blockedClimbs`, struck-through cells). ⛓ MOVE-14 waits for it. MOVE-14's ranges draw MOVE-13's refused climbs as struck-through marks on the edge of the range (at the cell side they cross) instead of whole cells.
- **MOVE-10** (backlog, after this one): its bound-Dash filter is per cell; amended 2026-12-18 to apply to the points of MOVE-14's Dash field if MOVE-14 lands first.
- **MOVE-6, MOVE-12, APP-96, APP-39, APP-78, APP-118, APP-119** (backlog): ordered, not locked. MOVE-12's spell moves and APP-96's placement keep their own pickers; APP-78 reads `Motion.Travel.path`, which stays; APP-118 moves the app code later and APP-119 can add a mouse hover ghost on top of M3's ghosts.

## Amendment (2026-12-18, MOVE-14)
Corrected in place before the first session (Christian, 2026-12-18): a Move and a Dash are separate ACTIONS, taken in either order with other ACTIONS between them unless a rule says otherwise. This replaces the card's first pick ("One path, Move then Dash"): no combined Move + Dash range, no path split into a Move and a Dash, the ⚡ Dash toggle stays, and each ghost path is one ACTION. Changed: "Decided", M1 step 3 and 5, M2 steps 2-4, M3 steps 1-2, M5 step 2, "Risks", the commit names and the size (about 1 h less). Model and lane tags unchanged.

## Amendment (2026-12-18, code)
Session 1 (cloud thread, engine only) built M0-M2; M3-M5 are left for the next session, best a PC thread, where the app compiles (`:app` cannot build in the cloud workspace: no Android SDK and `dl.google.com` is not reachable). What changes from the steps above:
- **MOVE-15 settled (Christian asked through the coordinator, 2026-12-18, to settle it in this item):** the Move and Dash ranges each carry their own refused climbs: `ReachView.moveBlocked` (from `PickAction.blockedClimbs`) with the Move range and `ReachView.dashBlocked` (from `dashBlockedClimbs`) with the Dash range. M3 marks the list of the range on screen (the ⚡ toggle picks it, as `Board.kt` `blockedClimbs(p, dashOn)` does today).
- **M0, Difficult ground:** a straight run over Difficult ground all the way is measured like any straight run and counted double (`lineRate`, `stepRate`; Rulebook p.19). Without it a range on rough ground was grid-shaped and up to 0.5" short of half the Move. Runs over mixed ground still go cell by cell.
- **M0, `reachAt`:** also searches the cell's route `SPOT_MARGIN` (0.75") past the budget, so a point near the edge is in reach when its cell's centre is not; a point the route reaches only past a corner (the base squeezing by) goes through the cell's centre. A Move or Dash to an exact point no longer needs its cell to be a legal cell as a whole (`pointMoveLegal`); Call of the Flesh and a bound Dash keep their cells.
- **M0 tolerances:** round a pillar the cost lies between the way round the bare corners and the way round corners pushed out by half the base (+0.25"), not within 0.05" (the search runs between cell centres before its last leg).
- **M1:** `ReachField` keeps costs up to 1.5" past the budget so the border falls between two known costs; a bound Dash's points come as `ReachView.dashPoints`. Build time for a 12" Move field and its outline on the densest map (marsh, 43x37): 35-65 ms warm in the 4-core cloud workspace (target 30 ms on the PC); the phone figure goes in 07 with M3.
- **M2:** a Retreat takes no ghosts (its free strikes are taken once, as it leaves); `Action.Retreat` keeps its exact point only. One log line plus a detail line "by way of N waypoint(s)" (`log.turns.via_ghosts`).
- Speed (`gradle :engine:run`, 1,000 games each, the two runs of `docs/tabletop-movement-v1.1.md` "Speed", main 7f2ffba against this branch on the same 4-core workspace, which is slower today than when the baseline was taken): Scenario I 199.9 s against 209.5 s (1.05x), the big-base skirmish 240.1 s against 249.8 s (1.04x); runs vary by about 5%.
- Unchanged: lane, model tag, waits.

## Amendment (2026-12-18, code, session 3)
What M3-M5 do differently from the steps above:
- **M3 step 4, dragging a ghost:** while the finger is down only the legs up to that ghost are measured; later ghosts wait where they are and are measured again (red if lost) when it lifts. Measuring them each frame needs a new reach field per leg, too slow on a phone.
- **M3 step 1:** a preview of a unit not yet activated shows its Move range only (it showed Move and Dash cells).
- **M4:** a ghost figure is the model's own sprite with the existing `fade` dither at 0.5, not an alpha blend (the sprite material is masked).
- **M5 step 1:** a ghost path is one `Motion.Travel`, not one per leg. Found on the way: a failed Risky roll on the last cell of a leg let the model walk the next leg; it now ends the move there.
- **M5 step 2:** `dragTo` keeps its Move / Dash branches, which only `DragSessionTest` calls now (it checks the snapping rules the ghosts share).
- Unchanged: lane, model tag, waits.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-18T12:46:59-05:00 | 2026-12-18T12:52:33-05:00 | 6m | | part: setup (cut off by an API error) |
| 2 | 2026-12-18T14:50:55-05:00 | 2026-12-18T16:31:01-05:00 | 1h 40m | b15a5d3 (PR) | part: M0, M1, M2; amended; stale check: small drift |
| 3 | 2026-12-18T17:22:22-05:00 | 2026-12-18T18:11:06-05:00 | 48m | 21895ad (PR) | done; amended |

Started 2026-12-18T12:46:59-05:00 · Resolved 2026-12-18T18:11:06-05:00 · Elapsed 5h 24m · Active 2h 34m

## Outcome (2026-12-18)
- **Intent.** Move models as on a real table: no movement cells, the range as a smooth shape, a see-through copy of the model with a line and a ruler, and more copies as waypoints, each with the smaller range that is left.
- **Applied solution.** M0-M2 (PR 44): exact routes, `ReachField`, ghost paths in the engine. M3-M5 (21895ad): `GhostPath` / `GhostPaths` (one path state for both views) and `RangeShape` in `engine/play`, `MoveDraw.kt` for the 2D map and the shared drawing data, `TableRenderer.setRanges` / `setGhosts` and the `HdBoard` overlay for 3D, `Motion.Travel.pts` so the walk follows the drawn line. Details: "MOVE-14: free movement on the screens" in `docs/tabletop-movement-v1.1.md`. Tests: `GhostScreenTest`, `RangeDrawTest`, with `FreeMoveTest`, `ReachFieldTest`, `GhostPathTest` from M0-M2. Quick suite, slow classes and app tests pass.
- **Checked on the Android emulator:** 2D in full (ranges, two ghosts, dragging one, a red one, removing it, confirming). 3D: the range, the line, the lengths and the ruler lie right on raised ground. The emulator does not draw the 3D figures (the same on main before this work), so the see-through 3D figure is not seen yet: 07 "Touch: moving models".
- **Speed.** The runs of session 2 stand (1.05x and 1.04x of main); session 3 did not repeat them, as it changed no route search. The field's build time on the phone is asked for in 07.
- **Left out:** nothing.
