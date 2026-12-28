# APP-257: nothing thin hides the target in the Eye view (plan)

Written against fe7a16d3 (main, planning conversation, 2026-12-27). No code changed or run.

**Lane, model, size:** [CODE] [Opus], 1.5-2 h Active, one pull request. No gate.
**Order:** after MOVE-26 (it changes `lintel`). Not beside SCENARIOS-33 or 34 (`TableMesh.kt`), APP-245 or APP-227 (`TableRenderer.kt`).
**Collisions checked (fe7a16d3):** MOVE-26 (being built): `lintel` in `TableMesh.kt`, ordered. SCENARIOS-33, 34: `TableMesh.kt`, ordered; what they add is covered by step 2 without more work. APP-245, APP-227: `TableRenderer.kt`, ordered. APP-258, APP-260, APP-259: `HdBoard.kt` or `GameScreen.kt`, other functions, ordered. The rest: none.

## What is wrong
APP-250 left 125 of 16,000 valid targets (0.8%) with none of their nine sight points showing: posts and boards on a trench's face, the crane's legs and beams, lintels. They are drawn only; the rules see past them.

## Decided
- What hides is left out of the picture, only while that target is aimed at, as the target's own cover is since APP-250.
- Only when the target shows in no other way, and as few things as possible. Terrain that the rules count is never left out.
- Line of sight and the rules do not change. The normal 3D view does not change.

## Steps
1. **Failing test:** in `EyeSeesTest` lower the allowed share from 1.2% to 0, with the kinds of thing that hide listed in the message.
2. **Name the dressing.** In `TableMeshes.parts` every drawn-only thing goes through one helper of `Builder` that knows where its triangles begin and end, under a key that does not depend on what else is drawn (kind and cell): the posts, bags and lumps of `bank`, `skirt`, `torn`, `lintel` and `span`, `TrenchDecor` items, `TableScatter` sides and things, and the thin parts of a crane. A cell's own column, obstacle, deck or ground never does.
3. **Choose what goes.** `EyeCamera.aside(...)`: for the aimed target, take the sight points the rules see (`Sight.showing`), and the lines to them. If one is clear in the drawn table, nothing goes. Otherwise take the line that crosses the fewest named things and give their keys. A line that also crosses something not named is not taken; if none is left, nothing goes and the test says which pair it was.
4. **Leave them out:** `build` and `parts` take the keys beside `over`; `TableRenderer.setBoard` and `HdBoard.kt` pass them on as they do `leftOut`. The table is made again only when the set changes, as now. They come back with another target, or when the Eye view closes.
5. A pair left over because of a mesh that stands over its cells is a mesh fault: fix it if it is one number, else set the test's limit to what is left (at most 0.1%) and write it in 06.

## Checks
- `EyeSeesTest`, `EyeCameraTest`, `EyeTableTest`: a target in plain sight leaves everything drawn; another target brings the things back; the normal view's mesh is the same, vertex by vertex.
- Time of `build` on the Old Front Line before and after: at most 5% longer. Time to choose on a change of target: under 20 ms on the PC.
- App compile, `:app:compileKotlinWasmJs`, CI. Two pictures of one pair the test names, before and after.
**07:** none; the smoke check's step 17 already asks for it.

Commit: `APP: APP-257 thin scenery no longer hides a valid target in the Eye view`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T16:42:00-05:00 | 2026-12-28T17:10:54-05:00 | 28m | 6304fbbb, PR 354 | stale check: small drift; done |

Started 2026-12-28T16:42:00-05:00 · Resolved 2026-12-28T17:10:54-05:00 · Elapsed 28m · Active 28m

## Outcome (2026-12-28)
**Intent:** a target the rules allow must show in the Eye view even when something thin that is drawn only stands before it.

**Applied solution** (PR 354):
- `Aside.kt`: `Trim` names a drawn-only thing by kind and cell, `Named` says which triangles are its, `EyeLines.aside` chooses what goes. `Builder.named` in `TableMeshes` notes or leaves out each thing; `EyeCamera.lines` carries the lines to the aimed target.
- `TableRenderer.setBoard` takes the lines, not the keys: the choice needs the drawn table, so it is made there, off the frame loop. The table is built again only when the set changes.
- Named besides the plan's list: ladders, deck posts, rafters, chimneys, copings, fallen stones, the irons and beams of a wagon, a tower, a mill, a landship, a barge and a strongpoint.
- Tests: `EyeSeesTest` (0 of 2,300 hidden, was 57), `EyeTableTest`, `TableRendererTest`.

**Different from the plan:** the uneven tops of ruin walls, a pillbox's roof and a crater's heaps stand over their height in the rules. They were not one number to fix without changing the normal view, so when they hide the target they are drawn again at the rules' height; they are never left out.

**Measured:** the normal view's mesh is the same as before on every map, vertex by vertex. `build` on the Old Front Line: 2 to 3% slower in the two pairs of runs that can be compared. Choosing: 5 ms the first time, 0.5 ms after. The two pictures were drawn from the mesh by a throwaway test, not taken in the app.

**Left out:** APP-267 (finding), 1 of 9,200 pairs in a larger sample.

**Phone test:** smoke check, step 17.
