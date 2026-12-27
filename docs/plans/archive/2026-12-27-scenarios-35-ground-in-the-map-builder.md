# SCENARIOS-35: choose a map's ground in the map builder (plan)

Written against c240d53b (the SCENARIOS-34 plan, on main cffbb951; planning conversation) and a1a96550 (the SCENARIOS-29 branch, `claude/project-thread-irwm1a`). No code changed or run. Christian, 2026-12-27: "plan and execute SCENARIOS-35".

**Lane, model, size:** [CODE] [Sonnet], 35-50 min Active, one part, no gate. Compare APP-200 (30 min) and SCENARIOS-18 (44 min). No new art, no rules, no `PROTOCOL` or map schema change.
**Waits:** ⛓ SCENARIOS-29, for the merge only: `Setting`, `MapLayout.setting` and the drawing of each ground are only on its branch. **The build can start now on top of that branch**: it changes none of `MapBuilder.kt`, `MapBuilderState.kt`, `TableStore.kt` or `MapEdit.kt`, and what this plan reads from it (`Setting`, `MapLayout.with`, `MapIo`) is finished there. Merge after it, rebased onto main (`git rebase --onto origin/main <the SCENARIOS-29 commit it started from>`). It does **not** wait for SCENARIOS-33 or 34.
**Collisions checked (c240d53b):** SCENARIOS-29: `Board.kt` (`groundSteps`), `TableLook.kt`, merge lock. SCENARIOS-33: adds six values to `Setting`, amended: whoever lands second names them. SCENARIOS-34: `TableStore.copyOf`, amended: whoever lands first does it. SCENARIOS-25 (PR 279): `MapEdit.kt`, `MapIo.kt`, `Board.kt`, other functions, ordered. SCENARIOS-26 and APP-246 (PR 281): `Board.kt`, ordered; APP-246 leaves the map builder alone. APP-243 (finding): the palette's pictures, not made worse (step 5). MOVE-23, APP-227, APP-146, SCENARIOS-27, 28, 31, 32, APP-245, BUILD-38: none. Text catalogs: many branches, ordered. Uncommitted work on the PC cannot be seen from here.

## Decided
1. **The chooser is a tab of the palette, "Ground", first in the row before Ruins**, not a button beside the name: at 360 dp the top bar already holds the name, undo, redo, Mirror and 3D. A tile for each ground; a tap changes the map at once, and Undo takes it back.
2. **All of `Setting.entries`, `PLAIN` included**, so SCENARIOS-33's six appear by themselves.
3. **New empty maps, and maps saved before, stay plain** until the player chooses. A copy keeps its table's ground.
4. **The 2D editor draws the ground, torn borders, walls and trench linings, but not the loose things** (crates, carts, litter). `TableScatter.Maker` rolls them in one run over the whole table, so every piece placed or moved would make them all jump, and they look like pieces but cannot be tapped. The 3D look and the match show them.
5. The palette's piece pictures stay as they are, on plain ground.

| `Setting` | Key `ui.maps.ground.` | English | Spanish |
|---|---|---|---|
| (the tab) | `ui.maps.ground` | Ground | Suelo |
| (line over the tiles) | `note` | Looks only: no rule changes | Solo cambia el aspecto, no las reglas |
| `PLAIN` | `plain` | Plain earth | Tierra sin más |
| `FOREST` | `forest` | Shelled wood | Bosque bombardeado |
| `FARMYARD` | `farmyard` | Farmyard | Granja |
| `WET_MUD` | `wet_mud` | Rain-soaked field | Campo empapado |
| `STONE_DUST` | `stone_dust` | Stone dust | Polvo de piedra |
| `CLAY` | `clay` | Clay field | Campo de arcilla |
| `CHALK` | `chalk` | Chalk field | Campo de creta |
| if SCENARIOS-33 is in: `COUNTRY`, `GARDEN`, `TOWN`, `WORKS`, `RAILYARD`, `QUAYSIDE` | the same, in lower case | Open country, Garden, Town, Factory yard, Railway yard, Quayside | Campo abierto, Jardín, Pueblo, Patio de fábrica, Patio ferroviario, Muelle |

`WET_MUD` is not called mud: mud is Difficult ground.

