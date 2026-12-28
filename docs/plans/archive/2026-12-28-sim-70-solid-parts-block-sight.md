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
| Code thread SIM-70 (secondary account, PC) | 2026-12-28T17:40-05:00 | 2026-12-28T18:58-05:00 | 1h 18m | PR 356 | done, all nine steps |

Started 2026-12-28T17:40-05:00 · Resolved 2026-12-28T18:58-05:00 · Elapsed 1h 18m · Active 1h 18m

## Outcome (2026-12-28)
**Intent:** what is drawn solid blocks Line of Sight and shots (Rulebook p.15) and gives Cover (p.19), and no wall or heap is drawn over the height the rules give it.
**Counted first (step 1):** of 2,300 pairs where one model sees the other, 31 targets were wholly behind drawn parts: posts of trench linings, seen right along the wall (12), ruin walls drawn over their height (about 10, some of them chimneys), lintels and arches (5), rafters and tiles (3), a strongpoint's posts (3), a crane's mast and a pillbox's roof edge (1 each); some had two in the way. No coping. Now none.
**Applied solution:**
- `sim/SolidParts.kt`: one list for each board, shared with its copies; `Sight`, `TableMeshes` and `WholePiece` read it, and its KDoc lists what stays drawn only. `RuinKind` (what a ruin was) moved to `sim` with the picks of roofs and chimneys. The clipping is shared with `LandmarkShape`.
- `Sight.blocker` and `Sight.stop`; `EyeCamera.hit` and `Projectiles.stop` stop at the same parts. A part that the eye or the point looked at is inside does not count, since a model may stand where a post is.
- Read by way of `Sight`, unchanged: `BlastShape` (a blast stops at a part, p.24), `GameBattery` (its lanes) and `Sight.seesPoint` (points aimed at).
- Cover as step 6 has it; `sheltered` (Court p.17) counts the same pieces.
- Tops: no ruin wall over its height, copings at most 0.1", crater heaps at their Cover's height and inside their cell (APP-267 (finding) closed). A lining's posts are level with it, and a wagon's straps and a strongpoint's rails stand 0.02" out: nothing hides behind them.
- `whyNotTarget` says "part of a building or other terrain in the way", in both languages. `PROTOCOL` 31; a match saved with 30 opens when it comes back the same.
**Tests:** nine in `SightTest`, one in `EyeSeesTest` (every piece's parts, turned four ways, hide what their picture hides) and its limit of 3% now 0, one in `TurnedTableTest` (both halves of a mirrored table have the same parts).
**Measured, 400 AI games before and after, the same seeds and lists, wins of the left and the right side and draws:**

| Table | Before | After | Change, left and right | AI time |
|---|---|---|---|---|
| The Train Station (skirmish) | 161, 233, 6 | 151, 244, 5 | -2.5, +2.8 points | -0.6% |
| The Canal Docks (XII) | 154, 239, 7 | 155, 243, 2 | +0.3, +1.0 points | +1.6% |

Within the limits of 5 points and 5%.
**Differs from the plan:** a window's bars are scatter (`Trim`) and go aside, for they are rods with gaps; a strongpoint's corner posts are solid parts. On mirrored tables a roof or a chimney is picked for a cell and its twin together, or the two sides would not see alike; a house in the middle of the table can have two chimneys.
**Left out:** nothing. Obstacles drawn narrower than their cells are SIM-69 (finding).
**Phone test:** none.
