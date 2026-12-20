# Models standing on sandbags, and moving through gaps they cannot fit (plan)

> Status (2026-12-14, DOCS-6): done (MOVE-3, 0e7866b (SCENARIOS-2 phone check in 07)) before `08-solved.md` existed; the write-up is in `docs/fixed-bugs.md`. Kept as history; nothing to run.

Written against commit 93d6698 (2026-12-12). No code changed. Lane: SIM (engine: `Geometry.kt`, `GameMovement.kt`), with SCENARIOS checks
(maps, validator, golden tables). The app needs no change: it draws what the engine allows.

## Rules (Rulebook V1.1, `rules/`)
- **Model Placement, p.15:** a base may not overlap Impassable terrain or another base; more than half of it must be on the battlefield or
  in terrain (the rest may be "in the air").
- **Terrain types, p.19:** the players agree each piece's boundary "and decide which surfaces on a terrain piece can be climbed or jumped
  from". **Climbing, p.19:** terrain up to 1" high counts as Open terrain (it is crossed freely).
- **Moving through Openings, p.19:** a model can pass an opening at least half its base wide, and "cannot finish a move in an opening that is
  narrower than the size of its base".
So: crossing a 1" sandbag line is legal; **standing on top of it is a table agreement**, and the usual one (and what the user asks for) is
that a line of sandbags, a hedge or a low wall is crossed, not stood on. The opening rule is about the whole path, not just the cells.

## Causes (read from the code)
### 1. Standing on an obstacle
- Obstacles (sandbags, hedges, wall fragments, barrels, crates…) are `Terrain.COVER` cells with `obstacleAt(p)` = 1-3" on top of the ground;
  `Board.heightAt(p)` = ground + obstacle (`Board.kt:111`).
- `Geometry.place` (`Geometry.kt:~166`) stands a base "at the height of the cell under its centre", `h = heightAt(centre)`, and only refuses
  cells more than 1" above `h` (or Impassable). A 1" sandbag cell is a 1" step, so **a base centred on a sandbag cell fits, standing on top of
  the bags** (h = ground + 1). Deployment, Move, Dash, the ghost base and the AI all use `ClearanceMap.canStop` from `place`, so all of them allow it.
