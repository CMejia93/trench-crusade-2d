# APP-242: a border round each objective in the colour of the side that would score it (plan)

Written against fbeaf927 (main, 2026-12-26, the planner). No code changed or run. Christian, 2026-12-26: "when a capture post is available, need to draw the border to it and color it with the color of the player that would get points at the end of the round".

**Lane, model, size:** [CODE] [Opus] (a new mesh in the 3D view), 45-60 min Active, on the PC (the pictures need the emulator).
**Collisions checked (fbeaf927):** APP-227: `TableRenderer.kt`, only its light values, no shared line. SCENARIOS-29: adds tables with objective pieces, no shared code; its tables get the border by themselves. SCENARIOS-24 to 28: may add end-of-Turn points in `sceneTurnEnd`, ordered: one that scores an objective in a new way also adds it to `objectivePoints` (step 1). Findings: none on these lines. Open PRs 146 and 147 (APP-164, APP-167): old, not these lines. Work not pushed from the PC could not be seen.

## Today
- 2D (`Board.kt`, `drawObjective`): the border is always gold; only a small diamond on the marker cell takes the holder's colour.
- 3D (`HdBoard.kt`, `hdMarks`): a gold square round the marker's cell only, never the piece, and never the holder's colour.
- `ViewState.objectiveOwners` (0 you, 1 the opponent, -1 nobody) comes from `objectiveController`. It leaves out II's extra 1 VP for a model within 1" (`sceneTurnEnd`), which a side can score without controlling the piece.

## What it does
- Every objective of the scenario (I, II, XI) has a border round its whole area (`Board.objectiveArea`: the piece, or the 3x3 cells of a bare point), in 2D and 3D, from deployment to the end.
- **One side would score more from it if the Turn ended now:** a solid, thicker border in that side's colour (`SideColors`, so it follows the colour picked in Options).
- **Nobody would, or both the same** (empty, or a tie): a thinner, dashed gold border. The dashes matter: gold is close to the opponent's default orange.
- It changes as soon as a model enters, leaves or is taken out. Models that may flee in the Morale step are not predicted.
- XI's secret priority objectives and other end-of-game points never change the colour: it would give the secret away.
- The Reliquaries (III) and Supply Caches (VII) keep their rings.

## Steps
1. **Engine.** `GameTurns.kt`: `fun GameState.objectivePoints(o: Pos): IntArray`, the VP each side would get from `o` if the Turn ended now: `vpPerObjectiveEachTurn` to `objectiveController(o)`, plus `rules.nearVp` to each side with a model within 1" (the test `sceneTurnEnd` uses; move it into one function both call). `fun GameState.objectiveLeader(o: Pos): Int`: the side with more, else -1. `InteractiveSession.kt`: `objectiveOwners` is filled from `objectiveLeader`, and its KDoc says so. Same field and type, so online play and saves do not change. `endTurn` keeps its scoring, order and log lines.
2. **The outline, once.** `play/RangeShape.kt`: `fun around(area: Set<Pos>, width: Double, dashed: Boolean, top: (Pos) -> Double): DoubleArray`, in the nine-number strips of `border`. Use the area's flat cells. For each cell side with no neighbour in the area, a strip just outside it, at the `top` of the cell outside (of the cell inside at the table's edge), so the border is one ring on the ground round the piece and does not climb its walls. Lengthen strips at outer corners so they close. Dashes as `border` has them.
3. **3D.** `TableRenderer.kt`: `class ObjectiveRing(val area: Set<Pos>, val r: Float, val g: Float, val b: Float, val held: Boolean)` and `setObjectives(key, rings, board)`, one mesh of its own built as `setRanges` does (`veil`, priority 6, dropped with the others in `destroy` and on a new board). Width 0.16" held, 0.09" dashed. `HdBoard.kt`: build the rings from `view.objectives`, `view.objectiveOwners` and `SideColors`; the key holds all three, the colours too, so a colour picked in Options shows at once. Take the objectives out of `hdMarks` and its key.
4. **2D.** `Board.kt`, `drawObjective`: the same two looks for a piece and for a bare point (the 3x3 square replaces the corner brackets and the inner dashes). Held: `maxOf(3.5f, c * 0.13f)` wide, with a thin dark line under it so it reads on light ground. Not held: today's width, dashed. Test the neighbours on flat cells, so a deck draws no line inside the piece. The diamond stays. The map builder has no owners, so it shows the dashed gold.
5. **Legend.** `Board.kt`, the objective row: a dashed gold square and one in each side's colour. `ui.legend.objective` in `en.json` and `es.json`: "Objective: the border has the colour of the side that would score it if the Turn ended now; dashed gold: nobody" / "Objetivo: el borde tiene el color del bando que puntuaría si el Turno acabara ahora; dorado discontinuo: nadie".
6. **Pictures** on the emulator, 2D and 3D, portrait and landscape: I with one objective yours, one the opponent's, one tied and one empty; XI with a 5" piece held; a table with a deck over an objective. The ring must be whole, and readable under a Move range. Send them with the report.

