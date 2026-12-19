# Movement and screen fixes: 3D moves, standing on platforms, safe climbing, thumb rotation, screen space (plan)

Written against commit 679b933 (2026-12-13), asked by Christian in the PLAN-CHAIN thread. No code changed. Five items, each can run on its own:
**APP-45** (3D moves too fast and through walls), **MOVE-4** (standing on platforms), **MOVE-5** (safe climbing faces), **APP-46** (rotate the
camera with the thumbs), **APP-47** (the screen-space layout that "took no effect").

---

## APP-45: in 3D, units move too fast and sometimes through walls

### What happens (read on 679b933)
- Your own Move, Dash, Retreat or Charge in 3D: `GameScreen.kt:124-135` waits only a 250 ms beat, then calls `s.skipFx` and sets `play = null`.
  `HdBoardPane` then passes `fx = null`, and `TableRenderer.setMotion` calls `endPlay` (`TableRenderer.kt:144-149`), which replaces the rest of
  the walk with a **straight 300 ms glide from where the standee is to where it ends** (`Glide`, `GLIDE_NS = 300 ms`, `footAt`). That glide
  ignores the path: it cuts across corners and walls, and the whole move takes about 0.55 s whatever its length. That is both symptoms.
  (APP-25 added the beat; APP-39 L2 kept it in 3D and made 2D play its path to the end, but 3D still glides.)
- `Motion.Travel` time is by number of cells, not distance (`InteractiveSession.kt:710`); your own moves are `200 + 90 × cells` ms, so a
  6-cell move is about 1 s at normal pace.
- FLYING moves (the Sorcerer, Levitate): the trail is the straight line of cells (`planTo`, `flyFrom`), and the standee's height is the cell
  under it (`TableSprites.standee`: `board.heightAt(cell)`), so it pops onto each wall and roof it passes over instead of flying over them.
- Two-point Travels (an evade, a forced move, a Charge from a rule at `GameSpecials.kt:364`) are drawn as one straight line from start to end,
  whatever the route.

### Fix
1. **3D keeps playing your move after the beat (`TableRenderer`, `HdBoard`).** The game still gets its next choice after 250 ms, but the
   renderer keeps the `Play` until its own time ends instead of dropping it when `fx` becomes null: `setMotion(null)` marks the play
   "detached" and `footAt` keeps posing along the path to t = 1; `endPlay` with its straight glide is used only when a *new* fx arrives
   before the old one finished, and then it glides along the rest of the path (pose at t, t+..., 1) in 150 ms, not in a straight line. Same
   idea as 2D (`delay(left - beat)`): the engine has already moved the model, so the next choice matches where it will stand.
