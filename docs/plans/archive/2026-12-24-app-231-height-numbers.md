# APP-231: the height numbers of the 2D map, three improvements (plan)

Written against a92a46e95 (main, 2026-12-24, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Sonnet], 1.5-2 h. Looks only: no height, move or rule changes. Can be built now. **Merge it on 2026-12-25 or later:** APP-175 landed on 2026-12-24 and no other drawing change goes in on its day.

**Collisions checked (a92a46e95):** none in `LevelLabels.kt`, `LevelDraw.kt` or `Board.kt`: PR 222 (APP-211, APP-223), APP-218 (`TableRenderer.kt`) and SIM-52/SIM-51 do not touch them. APP-120's spike merges no code. `MapBuilder.kt` ~492 also draws the numbers and must still compile.

## What is wrong (picture review of APP-205, CI run 51457266958)
1. With the whole table in view, two mirrored stairs show different steps (1, 3, 5 and 6, 4, 2): levels of one size are taken in reading order.
2. While a path is laid, a number can lie under a ghost or under the ruler.
3. A number sits on a cell, so on a level two cells wide it is off the middle, and it hides half of a small bridge.

## Steps
1. **Failing tests first,** in `LevelLabelsTest`: the cases under "Tests".
2. **Pairs.** `Level` gets `twin: Int?`: the place in the list of the level that is this one turned half round the table (each cell (x, y) to (width-1-x, height-1-y), same height, same cells); null for none or for itself. `levels()` sets it, and the first anchor of the later of the two is the turned anchor of the earlier one.
3. **`place` takes the first number of a pair together:** larger levels first as now, and at the turn of the first of a pair both are tried, on turned places where they can be, or else each at its nearest free place as today. If one has no room because of other numbers, neither is drawn. A base, a ghost or the ruler moves or hides only the one it covers. A level without a twin and the repeats stay as today.
4. **The middle.** `LevelTag` holds a point in inches (`x`, `y`) in place of `cell`. For a level's first number: if the row of the level's cells through the anchor is at most 4 long, x is the middle of that row; the same with the column for y. If that point touches a cell outside the level, it is the middle of the anchor cell. A number that had to move, and a repeat, go on the middle of a cell. `underBase` and `meets` work with the points.
5. **Ghosts and the ruler.** `place` gets `covered`: rectangles in the pixels of the map that no number may meet. In `Board.kt` ~1535: the ghosts of `path` (`Pt`, hundredths of an inch, with the model's base) join `bases`; the ruler's rectangle goes in `covered`. `rulerLabel` works out its rectangle in a function of its own (`rulerBox`), which `Board.kt` calls too, so there is one source for its size; the labels of `drawPathLabels` use it as well. `LevelTags.placed` keeps its result by these too.
   - **No jumping:** while a ghost is carried (`path.held != null`, or `drag.ghost` following the finger or the mouse) the numbers stay where they were; they are placed again when it is put down.
   - The aim line's label, the reach labels and the tape stay as they are: they come and go over everything.

## Tests
- Two mirrored stairs of six one-row steps, at a size with room for half of the numbers: the same heights are numbered on both sides.
- On every table of `Maps` at 24 pixels a cell: for each pair of levels both have a number or neither. `everyTableHasItsLevelsNumbered` stays, on points in place of cells: no overlap, and no level it asks for is missed. **If pairing makes it miss one,** that pair is placed as today, one by one, and the Outcome names the table.
- A 2 by 6 bridge and a 2 by 2 platform: the number is on the shared side or corner. A 3 by 3: the middle cell. An L shape: the point touches only its own cells.
- A base over one number of a pair moves that one only. A rectangle over a number moves it; one over the whole level leaves it out.
- `LevelDrawTest`: a path with one ghost on a platform: no number under the ghost or the ruler; the same while it is held as before it was picked up.
- `python tools/quicktest.py --run` once, app compile, `:app:testAndroidHostTest`.
- **Pictures:** Gallows Redoubt with the whole table in view, before and after, and a path laid over a platform, attached to the report. Go on without waiting.

**Phone test:** none new; smoke step 5 already looks at the numbers.

Commit: `APP: APP-231 mirrored levels numbered alike, numbers in the middle and clear of a path`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-24T05:49:00-05:00 | 2026-12-24T06:02:00-05:00 | 13m | - | stale check: no drift; wait: merge day |
| 2 | 2026-12-24T23:30:00-05:00 | 2026-12-24T23:44:26-05:00 | 14m | 2ccaf989 | done (Opus, tagged Sonnet) |

Started 2026-12-24T05:49:00-05:00 · Resolved 2026-12-24T23:44:26-05:00 · Elapsed 17h 55m · Active 27m

## Outcome (2026-12-24)
**Intent.** The height numbers of the 2D map read the same on both sides of a mirrored table, sit in the middle of a narrow level, and are never under a path being laid.

**Applied solution** (2ccaf989, PR 239). `Level.twin`, `Level.middle` and `LevelTag` as a point (`LevelLabels.kt`); `LevelTags.draw` takes the path and whether a ghost is carried (`LevelDraw.kt`); `rulerBox` (`Board.kt`) and `pathLabels` (`MoveDraw.kt`) are the one source of the labels' places and sizes. Tests: `LevelLabelsTest` (5 new; every table), `LevelDrawTest` (1 new). Pictures of Gallows Redoubt before and after were attached to the report. Differences from the plan:
- All numbers are first placed as if nothing covered them; then only those under a base, a ghost or a label move. So a base never moves another level's number, for a level without a twin too.
- The leg lengths of a path are kept clear, as well as the ruler.
- No table needed the one-by-one exception: `everyTableHasItsLevelsNumbered` passes with the pairs on every table.
- The wait for another day was dropped with the rule behind it (Christian, 2026-12-24: drawing changes no longer land one per day).

**Left out.** Nothing. **Phone test:** none new; smoke step 5.
