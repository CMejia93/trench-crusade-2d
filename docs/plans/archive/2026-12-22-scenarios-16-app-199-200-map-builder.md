# SCENARIOS-16, APP-199, APP-200: an in-app map builder (plan)

Written against d8d4735 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** SCENARIOS-16 [THREAD] [Opus], 1.5-2.5 h Active (engine: the map file, the piece catalogue, the edits, the play check). APP-199 [THREAD] [Opus], 2.5-4 h, after it (a new screen with drag). APP-200 [CODE] [Sonnet], 45-75 min, after APP-199. Compare SCENARIOS-6 (3 h 22m), APP-182 (31m) and APP-186 to APP-188 (43m).

## Christian's ask (2026-12-22)
"I'd like to have an in-app map builder."

**Choices (decision cards, 2026-12-22):**
- How a map is built: "Place ready-made pieces": from a palette, turned, with objectives set on them. No painting of cells.
- How strict the rules are: "Warn, block only broken maps": uneven sides, one level or crowded trenches only warn; a map is blocked when models cannot deploy, leave their zone, or reach the enemy or the objectives.

**Chosen by the planner, easy to change:** mirroring is on by default with a switch. The table is always the book's 36" x 36" with 6" zones (Rulebook p.79, p.93, p.98). The builder opens from Skirmish, beside the Map drop-down, as the warband builder does. Android and the web both get it.

## Today (d8d4735)
- A table is a `MapLayout` (`Maps.kt:25`): a list of `Placement`s of `Piece`s. A plain placement gets a half-turn twin, `central` stands in the middle, `single` stands alone, `onTopOf` stands on another piece. `Maps.board` turns it into a `Board`, adds the zone trenches, their walls and the rim, and **throws** when pieces overlap or leave the table.
- `TerrainPieces` has 64 pieces in `all`, plus catwalk, bridge, gantry, dug trenches, objective ruins and smoke as functions. A `Piece` turns only half way round (`rotated180`).
- `MapIo` writes JSON (schema 3) by cells per feature. It loses what an editor needs: the pairs (each becomes two single pieces) and `sectionRow` / `sectionCol`, so a dug trench read back no longer counts for the Trench Raider deed.
- `MapValidator.validate` returns named checks. Its hard ones mix "cannot be played" with the standards of the built-in tables.
- Skirmish picks a table by id through `Maps.byId` (`Setup.kt:138-145`, `TableBox`). The match itself needs only the `Board`: the web Worker, saved matches and the online protocol all carry a `BoardDto`, so a player's own table needs no change there.
- `Maps.wallThickness` reads the layout's **id**, so an id must never change when a table is renamed or shared.

## The rules
Rulebook p.28: 36" x 36" or 48" x 48". p.29: many pieces, two levels or more at least 3" apart. p.30: other terrain may stand on raised ground; landmarks are Impassable. p.32: one player may set up all the terrain, and the other then chooses the Deployment Zone. All of these are advice, so none blocks a map.

