# Map audit for v1.1 (Phase 0)

What the map code carried over from v1.0.2 or from shortcuts, what was changed, and what the bundled data does not settle. Written before the generator was built; kept up to date with what was done.

## Findings and what was done

| Area | Before | Now |
|---|---|---|
| **Cover** | `Board.targetInCover` gave cover when the target stood on a cover cell *or any cover cell lay anywhere on the line*, however far from the target and however narrow. Broader than the rule (v1.1 keeps the contact rule). | Contact rule: the cover piece must touch the target's base, lie between shooter and target, be at least ½" high (every cover obstacle is 1"-2"), and be at least as wide as the base, measured across the line of fire. The shared engine does this (`Board.targetInCover(attacker, target, baseMm)`, called from `GameState.attackContext` with the target's real base), so the generator and the validator get the same answer as a game. Tests: `SimTest`, `MapsTest`, `MapGeneratorTest.coverNeedsContactWithAPieceAsWideAsTheBase`. |
| **Smoke** | Not modelled. | A Line-of-Sight overlay (`Board.isSmoke`, `FeatureKind.SMOKE`): blocks sight at any height, never changes movement, gives no cover. It is a cell overlay beside the terrain, so it can lie over any ground. Test: `smokeBlocksSightAtAnyHeightAndNothingElse` (also checks that movement costs are identical with and without smoke). |
| **Trenches** | `TRENCH` cells in 2"-wide strips with nothing beside them. A v1.1 trench is a 2"-4" corridor between two pieces of raised ground. | `TerrainPieces.trenchCorridor(len, corridor 2-4, bank)`: a corridor of TRENCH cells between two 3" banks (sheer on the corridor side, ramped at the ends) as one feature of kind `TRENCH_CORRIDOR`. The validator measures the width across the corridor along its whole length and requires a raised bank on both sides. The legacy bare-cell sections still load and play; the validator reports them as a warning, not a failure. The generator makes corridors only when the profile asks (`trenchCorridors`, used by the "Sunken Lane" table). |
| **Terrain spacing** | No 3" rule in code, but the hand-built tables kept ~3" between pieces by habit. | Not enforced anywhere. The generator uses a 1"-2" margin only to stop pieces sealing each other by accident; what counts is the width of the opening, checked per base size. |
| **Placement order** | `MapLayout.placements` array order. | Each feature has a stable id and a `setupOrder` / `placedBy` (players alternate); the five objective pieces are always the first five (`Maps.setupPlan`). `MapLayout.fixedTournamentLayout` marks a prebuilt layout (true for every table here) as against a live alternating setup. |
| **Objective control** | 3x3 cells round a point, majority wins (a 1" ring in effect). | The marker is a point *on* a terrain piece; the whole piece is the objective area (`Board.objectiveArea`). A model inside the piece counts; a model within 1" outside does not. Tables with bare objective points (the legacy tables) keep the 3x3 area, because they have no piece. |
| **Objective pieces** | Free-standing points on cleared ground. | Five ruined halls (`TerrainPieces.objectiveRuin`) placed first; objective pieces are `fixed` (cannot be moved or removed). |
| **Pieces on top of pieces** | Not possible. | `Placement.onTopOf`: the upper piece may overlap only the piece it stands on, adds its height to the ground there, and marks the lower piece `fixed`. |
| **Raised ground** | Called hills; edges implied by heights. | `FeatureKind.RAISED_GROUND`. Climbing still follows the heights (a step over 1" is a Risky climb costing its height, a drop of 3" or more is a Fall), which the engine already did; explicit per-edge sheer/climbable flags were *not* added: the heights say the same thing on the 1" grid. |
| **Deployment-zone exclusion** | Pieces never touch the 3 outer columns. | Kept, and now checked by the validator. It is a table-setup choice of this project (a 3" zone on each side), not a v1.1 placement clause. |
| **Movement through openings** | A 1"-cell flood fill. | The validator runs the engine's own movement search (`GameState.probeReach`) per base class with an opening-width filter (opening >= half the base: 1 cell passes up to 50mm, 2 cells for 60mm and 80mm). |
| **JSON** | A flat export with no version. | Schema 2 (`MapIo`): features with ids, kinds, explicit cells, objective markers, fixed flags, setup order, pairs; gameplay (`t`, `h`, `ob`) apart from the drawing hint (`look`). Files without `schemaVersion` migrate on load (cells grouped into features, objective points kept). |
| **Rules data** | v1.1. | No v1.0.2 wording was imported. |

## Not settled by the bundled v1.1 data (marked, not guessed)

- **Objective ties**: a tie leaves the objective uncontrolled. The bundled scenario text does not say more.
- **A base half over the edge of an objective piece**: the model's centre cell decides.
- **Whether a trench may stand outside a deployment zone** in the No Man's Land archetype: not hard-coded; the profile decides (`trenchCorridors`, default 0).
- **Golden Rules wording on terrain**: not bundled; nothing was derived from memory.
- **Sheer-surface and gap-jump rules at the opening/jump level**: the engine has no jump move, so the validator cannot test "gap wider than the base and at least 1" deep". It only measures openings and climbs.
- **Footprint percentage**: reported as a diagnostic (`MapMetrics.footprintPct`) with a profile range (default 20-45%), never a rule.

## Where things live

`:engine` (no Android or Compose imports): `TerrainFeature.kt` (kinds, features, setup steps), `Board.kt` (features, smoke, objective areas, contact cover), `Maps.kt` (rasterising placements into cells and the feature layer, setup plan, presets), `MapGenerator.kt` (profiles and stages A-J), `MapValidator.kt` (checks, report, diagnostics), `MapIo.kt` (schema 2 and migration). `:app`: drawing only.
