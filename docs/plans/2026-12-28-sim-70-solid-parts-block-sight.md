# SIM-70: solid parts of terrain block Line of Sight as they are drawn (plan)

Written against 883b0f86 (main, planning conversation, 2026-12-28). No code changed or run. Rules read: Rulebook p.15, p.19, p.30, p.31.

**Lane, model, size:** [THREAD] [Opus], 2-3 h Active, one pull request. No gate.
**Order:** before SCENARIOS-38 and SIM-69; APP-257 is in (PR 354: `Trim`, `Aside.kt`, `EyeSeesTest`). Not beside SCENARIOS-38 (it measures games) or anything that changes `TableMesh.kt` or `Sight.kt`. SIM-69 (finding) builds on the shapes made here.
**Collisions checked (883b0f86):** SCENARIOS-38: its measurements, ordered after this. APP-267 (finding): `upheaval`, taken in here. SIM-69 (finding): `Sight.kt`, the same shapes, after this. MOVE-25, RULES-38, MOVE-27 (findings): other functions, none shared. APP-103, APP-146, BUILD-41: none. Unmerged branches: leftovers of squashed PRs.

## Decided
- Christian, 2026-12-28 (APP-257): "Follow p.15 strictly", for players and the AI alike. Scatter (p.31, `Trim`) stays ignored.
- Christian, 2026-12-28 (this conversation): no wall or heap is drawn above the height the rules give it, so the drawing gives way there, not the rules.
- Christian, 2026-12-28: these parts give Cover (p.19), judged by the whole piece they belong to, as landmarks do since SIM-68.
- Moving, climbing, Impassable, MOVE-26's ceilings do not change.

## What the code says (read, not run)
- `Sight.blocker` knows a cell's height, a deck's slab and SIM-68's landmark shapes. Everything else solid is drawn only, in `TableMeshes` (`lintel`, `span`, `roof`, `ruined`'s chimney, `deck`'s posts and beam, `leaning`) and `WholePiece` (crane, windmill, water tower, landship, strongpoint, pillbox lip and cross).
- `TableLook.skyline` draws a ruin's wall up to 0.6" over its height, plus one course at a corner; `upheaval` draws heaps up to 16% over theirs and 0.92" in radius, so over the next cell (APP-267). Tables with paving already keep walls at or under their height (SCENARIOS-33).

## Steps
1. **Count first:** `EyeSeesTest`'s hidden targets by the part in the way (its `behind`), in the Outcome: which parts matter, and none missed below.
2. **Failing tests** (`SightTest`, p.15), each with only that part in the way: a lintel, a deck's post, a crane's leg, a chimney. Beside it the line that just passes is still clear.
3. **One shape, two readers.** Move the block, drum and clipping of `LandmarkShape` to a shape both use, and add `sim/SolidParts.kt`: for a board, the solid parts over each cell, in table inches. The drawing takes its sizes from it, as SIM-68 did, so they cannot drift apart: lintels and arches, rafters and tiles, chimneys, posts and beams of decks, the parts of the `WholePiece` dresses above and a pillbox's roof edge. What is picked by a hash or noise in `play` (rafters, chimney cell) moves to `sim` with it. Trim under about 0.1" (bands, bolts, slats) and `Trim` scatter stay drawn only, listed in the KDoc.
4. **`Sight.blocker`:** a cell with parts blocks a segment that meets one. Worked out once per board, shared with its copies (`withPieces`), null where a table has none, so other cells cost one array read. `looksOver` (SIM-50) does not look through them.
5. **Tops:** `ruined`'s `top` is held at or under the wall's height on every table, as it is on paved ones, a corner's extra course included; the same for the other uneven tops the count of step 1 names (trench walls, copings). `upheaval`: no heap over its Cover's height, none wider than its cell (this closes APP-267 (finding)). Only what stands over the height is cut: nothing under it gets lower, or SIM-69 grows.
6. **Cover:** a line stopped last by a part counts when the target touches the piece it belongs to, and that piece rises 1/2" above its feet and is at least as wide as its base (`runWidth`). Which piece: a deck's post or beam, the deck (touching the post, or more than half under the deck as in MOVE-17); a lintel, rafters or a chimney, the wall they stand on; the parts of a `WholePiece`, any of its cells. `touchesPiece` must not leave early for these, and `sheltered` (Non Pavebo, Court p.17) counts the same pieces. Tests for a post and a lintel, touched and not touched.
7. **The other readers:** `Sight.stop`, `EyeCamera.hit`, `Projectiles.stop` stop at the same parts. Check `BlastShape`, `GameBattery`, `Sight.seesPoint` against their own rules before changing them; write down what each does.
8. **Why a shot is refused:** `whyNotTarget` (called in `GameScreen.kt`) gets a line for a target hidden only by such parts, as `smokeHides` does for smoke, in both languages.
9. **Online and saves:** raise `PROTOCOL`, add the old number to `MatchRecord.READS` as SIM-68 did.

## Checks
- `EyeSeesTest`: the limit on targets behind solid parts goes from 3% to 0; its other way round (`a body in plain view is seen`) does not get worse. One test that each part hides what its picture hides, turned four ways, as for landmarks.
- `SightTest`, `DeckSightTest`, `SmokescreenTest`, `EyeCameraTest`, `EyeTableTest`, `TableRendererTest`, the network tests; `python tools/runtests.py --quick --focus` once; app compile; CI. Tests that play fixed games may need new seeds: check that the rules, not a fault, moved them.
- 400 AI games before and after on a table with ruins and decks and on one with a crane: each side's share of wins within 5 points, AI time at most 5% longer, else a finding.
- One picture each of a ruin and of the Mine Crater, before and after step 5, in the report.
**07:** none.

Commit: `SIM: SIM-70 solid parts of terrain block Line of Sight (Rulebook p.15)`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
