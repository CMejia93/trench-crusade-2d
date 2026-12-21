# SCENARIOS-12: the zone trench's corridor the whole 6" zone, its parapet a 1" bank between the zone and No Man's Land (plan)

Written against 6667257 (main, 2026-12-21; the planner in the secondary account's project, cloud thread). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 1.5-2.5 h Active in two parts, no gate. Same code as SCENARIOS-11 (done in 1h 5m Active against 2.5-3.5 h planned): `Maps.board`, `TerrainPieces.zoneTrench`, `Deployment`, `MapValidator`, `MapIo`, the 3D and 2D views.

## Christian's ask and choice (2026-12-21)
- Ask, 9:39 AM: "the corridor must have the complete 6 inches deployment space since some models won't be able to fit otherwise (still can add little boxes or other trenches items)". Also asked whether the 1" is a division between the trenches and No Man's Land: no, today's rim is the trench's outer bank at the table edge; the division is the zone trench's 3" inner bank (answered in the thread).
- Read as: every cell of the 6" zone is the trench's floor at table level (TRENCH, 0"), so a large base fits anywhere in it; small scatter (crates, sandbags) may stand in the corridor without breaking the trench.
- **Choice** (decision card in this planning thread, 9:45 AM): **"1" bank between zone and NML".** The parapet that today fills the zone's inner 3" moves out of the zone, into a 1" bank of its own between each zone and No Man's Land. Board 40" wide: 1" rim, 6" corridor, 1" parapet, 24" No Man's Land, 1" parapet, 6" corridor, 1" rim. The zones are 26" apart instead of the book's 24" (the parapets are between them); No Man's Land keeps its full 24" of open ground. (Not chosen: the parapet on No Man's Land's first inch, 38" board; the zone dug 3" below the table like SCENARIOS-10.)

