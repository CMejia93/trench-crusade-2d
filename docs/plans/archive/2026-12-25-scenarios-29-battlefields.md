# SCENARIOS-29: six war-torn battlefields, one for each 36" scenario in the app (plan)

Written against 4a315521 (main, 2026-12-25, the planner). No code changed or run. Christian, 2026-12-25, on the six designs of SCENARIOS-21: "All good, would like also more battlefield/ war themed maps too".

**Lane, model, size:** [THREAD] [Opus], 2-3 h Active in four parts, a gate after P1; the balance games of P3 add 2-3 h of machine time in the background. Compare SCENARIOS-20 (thirteen pieces, 40 min) and SCENARIOS-21 P1 (six designs with sheets, about 30 min).
**Waits:** ⛓ SCENARIOS-21: `Maps.places`, `PlacesTest`, the home scenario and the table list grouped by scenario.
**Collisions checked (4a315521):** SCENARIOS-21 (being built): locked. SCENARIOS-23 (being built) and 24 to 28: `Maps.kt`, `TerrainPieces.kt`, `PieceCatalog.kt`, ordered: whoever lands second rebases. SCENARIOS-24 and 28 need 8" x 4" trench sections and bunkers: reuse this plan's pillbox if it is there. APP-239: it changes how the 3D table is drawn, so a new surface or look goes in after a rebase over it. SIM-60 (finding): the AI's play in II and XI, no shared file. APP-146, BUILD-1, RULES-37, the rest: none. Uncommitted work in the threads building SCENARIOS-21 and 23 could not be seen.

## The battlefields
The six of SCENARIOS-21 are places the war came to. These are the war's own ground. All 36" square, zones unchanged; the rules for a place are SCENARIOS-21's: a 3" level and one of 5" or more, cover from zone to zone, two routes for a 60 mm base and some for infantry only, no smoke (SCENARIOS-17), buildings and pieces standing once.

| Battlefield (id) | Home scenario | Also | Archetype (p.32) | What is there |
|---|---|---|---|---|
| The Gun Line (`gun-line`) | I | XII | No Man's Land | an artillery position in a shell-torn wood: three gun pits with their field guns, a ruined forester's house and a ruined battery office hold the five objectives; shattered trunks, felled trees, shell stores, a 5" observation post, a light railway, wire |
| The Command Post (`command-post`) | II | XII | No Man's Land | a headquarters dug in behind the line: four objective pieces, two concrete pillboxes, a ruined farmhouse and a signal station; a dug trench between them, a 5" lookout, staff cars and a wrecked transport, a roadside shrine, sandbag walls |
| The Old Front Line (`old-front-line`) | IX | XII | Trench Lines | a fire trench with traverses dug 3" from the top edge to the bottom one, a support trench behind it and two communication trenches joining them; dugout entrances, duckboards, machine-gun nests at 3", a 5" sandbagged strongpoint, thick wire. No ruined buildings (not on p.32's list) |
| The Broken Fort (`broken-fort`) | XI | XII | Decimated Ruins | a star fort after the bombardment: four corner bastions at 5" and the keep at 6" are the five objectives; breached curtain walls, casemates, a barrack block, a dry ditch, rubble ramps |
| The Tank Graveyard (`tank-graveyard`) | XII | Elimination | No Man's Land | an assault that stopped here: wrecked tanks and transports in two lines, rows of tank traps, shell holes, a broken causeway at 3", a 5" wrecked landship to climb on, a flattened hamlet's last two walls, flooded ground |
| The Mine Crater (`mine-crater`) | Elimination | XII | No Man's Land | a mine blown under the line: a 12" crater in the middle, 3" deep, with a raised lip; the cut ends of a trench on both sides, a 5" spoil heap, a ruined pumping house, a chapel wall, splintered trees, wire |

- **Markers.** I: (18,18) (12,6) (23,6) (12,29) (23,29). II: (18,8) (18,28) (11,18) (25,18). XI: (10,10) (26,10) (10,26) (26,26) (18,18), each piece 5" or taller, 3" apart, the middle one tallest, with handholds (p.97; as `Maps.fiveSummits` has them). Each protected as the validator asks, in at least two ways on I's and II's. The book prefers ruined buildings for I and II (p.79, p.80): use one wherever the scene allows it.
- **Archetype counts (p.32)** hold as for every place: No Man's Land two of each kind but smoke, Decimated Ruins six ruined buildings (over 8" counts as two).
- **Defaults:** the Broken Fort becomes XI's table and the plain Five Summits goes; it takes the place of the hill town SCENARIOS-21 proposed for XI. The Command Post becomes II's table only if SCENARIOS-21 did not make the Villa so; the plain Broken Manors goes once II has a place of its own. The other four are extra choices beside today's defaults.
- **Not here:** places for scenarios not yet in the app (a fortified farm, a railway bridge, burning farmland, a quarry, a gasworks) come with SCENARIOS-23 to 28.

