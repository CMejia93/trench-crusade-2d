# SCENARIOS-34: the random tables, Trench Line and the Armoured Train in a place of their own (plan)

Written against b5a5b6cd (the SCENARIOS-33 plan, on main cffbb951; planning conversation), 90c902b2 (the SCENARIOS-29 branch, `claude/project-thread-irwm1a`) and ec50809b (SCENARIOS-25 part 1, PR 279). No code changed or run. Christian, 2026-12-26: "all talbles have the same terrain texture, for exameple the dirt is the same and the ruined corners look all the same over distinct scenarios." On SCENARIOS-29's look: "This is the right style 👌".

**Lane, model, size:** [THREAD] [Opus], 1.5-2 h Active in two parts, a gate before the merge. No new art, no new `Setting` or `Dress`, no `PROTOCOL` change, no balance games. Compare SCENARIOS-29's second round (about 40 min for the drawing system and two battlefields).
**Waits:** ⛓ SCENARIOS-33, merged (and SCENARIOS-29 with it): the same functions of `TableLook` and `TableScatter`, and P2 uses its `COUNTRY` and `RAILYARD`. P2 also needs SCENARIOS-25 part 1 (PR 279) merged: if it is not, deliver P1 and leave P2. Names below are from the three commits above: check them against what merged.
**Collisions checked (b5a5b6cd):** SCENARIOS-33: locked. SCENARIOS-25: `Maps.kt`, `MapGenerator.kt`, `TableMesh.kt`, P2 waits for it. APP-246 (PR 281): `TableMesh.kt`, ordered. SCENARIOS-26 to 28: each adds a table to `Maps`, ordered; P1's test makes each choose a setting. SCENARIOS-31 (finding): may change a preset of III, ordered. MOVE-23 (PR 280), APP-227, APP-146, SCENARIOS-32, APP-243, APP-245: none. Uncommitted work on the PC cannot be seen from here.

## Decided
1. **Looks only.** Every cell, height, marker and piece stays, and a seed gives the pieces it always gave: the setting is worked out from the seed, never with a roll of the generator's `rng`.
2. **The settings are SCENARIOS-29's six**, war ground in the open. SCENARIOS-33's paved places suit no random table, which has no paving.
3. **Two kinds of ruin on one table.** `Place` gets a second family, `other`, which `TableLook.ruin` gives to a `RUINED_CORNER` with no `dress`. It is a drawing rule, not a `dress` on the generated pieces: `PieceCatalog.identify` compares dress, so the map builder would no longer know them. The approved battlefields do not change: all their corners have a dress.
4. Saved matches and saved maps keep the look they were saved with. Blank maps stay plain: choosing the place in the map builder is SCENARIOS-35 (finding).

| Table | Setting | Why |
|---|---|---|
| Burnt Convoy | `CLAY` | burnt-out transports, tracks and girders |
| Angel's Rest | `STONE_DUST` | broken angels round a fallen church |
| Four Towers | `WET_MUD` | watchtowers over a shelled hall |
| Buried Sap | `CHALK` | the pale spoil of a sap |
| Redoubt Hollow | `FOREST` | a hollow under rock shelves |
| Trench Line (IV) | `FARMYARD` | its ruin is a farm |
| Derailed Train (V, `derailed-train`) | `COUNTRY` | a railway line across open fields |
| any other seed | by the rule in P1 step 2 | |

Second family (`other`): `FOREST` church, `FARMYARD` cottage, `WET_MUD` farmhouse, `STONE_DUST` church, `CLAY` farmhouse, `CHALK` church. SCENARIOS-33's places repeat their first.

Broken Manors (II) and Five Summits (XI) go with SCENARIOS-29 P2. If one is still in `Maps.all`: `FARMYARD` and `WET_MUD`.

## P1: the random tables and Trench Line (about 50-60 min)
1. `Maps.Preset` gets a `setting`, passed on by `relabel`; `trenchLine` gets its own.
2. `MapGenerator.buildStrip` gives its table `settingFor(seed, placements)`: with a `SWAMP` piece one of `FOREST`, `FARMYARD`, `WET_MUD`, else one of the six; which one by `seed.mod(n)`, the attempt not counted. The profiles of the old 43" table stay plain.
3. `TableStore.copyOf` builds a new `MapLayout` field by field and leaves out `setting` and `digs`, so a random table, or a copy of any table, would turn plain in the map builder. Pass both on.
4. `TableLook.Place.other`, as decided above.
5. `TableScatter`: a column of a Deployment Zone with no zone trench or bank in it (Trench Line's left zone; the ground behind V's trenches) gets flat pictures only, so nothing there can be taken for terrain (Rulebook p.82; Christian, 2026-12-26, on V: "There shouldn't be any terrain behind the deployment zone").
6. `TrenchDecor` sets its lanterns and boxes in half-turn pairs, so Trench Line's three sections, on one side only, have none. Place them singly on a board whose zone trenches have no twins.

