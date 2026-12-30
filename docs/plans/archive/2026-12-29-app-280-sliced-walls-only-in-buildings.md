# APP-280: the whole map by default, sliced walls only for a unit in a building (plan)

Written against 66301d63 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 1h 15m to 1h 45m, one pull request, no gate.
**Order:** start after APP-279 is merged (being built in `.worktrees/app-279`).
**Collisions checked (66301d63):** APP-279 (backlog, being built, uncommitted): `GameScreen.kt` (other lines), `SelectionTest`, `en.json`, `es.json`, ordered. APP-278 (PR 390): `HdBoard.kt`, `HudTargets.kt`, none of them changed here; `docs/07-phone-tests.md`, other lines. APP-262, APP-263, TEST-26, TEST-27 (findings): other functions. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, they rebase on this. The other findings and 03 plans: none.

## Asked (Christian, 2026-12-29)
"by default display all the map height, switch to the sliced walls when a unit is moving into or starts its movement inside a building (4 walled space, like a ruined house or a bunker)". It changes APP-246, which slices the terrain 2" above whatever unit is selected.

## Decided
| Matter | Decision |
|---|---|
| Default | The whole terrain shows, on both tables, with a unit selected or not |
| Sliced | The view of APP-246 as it is (the whole table, 2" above the unit, dark hatched slices), when one of these is inside a building: the active unit; with none active, the unit selected to be activated; the end or any cell of the route laid; the actor, or any cell of the path, of the action playing, yours or the opponent's |
| Not enough | An enemy inside, aimed at from outside: the whole terrain stays, with APP-50's see-through |
| When it switches | A route: when the finger lifts, not while it drags (the point under it would move). A move that plays: from its first frame to its last. A unit that ends inside stays sliced until its Activation ends |
| Inside | At ground level, within a piece with walls on all four sides: ruined houses, halls, pillboxes, the ruined tower. A doorway or a breach in the outer wall is not inside. Nor are a corner ruin, a gantry, a trench, or a roof or upper floor (nothing of the building stands over 2" above those) |
| Deck right over the unit | Still left out, building or not, or a unit under a catwalk could not be seen. Nothing else is cut then |
| Getting in | A tap on a wall or roof of a building the move cannot end on, while the move can reach the inside: slices, and is all the tap does; the next one lays the route |
| By hand | ▲ ▼, PageUp and PageDown as today, until the next choice |
| Option "Terrain by height" | On (at first): as above. Off: all terrain always. The old "always sliced" goes |
| Rules | Drawing only: no rule, `PROTOCOL` or saved match changes |

## Steps
1. **`Board.indoors: Map<Pos, TerrainFeature>`** (`sim/Board.kt`, `by lazy`, for drawing only). For each feature of kind `RUINED_BUILDING` or `TOWER`: a wall is a cell of it with `Look.MASONRY` or `Terrain.WALL`; it counts when at least a third of the cells along each of the four sides of its bounding box are walls. (Halls have wide doors; a gantry has no wall on one side.) Inside: its `up == 0` cells that are no wall and whose four neighbours are all cells of the piece. Use `f.cells`, not `featureAt`: another piece can stand on the floor.
2. **`HeightCut.of`** (`play/HeightCut.kt`) gets `route: List<Pos> = emptyList()`, the cells of the route laid. The order of what decides stays, but:
   - The action playing slices only when its actor, a cell of its `Travel.path` or the active unit is in `indoors`. Otherwise go on to `byHand`, then to no cut; do not fall to the active unit's own ceiling.
   - The active, armed, aimed and previewed cases slice only when the active unit (with none, the previewed one) or a cell of `route` is in `indoors`. The last cell of `route` counts for the height and for `under`, as an aimed cell does.
   - Not sliced: `HeightCut(null, under)` with the deck over the unit, or `NONE`.
   - A deck that one of the units or ends counted stands on is never in `under`. Today a climb from under a deck onto it hides that deck (`show` joins the decks over both ends).
   - `byHand <= it.ceiling!!` fails once `auto` has no ceiling: with none, `under` is empty for a choice made by hand.
   - Keep today's numbers in a function of their own, so that the ceiling tests still call them directly.
3. **`GameScreen.kt`** (~606): pass `route = pendingMove?.takeIf { it.path?.held == null }?.cells`, plus the end of a Retreat. `HdBoard`, `Board.kt` and `TableRenderer` take the cut as now: check that a cut with no ceiling but an `under` draws in both (today only `HeightCut.ground` makes one).
4. **The tap that opens a building**: in `tapMap`, before `tap`, when the prompt is `PickAction`, `id` is null, nothing is aimed and `cut.ceiling` is null: `p` belongs to a building with `indoors` cells, `p` is not in `moveMode(pa).cells`, and one of those cells is. Then `byHand = HeightCut.over(ground of that cell)` and return. It goes back with the next choice, as every ceiling set by hand.
5. **After a drag** (~1399): `raise` stays for a ghost let go on a slice. It must not undo step 3 when the ghost is inside: look at the order.
6. **Texts**: `ui.options.terrainByHeight.note` in `en.json` and `es.json`: all terrain shows; when a unit is in a building or moves into one, it is sliced off 2" above it, so walls and roofs do not hide it; the rest of the note stays. KDocs of `HeightCut` and the comment at ~601.

## Tests (failing first)
- `HeightCutTest`, new:
  - `indoors` on every `PieceCatalog` entry and every preset table: every `TerrainPieces.building`, `objectiveRuin`, `barracks`, `ruinedBuilding`, pillbox and tower has some, in all four turns; corner ruins, gantries, walls, trenches and scaffold towers have none; a doorway is not in it. If a building fails the "third of each side" rule, change the rule, not the piece.
  - On a table with a house and a pillbox: a unit outside gives `NONE`; inside, a ceiling of 2"; on the pillbox's roof, `NONE`; a route in, out and through; a `Travel` in, out and through; a shot from inside, and one from outside at a unit inside; the opponent's move in; a unit under a catwalk leaves out that deck alone; a climb from under a deck onto it shows the deck; by hand before and after; the option off; the Eye view.
- `HeightCutTest`, today's ceiling tests: on the function of step 2. The two on `NONE` and on the deck over the unit follow the new rule.
- `SelectionTest.theCeilingFollowsTheUnitUntilItIsMovedByHand`: a unit picked in the open reads "All"; ▼ and ▲ move it; another unit picked: "All" again. `withTheOptionOffAllOfTheTerrainShows` stays.
- `SelectionTest`, new, with a unit beside a house: a tap on its wall slices and lays nothing; a tap inside lays the route and it stays sliced; ✕ and the next unit: "All".
- `TableRendererTest`, `DeckDrawTest`: a cut with no ceiling and an `under` leaves out that deck and draws no slice.
- Run: `python tools/runtests.py --quick --focus`, `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI.
- Look once, 3D and 2D, landscape and portrait: a unit in the open beside a ruin, walking in, inside, walking out; a pillbox.

**07:** in "APP-246 P3" rewrite steps 1 to 3: a unit in the open shows everything; one inside a ruin or walking into one slices it; a tap on the wall of a ruin in reach opens it, the next tap lays the way in; ▲ ▼ as they are. No new phone test.

Commit: `APP: APP-280 the whole map shows, sliced only for a unit in a building`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 29 7:28 PM | 8:28 PM | | engine, app and tests; PR 394 | stale check: small drift (APP-279). The look on screen was not done: the emulator did not boot |

## Outcome (2026-12-29)
**Intent:** the whole map height shows by default, sliced only for a unit in a building.
**Applied solution:** `Board.indoors`, `HeightCut` (`route`, `indoors`, `opens`), `GameScreen` (the route once the finger lifts, the tap that opens a building), option note in en and es.
**Differences from the steps:** the ceiling tests pass every cell as `indoors` instead of calling a separate function; while a ghost is held the route laid before counts; the fort's keep has no walls, so it has no inside; the drag's `raise` needed no change.
**Not done:** the look in 3D and 2D, landscape and portrait, left to 07 "APP-246 P3".
