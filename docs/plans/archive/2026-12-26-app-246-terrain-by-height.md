# APP-246: terrain shown up to 2" above the selected unit (plan)

Written against 64c2d7d (main, 2026-12-26, planning conversation). No code changed or run. Christian, 2026-12-26: "while an unit is selected either by activation or by focusing on it display terrain at their level plus an extra 2 inches up, try to copy the method that xcom 2 uses to display multiple height levels on a map".

**Lane, model, size:** [THREAD] [Opus], 3-4 h Active in three parts (compare MOVE-17, 3h 7m, and APP-50, 39 min). Gate: Christian looks at P2 on his phone before P3 merges.
**Waits:** ⛓ SCENARIOS-25 part 1 (PR 279): it changes the same lines of `FocusSet.blocked`, `TableCamera.pickSpot` and `TableMeshes.deck`.
**Collisions checked (64c2d7d):** SCENARIOS-25 (PR 279): locked. MOVE-23 (PR 280, not merged): what a climb costs and rolls, no shared drawing code; the lines both add to 03 and 06 are rebased by whoever lands second. APP-244: merged, nothing left to order. SCENARIOS-33: `TableMesh`, ordered: whoever lands second rebases, and its new pieces get their caps by step 3. APP-28 H7: `GameScreen.kt`, ordered. APP-227: `TableRenderer.Dials` only. SCENARIOS-26 to 29: new pieces go through `Builder`, so they get their caps by step 3. APP-245, APP-243 (findings): none. Uncommitted work on the PC cannot be seen from here.

## What XCOM 2 does
From players' descriptions; its code was not read. The view has a current floor. Roofs and floors above it are taken away. A soldier inside a building opens it, and the wheel or F and C move the view up and down a floor. Two complaints to avoid: the roof often stays opaque with a selected soldier inside, and a hidden floor cannot be picked until the view is raised by hand.
(steamcommunity.com/app/268500/discussions/0/ 412446292772129481, 412446292773221719, 412447524179215269.)

## Decisions
| Matter | Decision |
|---|---|
| Ceiling | The unit's height (`board.heightAt(pos)`, at least 0) + 2". On the ground 2", on a 3" platform 5". In a dug trench it counts from the ground, or the whole table would vanish |
| Which unit | First that applies: the action playing (the highest of actor, target and both ends of a move, held until it ends); the armed target or aimed cell with the active model (the higher); the previewed unit; the active unit, yours or the opponent's. None: the whole terrain shows |
| Where | The whole table, 3D and 2D. Not the Eye view, deployment or the map builder |
| Cut terrain | Sliced flat at the ceiling, the slice in one dark hatched colour, so a 4" wall reads as going on up and not as a 2" wall |
| Decks | One above the ceiling is not drawn. Neither is one over the unit, whatever its height |
| Models | Never hidden. One on cut ground keeps its true height, with a thin line down to the slice and its height beside it |
| Reach, ranges, objectives | On cut ground they lie on the slice, reach with a dashed edge, so higher ground the unit can climb to still shows |
| By hand | ▲ and ▼ under the camera row, with the ceiling between them (`2"`, `5"`, `All`): one step is the next standable height of this table + 2". PageUp and PageDown do the same (the wheel keeps its zoom, and with Ctrl it is the browser's own zoom). A new selection goes back to automatic. They replace the Ground / Upper switch |
| Tap on a slice | Raises the ceiling to that spot's height + 2"; the next tap acts. A tap on a model always means the model |
| Option | "Terrain by height": On (at first) or Off (all terrain always, ▲ ▼ still work) |
| Rules | Drawing only. Line of sight, cover and movement do not change, nor do `PROTOCOL` and saved matches |

## P1: the rule, in the engine (`play/HeightCut.kt`, pure)
1. `HeightCut(ceiling: Int?, under: Set<Pos>)`, null for no cut: `isCut(board, p)`, `deckShown(board, p)`, `top(board, p, over)` = `TableMeshes.shownTop` held to the ceiling. `under`: the cells of the joined deck over the unit.
2. `HeightCut.of(view, board, fx, armedTarget, aimedCell, previewId, byHand, on, eye)` as the table says, and `steps(board)`: the ceilings ▲ and ▼ go through.
3. `TableMesh`: `Builder.box`, `slab`, `drum`, `barrel`, the columns and the raised ground each note their footprint, foot and top. `TableMeshes.caps(solids, ceiling)` gives a flat face for each one the ceiling passes through (a slab only where its top is above it). Pieces have no bottom, so without caps a cut one is a hole.
4. `TableCamera.pickSpot` and `sees`, `FocusSet.isHidden` and `blocked` take the cut: what is not drawn neither stops a finger nor hides a mark. `pickSpot` says when it met a slice.

**Tests, failing first** (`HeightCutTest`, `DeckViewTest`, `FocusSetTest`): ceilings on the ground, on 1", 3" and 5", in a dug trench; attacker below and target on a roof; a climb from 0" to 5" (one ceiling throughout); a unit under a 3" deck, and on 1" ground under it; no selection. Caps cover every cut cell of each preset table, none lies above the ceiling, and none is made with no cut. A ray over a cut wall reaches the ground behind it. With no cut, mesh and picking are as before.