## P0: the pieces (about 30-40 min)
Each in `PieceCatalog` with names in both catalogs, so the map builder has them too. Reuse first: wrecked tank, transport and gun, wire, craters, sandbag rings, duckboards, trenches, bastions, firing-step walls.

| Piece | Size | Plays as |
|---|---|---|
| Pillbox | 6x5, 5x5 | a ruined building: 3" concrete walls with 1" loopholes and two ways in, its roof a deck at 3" with a ladder |
| Gun pit with field gun | 5x5, 6x5 | a sandbag ring open at the back, the gun 2" high inside, a clear cell for a marker |
| Shattered trunk | 1x1, 2x2 group | sight blocker 3" high |
| Felled tree | 5x2, 7x2 | Difficult (p.29) |
| Tank traps | rows of 3, 5 and 7, a gap every second cell | 1" cover, crossed as Open (p.30) |
| Great crater | 12x12, 9x9 | ground stepping down 1" a cell to a flat floor 3" below the table; a broken lip 1" high as cover; walked in and out of everywhere, its floor hidden from the table |
| Wrecked landship | 8x4 at 5" | raised ground, sheer, a ladder on one side and a broken track to climb by |
| Spoil heap | 6x6 at 5" | raised ground, a slope on one side |
| Sandbagged strongpoint | 5x5 at 5" | raised ground, steps, a 1" parapet with gaps |

- Two surfaces, drawn only: `concrete`, and `churned` (torn, dry earth). `churned` must not be taken for `mud`, which means Difficult ground.
- The crater's steps are not flat levels: check `second-level`, `trench-clear`, `no-unreachable-cells` and `no-overlap` with ground below 0 that is no trench.

Commit: `SCENARIOS: SCENARIOS-29 P0 pillboxes, gun pits, a mine crater and other battlefield pieces (Rulebook p.29-31)`.

## P1: the designs, then a gate (about 40 min)
As SCENARIOS-21 P1: `MapLayout`s in a probe, every hard check passed, the longest open lane 24" or less, neither zone's floor sees the other's, a sheet each (from above, 3D from both zones, heights, markers, routes for 60 mm bases, two lines of story), 200 games each. Reuse its sheet tool.
**Gate:** Christian approves, changes or renames each battlefield; P2 starts with those he approves.

## P2: build them (about 30-40 min)
1. The six join `Maps.places` with their home scenario, texts and names in English and Spanish (names marked for Christian in `docs/i18n-names-es.md`). Defaults as above; the plain tables they replace go, with their texts. A saved setup naming one falls back to the scenario's default.
2. Failing tests first: `PlacesTest` covers them by its loops; add II's and XI's markers and XI's heights and spacing. `HuntAndHighGroundTest` moves to the new tables, or to a bare board, checking the same rules.

## P3: even sides (about 30 min, plus the games)
As SCENARIOS-21 P3: 1,200 games each in the home scenario, right minus left under 5%, terrain moved if not, a finding after three tries; then 400 in each other scenario it is listed for, only 10% or more acted on. Run them in parallel, no more at once than the PC has room for beside the other threads.

Commits: `SCENARIOS: SCENARIOS-29 P2 six battlefields (Rulebook p.29-32, p.79-98)`, `SCENARIOS: SCENARIOS-29 P3 even sides`. Close: `docs/map-audit-v1.1.md`.

## Tests to run
- P0, failing first: each piece's heights, cover and ways up (`PlatformStandTest` for 60 mm bases on the roof, landship, heap and strongpoint); a shot out through a loophole; a model on the crater's floor is hidden from the table and walks out on any side without a Climb; tank traps crossed as Open; `PieceCatalogTest`.
- `python tools/quicktest.py --run` once a part, the slow map and whole-game classes (`docs/testing.md`), `:engine:compileKotlinWasmJs`, app compile, CI.

**Phone test:** the line SCENARIOS-21 adds to 07 ("can you tell what it is without its name?") covers these too.

## Amendment (2026-12-26, SIM-60)
SCENARIOS-21 is done: nothing to wait for. SIM-60 changes how the AI plays II and XI and stands before this item in 03: P3's games in those two are played after it. SIM-60 is done (PR 269): nothing to wait for.