## SCENARIOS-16: the engine side
Tests first in each part.
1. **Map file, schema 4 (`MapIo`).** `placements` instead of `features`: each with its id, x, y, `central`, `single`, `onTopOf`, marker, and the piece itself (name, kind, section row or column, catalogue id, cells). Cells are written in full, so a saved map still opens after a piece is redrawn or removed. Defaults left out and no pretty printing. Schemas 1 to 3 still read. Every table of `Maps.all` survives the round trip: equal boards, pairs and `trenchSections`.
2. **Quarter turns.** `Piece.rotated90()`: cells, decks, ladders, and row to column for the section. Four turns give the piece back. Render every catalogue piece at 0, 90, 180 and 270 degrees in 2D and 3D; a piece that draws wrong when turned (vehicles and the horseman are drawn as one model) is fixed, or its catalogue entry allows only the turns that work.
3. **`PieceCatalog`** (`sim/`): stable id, group, name key, the sizes offered (for example a wall of 4", 6" or 8"), the turns allowed, whether it can hold an objective and where its marker goes. Groups: Ruins, Walls and cover, Raised ground, Trenches, Bridges and walkways, Hazards, Landmarks and wrecks, Smoke. It covers `TerrainPieces.all` and the pieces the built-in tables use, except the zone trenches and parapets, which `Maps.board` makes itself.
4. **`MapEdit`** (pure functions, `MapLayout` in and out): `place`, `move`, `turn`, `resize`, `remove`, `setMarker`, `setMirror`. Each returns the new layout or the reason it cannot be done (`OFF_TABLE`, `OVERLAP`, `NO_ROOM_FOR_TWIN`, `DECK_OVER_DECK`, `NOT_ON_PIECE`), and never throws.
   - Mirror on: a piece brings its twin. A piece dropped over the middle becomes `central` when it is the same turned half way round, else it is refused with the reason.
   - Mirror off: each pair becomes two `single` pieces. Mirror on again: the left half is kept and copied to the right, after a confirmation in the app.
   - A small piece dropped wholly on raised ground gets `onTopOf`. Moving a piece takes what stands on it along; removing it removes them.
   - Test: 2,000 seeded random edits; `Maps.board` accepts every layout `MapEdit` accepts.
5. **Play check.** `MapValidator.playable(layout)`: which checks **block** and which **warn**.
   - Block: `table-size`, `feature-ids`, `feature-boundaries`, `no-overlap`, `zone-room`, `zones-connected`, `zone-exit`, and for a map with objectives `objective-markers` and `objectives-reachable`.
   - Warn: every other failed check, among them `half-turn-symmetry`, `two-levels`, `trench-clear`, `objectives-protected`, `objective-count` and `no-unreachable-cells`.
   - Each result has the cells to mark on the map. Built-in tables and the generator keep today's hard checks.
   - `validate` must finish on an uneven map and on an empty one. Measure its time on the PC and on the web build, and write it in the Outcome: APP-199 step 6 depends on it.
6. **Whole games.** 24 AI games on each of three test maps (empty; crowded and uneven; five objectives, mirror off): no exception, no `invariantViolations`, no stuck game.

## APP-199: the builder screen
Common code, new file `MapBuilder.kt`; the state in `MapBuilderState` (plain Kotlin, tested without a screen).
1. **`TableStore`**, like `RosterStore`: own maps in `prefs("tables")`, one entry per map. Ids are `own-` plus a random part, made once and kept through renames. A map that cannot be read is listed as such and never breaks the rest.
2. **Your maps** (home): a card per map with its picture (`MapPreview`), name and state (Ready, Warnings, Cannot be played). Actions: Edit, Copy, Rename, Delete (with a confirmation). New map: Empty, Copy of a built-in map, or Random (`MapGenerator` with a fresh seed, then edited by hand).
3. **Editor.** The table from above with the game's own terrain art: split `renderTerrain` / `drawBase` (`app/.../Board.kt:532-653`) so they draw a board with `ViewState.EMPTY`. Pinch and drag to zoom and pan as in a match. The palette is a strip at the bottom in portrait and a column at the side in landscape: group chips, then pieces with their picture and size.
4. **Placing.** Drag a piece from the palette, or tap it and then the table. While dragged it shows its footprint and its twin's on the 1" grid, green where it fits, red with the reason where it does not. A drop on red puts it back. Tap a piece to select it: turn, size, copy, delete, and "Objective here" where it can hold one. The selected piece can be dragged. Mouse and keyboard on the web: `R` turns, `Delete` removes, `Ctrl+Z` undoes.
5. **Undo and redo**, 50 steps. The map is saved after every edit, so a closed app loses nothing. The Mirror switch stands in the top bar.
6. **Check panel.** Overlaps are refused at once by `MapEdit`. The full check runs away from the UI thread 1 s after the last edit on Android; on the web, whose page has one thread, only when "Check" is tapped or the editor is left, unless step 5 of SCENARIOS-16 measured under 100 ms there. Blocking problems are red, warnings amber, in plain words; a tap marks the cells on the map. A line says which scenarios the map fits (`Scenario.misfit`), for example "Claim No Man's Land needs 5 objectives, this map has 3".
7. **3D look** (Android, `TABLE_3D`): a button shows the map in `HdBoardPane` with `ViewState.EMPTY`, camera only.
8. All texts in both catalogues (`en.json`, `es.json`), and the names of the catalogue's groups.
9. Screenshots of the home and the editor at 411 x 891, 891 x 411 and 1280 x 800 attached to the report; go on without waiting.

## APP-200: play on your maps, and share them
1. `SetupState` gets the own maps from `TableStore`; `picked`, `shownMap` and `rest` look there as well as in `Maps`. The Map drop-down has a "Your maps" group. A map that cannot be played, or does not fit the scenario, is greyed with the reason. A "Map builder" button stands beside the drop-down and returns to Skirmish with the edited map picked.
2. Remembered setups and Rematch keep an own map by its id; a deleted one falls back to the scenario's own table. After an app update a map's stored check is made again before it is offered.
3. An own map's name is shown as typed, never through `shownName`, which translates.
4. Quick match and Warband vs warband keep to the built-in tables.
5. **Share:** `Device.share` sends the map's JSON (a file on the web), "Copy as text" too. **Import:** paste, or a file on the web (`openTextFile`). An imported map gets a new id only when its id is already used by a different map; the wall thickness can then differ, and the import says so. Text that is not a map, or is over 1 MB, or has cells off the table, is refused with a message and never crashes.

## Tests
- SCENARIOS-16: `MapIoTest` (new), `PieceCatalogTest`, `MapEditTest`, `PlayableMapTest`; `MapsTest`, `MapGeneratorTest`, `NewTablesTest`, `ZoneTrenchTest` and `DeckBoardTest` stay green with no golden value changed.
- APP-199: `MapBuilderStateTest` (place, refuse, turn, mirror, undo, redo, marker), `TableStoreTest`, a fit test of the home and the editor at 360 x 640, 640 x 360, 411 x 891 and 800 x 360, `NoHardcodedUiTextTest`.
- APP-200: `SetupStateTest` (an own map picked, unplayable, misfit, deleted), a round trip of Share and Import, refused texts; `SoloHostTest` with an own map's board.
- App compile (Android and Wasm) and `:app:testDebugUnitTest` for the app items.
- 07: one B test for APP-199 (drag from the palette, pinch, turn and undo by touch, in both orientations); smoke step 2 or the Skirmish step gets the "Your maps" line with APP-200.

Commits: `SCENARIOS: SCENARIOS-16 ...`, `APP: APP-199 ...`, `APP: APP-200 ...`.

**Left out:** painting single cells, 48" x 48" tables, editing the zone trenches, own maps in Quick match and Warband vs warband, an online gallery.

## Execution log (SCENARIOS-16)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T16:54:00-05:00 | 2026-12-22T17:28:00-05:00 | 34m | 8a87175 | part: 1-5 written; wait: the PC, busy with SIM-45 |
| 2 | 2026-12-22T18:13:00-05:00 | 2026-12-22T18:45:57-05:00 | 32m | 0ab060d, b0eaa56 (PR 191) | done |

Started Dec 22 4:54 PM · Resolved 6:45 PM Lima · Elapsed 1h 51m · Active 1h 06m

## Execution log (APP-199)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T22:18:42-05:00 | 2026-12-22T22:46:00-05:00 | 28m | 3f1f28c6 | done; stale check: small drift |

Started Dec 22 10:18 PM · Resolved 10:46 PM Lima · Elapsed 28m · Active 28m

## Execution log (APP-200)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T23:06:00-05:00 | 2026-12-22T23:36:00-05:00 | 30m | 515e2d88 | done; stale check: no drift |

Started Dec 22 11:06 PM · Resolved 11:36 PM Lima · Elapsed 30m · Active 30m

## Outcome (2026-12-22): SCENARIOS-16
**Intent.** The engine side of a map builder: save a table so it can be edited again, know the pieces, change a table safely, and say whether it can be played.

**Applied solution** (PR 191).
- **Map file:** `MapIo` writes schema 4 (`MapFileDto`: placements, pieces in full, `mirror`; about one line, defaults left out). Schemas 1 to 3 still read; `toDto` still gives the schema 3 form. Sides over 100" are refused. `MapLayout.mirror` and `MapLayout.with` / `Placement.with` are new; `Maps.stands` is the one place that turns placements into pieces on the table.
- **Turns and catalogue:** `Piece.rotated90`, `turned`; `PieceRef` (entry, size, turn) goes with a piece and into its file. `PieceCatalog.palette` is what the builder shows; entries and sizes not offered are only there so that built-in and generated tables are recognised. `PieceEntry.turns`, `markerOn`, `nameKey` (`piece.<id>`; **the texts are APP-199's to write**).
- **`MapEdit`:** the plan's seven edits plus `empty` and `problem`. `move(..., twin = true)` moves a pair by its twin. Refusals beyond the plan's: `DECK_TOO_LOW`, `SAME_TURNED`, `NO_SUCH_SIZE`, `NO_MARKER`, `NO_SUCH_PIECE`, `SAME_ID`, `BAD_PIECE`. `Done.dropped` names pieces taken off with a base, or left out when the mirror goes on. `NO_ROOM_FOR_TWIN` comes up only near the middle: on a mirrored table the twin has room wherever the piece has.
- **Play check:** `MapValidator.playable` gives a `PlayReport` (`blocking`, `warnings`, `playable`); each `MapCheck` has `cells` on the whole board. `zone-room` is now counted per zone and `objectives-reachable` from both sides, which changes nothing on a symmetric table. A count of objectives other than 0 or 5 warns.
- **Drawing:** a turned cart (2D), and the ladder and boards of a turned catwalk, bridge or gantry (3D), now follow the piece.
- **Tests:** `MapIoTest`, `PieceCatalogTest`, `MapEditTest` (2,000 random edits: 1,154 done, 846 refused, all buildable), `PlayableMapTest`, `DeckViewTest` (one more), and `PlayerMapGameTest` (slow, 85 s: 72 whole games on the three tables, none broken or stuck). `DeckBoardTest` and `MapGeneratorTest` changed only where they read the file's text.

**Time of `playable`** (12 runs, median; the first run is 0.4 to 0.7 s): empty table 135 ms on the PC, 483 ms on the web build under Node; 22 pieces 155 ms and 703 ms. So **APP-199 step 6 takes the slow way on the web**: only on "Check" and on leaving the editor. `MapEdit` refuses overlaps by itself, without this check.

**Pictures.** Every offered piece except the smoke clouds and duckboards was looked at in its first size at the four turns. All lie along their cells. Not seen in the 2D pictures: decks and heights, which the test's helper does not draw. Pieces drawn the same from front and back at every turn (vehicles, statues, the gun deck's gun), and some drawn cell by cell at 0 degrees too, are APP-201 (finding).

**Left out.** Nothing of the plan. **Phone test:** none (no screen yet).

## Outcome (2026-12-22): APP-199
**Intent.** Let the player make a table of their own by placing pieces, and know whether it can be played.

**Applied solution** (3f1f28c6).
- **`TableStore`:** one entry per map in `prefs("tables")` (`MapIo` JSON), and the last check beside it with the app version that made it: a new version checks again. `TableStore.all` gives APP-200 id, name, layout and state.
- **`MapBuilderState`:** the editor without a screen: hold, hover, place, move, turn, size, mark, mirror, undo, redo. `Checked.of` turns a `PlayReport` into lines (one per kind of problem, with its cells) and the scenarios that fit. `objectives-placed-first` is not shown: the player cannot do anything about it.
- **`MapBuilder.kt`:** Your maps, the editor, the palette, the piece panel and the check panel. A finger's drag along the list scrolls it, one across it (or after a long press) carries the piece, drawn 48 dp above the finger. Keys: R, Delete, Ctrl+Z, Ctrl+Y or Ctrl+Shift+Z, Escape.
- **`Board.kt`:** `TerrainLayer` and `boardPicture` use `renderTerrain` and `drawBase` as they are; nothing was split. `HdBoardPane` was not changed.
- **Tests:** `MapBuilderStateTest`, `TableStoreTest`, `MapBuilderFitTest` (home and editor at six sizes; a map built by drag and by two taps in both orientations; two fingers move no piece). `MAPS_PNG=<folder>` keeps their pictures. The web build was tried by hand in a browser at 1280 x 800: drag, move, turn, undo, check, zoom, random table.

**Differs from the plan.** The Maps button is in Skirmish already (the plan has it in APP-200): it returns to Skirmish without picking the map. A pair is selected by the piece that was tapped, its twin outlined thinner.

**Not tested:** touch on a real phone, and the 3D look on a device (07, APP-199).

**Left out.** Nothing of the plan. **Phone test:** APP-199.

## Outcome (2026-12-22): APP-200
**Intent.** Play on your own maps in Skirmish, and give them to others.

**Applied solution** (515e2d88).
- **Table list:** a "Your maps" group. A map that cannot be read or played, is not checked yet, or does not fit the scenario is greyed with the reason; one with warnings says so. Names are shown as typed (`mapName`).
- **Back from the builder:** Skirmish comes back with the map last edited picked.
- **Check after an update:** Skirmish checks unchecked maps (the picked one first) and Start waits for the picked one; Rematch checks it at once. A deleted map falls back to the scenario's own table.
- **Share / Copy as text / Import** (Your maps): `TableStore.import` takes `MapIo` text up to 1 MB; refuses text that is not a map, or with pieces off the table or overlapping. It keeps the id unless a different map has it or it is not an `own-` id; then it says when the walls change. The same map again (also renamed) is not added twice. Android imports pasted text only; the web also a file.
- **Tests:** `SetupStateTest`, `TableStoreTest`, `SoloHostTest` (a match on an own map's board). Web build tried in a browser: copy a table, check, back to Skirmish, play on it, resume after reload, import.

**Not tested:** on a real phone (Android Share sheet, the clipboard, pasting a long map); the web's file picker and saved file.

**Left out.** Nothing of the plan. **Phone test:** APP-200.
