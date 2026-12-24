# APP-201: terrain pieces drawn whole, with a front (plan)

Written against 226c755 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [THREAD] [Opus], 2.5-3.5 h. Best after APP-204, APP-205 and APP-199: they change the same drawing code (`TableMesh.kt`, the app's `Board.kt`). Looks only: no cell, height or rule changes, so no game changes.

## What is wrong
- Tank, transport, field gun, saint, angel, horseman and the gun deck's gun look the same turned half way round: `vehicle()` and `statue()` read only the shape of their cells. For the pieces of a rectangle the catalogue does not even offer the other turns (`PieceEntry.turnsOf` compares cells), so the map builder cannot turn them round.
- Drawn cell by cell at any turn: fallen beams (a cross per cell), the cart (two half carts), the wreck (a block or wheel per cell), and in 2D every vehicle.
- Wire (2D) and the stream's ripples always run east-west. The curved sandbags have gaps, because their cells touch only at the corners.

## Part 1: which way a piece faces (engine)
1. `Piece` gets `front: Boolean` (it looks different turned round) and `turn: Int` (quarters clockwise from how it was made). `rotated90` adds 1 and `rotated180` 2; `with` keeps both. `front` is set for the tank, transport, field gun, the three statues, the cart and the gun deck.
2. `PieceEntry.turnsOf`: four turns for a piece with a front. Check `identify` / `known`, which find a piece by its cells: with several turns alike they answer turn 0, and a piece that has its `ref` keeps it.
3. `TerrainFeature` gets `turn: Int = 0`, filled in `Maps.board`. Half-turn twins so face opposite ways, which is wanted. The default keeps saved matches and the online protocol readable. In a map file the turn comes from `ref`; `PieceDto` gets an optional `turn` for a piece without one.
4. Tests: four turns of every piece with a front are four different pieces and the fourth gives the first back; twins differ by 2; a map file and a `BoardDto` keep the turn; one written before this reads as 0; `MapEdit.turn` goes through all four, and a mirrored pair stays a pair.

## Part 2: one drawing of a whole piece, for 3D and 2D
5. New `WholePiece` in `play/`: for a feature, its parts as plain data: boxes and sloping slabs with their place along and across the piece, heights, surface and colour, already turned by `turn`. A slab's list of tops is reversed when the piece faces the other way. Move the numbers of `vehicle()` and `statue()` there unchanged, so turn 0 looks as today.
6. Add three pieces: **fallen beams**, three long timbers across each other; **the cart**, one bed on its side over both cells, with its wheels; **the wreck**, one body over its five cells with one broken wheel. Limits: nothing above the cells' obstacle height or outside the piece's cells (a wheel lying off, as the transport's, may be), and the wreck keeps a flat top at full height over each cell, since models stand on it (MOVE-7).
7. `TableMeshes.build` draws a whole piece once per feature and `prop()` skips its cells. A cell with such a look but no feature keeps today's fragment. A piece with a cell the Eye view looks over (`over`, APP-204) is not drawn whole: its other cells show today's fragments, since they still block Line of Sight (APP-217, 2026-12-23; `broken` in `build` does this for wrecks today, and it becomes the rule for every whole piece, the three of step 6 too).
8. In 2D, `drawBase` draws the same parts from above after the tiles, lowest first, each in its surface with a dark outline, when any cell of the piece is in the range drawn (as the trench decorations are); `obstacleArt` skips those cells. The outline and height label of tall obstacles stay on top. Statues: the figure from above over the hatched plinth, so a turn shows. The web uses this code too.
9. Wire and water run along the longer side of their piece: `fromAbove` answers "turned" for them as it does for duckboards, and the 3D ground uses the same answer.
10. Curved sandbags: where a line's cells meet only at a corner, `run()` adds a slanting arm from the middle of the cell to that corner, and 2D the same.

## Tests and pictures
- `TableViewTest`: at each turn, the parts of every whole piece stay within its cells and height; the wreck's top is flat; a tank at turn 0 and 2 gives different meshes, mirror images of each other; a bare cell still draws its fragment. With one cell of a whole piece in `over`, that cell shows its ground and each other cell something as high as before (APP-217).
- `TerrainTilesTest`: the 2D picture of each such piece differs between turn 0 and 2; wire on a tall piece differs from wire on a wide one.
- One sheet before and after: every piece named above at its four turns, 2D and 3D, attached to the report. Go on without waiting.
- `python tools/quicktest.py --run`, app compile, `:app:testDebugUnitTest`. Mesh size of the fullest table before and after: no more than 5% larger.
- **Phone test:** none.

Commits: `APP: APP-201 pieces know which way they face`, `APP: APP-201 whole pieces drawn once in 3D and 2D`.

## Amendment (2026-12-23, code)
Stale check: small drift (`Board.kt`, `Maps.kt`), nothing the steps rely on.
- **Step 1:** `front` is worked out from the piece's looks and name, not stored, so a piece read from a file has it too.
- **Step 3:** the message version goes up to 9, since an app from before this cannot read a board with turns. A match saved with version 8 still opens (`MatchRecord.READS`).
- **Step 7:** beams in another shape than the piece's (the two in a ruin) keep today's fragments, and a statue's figure is left out when its plinth is looked over.
- **Step 8:** the outline of a tall piece runs along its edge only, not round each cell; the height stays on each cell.
- **Step 10:** in a curve's cell the slanting arms replace the straight one, which stuck out of the line. Only where neither cell beside the corner is the piece's own, so ruined walls stay as they were.
- **A tank turned a quarter** was the mirror image of the one it is now: its loose wheel and hatch change sides.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T19:50:04-05:00 | 2026-12-23T20:47:19-05:00 | 57m | ea18c6fe, d1df5482 | done; CI green (0.2.999) |

Started 2026-12-23T19:50:04-05:00 · Resolved 2026-12-23T20:47:19-05:00 · Elapsed 57m · Active 57m

## Outcome (2026-12-23)
**Intent:** a tank, a cart or a statue looks like one thing, and turning it round shows. **Applied:** `Piece.turn` and `front`, `TerrainFeature.turn`, four turns in the map builder, kept in map files and online; `WholePiece` holds the parts of each piece, drawn by `TableMeshes` and by `drawWhole` (`Board.kt`); wire and water run along their piece; curved sandbags have no gaps (`Board.cornersJoined`). Looks only: no cell, height or rule changed. **Checked:** the tests the plan asks for (`PieceCatalogTest`, `MapEditTest`, `MapIoTest`, `TableViewTest`, `EyeTableTest`, `TerrainTilesTest`); every piece at its four turns in 2D and 3D, before and after, in test renders (not in the app); triangles of the 11 tables: at most 0.7% more, one 1.4% fewer. CI green, build 0.2.999. `MapEditTest` builds each table once: four minutes down to three seconds (7bd34ef5). **Left out:** nothing. **Phone test:** none.
