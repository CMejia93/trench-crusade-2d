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

## Execution log (SCENARIOS-15)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
