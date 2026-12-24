# APP-205: the 2D map always shows the height of each level (plan)

Written against 649b2531 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [THREAD] [Sonnet], 2-2.5 h. Drawing and one pure engine helper; no rule changes, no protocol change.

## Christian's ask (2026-12-22)
"When using the 2D view always show the height of each level so the player knows before moving what would be the unit height once there."

## Today (649b2531)
- **Only while a move is planned.** `TileLook` adds `HEIGHT_LABEL`, `HEIGHT_TINT` and `OBSTACLE_HEIGHT_LABEL` only with `props` (`TerrainView.propsVisible`: Move or Dash pressed, a route waiting, a Charge, a preview, or `?`).
- **Too small.** `drawTile` writes the number in every cell at 0.24 of the cell. A 44" board on a screen 1080 px wide has 24 px cells, so the number is about 6 px high; under 22 px (`ICON_PX`) there is none.
- **Dug trenches show nothing.** Their floor is -3" (`TerrainPieces.junction`), and both the label and the tint need `height > 0`.
- **Crates and wrecks show two numbers.** Ground at the top right, obstacle at the bottom left: the player has to add them.
- **The ghost does not say its height.** Its ruler reads only "5.6 of 8".

## Design
- **One number per level, not per cell.** A level is a group of cells joined by their sides with the same standing height. Its number is what a model there stands at (`Board.heightAt`: ground plus a standable obstacle).
- **Always on in 2D,** in deployment, both turns, aiming and while an action plays. The tint is always on too, so the extent of each level reads. Difficult, Dangerous, sheer edges and the other marks stay as they are, only while a move is planned.
- **Table level (0") has no number on the map;** the ghost says "0"".
- **Same size on screen at any zoom:** 11 sp, bone on a dark tag, like `rulerLabel`.

## Steps
1. **`play/LevelLabels.kt` (engine, pure).** `levels(board, level): List<Level>`, with `Level(h, cells, anchors)`.
   - Cells: those on the level showing (`shownCell`'s rule: the deck when decks show, else the ground), on the battlefield, `passable` and `standableAt`, with `heightAt != 0`. Walls, barrels, sandbags and the rim are left out.
   - Anchors: the first is the cell deepest inside the level (largest distance to its border, then nearest its centre). Then one in each other 6" x 6" block of the table the level has a cell in, so a long parapet or trench repeats its number and one is in view when zoomed in.
2. **`LevelLabels.place(levels, cellPx, tagSize, taken, window)` (engine, pure).** Picks the tags to draw: first anchors before the repeats, larger levels first. It moves a tag to the level's nearest free cell when a base covers it (`taken`), and skips one that would overlap a tag already placed, or that lies within 48 dp of the same level's number.
3. **Draw them** in `BoardPane`'s second canvas (`Board.kt` ~1360), in screen pixels, after the ranges and before the tokens: `drawLevelTags` in a new `LevelDraw.kt`. Work out `levels` once per board and level showing, and `place` again only when the zoom, the visible window's cells or the models' positions change, never on every frame of the pulse. They do not fade with the terrain while aiming.
4. **Tiles.** Remove `HEIGHT_LABEL` from `TileLook` and `drawTile`. `HEIGHT_TINT` no longer needs `props` and applies to any height but 0: lighter above the table as now, darker below it. Pass whether the obstacle is standable, so `OBSTACLE_HEIGHT_LABEL` stays (while planning) only on obstacles a model cannot stand on. Drop the number from `drawDecks`: step 3 draws it. `Legend` draws the tag on its two raised keys.
5. **The ghost says its height.** `PathDraw.ruler` and the ruler of a dragged Retreat (`Board.kt` ~1386, `HdBoard.kt` ~759) end with the height at the last ghost in reach: "5.6 of 8 · height 3"" (`ui.map.ruler.height`, English and Spanish), from `Board.standHeight(cell, baseMm, heightMm)`, so a 60mm base is right. `placeText` adds the same words while deploying. The 3D table shares these functions and gets it too.
6. **Docs in the repo that state the old rule:** the KDoc of `TerrainView` and `TileLook`, `BoardPane`'s `props`, the comment above `showProps` in `GameScreen.kt`, and "Terrain properties shown only while planning a move" in `docs/sim-prototype.md`.

## Tests
- `LevelLabelsTest` (engine): a platform, a step, a -3" trench, a crate stack on 3" ground (the sum), a deck and the ground under it on each level; two levels of the same height that do not touch are two; no label on walls, barrels, the rim or 0". On every table of `Maps`: each level has an anchor inside itself, tags never overlap, and at 24 px cells each level of 6 cells or more gets a tag; at 60 px cells every level with a free cell does. If the 24 px case fails for a few levels, list them in the Outcome and keep the rule; do not shrink the text.
- `TileLookTest` and `TileDrawTest`: the height tint without `props`, above and below 0; no other property mark without `props`.
- App: `DeckDrawTest`; `SelectionTest` for `placeText`; a `PathDraw.ruler` test for a ghost on 3", on -3" and on 0"; `NoHardcodedUiTextTest` and the catalog tests.
- App compile and `:app:testDebugUnitTest`; the engine change through `quicktest.py --run`.
- Screenshots for Christian in the report: Gallows Redoubt (decks) and Forward Saps (dug trench), 2D, portrait 411 x 891 and landscape 891 x 411, whole table, nothing being planned.
- 07, smoke step 5: "in 2D each level shows its height in inches at all times, and the ruler ends with the height the model would stand at".

Commit: `APP: APP-205 the 2D map always shows the height of each level`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-23T04:57:00-05:00 | 2026-12-23T05:01:00-05:00 | 4m | d5b19935 | part: steps 1-6 written; the usage limit stopped the PC session (Opus, tagged Sonnet) |
| 2 | 2026-12-23T17:45:00-05:00 | 2026-12-23T18:00:00-05:00 | 15m | PR 234 | done |

Started 2026-12-23T04:57:00-05:00 · Resolved 2026-12-23T18:00:00-05:00 · Elapsed 13h 3m · Active 19m

## Outcome (2026-12-23)
**Intent.** The player sees the height of every level of the 2D map before moving, and the height a model would have where it goes.

**Applied solution.** `play/LevelLabels.kt` (engine) finds the levels and places their numbers; `LevelTags` in `LevelDraw.kt` (app) draws them at one size at any zoom, between the ranges and the tokens. `TileMark.HEIGHT_TINT` always shows, lighter above the table and darker below it; `HEIGHT_LABEL` is gone. The rulers and `placeText` end with "height 3"" (`ui.map.ruler.height`). `LevelLabelsTest` checks every table of `Maps`: at 24 px cells every level of 6 cells or more has its number, at 60 px every level, and no two meet.

Where it differs from the plan:
- `place` has no `window`: it places the whole table, so a pan never moves a number; only what is on the screen is drawn.
- A level's first number also moves away from another level's number instead of being skipped.
- The map builder draws the same numbers: it had used the label of each cell.
- The length of a path's last leg keeps clear of the ruler by the ruler's measured width, since the ruler is longer now.

**Pictures.** Taken by CI run 51457266958 from the real `BoardPane` and looked at on 2026-12-24: every number is readable, none overlap or stand under a model, the ruler is whole and the tint reads. What can be better is APP-231 (06). The pictures are in `build/app-205/` on Christian's PC.

**Phone test.** Smoke step 5.