- The same rule lets a base **overlap** a sandbag cell beside it while standing on the ground (a 1" step is allowed), so it looks pushed into
  the bags in 3D.

### 2. Squeezing through
- Move, Dash, Retreat and Charge searches step cell to cell with `canStep = squeezes(to, m) && …` (`GameMovement.kt:265, 270, 390, 424, 450`).
  `squeezes` = `ClearanceMap.passesIn(to)`: **some** lattice spot in the destination cell has half the base clear (`Geometry.place(p, r/2)`).
- Nothing checks the **way between** two cells. A diagonal step between two blocking cells that meet at a corner (wall, Impassable piece, a
  step of more than 1") passes through a zero-width gap. The any-angle shortcut (`plainLine`, line ~207) has the same blind spot: it checks
  cells on the line, not the clearance along it. A wide base can also hop between two spots of neighbouring cells that each have room while the
  straight line between them does not.

## Fix

### A. Obstacles cannot be stood on (decision: which kinds)
In `Geometry.place`, for a base standing at ground height `g = groundAt(centre)`:
- **The centre cell may not be an obstacle cell** of a kind that is not stood on (table below), and
- **the base may not overlap** any obstacle cell whose top rises above the base's standing height (a solid object the base would be inside).
  Touching is fine: a 25mm base on a cell centre is 0.49" from the cell edge, so contact with the bags (needed for Cover, p.19) still works.
- Passing over them is unchanged (p.19: up to 1" is Open terrain): `canPass` keeps using the half-base test with the obstacle's height, so a
  model still crosses a sandbag line in one move; it just cannot stop on it. Obstacles of 2-3" stay climbable (Risky roll) but likewise cannot be
  stood on unless their kind allows it.

| Look | Stand on top? (decided 2026-12-12) | Why |
|---|---|---|
| SANDBAGS, HEDGE, STONE_WALL (the line pieces, `MapValidator.LINE_LOOKS`) | **No** | What the user asked; narrow tops |
| BARREL, CRATES, CRATE_STACK, PILLAR, WRECK | **No** | Solid objects; same reasoning |
| ROCKS, DEBRIS (rubble) | **Yes** (as today) | Ground you stand in; `Board.onCover` gives Cover from standing in it |
Agreed by Christian 2026-12-12 (rubble and rocks stay standable, the rest not). Add it as `Look.standable` in `Board.kt` so map pieces carry the rule with them.

Consequences to handle in the same change:
- `Board.onCover` (cover from standing on a cover obstacle) then only applies to ROCKS/DEBRIS; Cover from sandbags comes from contact
  (`Sight.cover`), which is what p.19 says anyway.
- Deployment zones and objective areas: the generator and fixed maps place line pieces inside zones on some tables, so a few deployment cells
  disappear. `MapValidator` must re-check reachability and that each zone still holds a full warband (it has `unreachable`/`narrow` diagnostics).
- Golden tables (`MapGeneratorTest`, `engine/src/test/resources/maps/`) change only if the generator reads `canStop`; regenerate them on purpose
  and say so in the commit.
- Scenario IX / Trench Line with sandbags on the parapet: check that the trench lip stays reachable.

### B. Clearance along the path, not only at the cell
- In `ClearanceMap`, precompute for each cell and each of its 8 neighbours whether the **straight segment** between the two cells' best pass
  spots keeps half the base clear: sample the segment at `Geometry.LATTICE` steps with `canPass`. Store as `passEdge: ByteArray` (8 bits per
  cell), built once per board and base size like the rest of the map (the cost is a few ms per size per table).
- `GameState.squeezesStep(from, to, m)` = `passesIn(to) && passEdge(from, dir)`; use it in every `canStep` above instead of `squeezes(to, m)`.
- `plainLine` (any-angle shortcut): also require the sampled clearance along the whole line from `gp` to `q`.
- Diagonal corner rule in short: **a diagonal step needs half the base clear through the corner**, which the sampling gives without a special case.
- Forced moves (`forcedStep`, `blowBack`, `walkSteps`) and the "ends on the last cell where its base can stand" logic (`GameMovement.kt:613`):
  same edge test.

### C. The ghost base and taps
The ghost (`DragSnap`/`placeGhost`) snaps to cells the engine lists, so A and B fix it with no app change. Check that tapping a sandbag cell
now settles the ghost on the nearest legal spot beside the bags (it should, via `nearest reachable`).

## Tests (cite p.15 and p.19)
- `ObstaclePlacementTest`: (1) a 25mm model cannot be deployed, moved or dashed onto a sandbag cell; it can move across a 1-cell sandbag line
  in one Move and stand in contact on the far side; (2) standing in contact behind the bags still gives Cover from the front (p.19, the
  cover-indicator plan's test case); (3) rubble remains standable and `onCover` still applies there; (4) a 60mm base cannot stand overlapping
  a barrel cell.
- `SqueezeTest`: (1) two walls meeting at a corner: no diagonal step through, for 25/32/40/60mm; (2) a 1" gap between two walls: a 25mm
  and 40mm pass (half base ≤ 1"), a 60mm does not (1.18" > 1"), and none of them may stop in the gap if narrower than the base (p.19 last
  sentence); (3) any-angle shortcut does not cut a wall corner; (4) a charge route and a forced move obey the same.
- Re-run `MapsTest`, `MapGeneratorTest`, `ScenarioTest`, `FullGameStressTest`, the slow classes; `MapValidator` on every table must still pass.
- AI: deployment and destination scoring use `canStop`, so they follow automatically; check `SimTest` win rates do not shift oddly.

## Repro to confirm (ask the user)
If the "can't fit" moves the user saw are on a specific table, a screenshot or the table name and model (base size) would confirm whether they
are the corner case (B) or the obstacle case (A). The plan fixes both either way.

## Size
A: half a day plus map re-checks. B: half a day. Tests and slow classes: half a day. About 1.5 days, `[THREAD]` (touches maps and golden files).

## Proposed backlog items
- **MOVE-3** [THREAD] (also SCENARIOS): bases cannot stand on or overlap sandbags, hedges, low walls and solid obstacles (`Look.standable`;
  rubble stays standable), and movement checks half-base clearance along each step and any-angle line, not just the destination cell (diagonal
  corners): `docs/plans/2026-12-12-obstacle-placement-and-squeezing.md`. Re-check every table with `MapValidator`.
- **SCENARIOS-2** [PHONE] (after MOVE-3): check on the phone that no model can be put on sandbags (deploy, move, drag) and that moves no longer
  slip diagonally between touching walls.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
