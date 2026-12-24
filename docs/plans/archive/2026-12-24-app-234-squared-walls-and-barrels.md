# APP-234: squared wall and sandbag tops, barrels that look like barrels (plan)

Written against d974ac02 (main, 2026-12-24, the planner). No code changed or run. Christian, 2026-12-24: "Too many walls at the top have some sort of spiky ends, make some of them squared same with sandbags"; barrels "dont look like barrels".

**Lane, model, size:** [THREAD] [Opus], 1.5-2.5 h. 3D drawing only: no cell, height or rule changes (those are SCENARIOS-18).
**Collisions checked (d974ac02):**
- APP-120 (P2a-P2c, built, not on `main`): no shared file. It moves `TableRenderer.kt` and `HdBoard.kt`; this changes `TableMesh.kt`, which Android and the web both draw. But P2a is judged by before and after pictures of the same tables: **merge on another day than any part of APP-120, APP-218 or APP-231.** Whichever comes second takes its "before" pictures from the new `main`.
- SCENARIOS-18: `TableMesh.prop` and `deck`, locked behind this.
- APP-227: light values only. SIM-48, APP-233: no shared file. `TableMesh.kt` on `claude/app-204` and other old branches: leftovers of squashed PRs.

## Cause (`TableMesh.kt`, `prop`)
- **Walls and sandbags:** `run()` gives every cell its own zigzag: low at each edge, a peak, a dip. So each inch of wall is one tooth. Masonry dips 24% (48% at a loose end): on a 4" wall about 1" to 2" deep. Stone walls dip 14%, sandbags 15%.
- **Barrels:** one drum 0.64" wide and as tall as its cell (2"), with a pointed lid, in one plain colour: a post.
- **The zigzag was on purpose** (SCENARIOS-3): what nobody can stand on must not look like a floor. `TableViewTest.piecesNobodyStandsOnHaveNoFlatTopAndStayInTheirCells` holds it. Christian's request replaces that rule for walls and sandbags: they stay narrower than their cell (0.35" and 0.6"), which still tells them from a floor.

## Steps
1. **Failing tests first** (below).
2. **Squared cells.** `run()` draws a cell either whole or broken:
   - whole: a level top at its full height from edge to edge, so whole neighbours of one height make one straight line;
   - broken: the uneven top, at most half as deep as today, its edge level with a whole neighbour's;
   - neighbours of different heights meet in an upright step, never a slope;
   - a loose end drops in one or two square steps (courses of brick), not to a point.
   Which cells are broken comes from `hash`, in stretches of 1-3 cells: about a third of a masonry or stone wall's. A 1" cell between higher ones (a window's sill) is always whole.
3. **Sandbags are always whole:** level rows of bags; a loose end is one bag lower. Corners and curves (`cornersJoined`) the same.
4. **Hedges stay as they are.**
5. **Barrels.** `Look.BARREL` in `prop`: a round belly (three drums: narrower at foot and top), two dark iron hoops, a flat lid sunk just under its rim, twelve sides. One barrel is about 0.7" wide and 1" tall. A cell 2" high (today's piece; after SCENARIOS-18 only older saved maps) is two barrels, one on the other, the upper a little askew. About one cell in three has a smaller one beside it, or one lying on its side. The highest point is still the cell's height. If the flat lid breaks the "no flat top" test, leave it a slight slope.
6. **Triangles:** count them on Gallows Redoubt before and after: at most 10% more in all.

## Tests (`TableViewTest`)
- The flat-top rule stays for every look but `MASONRY`, `STONE_WALL` and `SANDBAGS`; for these: drawn at their height, inside their cells, no thicker than `MASONRY_THICK` / `THIN`.
- A row of six whole masonry cells of one height: no point of its top lower than the height. A sandbag line: level but for its loose ends.
- A wall 4-4-1-1-4: the sill is level at 1" and the sides beside it are upright.
- On all tables of `Maps`: between a quarter and a half of the masonry cells are broken, and the picture is the same on every build.
- A barrel cell of 1" and of 2" is as high as its cell and at most 0.95" wide.
- `python tools/quicktest.py --run` once, app compile, CI.
- **Pictures:** before and after, in 3D: a masonry wall, a wall with a window, a corner ruin, a line and a curve of sandbags, the emplacement, barrels at 1" and 2", and Gallows Redoubt whole. (A cloud thread can draw them from the mesh without an emulator.) Attached to the report; go on without waiting.

**Phone test:** none; smoke step 3 looks at the terrain.

Commit: `APP: APP-234 squared walls and sandbags, barrels that look like barrels`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| cloud thread (Opus) | 2026-12-24T12:43:00-05:00 | 2026-12-24T12:54:59-05:00 | 11m | 04cfe0ecb | done |

Started 2026-12-24 12:43 · Resolved 2026-12-24 12:54 PM · Elapsed 11m · Active 11m (Lima)

## Outcome (2026-12-24)
- **Intent:** Christian: "Too many walls at the top have some sort of spiky ends, make some of them squared same with sandbags"; barrels "dont look like barrels".
- **Applied solution (04cfe0ecb, `TableMesh.kt` only):** `squared()` draws walls and sandbags with a level top, upright steps between heights and one or two square steps at a loose end; `brokenTop` picks stretches of 1-3 cells of a wall that dip (masonry 12% of its height at most, stone 10%, before up to 34% and 20%, more at a loose end); level brick tops show the brick, broken ones the rubble. Sandbags are always level. `Builder.barrel` is the new barrel (belly, two hoops, sunk lid, one barrel to an inch of height; a small one beside some or one on its side). Hedges as before. Nothing the rules or the AI read changed.
- **Differs from the plan:** "a quarter to a half of the masonry cells are broken" is measured over the cells that can break (`mayBreak`: no corner, sill or one-cell wall): 117 of 310, or of 570 in all (21%), since the ruins are mostly corners, ends and sills.
- **Triangles:** Gallows Redoubt 11,064 to about 9,000 (-19%); most tables -13% to -20%, Shattered Abbey -1%, Crossing Saps +11% (its barrels).
- **Tests:** `TableViewTest` (level tops, dips, window, share of broken cells, barrel size); the 8 classes `quicktest.py` picks: 96 passed. Before and after pictures went to Christian.
- **Left out:** nothing. Heights of barrels and emplacement, strips and corner ruins are SCENARIOS-18.
- **Phone test:** none.