## P2: 3D
5. `terrain.mat`: `ceilLow`, `ceilHigh`, `ceilFade`. Above `ceilHigh` nothing is drawn; between the two the fragments dissolve with the 4 x 4 dither already there, over 200 ms, so a new ceiling needs no new mesh. The shadow pass cuts the same. Rebuild with `tools/build_materials.sh` (matc 1.75.1, address in the script).
6. `TableRenderer.setCut(cut)`: the values and the caps, one mesh of their own, made off the frame loop. They come on when the terrain above has gone, and go when it starts to come back. Decks not shown go through `setBoard` as today, by cell instead of all or none.
7. Embers, objective rings, base discs, highlights and ranges take their height from `HeightCut.top`. Add the line and height of a model on cut ground.
8. APP-50's see-through stays, for what is left below the ceiling.
9. `GameScreen`: `HeightCut` takes the place of `level` (its `LaunchedEffect`, `shownCell`, `modelUnder`, `deploySnap`). A ghost dragged onto a slice stands at its true height, and the ceiling rises only when it is let go: rising under the finger would move the point it picks.

**Check:** pictures on the emulator of Barracks Row, Crossroads and a trench table with a unit on the ground, on 3" and on 5", portrait and landscape, before and after. Time from selection to the cut on the emulator and in Chrome: no frame over 50 ms on the web (APP-240's rule). Send Christian the pictures and the APK.

## P3: 2D, buttons, option
10. `Board.kt`, in `drawOver` and not in the kept terrain pictures: a dark veil with a hatch on cut ground and walls, their height numbers (APP-205) above it; decks not shown keep today's dashed outline.
11. ▲ ▼ in `HudCameraBar`, 48 dp each, on every table with a height over 2". ▲ has a dot when the unit can reach, or aim at something, above the ceiling. The two keys in `Input.kt`.
12. `Settings.terrainByHeight`, its row in `Options.kt`, texts in `en.json` and `es.json`; the Ground / Upper texts go.

**Tests:** `HudLayoutTest` (the buttons at 360 x 640 and 640 x 360, clear of the other panels), `OptionsTest`, `SelectionTest` (select, preview, close, manual step, new selection), app compile, `:app:testAndroidHostTest`, the web build.
**Phone test (07):** select a unit on the ground beside a ruin, one on a roof and one under a catwalk; shoot at an enemy on a roof; tap a slice and climb onto it; ▲ ▼; the fps in 3D.

Commits: `APP: APP-246 P1 ...`, `P2`, `P3`.

## Amendment (2026-12-27, code)
- Step 3: the four SCENARIOS-29 pieces that are drawn face by face (pillbox shell, broken tops, ruined arms, craters' lips) say what they fill themselves, or their slices would be open. Seven cells of the wrecked tank are drawn lower than their height, so nothing is cut there.
- Step 6: the decks are a mesh of their own, always, so that they come and go without the table being built again; `setBoard` no longer takes them. The slices use the terrain's own material (parameter `slice`).
- The ceiling follows the unit picked, not one the mouse only passes over: the table would open and close under the pointer.
- Until P3, the button that shows Ground/Upper is, in the 3D table during play, the ceiling (`2"`, `5"`, `All`): a tap shows everything, another goes back. While models are placed and in 2D it is still Ground/Upper.

- P3: ▲ ▼ also work while models are placed, where all of the terrain shows until one is tapped (the Ground / Upper switch did that job). A choice below the lowest ceiling, `0"`, leaves out every deck, for tables whose decks are 2" or lower (Canal Docks). On the 2D map a model on a deck that is not drawn is left out, but for its mark, only where it stands right over another one.
- P3: PageUp and PageDown are in the Keys list; ▲ ▼ are drawn as high as the camera row and take touches over 48 dp.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-27T10:16:00-05:00 | 2026-12-27T11:09:00-05:00 | 0h 53m | `c4b67b1` (PR 309) | part: P1, P2, amended; stale check: small drift; in Chrome picking a unit takes no longer than before (software drawing, so the 50 ms limit is not measured); gate: his look on the phone (07), then P3 |
| 2 | 2026-12-27T14:37:00-05:00 | 2026-12-27T15:16:00-05:00 | 0h 39m | `f3d9850` (PR 310) | done: P3; Christian's phone check of P2 passed first; merged on his word at 16:38 |

## Outcome (2026-12-27)
**Intent:** with a unit selected, see what is round it at its own level: terrain shows up to 2" above it, sliced off there, as in XCOM 2.
**Applied:** the rule is `play/HeightCut.kt` (engine), used by both tables. 3D (`c4b67b1`): the material cuts and dissolves, dark hatched slices, decks left out one by one, a line and a height for models on cut ground. 2D, buttons and option (`f3d9850`): `CutShape` and `drawVeil` in `DeckDraw.kt`, `CeilingButtons` in `HudCamera.kt`, PageUp and PageDown, `Settings.terrainByHeight`. The Ground / Upper switch is gone. Tests: `HeightCutTest`, `DeckViewTest`, `FocusSetTest`, `LevelLabelsTest`, `TableRendererTest`, `DeckLevelTest`, `DeckDrawTest`, `HudLayoutTest`, `SelectionTest`, `KeysTest`, `OptionsTest`.
**Differences:** the Amendment above. The 50 ms limit per frame was not measured (Chrome in the cloud draws in software); picking a unit took no longer than before there.
**Left out:** nothing.
**Phone test:** APP-246 P3.
