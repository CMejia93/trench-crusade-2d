# Tabletop movement and measuring (free positions, base-to-base): plan

Status: Phase 0 delivered (ee14c50). Christian answered the open questions on 2026-12-12: every recommendation accepted (see "Decisions"). P1 in progress.
Starter prompt: `prompts/2026-12-12-tabletop-movement-prompt.md` in the project files. Every later phase starts by reading this file.

## The problem

Models stand on 1" cells, always on the cell centre (`ModelState.pos: Pos`). A base is a disc of radius mm/50.8" (`Sizes.radiusIn`). Anything over 25 mm overhangs its cell: a 32 mm base by 0.13", a 50 mm base by 0.48" and a 60 mm base by 0.68" on every side. `walkable`/`board.passable` look only at the centre cell, and `crowded` looks only at other models. So nothing stops a base from overlapping a wall, a column or a cell 3" higher. The flat 2D map hid this; the HD-2D view (`TableSprites.standee`) draws the picture at the cell centre, so it clips into the terrain.

The measuring is also off the tabletop rules in two ways:
- **Chebyshev distances.** `cheb()` counts a diagonal step as 1", so a 6" Move covers 6 diagonal cells, 8.5" in real distance. The same applies to every range, aura and "within".
- **Centre to centre.** Almost every "within N" check is `cheb(a.pos, b.pos) <= N` between centres. The Rulebook measures from base edge to base edge (p.15), so for two 25 mm models every aura, range and "within" is about 1" short, and more for big bases. Only contact and engagement (`near`/`touch`/`clearance`) and cover (`targetInCover`) use the base size, and they round it to the grid.

## Inventory (from `tools/grep.sh` on 7dd60ee)

Totals in `engine/src/main` and `app/src/main`: 158 `cheb(`, about 349 `.pos`, 138 `: Pos` parameters, 54 `Set<Pos>`, 42 `hasLos(`, 66 `near(`, 21 `touch(`, 16 `crowded(`, 12 `clearance(`. Tests: about 209 `Pos(` (MapGeneratorTest 29 and MapsTest 26 are terrain, not models; then HereticLegionsSimTest 17, AllyMovementTest 15, SkirmisherTest 13, ChargeWrapTest 11, CourtTest 10, ScenarioTest 8, TerrainViewTest 7, NoMansLandTest 6, TableViewTest 6, TakwinArmTest 5) and 31 `cheb(`.

Per file (cheb / near / touch / crowded / clearance / ring / occupied / walkable / hasLos / targetInCover):

| File | cheb | near | touch | crowded | clearance | ring | occupied | walkable | hasLos | cover |
|---|---|---|---|---|---|---|---|---|---|---|
| GameAttacks | 25 | 14 | 0 | 0 | 1 | 0 | 2 | 2 | 4 | 1 |
| GameSpecials | 30 | 14 | 2 | 1 | 0 | 0 | 0 | 4 | 8 | 0 |
| GameTurns | 22 | 11 | 3 | 0 | 1 | 1 | 0 | 3 | 7 | 1 |
| GameMovement | 16 | 6 | 15 | 13 | 2 | 1 | 3 | 4 | 3 | 0 |
| GameFactions | 14 | 6 | 0 | 1 | 1 | 0 | 0 | 0 | 0 | 0 |
| GamePreviews | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 6 | 0 |
| Ai | 10 | 2 | 0 | 0 | 2 | 0 | 0 | 0 | 5 | 0 |
| Deployment | 8 (own copy of `cheb`) | 0 | 0 | 1 | 0 | 0 | 6 | 0 | 1 | 0 |
| GameState | 5 | 2 | 1 | 1 | 4 | 1 | 1 | 0 | 1 | 0 |
| InteractiveSession | 5 | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 0 |
| Board | 2 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 1 | 1 |
| TerminalPlayer | 1 | | | | | | | | | |
| MapGenerator, MapValidator | 9, 1 | | | | | | | | 0, 4 | 0, 2 |
| HdBoard (app) | | | | | | 4 | | | | |
| GameScreen (app) | `Sizes.covers` x7 (taps on a base) | | | | | | | | | |

MapGenerator, MapValidator and TerrainPieces measure terrain against terrain. They stay on cells and are out of scope.

### The `cheb(` calls by kind (`file:line`)

