# APP-243: the map builder's editor opens without stopping the web page (plan)

Written against b453c348 (main, 2026-12-27, the planner). No code changed or run.

**Lane, model, size:** [CODE] [Opus], 1-1.5 h Active (measuring decides the steps).
**Order:** no waits. Not beside APP-246, SCENARIOS-33 or SCENARIOS-34 (`Board.kt`).
**Collisions checked (b453c348):** Every open 03 plan and 06 finding, PRs 146 and 147, and APP-249's thread. APP-246, SCENARIOS-33 and 34: ordered, above. APP-249 and APP-248 do not touch the map builder. The rest: none.

## Why
On the web everything runs on the page's one thread. Opening the editor stops it for 0.1 to 0.3 s (an empty table 301 ms, a random one 190 and 100), and the calculator and its Grid for about 60 ms. The palette's pieces are painted whole by `PiecePicture` (`MapBuilder.kt` ~690, `boardPicture`). The grounds beside them already go a slice at a time through `paintGround` (`Board.kt` ~646).

## Steps
1. **Measure first**, as APP-241 did (headless Chrome, 874x402 at 3x, the browser's Long Tasks): the editor with an empty and with a random table, three openings each, and how much is the pieces' painting, the palette's composition and the map's. If the pieces are under a quarter of it, start with step 3.
2. **Pieces in slices.** `PiecePicture` paints as `GroundPicture` does: the ground a slice at a time, then `drawOver` for decks and what stands above. One piece at a time. The picture must be the same pixel for pixel as `boardPicture`'s (test in `TerrainPicturesTest`, a flat piece, a ruin with a deck, a trench). On Android nothing changes but the function it calls.
3. **The palette a moment after the map.** The map and buttons first; the palette's tiles in the next frame. Its space is kept, so nothing jumps, and the first tap on the map works at once.
4. **Calculator and Grid:** profile once. If one cause stands out and is cheap to split, do it. If not, leave the 60 ms and write it here.
5. Measure again. **Target:** no stop over 50 ms caused by the palette, and no stop over 100 ms in all when the editor opens.

## Tests
`TerrainPicturesTest`, `MapBuilderStateTest`, `TileDrawTest`, `:app:testAndroidHostTest`, app compile, `:app:compileKotlinWasmJs`, CI. Before and after pictures of the palette for the report.
Commit: `APP: APP-243 the map editor's pieces are painted a slice at a time`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
