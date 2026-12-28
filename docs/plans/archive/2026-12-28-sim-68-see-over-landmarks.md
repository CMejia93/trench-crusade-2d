# SIM-68: a model sees over and past a landmark (plan)

Written against dc1cc1dc (main, planning conversation, 2026-12-28). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], 2-3 h Active, one pull request. No gate.
**Order:** before SCENARIOS-38 (it measures games on a table with a stone cross and a shrine), SCENARIOS-34 and APP-257.
**Collisions checked (dc1cc1dc):** APP-257: `EyeSeesTest`, `EyeCamera.kt`, `TableMesh.kt`, ordered after this. SCENARIOS-34: `TableMesh.kt`, `WholePiece.kt`, ordered after this. SCENARIOS-38: its measurements, ordered after this. PR 343 (APP-256, APP-258, TEST-25): no shared file. The open findings: none.

## Christian's finding (2026-12-28, online 1v1)
Aiming a gun in the Eye view with no valid target, a Pit Locust 5" up in plain view has no 👁, while another one lower down has. The shooter is a Trench Cleric 2" up.

## What the code says (read, not run)
- The 👁 is drawn for the enemies in `ViewState.coverMarks`, which is `GameState.sees`. The icon is right about the rule; the rule is wrong.
- `Sight.blocker` stops every line that crosses a `Terrain.WALL` cell, however high the line is (`Board.solid`). Every landmark is `WALL` on all its cells: statues, crosses, shrines, fountains, the chimney stump. Lava is too, so a flat pool hides what is behind it.
- They are drawn low or thin: a cross is a base 0.85" high with a shaft about 0.5" wide up to 3.5"; a fountain's basin is about 1"; a statue's plinth is 1.4" with a narrow figure on it.
- In the screenshot a monument on a low slab stands between the two models, and the line to the higher Locust passes over the slab; the line to the lower one does not. This fits, but the table and the exact spots are not known: step 1 proves it. It looks like The Pilgrims' Shrine (its Processional cross in the middle, the 5" Fallen belfry behind).

## Decided
- Rulebook p.15: a model sees what can be seen from behind it. p.30 makes a landmark Impassable; it does not say it blocks sight. So a landmark blocks the lines that meet its drawn shape, no others.
- This changes the rule result, not only the icon: such a target can also be shot when in range, by the AI too.
- Moving, climbing and Impassable do not change. Smoke, a map's rim and a bare `WALL` cell in no piece block at any height, as now.

## Steps
1. **Failing tests first** (`SightTest`, p.15): on The Pilgrims' Shrine, a `trench-cleric` 2" up and a `pit-locust` on the belfry's 5" top, the cross between them: seen. The same over a fountain and across lava on the ground. Still hidden: a model right behind a statue's plinth and figure, or behind the chimney. If the shrine pair is already seen, look for the pair on the other tables with a cross, shrine or statue before going on; if none is hidden by a landmark, stop and write what was found in 06.
2. **One shape, two readers.** New `sim/LandmarkShape.kt`: the solid boxes (x, y, height from and to, in inches) of each landmark by `Dress` or `StatueFigure`, turned as the piece is. `WholePiece.kt` and `TableMesh.column` take their main sizes from it, so the picture and the rule cannot drift apart. Small trim (chips, finials, a sword, a halo) stays drawn only. A plain landmark is its 3" block, a `TOWER` wall 7", lava nothing.
3. **`Sight.blocker`:** a `WALL` cell of such a piece blocks only when the segment meets one of its boxes. `Board` keeps the boxes by cell, made once, so other cells cost nothing more. `Sight.stop` and `EyeCamera.hit` use the same test; a point on such a cell still cannot be aimed at.
4. **Cover (p.19):** a landmark still gives Cover to a target touching it when it partly blocks the view. Lava is not 1/2" high and gives none: `Sight.rises`, and `ducks` in `GameAttacks.kt`.
5. **Look at each other reader of `Terrain.WALL`** and leave it unless it asks about sight: `flameLine` (a stream along the ground: stays), `Projectiles` (its flight must not stop in the air over a landmark), `highTerrainNear`, `Board.hasLos` (only the map checks use it: stays, so approved tables keep their figures).
6. **Texts:** the pieces' descriptions that say "blocks sight" (`TerrainPieces.solid`, `statue`, the piece texts in `i18n/`), in both languages.
7. **Online and saves:** both players must judge sight alike. Raise `PROTOCOL` and treat records of version 29 as earlier sight changes did (`git log -S"READS = setOf" -- engine/src/main/kotlin/tc/engine/play/net/MatchRecord.kt`).

