# SCENARIOS-14, SCENARIOS-15: thicker straight trench walls, sandbag nests, clear ground round trenches, trench decorations (plan)

Written against 3503bb7 (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [THREAD] [Opus] both. SCENARIOS-14 3-4 h Active in four parts (compare SCENARIOS-12, 57 min, plus moving pieces on six tables). SCENARIOS-15 1-1.5 h, after it.
No gate: both choices are made (below).

## Christian's asks (2026-12-22)
- Trenches that border the battlefield at least 2" thick, not every section the same, some up to 4", with a sandbag nest on top when possible; always at least 2" between any trench and other terrain.
- Later the same morning: "make trenches borders always straight".
- Decorations inside the trench corridor.
- **Choice (decision card):** "Make the table wider": the added wall goes outside No Man's Land. Board 40" to 44", zones 26" to 28" apart.
- **Choice (second card):** 3"-4" sections take their extra 1"-2" from No Man's Land, only in front of those sections.

**Reading of "straight":** each section of wall is a plain rectangle with both long faces straight. Thickness changes only from one section to the next, across a gap in the trench, never inside a section.

## The rules
Rulebook p.31: trench corridors 2"-4" wide between raised ground 2"-4" high with flat tops, which may have other terrain on them; scatter terrain is decorative and ignored. p.19: trench walls up to 3" high are Open terrain, so are obstacles up to 1". p.7: at least 24" between the two forces at the start.

## Today (3503bb7)
`Maps.RIM = 1` (outer wall, `Terrain.WALL`, nobody enters) and `Maps.PARAPET = 1` (inner wall, 3" high, sloped ends), inserted as columns by `Maps.board` round a 36" layout; `Board.rim`, `parapet` and their helpers take any width. Trench runs are rows 0-8, 12-23 and 27-35 (`zoneTrenchRuns`), broken by two 3" gaps. Pieces stand right against the zone (x = 6 or 7) on all six hand-made tables, so the 2" rule means moving them.

## SCENARIOS-14
- **P1, 2" walls (45-60 min).** `RIM = 2`, `PARAPET = 2`. Tests first (`ZoneTrenchTest`, `RimTest`): board 44" wide, No Man's Land 24", zones 28" apart, both faces of every wall straight, a 50 mm base stands on the wall. Check every reader of `rim` and `parapet` that meant 1 (`fromLayoutX`, `Maps.board`'s `stretched` pieces, Trench Raider's reach in `GameTurns`, `deployView`). Map files keep the 36" layout.
- **P2, thick sections and nests (45-60 min).** Each run gets one thickness, 2", 3" or 4", from the layout's id (the same every time; its half-turn twin the same); at least one run per side is 3" or more where it fits. The extra 1"-2" stands on No Man's Land's first columns, only where 2" in front of it is clear. These cells belong to the parapet's feature (`Maps.isParapet`), so `layoutView()`, `MapIo`, the footprint and the height bands leave them out as they do the parapet. On a run 3" or thicker, a sandbag nest in the middle: a 5"-7" line of `Look.SANDBAGS` 1" high on the front column, closed at its ends, open toward the trench; behind it 2" (3" wall) or 3" (4" wall) of standing room. Tests: a 40 mm base stands in the nest on a 3" wall and a 60 mm one on a 4" wall, in Cover from the front and with Elevated Position over open ground (p.21); a model steps up from the corridor with no Climb roll; nobody deploys on it.
- **P3, 2" of clear ground (60-90 min).** New hard check `trench-clear` in `MapValidator`: no feature within 2" of a zone wall or of a dug trench (`TRENCH_CORRIDOR`). Left out: bridges, catwalks and boards that cross a trench, pieces standing on it (`onTopOf`), the junction's own parts, the nest, small scatter inside the corridor, craters and smoke (no walls). First print every table's violations; then move pieces on the six hand-made tables (keep objectives, levels and routes legal; swap a piece for a smaller one of its kind when it no longer fits) and make `MapGenerator` place by the rule (re-seed the five presets).
- **P4, views and close (30 min).** 2D and 3D draw the walls from the ground already: check textures, camera framing (`deployView`) and the map preview on 44". A contact sheet of every table (top-down and 3D) to `build/scenarios-14/`, attached for Christian. `docs/map-audit-v1.1.md`, and 07 smoke step 3.

Whole-game check: the slow scenario classes still finish with the usual spread on the wider table. If draws at the turn limit rise clearly, write a finding, do not tune.

## SCENARIOS-15
1. `TrenchDecor` (engine, pure): for a board, a list of (kind, x, y, turn, wall side) along the corridors of the zone trenches and the dug trenches, the same for the same table, half-turn symmetric: lanterns, ammunition boxes, shovels, a leaning ladder, sign boards, wire spools, sacks, puddles, pipes along the wall. About one per 5" of corridor, against a wall, none in the gaps or where scatter or a ladder stands.
2. Decoration only (scatter terrain, p.31): nothing in the rules, sight, movement, deployment, AI or map files reads it. A test proves the board is equal with and without it.
3. Original pixel art at the terrain's scale (44 px an inch) drawn by a script in `tools/terrain`, as the surfaces are. 3D: flat decals on the floor and the walls' faces, low boxes at most 1/2" high; 2D: the same pictures from above. Models are drawn over them.
4. `TableViewTest`: every decal lies on its floor or wall, none off the corridor. Frame time on the PC emulator within 1 ms of before. A picture of two trenches for Christian.

## Tests to run
`quicktest.py --run` after each part; the map classes (`MapsTest`, `ScenarioTest`, `MapPickerTest`, `MapGeneratorTest`, `PlacementScanTest`) after P1 to P3; seeded tests that move are re-seeded with a probe (reason in the Outcome). App compile and `:app:testDebugUnitTest` after P4 and SCENARIOS-15.

Commits: `SCENARIOS: SCENARIOS-14 P<n> ...`, `SCENARIOS: SCENARIOS-15 trench decorations`.

## Execution log (SCENARIOS-14)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T08:45:00-05:00 | 2026-12-22T11:32:00-05:00 | 2h 47m | PR 182 | done; stale check: small drift |

Started 2026-12-22T08:45:00-05:00 · Resolved 2026-12-22T11:32:00-05:00 · Elapsed 2h 47m · Active 2h 47m (about 55 min of it behind another thread's builds on the PC)

## Execution log (SCENARIOS-15)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T14:09:00-05:00 | 2026-12-22T14:15:00-05:00 | 6m | PR 190 | part: 1-4 built; stale check: small drift; wait: the PC (another thread's build, then its session stopped) |
| 2 | 2026-12-22T16:51:00-05:00 | 2026-12-22T17:20:00-05:00 | 29m | PR 190 | part: looked at on the emulator; wait: the PC (frame time) |
| 3 | 2026-12-22T19:28:00-05:00 | 2026-12-22T19:44:13-05:00 | 16m | PR 190 | done |

Started 2026-12-22T14:09:00-05:00 · Resolved 2026-12-22T19:44:13-05:00 · Elapsed 5h 35m · Active 51m

## Outcome (2026-12-22, SCENARIOS-14)
**Intent.** Christian: the trench walls look thin and uneven and the terrain crowds them. Straight walls thick enough to stand and fight on, with sandbag positions, and clear ground round every trench.

**Applied solution** (PR 182).
- **P1.** `Maps.RIM` and `Maps.PARAPET` are 2: the board is 44" wide, No Man's Land 24", the zones 28" apart. `Board.layoutView` picks the layout's own columns, so map files, the validator and the generator keep 36".
- **P2.** `Maps.wallThickness`: each section is a plain rectangle, 2", 3" or 4" thick in an order read off the layout's id, each held to the room in front of it (`room` in `Maps.board`); its twin is the same. `TerrainPieces.zoneParapet(len, thick)` puts a 5"-7" sandbag nest on sections of 3" or more. "Straight" was read as: each section is a rectangle, and the thickness changes only from one section to the next, across a gap.
- **P3.** `MapValidator.trenchCrowders` and the hard check `trench-clear`. Pieces moved on all six hand-made tables; Crossing Saps' bastions are 5" across and its levels now 3" and 5". `MapGenerator` keeps 2" beside the zones and dug trenches and leaves room for one thick section. New seeds: Burnt Convoy 837, Angel's Rest 478, Four Towers 13773 (its quarters are now rings and ruined buildings: with the 2" rule no seed to 20000 has a redoubt there and four towers), Buried Sap 12140, Smoke Hollow 534.
- **P4.** The views read the ground, so no code changed. Contact sheet of all eleven tables from `TableMeshes`.
- Walls by section, top to bottom: Gallows Redoubt, Cinder Shelf and Barracks Row 3", 2", 4"; Shattered Abbey 4", 2", 3"; Crossing Saps 2", 2", 3"; **Forward Saps 2" throughout**, because its dug trench runs 2" in front of the wall for the table's whole length.

**Tests.** `ZoneTrenchTest` (thickness, straight faces, twins, map file round trip, the nest's room for 40 mm and 60 mm bases, step up with no Climb, Cover, Elevated Position, `trench-clear` and its exceptions) and `RimTest`, plus the board's columns in eight other classes. New seeds, because the wider table changes where models are set up: `BloodFrenzyPromptTest` 28, 29, 46; `PointTargetSessionTest` from 5; `SpellSheetTest` 17. The golden table was made again.

**Measured.** 144 AI games a table, left/right/draw: Gallows Redoubt 69/68/7, Cinder Shelf 65/70/9, Barracks Row 78/64/2, Shattered Abbey 61/77/6, Forward Saps 53/56/35, Crossing Saps 66/53/25: draws as in MOVE-17's figures. Time per AI action 35.5 ms against 34.8 ms on main (24 games).

**Left out.** In a nest a small model sees little of the ground close in front (SIM-50, finding); the cost of `previewPoint` (APP-193, finding).

**Phone test:** smoke step 3.

## Outcome (2026-12-22, SCENARIOS-15)
**Intent.** Christian: decorations inside the trench corridor, so the trenches look lived in, with no effect on play.

**Applied solution** (PR 190).
- `TrenchDecor` (engine, `play/`): from a board, the things along its zone trenches and dug trenches, about one for each 5" of corridor, at least 2.5" apart, half-turn symmetric, each kind once before any comes again. None in the gaps, on scatter, under a deck, at an objective or at a ladder that is climbed; the decorative ladder never leans on the table's rim. It works from the terrain alone; fire, an Elemental Obstacle, an Altar or a gun only takes away what stood on its cells.
- Pictures: `tools/terrain/decor.py`, two layers with clear pixels (`decor-face`, `decor-top`) at the end of the terrain atlas, which is RGBA now. `terrain.mat` cuts the clear pixels out; `terrain.filamat` was compiled with matc 1.75.1. `TrenchDecor.Kind` repeats each picture's place, and a test compares the two.
- 3D (`TableMeshes.decor`): pictures hung on the wall, leaning on it or flat on the floor, boxes and an eight-sided spool at most 1/2" high. A sign's arrow points toward the middle of the table. 2D (`TerrainTiles.decor`): the same things from above, under every mark.

**Tests.** `TrenchDecorTest` (new: at a wall inside a corridor, symmetry and the same table again, how many, the board unchanged, the atlas), `TableViewTest` (every picture on its floor or wall, facing out, as dense as the surfaces), `TerrainTilesTest` (inside the corridor for each wall). Seen on the PC's emulator: all nine kinds in 3D; a model beside a puddle keeps its feet, ring and highlight in view.

**Measured.** Frame intervals on the PC's emulator, Gallows Redoubt with the whole table in view, about 375 a run, branch and main in turn: medians 16.6, 16.7 ms against 16.7, 16.7 ms, 95th percentiles 17.9, 18.5 ms against 17.9, 18.3 ms. The emulator is capped at 60 fps, so this shows that both hold 60, not how much room is left; no phone was measured.

**Left out.** From the whole-table view they are small and hard to spot; they show when zoomed in. Half the 3D table can vanish on Buried Sap, on main too (APP-202, finding).

**Phone test:** smoke step 3.