**Tests, failing first:**
- `TableLookTest`: `aPlainTableHasNoneOfIt` runs on a table made plain by `with(setting = PLAIN)`; a new one asks that no table of `Maps.all` is `PLAIN`, and that no two of the five presets share a setting.
- `MapGeneratorTest`: for seeds 1 to 60 the same seed gives the same setting twice, each of the six comes up, and a table with a swamp is never `STONE_DUST`, `CLAY` or `CHALK`. `generated-pieces.txt` and `golden-burnt-convoy.txt` pass **unchanged**: never regenerate them here.
- Each preset and Trench Line: the board equals the board with `PLAIN` in terrain, heights, obstacles, looks, decks, ladders and markers.
- A table with a corner ruin and a ruined hall draws them of two materials (`TableGround.wall`).
- `TableStore`: a copy, and a random table saved and read back, keep `setting` and `digs`. `PageJob`'s random table keeps its setting (the web makes it there).
- `TableScatterTest` or `TableLookTest`: no standing thing in Trench Line's left zone. `TrenchDecorTest` stops leaving Trench Line out: its sections have props, clear of the ends models walk in by.

Commit: `SCENARIOS: SCENARIOS-34 P1 the random tables and Trench Line each in a place of their own (Rulebook p.31)`.

## P2: the Armoured Train, then the check and the gate (about 40-60 min)
1. `armouredTrain` gets `COUNTRY`.
2. `TableMeshes.dressed`: on a table with a setting an `EMBANKMENT` is `RAILYARD`'s ballast. PR 279 gives it `Surface.RUBBLE`, which elsewhere is broken masonry and Difficult ground; the bank is Open (p.84).
3. `TableMesh.kt`, the bank faces: `Maps.isParapet` becomes `Maps.isZoneBank`, so the rear bank of a 48" zone looks like the front one.
4. `TableScatter`: the counts of a mix grow with the board's area (52" x 48" against the 44" x 36" they were set on). A table with an `EMBANKMENT` adds three of `RAILYARD`'s things: stacked sleepers, trunks, signal levers. Nothing stands on the track (the middle 4" of the bank) or under the bridge.
5. **Speed**, as SCENARIOS-33 P3 measured it, same warbands and seed, before and after:

| What | Table | Limit |
|---|---|---|
| Triangles | all seven | none of the 36" ones over the heaviest of SCENARIOS-29's battlefields; V no more to the square inch than that one |
| Opening the 3D table, web, first and again, two runs | V and the heaviest 36" one | longest stop no more than 10% over the same table before |
| Frames a second, web on the PC | V | no lower than before |

Over a limit: cut as SCENARIOS-33 P3 says, V's added counts first. Still over: stop and post the numbers with the pictures.

6. **Gate, before the merge:** one post with the seven tables, from above and one close picture each, beside the same views on main, three more random tables from any seeds, and the numbers. Look at each first: is Difficult ground, wire, the trench and the embankment still told apart at a glance? He can approve some and send back others.

**Tests, failing first:** `ArmouredTrainTest`: the bank's surface is not the one of Difficult rubble; no standing thing on the track, under the bridge or behind a trench; the board equals its plain one, as in P1.

Commit: `SCENARIOS: SCENARIOS-34 P2 the Armoured Train across open fields (Rulebook p.31, p.84)`.

## Tests to run
`python tools/quicktest.py --run` once a part (BUILD-38 if Windows refuses the command's length: run the picked classes by package), the slow map classes (`docs/testing.md`), `TerrainTilesTest` in `:app:testAndroidHostTest`, app compile, `:engine:compileKotlinWasmJs`, CI. Close: a line in `docs/map-audit-v1.1.md`.

**Phone test (07), not a gate:** the Armoured Train in 3D on both phones: Options > Show timings > Time the 3D table. Expect 45 frames a second or more. Then make three random tables in the map builder: do they look like different places?

## Amendment (2026-12-27, SCENARIOS-35)
SCENARIOS-35 is planned and does not wait for this item. If it is in first, P1 step 3 (`TableStore.copyOf` passing on `setting` and `digs`) and its copy test are done: only check them. The 2D map builder then draws no loose things, so look at P1's random tables there in the 3D look or in a match.

## Amendment (2026-12-27, SCENARIOS-31)
SCENARIOS-31 is planned: III gets a hand-made table of its own, with its own ground, and Burnt Convoy stops being III's. Burnt Convoy still gets `CLAY` here. If the new table is in first, check only that it has a ground; if not, SCENARIOS-31 sets it. PR 279 (SCENARIOS-25 part 1) is merged, so P2 waits for SCENARIOS-33 only.

## Amendment (2026-12-28, as built; at the gate)
- P1 and P2 are in one commit, with two small ones after it.
- Three tables merged after this plan was written got a setting too: Scorched Fields (VI) `CLAY`, Weeping Quarry (VIII) `STONE_DUST`, Gas Line (X) `WET_MUD`.
- `STONE_DUST`'s second family is the cottage, not the church: its first is limestone as well, and the two must be of two materials.
- P2 step 3 fell away: V now has 6" zones with no rear bank, and there is no `isZoneBank`. P1 step 3 was done by SCENARIOS-35.
- A shell hole one square wide was nearly closed by the ground spilling over it from four sides, worst on wet mud. The spill now reaches less far in and the hole is darker. The rule holds for every table with a setting, so 14 squares of three approved tables change a little: Crossroads 8, Villa 4, Town Square 2.
- `EyeSeesTest`'s limit is 2.5%, was 1.7% (56 of 2,300 hidden); APP-257 (backlog) takes it to 0.
- P2 step 4: the counts of a mix do **not** grow with the board's area, and a railway line adds four things, not eight. Both were cut for speed.

**Speed.** Triangles after the cut: V 35,022 (13.0 to the square inch, Broken Fort 18.9), Gas Line 28,812, the heaviest 36" table Four Towers 23,478 (Broken Fort 29,916). Web on the PC, main against the branch in turn:

| What | Main | Branch | Limit |
|---|---|---|---|
| Four Towers, 3D first, longest stop, ms | 325, 334 | 339, 336 | +10%: met |
| Four Towers, again | 44, 52 | 47, 44 | met |
| V, first, models on the table (before the cut) | 320, 325 | 312, 324 | met |
| V, again, models on the table (before the cut) | 42, 45 | 48, 42 | met |
| V, again, no models yet (before the cut) | 32, 33, 31, 30, 32 | 41, 37, 44, 46, 45 | **over: about +35%** |
| V, frames a second (before the cut, 5 runs of two readings) | mean 124 | mean 119 | **4% lower** |
| V, frames a second (after the cut, 5 runs of two readings) | mean 142 | mean 134; 139 without one reading of 95 | **2 to 5% lower** |

The stops after the cut could not be compared: something else on the PC was busy, and main itself stopped for 190 to 420 ms on reopening. The rest of the cost is the ground, its torn edges and the walls, which every table with a setting has.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T14:09:00-05:00 | 2026-12-28T15:34:01-05:00 | about 85 min | 73e986ed, 08dcdf55, 9680ef12 | part: P1, P2; gate: Christian sees the tables |
| 2 | 2026-12-28T16:03:27-05:00 | 2026-12-28T16:04:21-05:00 | 1m | PR 353 | done: Christian approved all |

Started 2026-12-28 14:09 · Resolved 2026-12-28 16:04 · Elapsed 1h 55m · Active 1h 26m

## Outcome (2026-12-28)
**Intent.** The random tables, Trench Line and the Armoured Train all lay on the same dirt with the same corner ruins. Each should be a place of its own, by its look only.

**Applied solution** (PR 353). A `Setting` for the five ready-made random tables, IV, V, VI, VIII and X; one worked out from the seed for every other random table (`MapGenerator.settingFor`); a second kind of ruin in each place (`TableLook.Place.other`); the train's bank as ballast; nothing standing on the track or in a bare Deployment Zone. What differs from the plan, and the speed table, are in the amendment "as built".

**Speed.** Four Towers opens as fast as on main. The Armoured Train missed two limits on the web: 2 to 5% fewer frames a second, and a longer stop on reopening with no models yet (about 43 ms against 32, before the cut). Accepted by Christian at the gate.

**Tests.** Focused quick suite 1,336 passed; app tests with the app and web compiles 590, before the last drawing fixes; `PlayerMapGameTest` and `MapPickerTest` 11, before the last cut of loose things; CI runs the full pick. The generated goldens are unchanged.

**Gate.** Christian, 2026-12-28, of the 13 tables before and after: "approve all". Asked first why Trench Line and Gas Line have trenches on one side only: that is the book's (Rulebook p.82, p.94), checked against its maps. The top pair of Gas Line's sections touches the table's edge, about 5" in on the book's map; left as it is.

**Left out:** nothing. **Phone test:** SCENARIOS-34 (07).