## Checks
- A new test the other way round from `EyeSeesTest`: on every map, for random pairs, when all nine sight points are clear in the drawn table the rules see the target too. What is left over and is not a landmark goes in 06.
- `SightTest`, `SmokescreenTest`, `DeckSightTest`, `EyeCameraTest`, `EyeSeesTest` (its limit does not rise), `NewTerrainPiecesTest`, the network tests; then `python tools/runtests.py --quick --focus` once, app compile, CI.
- Time of a batch of AI games before and after: at most 5% longer.
- 400 AI games before and after on The Pilgrims' Shrine and The Town Square: each side's share of wins within 5 points, else a finding.
- One Eye view picture of the pair in step 1, with the 👁.
**07:** none.

Commit: `SIM: SIM-68 a model sees over and past a landmark (Rulebook p.15)`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Cloud project thread on the PC | 2026-12-28T08:49-05:00 | 2026-12-28T09:26-05:00 | 37m | PR 348 | done; stale check: no drift |
| the same | 2026-12-28T09:38-05:00 | 2026-12-28T09:42-05:00 | 4m | PR 348 | fix: CI 52315009844 (`PointTargetSessionTest` plays fixed games, and they changed: new seeds, no fault in the rules) |

Started 2026-12-28T08:49-05:00 · Resolved 2026-12-28T09:42-05:00 · Elapsed 53m · Active 41m

## Outcome (2026-12-28)
**Intent:** an enemy in plain view past a monument has the 👁 and can be shot.
**Cause, proved:** on The Pilgrims' Shrine ten pairs of cell centres (a Trench Cleric 2" up, a Pit Locust on the belfry 5" up) were hidden by the Processional cross alone, a base 0.85" high with a thin shaft. That this is the table of the screenshot is likely, not known.
**Applied solution:**
- `sim/LandmarkShape.kt`: the solids of every landmark, 7" for a tower's walls, 3" for a plain landmark, nothing for lava. `WholePiece` and `TableMeshes` draw from it; small trim (chips, a halo, a sword, a band) is drawn only.
- `Sight.blocker`, `Sight.stop`, `EyeCamera.hit` and `Projectiles.stop` stop at the shape. No point on such a cell can be aimed at (`Sight.seesPoint`).
- Cover (p.19): touching any cell of a landmark counts when any part of it hides part of the view. Lava gives none (`Sight.rises`, read by `ducks` too).
- Left as they were, for they do not ask about sight: `flameLine`, `highTerrainNear`, `Board.hasLos` and the map checks, the terrain pieces of Hide, Undo Creation and Gluttony.
- `PROTOCOL` 30. A match saved with 29 opens when it comes back the same.
**Tests:** seven new in `SightTest`; in `EyeSeesTest` one that nobody in plain view in the drawn table is unseen, on every map, and one that each landmark, turned four ways, hides what its picture hides.
**Measured, 400 AI games before and after, the same seeds and lists, wins of the left and the right side and draws:**

| Table | Before | After | Change, left and right | AI time |
|---|---|---|---|---|
| The Pilgrims' Shrine (III) | 192, 179, 29 | 181, 188, 31 | -2.8, +2.3 points | +1.9% |
| The Town Square (skirmish) | 207, 187, 6 | 195, 202, 3 | -3.0, +3.8 points | +2.6% |

Within the limits of 5 points and 5%.
**Differs from the plan:** the picture of the Eye view was drawn from the table's mesh by a throwaway test, not taken in the app: playing a match to that position was not worth it.
**Left out:** 9 of 377 bodies in plain view are still unseen, none because of a landmark: SIM-69 (finding).
**Phone test:** none.