- **Contact, engagement and placement** (base-aware today, rounded to cells): GameState 315 `near`, 317 `touch`, 320 `crowded`; GameMovement 481 `overlapsModel`; GameAttacks 86 (shooting into melee: friends within 1" of the target); GameFactions 240 `nearAltar`.
- **Weapon range, Long Range, point targets** (centre to centre): GameAttacks 66, 178, 196, 222, 450; GamePreviews 145, 163, 174, 477; GameSpecials 148, 422, 425, 435, 448, 461, 463, 464; GameTurns 113, 318; InteractiveSession 570, 843. Log text only: GameAttacks 170, 245, 287; InteractiveSession 689, 862; TerminalPlayer 79.
- **Charge declaration 12", nearest-enemy rules** (Charge of Hatred, Call of the Flesh lure): GameMovement 238, 321, 406, 407; GamePreviews 38, 39; GameSpecials 145, 154; GameTurns 287, 292, 297, 341, 345, 346, 353, 354, 362, 364, 365; Ai 245, 246, 247, 291, 293; InteractiveSession 573.
- **Auras and "within N"** (centre to centre): GameAttacks 21, 24, 73, 77, 94, 99, 100, 102, 111, 140, 546, 668; GameFactions 16, 18, 20, 25, 56, 91, 99, 125, 165; GameSpecials 158, 159, 160, 161, 162, 174, 189, 426, 428, 477; GameState 325 (Musical Instrument 4"), 331; GameTurns 139, 141, 150, 177, 219, 239; GamePreviews 179; GameMovement 88 (Daemonium Meridianum makes ground Difficult within 6").
- **Mines, markers, trench sections** (cell within 1"): GameMovement 313, 597; GamePreviews 28; GameTurns 259.
- **Areas: BLAST, SCATTER, Blow Back, pulls**: GameAttacks 256 (BLAST radius), 266 (scatter ring), 294; GamePreviews 132, 133 (stray targets); GameMovement 544 (push over a ledge), 567 (Blow Back log); GameFactions 99, 102, 103, 104 (Lanx pull towards the carrier).
- **Deployment**: Deployment 104, 113, 125, 131, 132 (INFILTRATOR 8", Survey the Land 16"), 137, 150; GameTurns 102 (redeploy nearest free cell); GameSpecials 550, 564; GameFactions 260 (Altar anchor).
- **Ordering and AI heuristics only** (a nearest-first sort or a score; no rule depends on the exact value): GameMovement 31, 227, 228, 342, 344, 346; GameSpecials 112, 113, 234, 443, 444, 445, 452, 454; GameTurns 485; Ai 69, 89, 211, 219, 300.
- **Cover reach**: Board 218 (`targetInCover`: a cover cell within the base's reach of the target).

Other cell-bound pieces: `GameMovement.dijkstra/stepCost/climbs/falls/trenchWall/flightSearch/moveSearch/retreatSearch/chargeSearch/chargeWraps/evadeCells/walkSteps/forcedStep/blowBack/pushOverLedge`, `Plan(cells, cum: List<Int>)`, `moveAllowance` (Int: `moveStat(m) / 2` drops the half inch), `Board.hasLos/line/between/targetInCover`, `objectiveHolders` (`it.pos in board.objectiveArea(o)`), the `Action.Move/Retreat/Dash(to: Pos)` and `Shoot(at: Pos)` actions, the `InteractiveSession` view (`moveCells`, `dashCells`, `retreatCells`, `routeFor(to: Pos)`, `ModelView.pos`, `Deploy.zones`), `TableSprites.standee(pos: Pos)`, `TableCamera.pick` (returns a cell) and `GameScreen.covers`.

## Rulebook (V1.1 Digital Rulebook) against the engine today

| Rule (page) | Engine today | With free positions |
|---|---|---|
| Measure from the base (p.15) | Centre to centre, Chebyshev | Edge to edge: centre distance minus both radii, Euclidean |
| "In contact": any part of the models or bases touch (p.15) | `cheb <= clearance` (rounded; up to ~1/3" overlap allowed) | Edge distance ≤ ε (ε = 0.01") |
| "Within": nearest points ≤ distance (p.15) | `cheb(centres) <= N` | Edge distance ≤ N |
| Line of Sight to any part of the target model, not its base, hands, feet or kit; 360° (p.15) | Bresenham cell line, an eye 1.5" over each cell, centre to centre | Rays from the attacker's eye to sample points on the target's body, through the height grid |
| A point is 1 mm across and high (p.15) | A cell | A point (`Pt`) at ground height |
| Placement: no overlap with Impassable terrain or another base; more than half the base on the battlefield or terrain (p.15) | Centre cell passable; model overlap rounded | Disc against the terrain cells and other discs (see "Standing height") |
| Fractions kept for distances (p.15) | `moveStat(m) / 2` is Int division | Hundredths of an inch keep the .5 |
| Pre-measuring at any time (p.16) | UI shows cells | UI ruler in inches |
| Move up to the Movement Characteristic, any path (p.17) | Dijkstra, diagonal step = 1" | Path length in real inches |
| Move across a friend only with enough movement to clear it (p.17) | Pass through friends, never stop on one | The same, with discs |
| A Move cannot go within 1" of an enemy (p.17) | `touch` against enemies, rounded | Edge distance > 1" along the whole path |
| Starting within 1": stay within 1" of each such enemy, or retreat (p.17) | Checked on cells | Checked along the path |
| No part of the base ends further from the start than the Movement (p.17) | Implied by the path cost | Centre displacement ≤ Movement (a translation moves every point equally), plus path length ≤ Movement |
| Charge: target visible and within 12" (p.17, p.18) | `cheb <= 12` and `hasLos` (centres) | Edge distance ≤ 12" and the new LoS |
| Interposing enemies: route within 1" of another enemy (p.18) | `touch` on route cells | Minimum edge distance along the route ≤ 1" |
| Charge Bonus D6, Movement up to 12" (p.18) | Yes | Same, in inches |
| Shortest route straight towards the target; jump, climb or Dangerous optional if the detour is as short as possible; stop at base contact unless carrying on keeps contact (p.18) | Dijkstra to the nearest touching cell, no climbs, falls or Dangerous; `chargeWraps` for carrying on | Any-angle shortest path to the contact circle; wrap = an arc around the target at contact distance |
| Retreat ends more than 1" from all enemies; free strikes when leaving 1" (p.18) | Cells | Edge distances along the path; the free strike happens at the exact point where it crosses 1" |
| Cover: on or in contact with a piece at least ½" high and at least as wide as the base, which partially blocks LoS (p.19) | `targetInCover`: a cover cell on the line within the base's reach, run of cover across the line ≥ base width | Same piece test with real contact, plus partial LoS from the ray samples (see question 3) |
| "In" terrain: more than half the base inside the boundary (p.19) | Centre cell | Area of the disc over the terrain cells (> 50%) |
| Openings: pass if at least half the base wide; cannot finish in one narrower than the base (p.19) | One cell is always wide enough | Path clearance with radius/2; stopping clearance with the full radius |
| Up to 1" high, and trench walls up to 3", are Open terrain (p.19) | `climbs`: step > 1" and not a trench wall | Same, per base |
| Climbing a sheer surface: Risky, enough movement to clear it, placement on top is free (p.19) | `stepCost` = height; Risky in `walkSteps` | Same, and the base must fit on top |
| Jumping over gaps: at least 1" deep, base-wide, at most half the Movement, Risky; height added if the far side is higher (p.20) | Not simulated | P3b (see question 5) |
| Jumping down is free; 3" or more is Falling (p.20) | `falls` | Same |
| Falling: straight down; +1 INJURY DICE per 3" (p.20) | `fallInjury` | Same |
| Range: closest base point to closest base point (p.20) | `cheb(centres) <= range` | Edge distance ≤ range |
| Short/Long Range: half the range (p.21) | `cheb * 2 > range` | Edge distance × 2 > range |
| Elevated +1 DICE: 3" higher, using the bases (p.21) | Cell heights | Standing heights |
| Diving Charge: jump down 3" or more and land within 1" (p.22) | `chargeSearch(dive)` | Same on the new path |
| BLAST: radius includes height, from the centre of the target's base (or the point) to the closest point of the other base (p.24) | `cheb(it.pos, c) <= radius` + LoS from the point | 3D distance from the centre point to the other disc |
| DIFFICULT: each 1" counts as 2" (p.25) | Per cell entered | Length inside Difficult cells counted twice |
| DANGEROUS: Risky on entering or Activating in it (p.25) | Cell entered | "In" = more than half the base (p.19), or the first touch? (question 8) |
| FLYING: path through the air; must end on the battlefield or terrain, never Impassable (p.25) | Straight line, Chebyshev | Straight line, Euclidean |
| IMPASSABLE: cannot move onto or across (p.26) | `passable` on the centre cell | The disc never overlaps it |
| MINED: on contact with the Marker or piece (p.26) | Cell within 1 | Disc against the marker or the piece's cells |
| INFILTRATOR: out of LoS of all enemies and at least 8" away (p.26) | `cheb >= 8`, `hasLos` | Edge distance ≥ 8", new LoS |
| Deployment zone: models set up wholly within it (p.77) | The centre cell in the zone | The whole disc inside the zone cells |
| Objectives: "within 1" of one or more of their models" (p.80) and "control" | `pos in objectiveArea(o)` | Edge distance to the objective marker or piece; each scenario's text is checked in P2 |

## Design proposal (recommended options)

### a. Position type
Recommended: **fixed point in hundredths of an inch**, `data class Pt(val x: Int, val y: Int)`, with `Pt.cell: Pos` (floor of /100). A 48" table is 4,800 units; squares fit in a `Long`. It gives exact equality and hashing for sets, routes and replay tests, deterministic logs and no floating-point drift across many simulated games. Distances come back as `Double` inches; rules compare with a 0.01" tolerance. `Pos` stays for terrain cells (`Board` is untouched). `ModelState.pos` becomes a `Pt`, and `ModelState.cell` gives the cell under the centre for terrain lookups. Doubles would also work, but tests that pin exact positions get fragile.

### b. Geometry core (`sim/Geometry.kt`, pure functions)
- `Base(centre: Pt, radiusIn)`; `edgeDistance(a, b) = max(0, |ca − cb| − ra − rb)`; `inContact` (≤ ε); `within(a, b, n)`; `engaged` (≤ 1").
- `discCells(base)`: the cells the disc overlaps, with the area fraction of each (for "in" terrain and "more than half on the battlefield").
- **Standing height** (question 2). Recommended: a model stands at the height of the cell under its centre. Its disc may hang over lower cells, as long as more than half of its area is at that height or within 1" below it (p.15). It may never overlap a cell more than 1" **above** its standing height (a sheer face or a wall), except a trench wall up to 3", and never a `WALL` or piece cell. This last rule is the one that stops the clipping.
- Distance between a model and a point or a set of cells (objectives, mines, markers, BLAST centres).

### c. Movement and paths
- Recommended: **any-angle Theta\* over a ¼" lattice** (a 37×37 table is 148×148 = about 22,000 nodes). Edges have Euclidean length; Difficult cells count their part of a segment twice; a sheer step costs its height and carries the Risky roll, as `stepCost` does now.
- **Clearance maps** built once per board and cached: for each of the 5 base radii in the data (25, 30/32, 40, 50, 60 mm) and each standing height, whether a disc fits at each lattice node. A moving model passes with radius/2 (openings, p.19) and stops only where the full radius fits. Rebuilt only when pieces, smoke or fire change. Other models are checked per node against their discs.
- Enemies: a Move keeps the edge distance above 1" along the whole path. A model that starts engaged keeps within 1" of each starting enemy, or Retreats. Friends: pass through, never stop overlapping.
- FLYING: a straight line, Euclidean; the end must be a legal placement. Under a roof or a floor it goes level to an opening first (MOVE-26, `Flights.kt`).
- Destinations for the AI and the odds: they cannot try every point. Candidates are the reachable 1" lattice (cell centres, the same count as today), plus contact points around each enemy in reach (12 angles at contact distance), plus points against cover pieces. The AI does about the same amount of work as today; the extra cost is in the path search and the distance maths.
- `Plan` becomes a polyline of `Pt` with cumulative inches (`Double`). `walkSteps` replays it segment by segment, so mines, Dangerous terrain, free strikes and falls happen at the right point.

### d. Charges
- Goal: the contact circle around the target (centre distance = ra + rb). Theta\* to the nearest reachable point of it. Climbing, jumping down and Dangerous ground stay out unless the route through them is shorter (p.18; the engine excludes them today; keep that for P3 and list it).
- Interposing: the route's minimum edge distance to another enemy is at most 1". Wrap: points on the contact circle reachable along the arc within the spare movement, within 1" of another enemy (`chargeWraps`).
- Diving Charge, SKIRMISHER evade (D3", ends more than 1" from all enemies) and Charge of Hatred keep their logic on the new distances.

### e. Line of Sight and cover
- **Body heights** (question 4). Recommended: use the HD-2D picture's height (`TableSprites.size`), so what the player sees is what the engine uses: about 1.4" for 25 mm, 1.8" for 32 mm, 2.3" for 40 mm, 2.25" for 50 mm and 2.7" for 60 mm. The eye is at 90% of that height.
- Rays from the eye to 9 points on the target's body: centre and both sides (± radius, across the line), at the bottom, middle and top. Each ray is walked through the height grid with a 3D DDA. `WALL` blocks; `BLOCKER` and raised ground block below their top; smoke blocks; cover obstacles do not block (as today).
- Seen = at least one ray is clear. Partial = some rays are blocked.
- Cover (question 3). Recommended: the book's own test. The target is on or in contact with a piece at least ½" high and as wide as its base (today's `coverWidth`, with real contact), **and** LoS is partial.
- Elevated: standing heights differ by 3" or more. BLAST: the 3D distance from the centre point to the other disc, plus LoS from the point.

### f. Placement
- Deployment: the whole disc inside the zone's cells (p.77). INFILTRATOR: edge distance ≥ 8" from every enemy, out of their LoS. Survey the Land 16" and Guardian 12" the same way.
- Objectives: per the scenario text (P2 lists each scenario's wording); "within 1" of their models" uses edge distance to the marker.
- Mines: the disc touching the marker or the piece's cells. Altar of Torment: the same. Blow Back and forced moves: move the centre along the direction and stop at the first point where the disc would overlap terrain or another base (then the existing ledge/fall rules).

### g. Interaction (2D map and HD-2D)
- The engine's view model gives the UI: the reach region as a mask on the ¼" lattice (Move, Dash, Retreat, Deploy) and its outline as polygons; `routeFor(pt)` (the polyline and its length); `snap(pt)` (the nearest legal point); and each model's `Pt` and radius.
- Move by dragging a ghost base. It snaps to the nearest legal point and shows a ruler with the path length ("5.6 of 8"); lift to confirm, or tap Confirm. A tap on a model hits its disc (or the picture in 3D).
- 2D: shade the region and draw its edge instead of cells. 3D: lay the region on the table as a mesh or a texture. That part waits for the HD-2D conversation's work to merge.
- Fx (`FxDraw`) and the camera follow use `Pt` in inches instead of cell centres.

### h. The old grid mode
Recommended: **drop it** once P3 lands. Keep `baseSizes` only until then: the odds should match the tabletop, and keeping two geometries doubles the tests. Done in P6: the switch is gone from the engine, the session, the match setup and the options.

### i. Speed
Baseline: see "Speed" below. Budget: no worse than 2× slower in games per second. Caches: clearance maps per board; edge distances per pair, per activation (invalidated when anyone moves); LoS per pair of `Pt`s within an activation; the reach search per model and activation, shared by the AI, the previews and the UI.

## Phases (rough size in conversation-days)

| Phase | What | Size | Tests that change |
|---|---|---|---|
| P1 | Geometry core: `Pt`, `Base`, edge distance, contact, discs over cells, standing height, clearance maps. Pure functions with tests from the book's examples (9" halved to 4.5", a 60 mm base through a 30 mm gap, a 6" mover jumping a 3" gap, range between base edges, BLAST with height). No behaviour change. | 2–3 | New ones only |
| P2 | Measuring: every range, within, aura, charge-12", contact and engagement call goes through the core, with models still on cell centres (`Pt` = centre of the cell). Removes `cheb` from rules; keeps `crowded` as today. | 3–4 | Expectations where Chebyshev diagonals and centre-to-centre become edge-to-edge inches. Notable: auras and ranges reach about 1" further for 25 mm pairs; two 32 mm models two cells apart in a straight line become engaged (edge 0.74"). Each one goes in "Changed expectations" |
| P3 | Free positions and movement: `ModelState.pos: Pt`, Theta\*, Move/Dash/Retreat/Charge/wrap/evade, forced moves, climbing, falling, FLYING, deployment, AI candidate points, `Action`s with `Pt`. P3b: Jumping over gaps (new). | 6–9 | Every test that places or moves models on cells (AllyMovement, Skirmisher, ChargeWrap, HereticLegionsSim, NoMansLand, Court...): converted with a `cellPt(x, y)` helper |
| P4 | LoS and cover from body sample points; Elevated and BLAST on standing heights. | 3–4 | LoS and cover tests, MapValidator LoS checks stay cell-based |
| P5 | UI: 2D map first (drag, ruler, region, discs, Fx in inches), then HD-2D (after the other conversation merges: `TableSprites.standee(pt)`, picking a point, region on the table). | 5–7 | TableViewTest, TerrainViewTest, app compile |
| P6 | Speed and AI tuning, full suites, the slow classes, docs, fixed-bugs entry. | 2–3 | Sim balance tests if any shift |

Total: about 21–30 conversation-days. P1 and P2 are engine-only and can run alongside the HD-2D work.

## Speed

Measured on 7dd60ee in the cloud workspace (`gradle :engine:run`, 1,000 games each):
- Sultanate (Yüzbaşı, 2 Janissaries, 2 Azeb Skirmishers) against New Antioch (Lieutenant, 4 Yeomen), Scenario I: 1,000 games in 122.0 s, **8 games/s**.
- Court (Praetor, Yoke Fiend, 2 Wretched, Brazen Bull) against Sultanate (Yüzbaşı, 2 Janissaries, Azeb Skirmisher, Anchorite Shrine), skirmish: 1,000 games in 102.9 s, **9 games/s** (this one has 50 mm and 60 mm bases).
- Workspace with 4 cores; `gradle -q :engine:run --args="..."`. Repeat these two runs after each phase, on the same kind of workspace.

## Open questions (answers decide P1)

1. Position unit: fixed point in hundredths of an inch (recommended) or `Double` inches?
2. Standing height when a base spans cells of different heights: the rule in "b" (recommended)?
3. Cover: the book's test, a piece in contact as wide as the base **and** partial LoS (recommended)? Or keep today's piece-only test with real contact?
4. Body heights for LoS: from the HD-2D picture sizes per base (recommended), or one 1.5" eye for everyone as today?
5. Jumping over gaps (p.20) is not simulated today: add it in P3b (recommended), or leave it out?
6. Drop the old grid mode after P3 (recommended), or keep it as an option?
7. Moving in the UI: drag a ghost base with a ruler and snapping (recommended), or tap a point?
8. Dangerous terrain trigger: when more than half the base is in it ("in" terrain, p.19; recommended), or on the first touch?
9. Speed budget: no worse than 2× slower than today (recommended)?

## Decisions (Christian, 2026-12-12)

1. Positions are fixed point in hundredths of an inch (`Pt`).
2. Standing height: the cell under the centre; the base may hang over lower ground with more than half supported, and never overlaps a cell more than 1" above (trench walls up to 3" excepted).
3. Cover: a piece in contact, at least 1/2" high and as wide as the base, **and** partial Line of Sight.
4. Body heights for Line of Sight follow the HD-2D picture heights per base size (`Geometry.bodyHeight`, kept equal to `TableSprites.size` by a test).
5. Jumping over gaps is added in P3.
6. The old grid mode goes after P3.
7. Moving in the UI: drag a ghost base, with a ruler and snapping.
8. Dangerous terrain triggers when more than half the base is in it ("in" terrain, p.19).
9. Speed budget: no worse than 2x slower than the baseline.

## P1: geometry core (delivered)

`sim/Geometry.kt`, tests in `GeometryTest` (18, each citing its Rulebook page). Nothing in the game uses it yet, so no behaviour changed (quick suite 1,114 and the slow classes pass unchanged).
- `Pt(x, y)`: hundredths of an inch; `Pt.cell`, `Pt.centreOf(cell)`, `distTo` (Euclidean inches).
- `Geometry`: `radius(mm)`, `bodyHeight(mm)`/`eyeHeight(mm)` (equal to `TableSprites.size`, checked by a test), `edgeDistance`, `gap`, `inContact`, `within`, `engaged`, `pointToBase`, `blastDistance` (with height), `coverage` (area of a base over each cell), `overlaps`/`overlapped`, `inCells`/`fractionIn` ("in" terrain, more than half), `place` (standing height and the placement rules of decision 2, plus wholly on the table), `canPass`/`canStop` (openings), `canJump` (p.20), `halve` (fractions, p.15).
- `ClearanceMap(board, mm)`: `canStop`/`canPass` on a 1/4" lattice that includes every cell centre, `snap`. Building the five maps (25, 32, 40, 50, 60 mm) for a 36x36 `Board.fields(dense, trenches)` takes about 30 ms once warm (75 ms cold). That is about a quarter of one simulated game today (about 110 ms), so P3 must cache them on the `Board` (lazily per base size: games of a batch share one board), not per game.
- Choices made in P1 that P2/P3 rely on: a base must lie wholly on the table (the p.15 "in the air" allowance is read as ledges and drops, not the table edge); a base may touch a wall face but not reach into it by more than 0.01"; "in" terrain needs more than half the area plus 0.1% (exactly half is not "in").

## P2: measuring base to base (delivered)

Models still stand on cell centres; every rule distance between models now goes through `Geometry`:
- `GameState`: `rad(m)`, `standing(p)`, `gapIn(a, pa, b, pb)` (edge to edge, **height included**: two models 0.5" apart across a 3" cliff are 3.04" apart), `apart`, `within`, `withinAt`, `toPoint` (base to a point), `toCell` (base to a terrain cell), `blastReach` (BLAST, p.24, with height), `inch` (log text), `contact` (base contact on the grid, the old `clearance` test).
- `near`/`touch` = within 1" between the bases (pp.17-18). `crowded`, `overlapsModel` and `nearAltar` keep the grid's `clearance` (placement is P3).
- Converted: every aura and "within N" (GameAttacks, GameFactions, GameSpecials, GameTurns, GameState, GamePreviews), weapon range and Long Range (model and point targets), shooting into melee (friends within 1" of the target), charge declaration 12", Charge of Hatred's closest enemy, Enhanced Bullets, Undo Creation's 12" to the piece, Daemonium Meridianum, INFILTRATOR 8" / Flanking 8" / Survey the Land 16" / Hallucinogen Disguise, the AI's range and charge-reach checks, the Session's shoot and charge lists and the distances it shows.
- **Charges** (p.18): the route goes into base contact (`contact`, as before), but the charge succeeds as soon as it ends within 1" of the target. `Plan.need` is the movement to get within 1"; `chargeChance`, the previews, the AI and the Session's "need" use it. Wrapping round the target still needs base contact.
- **Tormentor Chain** (p.36): drags the target "as close as possible", so into base contact (`contact`), not just within 1".
- Left on the grid on purpose (P3/P4): mines and markers, trench-raid sections, objectives, Blow Back, Lanx pull steps, flame lines, Left Hand Path and Goetic Portal points, evade cell choice, AI scoring heuristics, `targetInCover`, Line of Sight, Elevated (+1 DICE still compares ground heights).
- The Session's `Option.distance` stays whole inches (rounded) until the UI phase.

Speed after P2 (same two runs as the baseline): Scenario I 98.6 s (10 games/s, was 8), the big-base skirmish 137.4 s (7 games/s, was 9): 1.34x slower at worst, inside the 2x budget.

## P3a + P3b: bases on real points, movement in hundredths (delivered)

Placement alone (P3a) could not ship with models on cell centres: a 32 mm base (radius 0.63") on a cell centre is only 0.5" from a wall face, so every 32 mm or larger model would have been kept out of every cell beside a wall, cliff or obstacle. P3a and P3b ship together.
- **Positions**: `ModelState.at: Pt` is where the centre of the base stands; `pos` is the cell under it (setting `pos` places the base on its best spot in that cell). Searches, actions and the app stay cell based; each cell offers 16 stand spots a quarter inch apart (`ClearanceMap.spots`).
- **Exact points (MOVE-2, 2026-12-13)**: `Action.Move` and `Action.Dash` take an optional `at: Pt`, a ¼" lattice point in cell `to`. `GameState.reachAt(m, p)` checks it (the base fits, no other base overlapped, more than 1" from every enemy) and measures the route to the cell with its last step re-aimed at the point (the step's cost scaled by its new length; a jump or a flight keeps the cell's length). Dragging the ghost in the app snaps to the legal point nearest the finger (`InteractiveSession.dragTo`, two cells of 16 points each); a tap keeps the cell's best spot. Retreat and Deploy stay cell based, and so does the AI.
- **Stand spot** (`GameState.standAt`): the spot nearest the cell centre where the base fits the terrain (`ClearanceMap.canStop`, P1) and overlaps no other base; leaning toward a point (a charge toward its target) uses the spots within a lattice step of the centre first, so a route is never stretched by more than about a third of an inch. A big base still stands flush against a wall (a 50 mm Praetor in the cell beside a wall stands 0.98" from it, not in it). Setting `pos` on a cell with no such spot falls back, in this order (MOVE-8), to a spot that fits the terrain but may overlap a base, then to one that only avoids the other bases, then to the cell centre.
- **Placement** (p.15): `fits` = some spot of the cell fits the terrain; `squeezes` = half the base passes (p.19 openings); `crowded` = no spot clear of the other bases (discs, not the old `clearance` cells); `whollyIn` for deployment zones (p.77). Moves, retreats, charges, evades, forced moves, Blow Back, drags, Lanx, releases, portals and deployment all end only where the base fits. A move that stops part way (failed climb, fall, mine) backs up to the last cell where the base stands clear. The invariant check now tests the real spot (`standsClear`).
- **Measuring from the real spot**: `gapIn`, `apart`, `within`, `toPoint`, `toCell`, `blastReach` use `at`; for a cell a model is not on, `ptOf` gives the spot nearest the other model (fast, terrain only). `touch` (would a model ending a move here be within 1") uses the spot nearest the centre, where a move puts it; `reaches` (charge success, p.18) uses the spot nearest the target, where a charge puts it. `contact` = can stand within `Geometry.CONTACT` (0.3") of the other base.
- **Movement in hundredths** (p.17): `stepCost` is 100 across a cell side, 141 across a corner, doubled on Difficult ground, a climb its height ×100. Over plain level ground the search measures straight runs (Theta\*: a cell may take the straight line from the cell before its parent when every step of the line is plain), so routes are any-angle, never longer than the grid and never shorter than a tape measure. `Plan.cum`/`len`/`needH` are hundredths; `Plan.cost`/`need` are whole inches rounded up (screens and logs). Split moves keep the fractions (`act.moveLeft`/`dashLeft` in hundredths, `moveBudgetH`); `moveBudget()`/`dashBudget()` are whole inches rounded down for the app. FLYING moves and charges measure the straight line.
- The public cell APIs (`moveCells(m, inches)`, `movePlan(budget = inches)`, `chargeWraps(spare = inches)`) keep inches; `...H` variants take hundredths.
- Not yet: jumping over gaps (P3c), LoS and cover from bodies (P4), dragging a free point in the UI (P5). Base sizes off still counts every model as 25 mm.

Speed after P3a+P3b (same two runs, 1,000 games): Scenario I 139.4 s (7 games/s; baseline 122.0 s, 1.14x), the big-base skirmish 170.6 s (5 games/s; baseline 102.9 s, 1.66x). Inside the 2x budget. The hot paths are `ptOf`/`standAt` and `crowded`; `Board.clearanceFor` keeps the maps in an array by base size, `saintsWith` skips auras nobody carries.

## P3c: jumping over gaps (delivered)

Rulebook p.20, Jumping Over Gaps, in Move, Dash and Retreat routes (`jumpsFrom`, `jumpGap`; tests in `JumpTest`, each citing p.20):
- A gap is a straight run of cells (any of the 8 directions) at least 1" lower than both sides. The jump goes from the cell before it to the cell after it and costs the gap's width (1" a cell, 1.41" across corners); placing the model on the far side is free. A far side higher than the takeoff adds its height. The gap may be no wider than half the Movement Characteristic, and the move up to it plus the jump must fit in what the model can move (`Geometry.canJump`, now with the allowance: P1 compared the modified jump with half the Movement, the book compares it with the distance the model can be moved).
- A gap at least as wide as the base takes a Risky Success Roll (`RISKY JUMP`, AGILE counts). On a Failure the model Falls into the gap on the side it jumped from (the opponent may choose the side; the engine takes the takeoff side) and its Activation ends. Landing 3" or more lower is Jumping Down: an Injury Roll as a Fall.
- A gap narrower than the base is stepped across without a roll: the base spans it, as on the table.
- Routes jump only where it helps: a cell keeps the walking route unless the jumping route has fewer Risky rolls and falls, or walking cannot get there (`walkOrJump`: two searches only when a jump was found). The AI prices a jump like a climb (`hazardCost`); the Session's route notes say "jump the gap".
- Not in charges or SKIRMISHER evades (they take no climbs or Risky rolls in this engine either), and FLYING models fly over.

Speed after P3c (same two runs, 1,000 games): Scenario I 140.8 s (1.15x the baseline), the big-base skirmish 186.5 s (1.81x). Inside the 2x budget, with little room left: P6 should look at `ptOf`/`touch` in the move searches first.

## P4: Line of Sight and Cover from the bodies (delivered)

Rulebook p.15 (Line of Sight, Partial Line of Sight, points), p.19 (Cover), p.21 (Elevated, Defended Obstacle), p.24 (BLAST). New `sim/Sight.kt`; tests in `SightTest`, each citing its page.
- A model looks from its eyes (`Geometry.eyeHeight`, above the surface it stands on, over its base centre) to 9 points of the target's body: the HD-2D picture (decision 4), `Geometry.bodyHeight` high, sampled 3 across (centre and 0.6 of the base radius either side) by 3 up (0.2, 0.55, 0.9 of the height; the base and feet are not looked at). A sight line is a straight 3D segment walked cell by cell: a wall or smoke blocks it, and so does any cell whose top (ground plus obstacle; an Altar of Torment counts 1") rises above the line where the line crosses it. Models never block. Some points seen and some not is a partial Line of Sight.
- What changed against the old cell check (`Board.hasLos`, eyes 1.5" for everyone): low cover obstacles now hide the legs (they used to be ignored), ground steps of 1" hide what is below the line (they used to be ignored up to 1"), and a 50mm model's head shows over a 2" wall that hides a 25mm one.
- Cover (decision 3): partial Line of Sight, and one of the hidden points is hidden last (nearest the target) by a cell rising at least 1/2" above the target's feet that its base touches (`Geometry.CONTACT`, the stand spots' resolution), whose connected run of such cells is at least the base's width across the line of fire. Walls and raised ground count as terrain pieces; smoke does not. A model standing on a cover obstacle cell keeps its Cover as before (`Board.onCover`). The same check is Defended Obstacle in melee.
- Points (p.15): a point is 1mm across and high; a model sees it from its eyes. BLAST (p.24): a blast on a point hits the models whose eyes see the point; a blast on a model is measured from the centre of that model's base (its real spot) and hits the models that see that model. The blast area preview draws the cells whose centre the blast centre sees at ground level.
- Elevated position, Pride Comes Before the Fall and the Necrotic Gaze preview now use the height the bases stand at (`standing`), as p.21 says.
- `GameState.sees / seesAt / view / seesPoint / pointSees / pointSeesPoint / inCover` replace every rule and AI use of `Board.hasLos` and `Board.targetInCover`; the Session's shoot and charge lists use them too. `MapValidator` keeps the old cell checks (its table statistics are about the layout, not a game).
- SIM-53 (2026-12-22, p.15 "any part of the target model"): the nine points now lie on the figure, not in the air beside it (`Sight.BODY`): to each side 0.3 of the base radius at 0.55 of the height, 0.15 at 0.9 and 0.1 at 0.2, in place of 0.6 everywhere.
- SIM-68 (2026-12-28, p.15, p.30): a landmark, a ruined tower's walls and lava block only the sight lines that meet their shape (`LandmarkShape`, the solids the 3D table draws), at any height before. Lava hides nothing and gives no Cover; no point on any of them can be aimed at. A bare `WALL` cell in no piece, a map's rim and smoke still block at any height.
- SIM-50 (Christian, 2026-12-22; the book is silent): a model sees over an obstacle its base touches when the top is below its eyes; seen only that way, it is seen back partly and in Cover (`Sight.looksOver`, `Sight.seenOver`).
- Speed: a cover check is skipped unless the base touches a cell rising 1/2" above its feet, and what one spot sees of another is remembered per table (`Board.sightCache`, keyed by both spots and base sizes, shared by every game on the table, cleared past a million entries). After P4 (same two runs, 1,000 games): Scenario I 154.0 s (1.26x the baseline), the big-base skirmish 170.0 s (1.65x). Without the cache the big-base run took 209 s (2.03x): the AI weighs Cover for every attack it considers.

## P5a: the screens draw models where they stand (delivered)

The fix for the original report (big bases clipping into terrain in the HD-2D view):
- HD-2D: each picture stands at `ModelView.atX/atY` (`TableSprites.standee(board, model)`), at the height of the cell under that point; the rings sit round the real base (base radius plus a margin) and the sight line runs from the shooter's eyes (`Geometry.eyeHeight`) to the middle of the target's body. The camera's "focus" centres on the spot.
- 2D map: tokens, effects (`FxDraw`), the sight line, area marks and the camera follow use the spot. A tap inside a model's base picks that model, even where the base spills over a neighbouring cell.
- Still on cells: the highlights (reach regions), the route line, and the travel animation (it runs cell centre to cell centre and settles on the spot). Next (P5b): drag a ghost base with a ruler and snapping, and the reach region drawn as a shape instead of cells.

## P5b: dragging a ghost base (delivered)

Decision 7. Press on the active model's base and drag (2D map and 3D view):
- The ghost base settles on the reachable spot nearest the finger: of the highlighted cells for the current mode (Move, Dash with the toggle on, or Retreat when only that is open), the one whose stand spot, where the model would really end, is nearest (`InteractiveSession.dragTo`, tested in `DragSessionTest`). A dashed tape runs from the model to the ghost, and a ruler above it reads the movement the route spends of what the model may spend ("5.6 of 8", difficult ground counted double).
- Each new spot plans its route like a tapped cell: the route, its hazards and Risky rolls show in the move bar. Lifting the finger leaves the move waiting for the usual tick (or a second tap on the same cell), so a slip of the finger never moves a model by itself.
- A drag that does not start on the active base pans the map as before; taps and pinches are unchanged. In 3D the finger's point comes from `TableCamera.pickPoint` (the first solid top under the finger).
- Still on cells: the reach highlights. The end point is still one spot per cell (the engine's stand spot), so the ghost moves in steps of about an inch.

## Lift-to-move (MOVE-1, delivered)

Picking the model up and putting it down, next to press-and-drag (which still works). App only (`GameScreen.tap`, `DragCtl.held`, `dragGhost`); the engine is the same `dragTo`.
- A tap on the active model picks it up: a dashed gold ring round its base (2D map and 3D view) and "Picked up: tap or drag where to put it down" in the side panel. A model that cannot move now says so instead.
- The next tap anywhere puts it down: the ghost base settles on the reachable spot nearest that cell (also when the tap is outside the highlighted area), with the tape and ruler, and its route waits for ✔ as a drag's does; a second tap on the same cell confirms. While held, a one-finger drag that starts anywhere on the table carries the ghost, and lifting the finger puts it down. A tap on the held model puts it back; a tap on an enemy drops it and targets the enemy as before.
- While held, one finger no longer pans the map (it carries the model); a pinch still zooms, and the map buttons still pan and zoom. A new prompt, Undo, or a put-down clears the hold.

## P5c: reach regions drawn as one shape (delivered)

Move, Dash, Retreat and Deploy highlights are now one filled area with a single border (dashed for Dash) on the 2D map and on the 3D table, instead of a grid of outlined tiles (`regionEdges`, `TableRenderer.Mark.edges`). The area is still the set of cells the engine says the model can reach; its border follows cell sides. Candidates and the picked cell keep their tile look.

## P6: the old grid mode dropped, speed (delivered)

- Decision 6: the "Base sizes" switch is gone (`GameState.baseSizes`, the `baseSizes` argument of `InteractiveSession`, the switches in the match setup and the options, the saved setting). Every model always measures and stands by its real base. `BaseSizesTest` lost its one "sizes off" assertion.
- Speed after P6 (same two runs, 1,000 games): Scenario I 142.4 s (1.17x the grid baseline of 122.0 s), the big-base skirmish 178.3 s (1.73x of 102.9 s), inside the 2x budget (decision 9). Runs vary by about 5% on this machine. Quick suite and the slow classes pass.
- AI: no retuning was needed for the suites to pass; the AI already plans on hundredths, prices jumps like climbs and uses the new sight and cover. Weighing finer stand spots (more than one per cell) is left for later.

## MOVE-14: free movement on the screens (delivered)

A Move or a Dash is laid as a path of ghosts and then confirmed, on the 2D map and on the 3D table alike. It replaces "P5b" and "P5c" for Move, Dash and Retreat and the tap rules of "Lift-to-move" where they differ; deployment keeps its cells and its single ghost base.
- **Ranges.** No cells: the engine's `ReachView` outlines as smooth shapes, solid for a Move, dashed for a Dash (⚡), amber for a Retreat (`MoveDraw.rangeOf`). Refused climbs (MOVE-13) are struck through where they cross the edge of the range; a bound Dash shows its end points as dots. In 3D the shapes are one mesh on the ground (`RangeShape`, `TableRenderer.setRanges`), so walls hide them.
- **Ghosts.** The model's own token or standee at half strength. Drag the model, or tap a point in range: the first ghost. Tap inside the gold ring round the last ghost: one more. Drag any ghost: it moves. Tap the last ghost: it goes. Tap the model, or ✕: the path is cleared. Out of reach: red, and ✔ is off until it is moved or removed. One path state for both views (`GhostPath`, `GhostPaths` in `engine/play`), so switching 2D / 3D keeps it. A Retreat takes one base and no ghosts, as before.
- **Line and ruler.** The line the base will walk, with each leg's length when there is more than one, and "5.6 of 8" over the last ghost; a Dash adds its Risky chance.
- **While a finger drags**, the range left is a plain circle and later ghosts wait; both are measured when it lifts (a new reach field each frame would be too slow on a phone).
- **The walk.** The whole path is one `Motion.Travel` whose `pts` is the same line (`legLine`), and token, standee and effects follow it (`FxPose.along`, `travelHeight`). A move that a failed Risky roll ends on the last cell of a leg now stops there instead of walking the next leg.

## Changed expectations

| Test | Was | Now | Rule |
|---|---|---|---|
| `SultanateTest` Sandstorm | 12 cells apart within 12", 13 not | 13 cells (11.88" between bases) within, 14 (12.88") not | p.15 measuring from the base |
| `SultanateTest` Ilm al-Mizan | 6 cells within 6", 7 not | 7 cells (5.39") within, 8 (6.39") not | p.15 |
| `SultanateTest` Hallucinogen Disguise | 8 cells (Chebyshev) from the enemy | 8" between the bases | p.15, p.26 INFILTRATOR |
| `WrathTest` Hellfire Spit range 4" | 4 cells in, 5 out | 5 cells (3.92") in, 6 (4.92") out | p.20 range between bases |
| `WrathTest` Hellfire Spit (default enemy) | Pit Locust 2 cells from a Wretched | 3 cells: 2 cells is 0.92" between the bases, within 1", so no Ranged Attack | p.20 |
| `CourtTest` Slavemaster | Azeb 2 cells from the Yoke Fiend | 3 cells: at 2 cells (0.88") the Fiend is engaged | pp.17-18 |
| `BaseSizesTest` large model | no Move ends 2 cells (Chebyshev) from a Praetor | no Move ends within 1" between the bases (diagonal cells 2 off are 1.22" away and now allowed) | p.17 |
| `MovementTest` charge chance | the chance uses the cost to base contact (11") | uses `need`, the cost to within 1" (10") | p.18 |
| `CourtTest` Tormentor Chain | stops within 1" | still passes: now drags into base contact | p.36 |
| `AllyMovementTest` corridor | 1" corridor (3 rows, middle open) | 2" corridor: a 32 mm Janissary (1.26") cannot stop in a 1" corridor | p.15 placement, p.19 openings |
| `BasePlacementTest` (new, P3a) Praetor beside a wall | could not stop in the cell beside the wall | stands flush (its spot keeps the whole base out of the wall) | p.15 |
| `BaseSizesTest` crowding | (13,5) beside a 50 mm Praetor crowded for a 32 mm base | the diagonal cell has a spot clear of the Praetor; (13,4) is crowded | p.15 bases may not overlap (and may touch) |
| `BaseSizesTest` deployment | (0,3) taken by a Praetor at (1,4) | (0,3) has a clear spot; (0,4) is taken | p.15, p.77 |
| `DeployFootprintTest` Praetor next to a Yoke Fiend | no cell within 1 (Chebyshev) | no cell sharing a side; a diagonal cell leaves room | p.15 |
| `BlessingAssaultTest` All are Beneath Me | Praetor on a 1"x1" 3" pillar | on a 4"x3" platform: a 50 mm base cannot stand on a 1" pillar | p.15 (more than half supported) |
| `RulebookV11Test` interposing corridor | 3" wide | 5" wide: in 3" a 32 mm base could not pass a 25 mm one at all | p.15, p.18 |
| `SkirmisherTest` interposed friend | corridor 2 cells wide | 4 cells wide, same reason | p.15, p.18 |
| `SkirmisherTest` charge odds after an evade | 2/3 (needs 8", 9", 10") | 5/6 (needs 7", 8", 9": base to base, success within 1") | p.18 |
| `RulebookV11Test`, `CourtTest` `stepCost` | 3, 1, 2 (inches) | 300, 100, 200 (hundredths) | p.17 |
| `GluttonyTest` Indolent Elites | `Plan(cum = 9)` | `Plan(cum = 900)` | units |
| `MovementCostOracleTest` | equal to the grid oracle | between a tape measure from the start and the grid cost (one hundredth of rounding a step); the oracle also skips cells the base cannot pass | p.17 any angle |
| `SplitMoveSessionTest` | a cell 2 away (Chebyshev) costs 2" | a cell 2 away in a straight line (a diagonal is 1.41" a step) | p.17 |
| `SplitDashSessionTest` | budgets add up in whole inches | steps shown rounded up, what is left rounded down: may differ by 1 after two steps; seed 2 for the Black Heart case (seed 3 now fails the first Risky Dash) | p.17 |
| `GeometryTest` jump p.20 | a 2.5" gap with a 1" higher far side (3.5") is not allowed for a 6" mover | allowed (3.5" fits in the 6" it can move); not after a 3" move first | p.20 |
| `RulebookV11Test` Defended Obstacle | the open target diagonally below the crate | straight below the attacker: diagonally, the crate touches the target and hides one leg, so it is in cover | p.19 partial Line of Sight |
| `ClimbCostTest` flying model (MOVE-14 M0) | 1" to the next cell | from where its base stands (its cell's best spot) to the next cell's centre | p.17 measured from the base |
| `SplitMoveSessionTest` (MOVE-14 M0) | a cell 2 away in a straight line costs 2" | the base put down exactly 2" along (a route starts at the base, which may be off its cell's centre) | p.17 |
| `MovementCostOracleTest` (MOVE-14 M0) | tape and grid oracle from the start cell's centre | tape from the base's own point; the grid bound and "missing" cells allow for the base being off the centre (twice that distance on Difficult ground) | p.17, p.19 |
| `SkirmisherPromptTest` quick sample (MOVE-14) | seeds 1-2 | seeds 1-3 (the games played changed; no Skirmisher was charged in 1-2) | sampling |
| `PointTargetSessionTest` point shot and Undo (MOVE-14) | seed 5 | the first of seeds 5-16 whose game takes a point shot | sampling |
| `ActionsBeforeMoveTest` first choice (MOVE-14) | seed 25 | seeds from 25 until both a shot and a charge were offered | sampling |
