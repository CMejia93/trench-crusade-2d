# MOVE-7: models may stand on flat-topped crate stacks and wrecks (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 40-60 min plus a phone look (one enum, the scan test, the 3D standing height).

**Decision (Christian, 2026-12-15):** both crate stacks and wrecks can be stood on, as the Rulebook allows (p.19: the players decide which surfaces can be stood on; p.15 for standing on a level). This replaces the 2026-12-12 call (MOVE-3: rubble only) for these two looks. Barrels, crates, pillars and the line pieces stay as they are.

## What exists (3ba7847)
- `Board.kt:24`: `enum class Look(val standable: Boolean)` with `CRATE_STACK(false)` and `WRECK(false)`; the comment above it records MOVE-3.
- `Geometry.place` (~171-185) refuses a base whose centre is on a non-standable obstacle or that reaches into one above its standing height.
- `PlacementScanTest` (MOVE-4) counted about 6,000 crate-stack and 8,000 wreck spots over all tables and five base sizes that would become legal.

## Steps
1. Set `CRATE_STACK(true)` and `WRECK(true)`; update the comment (decided 2026-12-15, MOVE-7).
2. Reaching the top: check that movement climbs onto these pieces like any other raised level (Climb, Rulebook p.17; the MOVE-5 "safe way up" test). If a stack or wreck is taller than a model can climb in one go, it is reached the same way as other levels; nothing special should be needed. Run `PlacementScanTest` and the MOVE-5 way-up test and update their expected counts, with the new numbers in the commit message.
3. Cover and LoS: a model standing on top is at the piece's height (it stands at the height of the cell under its centre), so it sees over it and gets Elevated Position where the rules give it. Check one case in a test.
4. 3D: standees on these pieces stand on their top surface (the standee height comes from the cell height; check `HdBoard`/`TableRenderer` use the same height and that the piece's mesh top matches it within a few mm). 2D: a token on a crate stack is drawn over the stack picture.
5. The AI: no change; it now finds these spots through the normal move plans. Run `QuickMatchTest` and `MapPickerTest` (quick samples) to be sure no game stalls.

## Tests
`PlacementScanTest` (new counts), a `StandOnPiecesTest`: a 32mm model ends a Move on a crate stack top and on a wreck top, sees over a 1" wall it could not see over from the ground. App compile on the PC.

**Phone:** add one line to 07's smoke check, "a model can be moved onto a crate stack and a wreck top, and its figure stands on it in 3D". No separate phone test.

Commit: `MOVE: MOVE-7 crate stacks and wrecks can be stood on (Rulebook p.19, Christian 2026-12-15)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T21:39:54-05:00 | 2026-12-15T22:12:00-05:00 | 32m | c8ac78f | done |

Started 2026-12-15T21:39:54-05:00 · Resolved 2026-12-15T22:12:00-05:00 · Elapsed 32m · Active 32m (incl. waiting on tests). Stale check: small drift (MOVE-8 and SIM-27 changed placement; `Geometry.place` still gates on `standableAt`, so no change was needed there).

## Outcome (2026-12-15)
**Intent:** let models stand on crate stacks and wrecks (Rulebook p.19), as Christian decided.
**Applied:** c8ac78f: the two `Look` flags set to standable (Board.kt, comments updated); the 3D meshes of both looks now have a flat top over the whole cell, so a standee on any cell stands on the drawn surface (TableMesh.kt); `StandOnPiecesTest` (a 32mm model climbs onto and stands at 3" on each, barrels, crates and pillars still refused, sight over a 2" wall from the top). Movement needed no change: the existing Climb handles the 3" step. `PlacementScanTest` has no fixed counts and stayed green. Quick suite 1541 and the slow list green, run in a clean worktree because other threads had uncommitted edits in the shared tree. No AI change.
**Left out:** the 2D token drawing was not touched (tokens already draw over terrain); the 3D look is for Christian's phone check (07 smoke step 5).