## Tests
- `ScenarioTest`: `objectiveLeader` for one side, a tie and an empty piece in I (Rulebook p.79).
- `HuntAndHighGroundTest`: II (p.80), one side only within 1" leads with 1 VP; controlling beats being near; both only near is -1. XI (p.97), the higher model leads, and a secret priority changes nothing.
- The forecast is the score: in I and II, with no Morale test due, `objectivePoints` summed over the objectives equals what `endTurn` adds to `vp` for them.
- `RangeShapeTest` (new): `around` on one cell, an L shape and a cell at the table's edge: closed, outside the area, right heights.
- `TableRendererTest`: another owner or colour builds the mesh again, the same key does not, `destroy` leaves nothing.
- A 2D drawing test like `DeckDrawTest`: the border pixel is `SideColors.mine`, `SideColors.theirs` or gold for owners 0, 1 and -1.
- App compile (Android and web), `:app:testAndroidHostTest`, `python tools/quicktest.py --run`.

**Phone test:** one line in 07's smoke check, at the Move step: "the border of an objective takes your colour when your model would score it, in 2D and 3D".

Commit: `APP: APP-242 objective borders in the colour of the side that would score`.

## Amendment (2026-12-26, SCENARIOS-24)
IV Trench Warfare, added since, scores its three Trench sections at the end of every Turn (Rulebook p.83), so they get the border too. They are areas, not entries of `Scenario.objectives`:
- Step 1 also: `TrenchWarfare.kt`: `sectionPoints()`, the VP each section would score each side, which `scoreSections` now uses as well (same scoring, order and log lines), and `sectionLeaders()`. `ViewState.sectionOwners` (default empty) carries the leaders; the screens take the areas from `Board.scoredSections`. Protocol 19; a match saved with 18 still opens.
- Steps 3 and 4: objectives and sections go through one list of areas (`scoreAreas` in `Board.kt`).
- Tests: `TrenchWarfareTest`: empty, attacker alone, defender alone, both, and the forecast is what `scoreSections` adds. Step 6: IV with a section of each colour.
- `RangeShape.around` takes a `top` that is null off the table (it then uses the cell inside). A corner square level with neither strip is left out: beside a trench bank it looked like a stray dot.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-26T07:18:00-05:00 | 2026-12-26T08:48:17-05:00 | 1h 30m | e9bb135a | part: steps 1-2; stale check: small drift; wait: APP-240 |
| 2 | 2026-12-26T11:21:00-05:00 | 2026-12-26T11:50:19-05:00 | 29m | 0c5de5d6 (PR 277) | done; amended |

Started 2026-12-26T07:18:00-05:00 · Resolved 2026-12-26T11:50:19-05:00 · Elapsed 4h 32m · Active 2h 0m

## Outcome (2026-12-26)
**Intent.** Christian asked for a border round each objective in the colour of the player who would get its points at the end of the round.

**Applied solution.**
- Engine: `objectivePoints` and `objectiveLeader` (`GameTurns.kt`), `sectionPoints` and `sectionLeaders` (`TrenchWarfare.kt`); `ViewState.objectiveOwners` and the new `sectionOwners` come from them.
- 3D: `RangeShape.around` makes the ring, `TableRenderer.setObjectives` draws it; the gold square on the marker cell is gone (`Mark.outlineOnly` with it).
- 2D: `scoreBorder` in `Board.kt`, used by the map and by the legend's three squares.
- Differences from the plan: the amendment above, and the corners of a dashed ring are always drawn. A ring beside a hedge or a bank lies on top of it, so it changes height with the ground.

**Tests.** Quick picks 2,656 passed, all app tests 495 passed, `ScenarioTest` with its slow whole games, the Android and web compiles, CI on PR 277. On the emulator (`-gpu host`), 2D and 3D, portrait and landscape: I (one each, a tie, an empty one), XI with a 5" piece held, IV with a section of each colour, a table with decks in its objectives, a Move range over a ring.

**Left out.** Nothing.

**Phone test:** smoke step 5 (Move).