## Steps
1. **`MapEdit.setGround(l, s)`**: `EditResult.Done(ready(l).with(setting = s))`.
2. **`MapBuilderState.setGround(s)`**: nothing when it is the map's ground already; else through `done`, so it is one step of undo and is saved. The selection stays.
3. **`TableStore.copyOf`** passes on `setting` and `digs`. Both are left out today: a copy loses its ground, and a copy of Trench Line gets zone trenches it should not have (on main too).
4. **`MapIo.json`**: `coerceInputValues = true`, so a shared map with a ground this version does not know opens plain instead of being refused as "not a map".
5. **`MapBuilder.kt`**: in `Palette` the group becomes `PieceGroup?`, null for Ground; opening that tab puts away a piece in hand. `GroundTile`: the size, `panel(on)` and `FitText` of `PieceTile`, tag `maps.ground.<name>`, selected semantics, no drag. The list keeps the tag `maps.pieces` (`MapBuilderFitTest` allows it to scroll). Its picture: a `corner-ruin-stubs` on an 8" x 6" `MapLayout` of that setting with `zone = 0`, painted by `paintGround` (in slices on the web), kept in a map by setting and by whether the tiles are loaded. The editor opens on Ruins, as today.
6. **`Board.kt`**: `TerrainKey` gets `loose: Boolean = true`, handed to `groundSteps`; with it off, only the borders are drawn, from a new `TableGround.borders(board)` that never makes the scatter. `TerrainLayer` (only the map builder uses it) and the tiles turn it off, in the kept picture and in the direct `drawGround` when zoomed in.
7. The texts above in `en.json` and `es.json`; the Spanish ones marked for Christian in `docs/i18n-names-es.md`.

## Tests, failing first
- `MapEditTest`: for each setting, `setGround` changes the setting and no cell, height, piece or marker of the board; a later place, move, turn, mirror off and on keep it.
- `MapBuilderStateTest`: a ground chosen is saved once; undo and redo; the same one again adds no step; the selected piece stays selected. `everythingHasItsText`: every `Setting` has its key in both catalogs and no two read the same (this is what makes SCENARIOS-33 name its six).
- `TableStoreTest.everyBuiltInTableSurvivesACopy`: `setting` and `digs` too, with a table given a setting; import keeps the ground.
- `MapIoTest`: a file whose `setting` is an unknown word opens as `PLAIN`, its pieces unchanged.
- `TerrainTilesTest`: with `loose` off a table with a setting still differs from the plain one; a small piece added in one corner leaves the pixels of the far corner as they were (they change with `loose` on).
- `MapBuilderFitTest`: the Ground tab at all its sizes, in both languages, nothing cut and only the lists scrolling; a tap on a tile changes the saved map, Undo takes it back.

Commit: `SCENARIOS: SCENARIOS-35 choose a map's ground in the map builder`.

## Tests to run
`python tools/quicktest.py --run`, `:app:testAndroidHostTest`, app compile, `:engine:compileKotlinWasmJs`, CI. No games, no slow classes: nothing the rules read changes. In the final report: pictures of the tab at 360 x 640 and 1280 x 800 (`MAPS_PNG`), and one map on three grounds in 2D and 3D.

**Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Sonnet) | Dec 26 11:07 PM | Dec 27 3:40 AM Lima | about 1 h active, the rest waiting on SCENARIOS-29 | PR 287 | done |

## Outcome (2026-12-27)
**Intent:** choose a map's ground in the map builder.
**Applied:** all seven steps and the tests, as planned: `MapEdit.setGround`, `MapBuilderState.setGround`, `TableStore.copyOf` (keeps `setting` and `digs`), `MapIo` (`coerceInputValues`), the Ground tab and its tiles in `MapBuilder.kt`, `TerrainKey.loose` and `TableGround.borders`, the texts in both catalogs.
**Differences:** the tiles' ruin is centred on a table of at least 8" x 6" (the piece did not fit at the plan's spot). Built and tested on GitHub only (no Gradle in the cloud), on the SCENARIOS-29 branch, then moved onto main after PR 291. No screenshots and no 3D comparison were made: the run's picture files could not be downloaded from the cloud session.