## Amendment (2026-12-26, P1 second round: the look)
Christian, 2026-12-26, on P1's sheets: "scenarios don't relly look like real scenarios, they seem too artifcial, they also need more decorations like signs, carts, etc (any items that one would find on each scenario). also all talbles have the same terrain texture, for exameple the dirt is the same and the ruined corners look all the same over distinct scenarios." He added 13 pictures of terrain pieces and trenches (shapes, materials and wear only; the art stays our own). Those designs were **not** approved. On the first two redrawn (Old Front Line, Command Post), Christian, 2026-12-26: "This is the right style". That settles the style; the six layouts still wait at the gate. This grows P1 by a drawing part, before the same gate:

- **`Setting`** (`sim/TerrainFeature.kt`): a table's kind of place, PLAIN, FOREST, FARMYARD, WET_MUD, STONE_DUST, CLAY or CHALK. Drawing only, no rule reads it; it travels with the table (`MapLayout`, `MapIo`, `BoardDto`, protocol 20, 19 still read). PLAIN looks as before.
- **`play/TableLook.kt`**: what each setting is made of: two grounds in patches with torn borders, the colour of its cut earth, two trench facings patched into each other with bare earth, and five families of ruin (fieldstone cottage, plastered farmhouse, brick factory with piers and barred arches, church, fort) with broken skylines, chimneys and roof remains. `Dress` names the family of one building.
- **`play/TableScatter.kt`**: small things with no rules effect (scatter terrain, Rulebook p.31), 33 kinds and 18 flat pictures, each setting its own mix, clear of objectives and ladders, low, thin or against a wall. Anything big enough to block is a real piece: crosses and shrines are `Dress.CROSS` and `Dress.SHRINE` on a 2x2 landmark.
- **The other places** (SCENARIOS-21) keep today's look. Giving them this one takes a `setting` per layout, a `dress` per ruined building, renders to look at, and `TableViewTest`'s rules on flat tops run on them; no new code.

- **Clash with SCENARIOS-25 (PR 279):** both raise `PROTOCOL` to 20 and both add values at the end of `Dress`, which saved matches name by position. Whichever merges second takes protocol 21, puts its `Dress` values after the other's and adds 20 to `MatchRecord.READS`. Check at every rebase and right before merging, then run `ProtocolRoundTripTest` and `SavedMatchTest`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| P0 and P1 | 2026-12-26 06:16 | 2026-12-26 08:15 | 2 h, about half of it waiting for the PC's one build slot | PR 270 | P0 done; P1's six designs wait for Christian at the gate |
| P1, second round | 2026-12-26 17:45 | 2026-12-26 20:01 | 2h 15m | PR 291 | gate: Christian's look at the six |
| P2 and P3, four battlefields | 2026-12-26 20:25 | 2026-12-27 02:56 | 6h 30m, about half of it waiting for the build slot, games and checks | PR 291 | part: Gun Line, Command Post, Old Front Line, Tank Graveyard; gate: the other two |
| P2 and P3, the last two | 2026-12-27 06:25 | 2026-12-27 07:33 | 1h 08m, most of it tests and games | PR 299 | done |

