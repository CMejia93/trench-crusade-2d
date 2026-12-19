# MOVE-2: put a model down anywhere on the ¼" lattice, not only on one spot per cell (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM (engine `sim/`, `play/`), then APP (ghost base).
Backlog: "if wanted". MOVE-3 is done (0e7866b): reuse its `ClearanceMap.passesBetween(from, to)` and `Board.standableAt` / `Look.standable` for the last leg to a point. Checked again 2026-12-13 against 71a9dd9 (after the overnight run).

## Today (`docs/tabletop-movement-v1.1.md`)
- Bases stand at real points (`ModelState.at: Pt`, ¼" `Geometry.LATTICE`), but **actions are cell based**: `Action.Move(to: Pos)`,
  `Dash(to)`, `Retreat(to)`, `Deploy(cell)`. The engine puts the base on the cell's **best spot**: `GameState.standAt` (nearest the cell
  centre where it fits, or leaning toward a point for a charge).
- Each cell has 16 lattice spots (`ClearanceMap.SPOTS`), but the player can only pick the cell, so the ghost base jumps about 1" at a time.
  In tabletop terms the player cannot "nudge it a bit left" to get into contact with a wall for Cover, stay exactly 1" away, or line up
  behind a piece.

## Design
1. **Actions take an optional point:** `Move(to: Pos, at: Pt? = null)`, same for `Dash`, `Retreat`, `Deploy`. `at` must lie in cell `to`
   (or the base's spot rule picks it if null, so the AI and every existing caller are unchanged).
2. **Reach of a point:** the search is per cell and gives the route to the cell's spot. For a point `p` in cell `c`: legal if
   `canStop(p)`, no base overlap, and **route length to `p` ≤ allowance**, where the route is the cell's route with its last leg re-aimed at
   `p` (`last vertex → p`, clearance checked along the leg with MOVE-3's segment test, the same sampling `passesBetween` uses). `GameState.reachAt(m, p, mode): Double?`
   (length or null). One function used by validation, the ghost and the ruler.
3. **Snap:** `InteractiveSession.snapMove(m, pt)` → the nearest legal lattice point to a finger position (search the lattice spots of the
   touched cell and its neighbours: at most 9 × 16 = 144 checks, each a disc test, fine per drag frame at 60 Hz… throttle to every 30 ms).
4. **Ghost and ruler (app):** dragging moves the ghost in ¼" steps; the ruler reads the route length to the point. Tap-to-place keeps the
   cell behaviour (tap = best spot of the cell); fine placement is by drag. "Picked up" mode (MOVE-1) works the same.
5. **Undo, replay, saves:** `Step` records carry `at`; old records without it replay as today.
6. **AI:** unchanged (cell centres + contact points around enemies, as the movement doc says). Optionally later: let the AI also try the
   point in contact with the nearest cover piece.
7. **Measuring rules:** everything already measures from `at` (`gapIn`, `within`, `contact`…), so 1"-rules, Cover contact and charges follow.

## Tests
- `FineSpotTest`: (1) a Move to a point in a cell 4.75" away with 5" allowance is legal, 5.25" is not; (2) a base can be put flush against a
  wall at a ¼" spot that is not the cell's best spot, and gains Cover from it (`Sight.cover`, Rulebook p.19); (3) a point overlapping another
  base is refused; (4) `Move(to)` without `at` behaves exactly as today (seeded game comparison); (5) Undo restores the exact point.
- `DragSessionTest`: snapping returns lattice points, never an illegal one.
- Slow classes (the AI paths must not change), `FullGameStressTest`.

## Size
Engine 1.5 days; session + app 1 day. `[THREAD]`.

## Proposed backlog change
- **MOVE-2** [THREAD] (MOVE-3 done): optional `at: Pt` on Move/Dash/Retreat/Deploy, `reachAt` for a point, ¼" ghost snapping while
  dragging; AI unchanged: `docs/plans/archive/2026-12-13-move-2-finer-standing-spots.md`.

## Outcome (2026-12-13)
Done. Move and Dash earlier (see fixed-bugs); Retreat and Deploy now: `Action.Retreat(to, at)`, checked by `retreatPointOk` (the base fits, more than 1" from every enemy), the drag snaps a Retreat to the nearest such ¼" point; `DeployChoice.Place(model, at, pt)` and `InteractiveSession.deploy(model, at, pt)` put a deployed base on its point (`canStandAt`), Rapid Redeployment too. Tests: `FineSpotRetreatDeployTest`, the snapping check in `DragSessionTest`. AI unchanged. Not done: a drag gesture for deployment in the app (APP-57, a finding).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