## Today (6667257)
- `TerrainPieces.zoneTrench(len, zone)` (~534): columns 0-2 the corridor (TRENCH, 0", `ZONE_CORRIDOR = 3`), columns 3-5 a bank 3" high sloping to 1" and 2" at each end. `Maps.board` (~572) paints it in runs clear of pieces and of the gap rows (`zoneTrenchRuns`, `zoneTrenchGaps`: rows 9-11 and 24-26 on 36"), Trench Raider section on column `ZONE_CORRIDOR / 2`; then widens the layout by `RIM = 1` column of `Terrain.WALL` at `RIM_HEIGHT = 3` on each side (`rimOf`, ~592). Layouts and map files stay 36" wide.
- `Board.rim` and its helpers (`fieldLeft`, `fieldRight`, `onBattlefield`, `isRim`, `edgeGap`, `atEdge`, `battlefield()`, Board.kt ~133-150); `BoardDto` carries `rim`.
- `Deployment`: `zoneCells` (~57) from `fieldLeft`/`fieldRight` and `zoneDepth`; `onZoneTrench` (~67) lets every zone-trench cell take a model at its height; `inZone` (~74); the AI puts shooters on the bank's top (+4, ~97). `GameTurns.kt` ~282 measures Trench Raider's 8" from the zone's front column.
- `MapValidator` measures `battlefield()`: `zone-room` (~104), `zone-exit` (~173), `trench-width-*` (~140, 2"-4"), `trench-present`, SCENARIOS-10's `trench-dug` leaving zone trenches out (~143). `MapIo.toDto` (~41) writes `battlefield()`; `MapGenerator` (~308) levels on `battlefield()`.
- Views: `TableMeshes.build` draws the rim as an earth bank (`TableMesh.kt` ~72) and revets the zone trench's banks toward the corridor (~362); `Board.kt` (app, ~511-521) and `Setup.kt` (~600-619) draw the rim as a bank with a line at the battlefield's edge; `HdBoard.deployView()` (~307) frames `zoneDepth + rim`.
- Small pieces in a zone: `Maps.board` breaks the zone trench on any row where a piece stands in either zone (finding SCENARIOS-9).

## Parts
- **P1, the corridor, the parapet and the board (about 1-1.5 h).**
  1. Failing tests first (`ZoneTrenchTest`, `RimTest`, `MapsTest`, `DeploymentTest`): a book-zone layout builds a board `l.w + 4` wide (40"): column 0 and 39 the rim as today; columns 1-6 and 33-38 the zone, every cell TRENCH at 0" on a trench row; columns 7 and 32 the parapet, 3" high on trench rows, sloping 2" and 1" toward each gap and table end like today's bank, level 0" ground on the gap rows; No Man's Land columns 8-31 (24"). A 120 mm base fits anywhere in a free corridor row band. Placements, objectives, smoke, ladders and sections shift +1 in the zones, +2 in No Man's Land, +3 in the far zone (layout x to board x); a central piece stays centred (36" layout middle 18 → board 20). The Trench Raider section is the corridor's middle column. `BoardDto` round trip keeps the parapet (`RimTest`).
  2. `zoneTrench(len, zone)`: the whole zone is corridor (`ZONE_CORRIDOR` goes; the corridor is `zone` wide). The parapet is a new piece or part of the same feature (`zoneParapet(len)`, 1" wide, same height profile as today's bank), so `Maps.isZoneTrench` still names the trench and the validator can tell the parapet apart (`Maps.isParapet`, or a `ZONE_PARAPET_ID` prefix).
  3. `Board`: a `parapet` width (1 on book tables, 0 on test boards and old 3" map files) beside `rim`, carried by `BoardDto` and the copy functions. `battlefield()` and `onBattlefield` keep the parapet on the battlefield (models cross it); `zoneCells`/`inZone` are unchanged (the zone is `zoneDepth` in from `fieldLeft`/`fieldRight`); a helper for No Man's Land's columns (`stripLeft`/`stripRight`) for the readers that mean the strip. `Maps.board` inserts the parapet columns between zone and strip when it widens the layout; `MapIo.toDto` writes the 36" layout back (drop the rim and the parapet columns), so map files and SCENARIOS-7's layouts need no change.
  4. Small scatter in the corridor: a piece of at most 2" x 2" and 2" high (crates, a sandbag stub; the `FeatureKind`s the layout may use there listed in the test) stands in the corridor without breaking the trench run (`zoneTrenchRuns`' `blocked`); larger pieces still break it (SCENARIOS-9). The scatter's cells are not set-up cells; `zone-room` still asks for its share of clear cells.
  5. Readers: `Deployment` (the AI's +4 for shooters on the bank goes: no bank in the zone; shooters prefer the corridor's front column behind the parapet), Trench Raider's reach (`GameTurns.kt` ~282: still measured from the zone's front column, so the parapet adds 1"), `Simulator`'s quick placement, the generator's lanes (`MapGenerator` on the strip helper). `Infiltrators` and other "within X of the zone" rules keep measuring from the zone; the 26" between zones is the parapets', as Christian chose.
  6. `MapValidator`: `zone-room` counts the whole corridor; `zone-exit` leaves the zone through a gap row or over the parapet (3" climb), and a 60 mm base still gets out; `trench-width` reads a zone trench as 6" by design (skip the 2"-4" check for zone trenches, as `trench-dug` does); the parapet is left out of `footprint` and of the height bands. Every current table and the generator's presets pass.
- **P2, the views and the close (about 30-45 min).**
  1. 3D (`TableMeshes.build`): the parapet drawn as the rim is (earth bank, revetment toward the corridor, plain slope toward No Man's Land); `TableViewTest` first: the parapet's top quads at 3" on columns 7 and 32 of trench rows, 0" on gap rows. `deployView()` frames zone, rim and parapet (`zoneDepth + rim + parapet`).
  2. 2D (app `Board.kt`, `Setup.kt` preview): the parapet shaded as a bank, the zones' lines on the corridor's front edge, the No Man's Land line inside the parapet.
  3. Contact sheet of one zone (top-down and 3D, a large-base figure in the corridor, a crate, the parapet and rim) with the SCENARIOS-6 renderer to `/mnt/project-files/scenarios-12/` (cloud) or `build/scenarios-12/`; not a gate.
  4. `docs/map-audit-v1.1.md`: the 40" board, the 6" corridor, the parapet and the 26" between zones (Christian's choice; book p.77, p.79). 07 smoke step 3: "models deploy anywhere in the 6" trench; nobody on the rim or the parapet at set-up".

## Tests to run
`python tools/quicktest.py --run` after each part; `ZoneTrenchTest`, `RimTest`, `DeploymentTest`, the map classes (`MapsTest`, `ScenarioTest`, `MapPickerTest`, `PlacementScanTest`) and the slow scenario game classes after P1; seeded tests that move with the wider board or the AI's new set-up re-seeded with a probe loop (reason in the Outcome). Engine web target. App compile and `:app:testDebugUnitTest` after P2 (watcher `app` request, then CI, from a cloud thread).

## Order and locks
- Runs before SCENARIOS-7 P2 (⛓ in 03): its six tables are validated and drawn on the 40" board, and its zone-trench checks (`footprint`, `trench-width`) change here. SCENARIOS-7's plan is amended; its stopped code thread is not touched.
- APP-171 (textures) runs after it and textures the parapet like the rim (amended). MOVE-17's decks stand in No Man's Land and take their board coordinates from the same helpers: not touched.
- Finding SCENARIOS-9: small scatter no longer breaks the zone trench (P1 step 4); larger pieces still do.

Commits: `SCENARIOS: SCENARIOS-12 P1 the whole 6" zone a trench corridor, its parapet a 1" bank before No Man's Land (Rulebook p.31, p.77)`, `APP: SCENARIOS-12 P2 the 6" corridor and the parapet in 3D and 2D`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