Started 2026-12-26 06:16 · Resolved 2026-12-27 07:33 · Elapsed 25h 17m · Active about 11h 53m (the first three sessions' times are read from the commits)

- **Stale check:** small drift (SCENARIOS-21's own changes).
- **P0:** as planned, and: the protocol goes to 17 (new looks); `second-level` also refuses a flat floor 1"-2" down that is no trench; a crater darkens as it goes down, in 2D and 3D, or it could not be seen from above.
- **P1:** all hard checks pass on the six (`strictTables`), the longest open lane is 23", no zone sees the other (measured with `Sight.view`, 32 mm models on every second cell and the edge of each zone), at least two ways across for 60 mm bases. 200 games each, the same list on both sides, seed 2901:

| Battlefield | Scenario | Left | Right | Draws | Right minus left |
|---|---|---|---|---|---|
| Gun Line | I | 81 | 108 | 11 | +13.5% |
| Command Post | II | 89 | 104 | 7 | +7.5% |
| Old Front Line | IX | 76 | 71 | 53 | -2.5% |
| Broken Fort | XI | 94 | 87 | 19 | -3.5% |
| Tank Graveyard | XII | 101 | 96 | 3 | -2.5% |
| Mine Crater | Elimination | 90 | 107 | 3 | +8.5% |

- **Differences from the plan:** the Command Post's fourth objective is a signal post in a sandbag ring, not a ruined station, since the validator wants two kinds of protection; the Broken Fort's keep counts as a ruined building for the same reason, it has one stretch of curtain wall, and its ditch is dug along the south edge only. At 200 games the error is about 7 points: P3 measures the lean, the Gun Line first.
- **For P2:** the layouts (`fields.txt`, and a JSON of each for `MapIo`), the probe `ZzField.kt` and the sheets are in `build/scenarios-29/` of the PC's main folder, out of git.

### P1, second round (2026-12-26): six battlefields redrawn, waiting for Christian's yes

- **Done:** grounds, ruins, trench facings and loose things by place (amendment above); pillboxes lean in with a wide slit; earth at the foot of strongpoints and dugouts, never a slope; round low sandbags; the six layouts redrawn. The layouts are in `2026-12-25-scenarios-29-fields.txt` (the probe's format), not in `Maps`. Nothing of P2 or P3 is started.
- **Checks:** every hard check passes on all six, no line of sight from zone to zone, 60 mm bases get across. Tests: engine quick suite 653, then the 86 of the table, protocol and saved-match classes on the final code; app 513; atlas check clean; APK and web site build.
- **Games** (200 each, seed 2901, same warband, right minus left): Old Front Line -6.5 % (59 drawn), Command Post -5.0 %, Gun Line +3.0 % (was +13.5 %), Broken Fort -6.0 %, Tank Graveyard -1.0 %, Mine Crater -3.5 %. Chance alone moves this by about 7 %.
- **Triangles** (old design, new): Old Front Line 9,162 and 24,950; Command Post 8,778 and 25,204; Gun Line 10,766 and 24,484; Broken Fort 9,214 and 23,260; Tank Graveyard 7,926 and 19,868; Mine Crater 9,296 and 23,622.
- **Opening the 3D table** (both designs in the same build, one run each, app started fresh). Emulator `tcsim218`, first log line to first frame, old and new ms: Old Front Line 800 and 1,166 (first two runs after the boot); Command Post 348 and 401; Gun Line 379 and 595; Broken Fort 468 and 479; Tank Graveyard 349 and 431; Mine Crater 325 and 469. Web, headless Chromium with the PC's graphics card, press to table on screen: Command Post 1,219 and 1,403; Old Front Line 1,399 and 1,426; Gun Line 1,164 and 1,168. Not measured: a real phone, frames per second, the other three on the web.
- **Seen, not changed:** the 2D map drawn small (a whole table in a narrow pane) leaves out 1" cover such as sandbags and field walls: `TileLook.compute` adds `OBSTACLE_ART` only with `icons`. Old tables do it too.

### P2 and P3 for the four approved (2026-12-27)

- **Gate:** Christian approved the Gun Line, the Command Post, the Old Front Line and the Tank Graveyard on 2026-12-27. The Broken Fort and the Mine Crater were redrawn after his remarks and wait for his yes: they are not in `Maps.places`, and XI's table and the plain Five Summits stay as they are.
- **P2:** `Battlefields.kt` holds the four and their pieces, in `Maps.places`. II plays on the Command Post; the plain Broken Manors is gone, and the tests that used it have it as a fixture (`TestTables`). The tests were written with the code, not run failing first.
- **What moved from the approved layouts:** Gun Line: the middle gun pit 2" west and turned, so it stands as near one zone as the other (it was 3" nearer the right one, the cause of the lean), its shell boxes to its east side, one strip of wire from the south edge to under the observation post. Command Post: one shattered trunk added, to close a line of sight; the big stump of the north-west and a small trunk of the north-east changed places, so both northern lanes have as much in the way. Old Front Line: a trunk and a patch of shell holes 2" down, one duckboard 2" aside. Tank Graveyard: nothing.
- **1,200 games each, home scenario** (same list on both sides, right minus left):

| Battlefield | Scenario | Left | Right | Draws | Right minus left |
|---|---|---|---|---|---|
| Gun Line, as approved | I | 506 | 606 | 88 | +8.3% |
| Gun Line, wire moved | I | 493 | 627 | 80 | +11.2% |
| **Gun Line, final** | I | 570 | 556 | 74 | **-1.2%** |
| Command Post, as approved | II | 548 | 607 | 45 | +4.9% |
| Command Post, line of sight closed | II | 568 | 591 | 41 | +1.9% |
| the same after MOVE-23 | II | 536 | 619 | 45 | +6.9% |
| crates moved to the left, after MOVE-23 | II | 507 | 646 | 47 | +11.6% |
| **Command Post, final** (stump and trunk changed), after MOVE-24 | II | 542 | 603 | 55 | **+5.1%** |
| the same with the lookout 2" north, after MOVE-24 | II | 534 | 613 | 53 | +6.6% |
| Old Front Line, as approved | IX | 433 | 427 | 340 | -0.5% |
| **Old Front Line, final** | IX | 448 | 418 | 334 | **-2.5%** |
| Tank Graveyard, as approved | XII | 604 | 563 | 33 | -3.4% |
| **the same after MOVE-23** | XII | 573 | 587 | 40 | **+1.2%** |

- **After MOVE-23** (climbs take their roll) the Gun Line and the Old Front Line were played 400 times each, +1.8% and +3.0%, not 1,200 again. The Command Post misses the 5% by 0.1 after three tries: SCENARIOS-37 (finding).
- **400 games each, the other scenarios** (acted on from 10%): Gun Line XII -5.5%; Command Post XII +0.0%; Old Front Line XII +9.3%; Tank Graveyard Elimination +8.3%. Chance alone moves these by about 5 points either way.
- **Drawing faults the older tests found, fixed:** loose things stood in doorways; a telephone wire and a pillbox door hung lower than a head; a bough of a shattered trunk went into the wreck beside it; with the eye view's cells left out, torn ground and what leaned on a wreck stayed, and bare cells lost bags.
- **Protocol 22** (SCENARIOS-26 took 20, SCENARIOS-25 took 21): `BoardDto.setting` and the new `Dress` kinds. Matches saved with 21 or earlier (from 8) still open.

### P2 and P3 for the last two (2026-12-27)

- **Gate:** Christian approved the Broken Fort and the Mine Crater on 2026-12-27.
- **P2:** both in `Battlefields.kt` and `Maps.places`; the tests were run failing first. The Broken Fort is XI's table, and the plain Five Summits is gone with its texts: a saved setup that names it plays the scenario's own table, and the tests that count on its squares have it as a fixture (`TestTables`). Nothing moved from the approved layouts: the tables in the game were compared with them cell by cell and vertex by vertex. A bastion's marker stands in its middle, up to 1" from the book's spot: "anywhere on the terrain piece that covers its starting position" (p.97).
- **1,200 games each, home scenario** (same list on both sides, right minus left), and the Gun Line and the Old Front Line again, on the rules after MOVE-24:

| Battlefield | Scenario | Left | Right | Draws | Right minus left |
|---|---|---|---|---|---|
| Broken Fort | XI | 546 | 550 | 104 | **+0.3%** |
| Mine Crater | Elimination | 575 | 599 | 26 | **+2.0%** |
| Gun Line | I | 564 | 541 | 95 | **-1.9%** |
| Old Front Line | IX | 383 | 415 | 402 | **+2.7%** |

- **XII, the other scenario of both:** 400 games each passed the 10% that is acted on (Broken Fort +11.8%: 167, 214, 19 drawn; Mine Crater -16.3%: 228, 163, 9 drawn), so 1,200 more were played with other seeds: Broken Fort +0.7% (571, 579, 50 drawn), Mine Crater +1.0% (580, 592, 28 drawn). All 1,600 together: +3.4% and -3.3%. Nothing moved.
- **Fixed:** the shoulders of a stone arch over an opening in a 3" wall hung at 2.25", lower than a head; they stop at 2.5".
- **The Mine Crater's high ground is narrow:** the spoil heap's top is a ridge 2" x 4" at 5" and the dugout roof has a parapet, so neither is a floor for a 60 mm base and two more models, which `PlacesTest` asks of the other places; there it asks that every spot of both tops is reached.

## Outcome (2026-12-27)
**Intent:** the war's own ground beside the places the war came to: six battlefields, one for each scenario played on a 36" table, each looking like a real place.
**Applied:** all six in `Battlefields.kt` (Gun Line for I, Command Post II, Old Front Line IX, Broken Fort XI, Tank Graveyard XII, Mine Crater Elimination; all serve XII), the pieces they are built of, and by Christian's remarks of 2026-12-26 a ground, ruins, trench facings and loose things for each place (`Setting`, `TableLook`, `TableScatter`, `TrenchDecor`; looks only). II and XI play on them by default; Broken Manors and Five Summits are gone. PRs 270, 291 and 299.
**Differences:** the Command Post's fourth objective is a signal post; the keep counts as a ruined building; one stretch of curtain wall; the ditch only on the south edge. Moved terrain: the lists above.
**Balance:** under 5% over 1,200 games in the home scenario, but for the Command Post, 5.1% to the right.
**Left out:** the Command Post's lean (SCENARIOS-37, backlog); a third of the Old Front Line's games drawn (SCENARIOS-38, finding). Not measured: a real phone's frame rate.
**Phone test:** smoke step 2.
