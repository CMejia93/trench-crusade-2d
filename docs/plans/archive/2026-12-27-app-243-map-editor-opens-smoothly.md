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
| 1 | 2026-12-27T22:03:04-05:00 | 2026-12-27T22:32:00-05:00 | 0h 29m | PR 327 | done; stale check: small drift |

Started 2026-12-27T22:03:04-05:00 · Resolved 2026-12-27T22:32:00-05:00 · Elapsed 0h 29m · Active 0h 29m

## Outcome (2026-12-27)
**Intent.** On the web, opening the map builder's editor does not stop the page.

**Applied solution.**
- **What the stop was made of** (first opening in a new browser): the first frame 125 ms, of which 78 ms were the browser preparing its drawing programs and sending the frame, and 11 to 17 ms the map drawn cell by cell because its picture was not there yet; cutting the surfaces' file into its layers; the six pieces painted twice, 16 ms in plain colours and 34 ms again with the surfaces.
- **Pieces in slices.** `paintPiece` (`Board.kt`): the ground a slice at a time, then `drawOver`, one piece after another. `boardPicture` stays as what the tests compare with.
- **Nothing painted twice.** On one thread the map, the grounds and the pieces wait for the surfaces (`groundReady`, the rule a match had already), and the map is not drawn cell by cell while its first picture is painted.
- **The surfaces cut one at a time** (`TerrainTiles.cut`), so a match gains too. Not in the plan; same cause.
- **The palette after the map:** its groups two frames later, its pieces two frames after that. Its place is kept.
- **Android:** painted off the UI thread as before; the palette's pieces now one after another.

**Measured** (headless Chrome, 874x402 at 3 pixels to the point, a new browser each time): stretches of work over 50 ms.

| What | Before | After |
|---|---|---|
| Editor, empty table | 125 to 129, 59 to 63, 65 to 71 ms | none, three times |
| Editor, random table | 157 to 169, 59 to 66, 83 to 104 ms | 52, 57, 53 ms, one each time |
| Calculator opened | 83, 57 ms | not changed |
| Grid | 84 ms | not changed |

Both targets are met. By its time, what is left with a random table is the editor's first frame, before the palette.

**Calculator and Grid (step 4).** Left as they are: about half of each stop is the browser preparing its drawing programs, the rest is spread over text and layout. No one cause to split.

**Tests:** `TerrainPicturesTest` (a flat piece, one with a deck and a trench the same pixel for pixel; the surfaces cut one at a time the same); 574 app tests, app compile, the web page's build. The palette looks the same before and after.

**Left out.** Nothing. **Phone test.** None.