2. **Walking pace by distance (`InteractiveSession`).** Travel time = `distance in inches × msPerInch` with a floor: about 150 ms/" for your
   own moves (6" ≈ 0.9 s), 260 ms/" for the AI (unchanged feel), Dash × 0.8, Charge × 0.9; distance from the path (diagonal steps 1.41").
   `FxPose.alongPath` then spaces time by segment length, not by segment count, so a long straight run does not race.
3. **Heights along the path (engine `play/FxPose.kt`, the A0 part APP-30 left).** `Pose.lift` follows the standing height between cells (a
   1" step is a ramp, a climb rises straight up at the wall face, a jump arcs, a drop falls), so the standee no longer snaps up and down.
   FLYING: the lift follows a **flight arc** at least 1" above the highest cell under the line, rising at the start and landing at the end.
4. **Two-point Travels follow a route.** When a Travel has only start and end and the straight line crosses an Impassable cell, the pose
   uses the engine's route (`planTo` over the movement search for that base, computed once when the fx is built and stored in `Motion.Travel.path`).
   Engine change: every `Motion.Travel(..., listOf(a, b), ...)` site builds its path with a helper `travelPath(m, a, b)`.

### Tests
- `FxPoseTest`: a FLYING path over a 3" wall never has `lift` below the wall top + 1" while over it; a climb rises only at the wall face;
  time along a path with one 4" segment and four 1" segments is shared 4:1:1:1:1; a two-point Travel across a wall has a path round it.
- `TravelPaceTest` (engine): a 6" Move takes 0.8-1.0 s at normal pace for you, 1.4-1.7 s for the AI.
- Phone (07): move round a wall corner in 3D: the standee walks the path, never through the wall, at the same pace as 2D; the Sorcerer
  flies over a ruin instead of popping onto it.

Size: 1.5 days. `[CODE]` for steps 1-2 (Claude Code on the PC, phone check right after), `[THREAD]` if done with 3-4.

---

## MOVE-4: a model cannot stand on a platform that holds more than half its base

### The rule
Rulebook p.15, Model Placement: a model can be set up "so that part of its base is ... in the air, as long as more than half of the model's
base is on the battlefield or in terrain". So a base hanging over a ledge is legal when more than half of it is on the ledge.

### What the engine does (`Geometry.place`, `Geometry.kt:171-193`)
- The standing height is the height of **the cell under the base's centre**. A 50 mm base (the Sorcerer, 0.98" radius) whose centre is just
  off a platform but with 60% of its area on it is placed at the *lower* height, and the platform cells under it are then a "sheer surface"
  (more than 1" above): refused. With the centre on the platform and 40% off, it is accepted. So the test is "centre on the platform", not
  "more than half on it".
- Standing spots are a ¼" lattice inside the cell (`ClearanceMap.spots`); a spot whose centre is off the platform can never stand on it.
- Pieces whose `Look` is not standable (crate stacks, wrecks, pillars, barrels: `Board.kt:24-27`) refuse any base whose centre is on them,
  even flat-topped crate stacks and wrecks a large base could sit on.

### Fix
1. **Standing height = the level that carries more than half the base.** In `place`, compute the area of the base on each standing height
   under it (`coverage`, already there); the base stands at the height `h` whose cells at `h` (or up to 1" below it, as today) hold more than
   half of it. If no height does, refuse with "more than half in the air". The centre cell must still not be Impassable. Everything else
   (no Impassable cell under the base, nothing more than 1" above `h` under it except trench walls, obstacles) stays as it is.
2. `ModelView` and `TableSprites.standee` take the standing height from the engine (`Placement.height`, stored with `m.at`) instead of the
   cell under the centre, so 2D and 3D draw the model on the ledge it stands on.
3. **Similar cases: a scan.** A slow test `PlacementScanTest` runs over every table the game generates (each table template × a few seeds)
   and every base size used by the data (25, 28, 32, 40, 50, 60 mm and the large ones) and lists every lattice spot where more than half of
   the base is on one level and nothing Impassable is under it, but `place` says no, grouped by reason. The scan's list (expected: platform
   edges, crate-stack and wreck tops, trench lips, 1" steps next to 3" walls) is checked by hand; each reason is either fixed by step 1 or
   written in the plan's Outcome as intended (for example "a base reaching into a wall higher than it" stays refused).
4. Decide with the scan: whether flat-topped `CRATE_STACK` and `WRECK` should be standable. The 2026-12-12 decision (MOVE-3) was "rubble only";
   changing it needs Christian's OK, so the plan asks before step 4 is coded.
5. Movement uses `ClearanceMap.canStop`, built from `place`, so the reach map and the drag ghost pick up the change with no other code.

### Tests
- `BasePlacementTest`: a 50 mm base with 60% on a 3" platform stands at 3"; with 40% on it, at the ground; a 25 mm base on a 1"-wide ledge
  stands; a base touching a wall higher than its level is still refused; trench walls unchanged.
- Re-run `MovementTest`, `DragSessionTest`, `SimTest` and the slow classes (placement feeds everything).
- Phone: the Sorcerer lands on the ledge it could not stand on (Christian's case; send the table and spot if the scan does not find it).

Size: 1-1.5 days. `[THREAD]` (engine-wide effect, needs the slow suite).

---

## MOVE-5: ledges and rugged walls that non-flying models climb safely

### The rule
Rulebook p.19, Climbing & Jumping: "ladders, ramps, ropes, stairs, and other devices meant for climbing ... are treated as Open terrain." So a
wall face with a ladder, rungs or a rugged face is climbed with no Risky roll and no Fall; it still costs its height in movement, and the
model must be able to stand at the top (Model Placement).

### Today
- A climb is any step of more than 1" (`GameMovement.kt:87`, `climbs`): it costs its height and takes a Risky roll (`stepRisk`). Ladders exist
  only as 1"/2" step cells in two ruin pieces (`TerrainPieces.kt:109-125`), which work as stairs but take a cell of floor each.
- No face of a wall can be marked climbable.

### Design
1. **Climbable faces on the board (engine `Board`).** A new `climbable: Set<Edge>` (an `Edge` is a pair of neighbouring cells, stored
   both ways). `climbs(from, to)` stays true (it still costs the height), but `stepRisk` adds no Risky roll and `falls` is false across a
   climbable edge (climbing down a ladder is not a fall). Jumps are unchanged.
2. **Pieces get them (`TerrainPieces.kt`).** Each piece with a level of 2" or more gets at least one climbable face: the ruined buildings and
   L-ruins a ladder on an outer wall, raised ground a rugged slope face, wrecks and crate stacks (if MOVE-4 makes them standable) a ladder
   side. The table generator keeps the rule "every raised level can be reached without a Risky roll" (a check in `MapGeneratorTest`).
3. **Drawing.** 2D: rungs drawn on the edge (`Board.kt` terrain pass). 3D: a ladder or rugged-stone quad on the wall face
   (`TableRenderer` terrain mesh, same atlas as the walls; a generated texture, no new art needed).
4. **The AI** already plans by `stepCost` and `stepRisk`, so it starts using ladders for free; check its route choice in a test.
5. The route shown while dragging marks a climbable face with a ladder icon instead of the Risky die.

### Tests
- `ClimbTest`: a 3" climb over a climbable edge costs 3" and makes no Risky roll; down it, no Falling roll; the same wall elsewhere still
  needs the roll; a model without the movement to clear it cannot start it (Rulebook p.19); FLYING models unaffected.
- `MapGeneratorTest`: every generated table has a safe way up to each level of 2" or more.
- Phone: a Trench Pilgrim walks up a ruin's ladder with no roll; the ladder is visible in 2D and 3D.

Size: 1.5-2 days. `[THREAD]`.

---

## APP-46: rotate the 3D camera with the thumbs

### Today
`HdBoard.kt:189-193` uses `detectTransformGestures { _, pan, zoom, _ -> ... }`: the fourth value, the **rotation** of a two-finger gesture,
is ignored. Turning is only the ⟲ ⟳ buttons on the right (45° steps, `TableCamera.turned`, with a 300 ms swing on `spinDeg`).

### Design
1. **Two-finger twist turns the table.** Use the rotation delta: while the fingers are down, the camera yaw follows the twist freely
   (`spinDeg` accumulates); when they lift, it swings to the nearest 45° step (the existing 300 ms swing), so the 45° views and the compass
   stay as they are. A twist smaller than 12° snaps back (no accidental turns while pinching to zoom).
2. **Two-thumb drag.** Two fingers moving sideways together (both near the bottom corners, the usual landscape grip) turn the table too:
   horizontal movement of the pair's midpoint turns, vertical movement pans (as today). Both gestures live in one `awaitEachGesture` handler
   so a pinch, a twist and a pan cannot fight.
3. **Optional thumb buttons:** an Options switch "Turn buttons at the thumbs" moves ⟲ ⟳ to the bottom left and right corners of the map.
4. Engine part (`TableCamera`, pure, tested): `twisted(deg)` and `settled()` (nearest step and its remaining spin) with `TableCameraTest`
   cases (in `TableViewTest`): 30° twist then release → one step; 10° → back; 100° → two steps; yaw wraps past 360°.

Size: 0.5-0.75 day. `[CODE]`: Claude Code on the PC with live phone testing (a gesture needs the hand on the phone).

### Amendment (2026-12-14, backlog audit; Christian decided)
**Step 3 is dropped.** APP-48 (done) put all camera controls in the upper left at Christian's request, and the bottom of the screen now holds the roll strip (APP-49) and the action bar, so ⟲ ⟳ do not move to the bottom corners and no Options switch is added. Step 1 is done (be3108f); what is left of APP-46 is step 2, the two-thumb drag, with its phone check. Size now about 0.25-0.5 day.

---

## APP-47: the UI still takes too much screen space

### Why the earlier plan "took no effect"
The plan is APP-28 (`docs/plans/2026-12-12-contextual-unit-hud.md`, tactical HUD). Only its **H1** is built (af3c290), and it is behind
**Options > "Tactical HUD (preview)", off by default** (`Settings.kt:33`, `Options.kt:108`). With it off, the game is the old layout: the left
`Sidebar` (0.21 × width, 224-272 dp) and the right `LogPanel` (0.16 × width, 176-224 dp), about half the width on an 800 dp phone, which is
what Christian's screenshot of 2026-12-13 shows. H2-H7 (action bar, prompt sheet and target card, roster rail and roll toast, portrait,
removing the old layout) were never done.

### Plan
1. **Now (small):** turn the tactical HUD on by default and keep the switch for one more release as "Classic panels" (off), so the map fills
   the screen at once. Check the H1 drawer covers every prompt (it shows today's game panel, so nothing is lost).
2. **Then APP-28 H3-H7 in its plan's order** (action bar, prompt sheet and target card, roster rail and roll toast, portrait, remove the old
   layout and the switch). These are already planned and in 03 as APP-28; APP-47 only adds step 1 and the order.
3. **Right panel while H5 is pending:** in the HUD, the roll cards (the right panel in the screenshot) become a toast that shows the last roll
   for 3 s and a ≡ button for the history, instead of a fixed column.
4. Size target from the HUD plan: the map at least 85% of the width in landscape while you act, 100% while the AI plays.

### Tests
- Robolectric smoke test (BUILD-7's job): the game screen opens with the HUD on by default and the map's width is the screen's width.
- Phone: the screenshot's moment (an enemy Risky Dash with Blood Markers to spend) shows the prompt in the drawer and the map full width.

Size: step 1, 0.25 day (`[CODE]`, Claude Code on the PC); steps 2-3 are APP-28's remaining 3-4 days (`[THREAD]`).

---

## Order and where to run
| Item | Size | Where |
|---|---|---|
| APP-47 step 1 (HUD on by default) | 0.25 d | Claude Code on the PC: one switch, check on the phone at once |
| APP-45 steps 1-2 (3D keeps the path, pace by distance) | 0.5 d | Claude Code on the PC: needs the phone to judge the pace |
| APP-46 thumb rotation | 0.5-0.75 d | Claude Code on the PC: gesture work needs the hand on the phone |
| MOVE-4 standing on platforms | 1-1.5 d | new thread: engine-wide, slow suite |
| MOVE-5 safe climbing faces | 1.5-2 d | new thread, after MOVE-4 (both touch placement and pieces) |
| APP-45 steps 3-4 (heights, flight arc, routes) | 1 d | same thread as APP-30's remaining phases |
| APP-47 steps 2-3 (APP-28 H3-H7) | 3-4 d | new thread (APP-28) |

## Proposed backlog items
- **APP-45** [CODE] (bug; then THREAD for steps 3-4): 3D moves follow their path to the end instead of a straight 300 ms glide after the
  250 ms beat; walking pace by distance; heights and flight arcs along the path; two-point Travels routed round walls.
- **MOVE-4** [THREAD] (also SIM): a base stands on the level that holds more than half of it (Rulebook p.15), not the level under its
  centre; `PlacementScanTest` lists every similar refusal on the generated tables; crate-stack and wreck tops need Christian's OK.
- **MOVE-5** [THREAD] (also SIM, after MOVE-4): climbable faces (ladders, rugged walls; Rulebook p.19 Open terrain): no Risky roll, no
  Fall, still cost their height; every raised level reachable safely; drawn in 2D and 3D.
- **APP-46** [CODE]: two-finger twist and two-thumb drag turn the 3D camera, settling on 45° steps; optional turn buttons at the thumbs.
- **APP-47** [CODE] (then APP-28): tactical HUD on by default (the earlier plan was built only as an off-by-default preview), then
  APP-28 H3-H7; roll cards as a toast.
- Plan: `docs/plans/archive/2026-12-13-movement-and-screen-fixes.md`.

## Progress (2026-12-13)
- **APP-47 step 1 done:** the tactical HUD is on by default under a new settings key (an old "off" from the preview does not stick), the Options switch is "Full-screen map (tactical HUD)", and the newest roll shows as a card at the bottom of the map for 3.5 s (plan step 3, the roll toast). Steps 2 (APP-28 H3-H7) left.
- **APP-45 steps 1-2 done:** a cut move keeps walking its path in 3D (`TableRenderer.setMotion`; an Undo stops it at once); `FxPose.alongPath` spaces time by distance (2D too); `travelBase` sets move time by inches walked (yours 100 + 110 ms/", the AI's 700 + 260 ms/", capped at 10"). Steps 3-4 (heights, flight arc, two-point routes) left.
- **APP-46 done in part:** the two-finger twist (`TableCamera.twisted` / `settled`, 12° minimum, nearest 45° step) in a gesture handler that keeps pan and pinch. Left: the two-thumb sideways drag and the thumb-corner buttons (the twist covers the thumbs; the drag would take away the two-finger pan).
- Tests: `MovePaceTest` (pace by distance, travel time, twist settling).
- **MOVE-4 finding:** the Corner ruin's 3" floor cannot hold a 50 mm base (the Sorcerer): the floor is an L of three cells against two walls, so the only spot 0.98" clear of both walls is the lattice point (2.0, 2.0), whose cell is the 0" ground, and the base's height comes from that cell. Three quarters of the base would be on the floor. The engine ties a model's cell to the centre of its base (`ModelState.pos` is `at.cell`) and reads every height from that cell (elevation, sight, climbs, falls, Diving Charge), so step 1 needs a standing cell kept apart from the centre's cell; that is the MOVE-4 thread's main job.
- **APP-45 steps 3-4 done:** `FxPose.travelHeight` (feet follow the ground: 1" steps slope, climbs and drops go straight at the wall face; FLYING arcs `FLY_CLEAR` = 1" over the highest cell crossed), used by `TableRenderer` for the mover; `GameState.travelPath` routes an evade round walls (breadth-first through cells that can be entered); the Flower of Lytos pull animates the cells walked. Tests: `TravelPathTest`.
- **MOVE-4 step 1 done another way:** along a straight ledge, more than half of a base is on the ledge only when its centre is, so the old "centre's cell" rule was right there; it was wrong only in inside corners, where the base must sit with its centre on the corner of the cells. `ClearanceMap.EDGE_SPOTS` (0.99" into a cell, tried only when no lattice spot fits) put that centre on the floor's own cell, so its height is right everywhere without a separate standing height. Tests: `PlatformStandTest` (the Corner ruin case, lattice spots kept where they fit, a straight ledge unchanged). Left: the scan test (step 3) and the crate-stack and wreck tops (step 4, needs Christian's OK).
- **MOVE-5 done (steps 1-3, 5 by the route notes):** `Cell.ladder` / `Canvas.ladder`, `Board.ladders` and `Board.ladderBetween` (either cell of a step more than 1" high carries the ladder); `climbs` and `falls` are false across it, `stepCost` charges the height both ways. Ladders on the Mesa (two short sides), both Ziggurats (each tier, west and east, still point-symmetric) and the Ridge (middle of the front); the ruins, tower and trench already had stairs or ramps. Saved maps keep them (`CellDto.ladder`). Drawn as rungs in 2D and a wooden ladder in 3D (`TableMeshes.ladder`). The AI uses them through `stepCost` / `stepRisk` with no change. Tests: `LadderClimbTest`. Left: a check that every raised level has a safe way up (every piece has one today), the drag route's ladder icon.
- **APP-28 (from APP-47 step 2) H3-H5 done** in the HUD plan: action bar, target card, roster rail (see `docs/03-backlog.md` APP-28).

## Outcome (2026-12-13)
- **APP-45 done** (be3108f, 84a5e81): 3D moves walk their whole path at one pace (yours 100 + 110 ms per inch, the AI’s 700 + 260 ms per inch, capped at 10"), feet follow the ground, climbs and drops at the wall face, FLYING arcs over walls, evades routed round walls. Phone test: 07 "APP-45".
- Still open in this plan: MOVE-4 (crate-stack and wreck tops need Christian’s OK; the scan test), MOVE-5 (the "every level has a safe way up" check, the drag-route ladder icon), APP-46 (two-thumb drag, thumb buttons), APP-47 step 2 continues as APP-28 H6-H7.

## Amendment (2026-12-17, code)
**Recommended model:** APP-46 [Sonnet], MOVE-4 [Opus], MOVE-5 [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (MOVE-4)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:55:28-05:00 | 2026-12-15T05:21:50-05:00 | 26m | d366ece | done |

Started 2026-12-15T04:55:28-05:00 · Resolved 2026-12-15T05:21:50-05:00 · Elapsed 26m · Active 26m

## Outcome (2026-12-15): MOVE-4
- **Intent:** find every place where the Rulebook (p.15) lets a base stand and the game refuses.
- **Applied solution (d366ece):** `PlacementScanTest` (slow suite) checks every table, five base sizes and every quarter inch. Apart from obstacles, the only refusal left is a 60mm base on the Corner ruin's small floor and at a few spots of two tower tops (MOVE-6, finding). Nothing else needed a code change: 84a5e81 had already fixed the ledges.
- **Intended refusals:** sandbags, hedges, barrels, crates, stone walls and pillars are not stood on (MOVE-3).
- **Left for Christian:** crate-stack and wreck tops (MOVE-7, finding). **Phone test:** none.

## Execution log (MOVE-5)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:55:28-05:00 | 2026-12-15T05:21:50-05:00 | 26m | d366ece | done |

Started 2026-12-15T04:55:28-05:00 · Resolved 2026-12-15T05:21:50-05:00 · Elapsed 26m · Active 26m

## Outcome (2026-12-15): MOVE-5
- **Intent:** every raised level has a safe way up, and the route shows where a ladder is used.
- **Applied solution (d366ece):** the scan passes on all tables with no change to the pieces: each level of 2" or more can be reached without a Climb. A route or a dragged ghost shows a small ladder where it goes up or down one, in 2D and 3D.
- **Tests:** `PlacementScanTest`, `LadderClimbTest`; full run: 1664 engine tests (quick and slow) and the app tests, 0 failed. **Phone test:** none.

## Execution log (APP-46)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:55:28-05:00 | 2026-12-15T05:21:50-05:00 | 26m | d366ece | done (Opus, tagged Sonnet) |

Started 2026-12-15T04:55:28-05:00 · Resolved 2026-12-15T05:21:50-05:00 · Elapsed 26m · Active 26m

## Outcome (2026-12-15): APP-46
- **Intent:** turn the 3D camera with both thumbs without letting go of the phone.
- **Applied solution (d366ece):** one thumb in the left third and one in the right third, both in the lower half of the screen, dragged sideways together turn the table: half a turn for the whole width, then it settles on the nearest 45 degrees. Up and down still pans. Two fingers anywhere else pan, pinch and twist as before.
- **Choice made while Christian was away:** the gesture needs both thumbs in those areas, so a normal two-finger pan never turns the table.
- **Tests:** `MovePaceTest` (grip areas and angle). **Phone test:** 07, Touch: moving models, step 6.
