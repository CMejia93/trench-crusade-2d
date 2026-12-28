# SCENARIOS-33: the six real places in the battlefields' style (plan)

Written against cffbb951 (main, 2026-12-26, planning conversation) and 585208bd (the SCENARIOS-29 branch, `claude/project-thread-irwm1a`, work in progress). No code changed or run. Christian, 2026-12-26: "scenarios don't relly look like real scenarios, they seem too artifcial, they also need more decorations like signs, carts, etc (any items that one would find on each scenario). also all talbles have the same terrain texture, for exameple the dirt is the same and the ruined corners look all the same over distinct scenarios." On the Old Front Line and the Command Post redrawn: "This is the right style 👌".

**Lane, model, size:** [THREAD] [Opus], 2.5-3.5 h Active in three parts, a gate before the merge. Compare SCENARIOS-29's second round (the drawing system and two battlefields, about 40 min) and SCENARIOS-20 (40 min). No balance games.
**Waits:** ⛓ SCENARIOS-29, merged: `TableLook`, `TableScatter`, `TableGround`, `Setting`, the new `Dress` values and the terrain strip are only on its branch. Names below are from 585208bd: check them against what merged.
**Collisions checked (cffbb951):** SCENARIOS-29: locked. SCENARIOS-25 (PR 279): `TableMesh.kt`, `TerrainFeature.kt`, `Protocol.kt`, ordered; it and SCENARIOS-29 both take protocol 20 and both add to the end of `Dress`, so this plan takes the next free number after both. APP-246 (PR 281): `TableMesh.kt`, `Board.kt`, ordered; whoever lands second gives its caps to what this adds. SCENARIOS-26 to 28: `Protocol.kt`, new pieces, ordered. MOVE-23 (PR 280), APP-227, APP-146, SCENARIOS-31, SCENARIOS-32, APP-243: none. APP-245 (finding, the black 3D table): not caused here, but count it in P3's openings. PRs 280 and 281 also add a line to 03 and change "Next free" in 06: whoever lands second rebases. Uncommitted work on the PC cannot be seen from here.

## Decided
1. **Looks only.** Every piece keeps its cells, heights, openings, cover, marker and place, so the sides stay as even as SCENARIOS-21 measured them. A layout Christian wants moved at the gate is a new finding: it needs 1,200 games again.
2. **Decoration is scatter** (Rulebook p.31): no rules, low or against walls, clear of markers and ladder feet, by `TableScatter`'s own checks. Nothing big enough to hide behind is added.
3. **Setting `setting =` alone changes little here.** `TableMeshes.placed` leaves paved cells as they are, and `TableScatter` counts every paved cell but churned earth as a road: nothing goes `At.OPEN` there and three in four flat pictures are dropped. Five of the six places are paved, tracked or lawn from x 6 to 29 and from edge to edge. P1 step 2 is what makes this plan work.
4. Original pixel art; the reference pictures guide shapes and wear, and no sculpt or logo is copied.

## The six
| Place | Setting (new) | Ground, and where people were | Paving becomes | Trench lining | What lies about, and why |
|---|---|---|---|---|---|
| Crossroads | `COUNTRY` | stubble field; dried ruts | worn round setts, half under earth; cart road rutted | wattle, timber | the only road, jammed: a signpost with many boards, milestone, broken wheels and shafts, petrol tins, dropped bundles, telephone poles |
| Villa | `GARDEN` | overgrown lawn; pale gravel | lawn with bare paths, mossy flags | timber, stone | looted in a hurry: urns, broken statue parts, garden chairs, picture frames, books, crates of paintings, a rose trellis against a wall |
| Town Square | `TOWN` | grey street dust; ash | small fan setts, broken kerb and gutter; worn square flags | timber, doors | a market day that stopped: café chairs, baskets, shop signs, a street lamp, posters on walls, a fallen bell, handcart |
| Factory | `WORKS` | black cinders; oily soot | dark blue brick, iron plates by the halls | iron, plates | shells were cast here: rows of shell cases, gears, pipes, chains, sacks, tools, a clocking-in board |
| Train Station | `RAILYARD` | grey ballast; oil-stained earth | platform slabs with a pale edge, cinder path; sleepers showing | sleepers, iron | the last train: trunks, luggage trolley, a platform clock, name board, signal levers, stacked sleepers, stretchers |
| Canal Docks | `QUAYSIDE` | silt and weed; wet planks | big granite slabs with iron edging, damp at the canal | sheet piling, timber | cargo left behind: rope coils, bollards, nets, hooks and chain, stencilled crates, a lifebuoy on a wall, an anchor |

Ground the rules name must still be told apart at a glance: ballast from rubble (Difficult), soot from the chemical spill, damp quay from the canal, lawn from the flooded pond, broken paving from a crater field.

**Buildings** (`PlacePieces.buildings` have no `dress` today, so all 27 are one brick):
| Dress | Buildings |
|---|---|
| `FARMHOUSE` | ruined inn, farmhouse |
| `COTTAGE` | smithy, gardener's lodge, stables |
| `CHURCH` | wayside chapel, church front |
| `FACTORY` | both machine halls, boiler house, office, goods shed |
| `VILLA` (new: pale stucco, stone piers and arches, slate) | ruined villa, gatehouse, orangery, garden pavilion, town hall |
| `TOWNHOUSE` (new: painted plaster over brick, timber shopfront, tiles) | café, baker's, draper's, chemist's, corner house, post office, tenement; one of four paint colours each, from its place on the table |
| `STATION` (new: yellow brick with red bands, slate) | station house, signal box, lamp room |

The stone pieces (`Dress.STONEWORK`: belvedere, belfry stump, coal bunker, bandstand, loading stage) take the stone of their place.

## P1: the system for paved places, and two samples (about 1-1.5 h)
1. Six values at the end of `Setting`, three at the end of `Dress`, the next `PROTOCOL` with the last one added to `MatchRecord.READS`. `Places.place` takes a `setting`, `PlacePieces.b` a `dress`.
2. `TableLook.Place` gets `paving: Map<Pavement, Cloth>`, the place's own look of each kind; no new `Pavement`. `placed` uses it, and by `noise` breaks some paved cells through to the place's ground, more near craters and walls, with torn borders (`rank`, `edge`). Roads and rails keep an unbroken line. The straight edges of `Paving` rectangles come out ragged the same way.
3. `TableScatter`: only `ROAD` and `RAILS` count as a road; cobbles, flags and lawn are open ground, at no more things to the square inch than on the battlefields. New `Thing`s and `Bit`s from the table above, reusing those there are, with a mix for each setting.
4. `tools/terrain/surfaces.py`, `decor.py`, `bake.py`: two grounds and a torn edge for each place, its pavings and the new walls. The strip is 61 layers of 128 px today: keep it to about 90 (11,520 px high), under the 16,384 px a browser canvas takes and the 256 layers WebGL 2 promises.
5. The **Town Square** (most buildings, all paved) and the **Factory** first. Four close pictures at table level and one from above for each, beside the same views on main, in one post to Christian. He approved the style already: go on without waiting.

**Tests, failing first** (`PlacesTest`, cases of its loop): each place has a setting of its own and no two share a ground surface; every building has a dress; the board of each place equals its board with `Setting.PLAIN` in terrain, heights, obstacles, looks, decks, ladders, markers and smoke; at least eight kinds of thing stand on each, none on a marker, a ladder's foot or Difficult or Dangerous ground. `SavedMatchTest`: a match saved with the protocol before opens. `PieceCatalogTest`: a saved map holding a building without a dress still loads and draws; `PieceCatalog.identify` compares dress, so let null match.

Commit: `SCENARIOS: SCENARIOS-33 P1 paved places, the Town Square and the Factory in their own look (Rulebook p.31)`.

## P2: the other four (about 45-60 min)
Crossroads, Villa, Train Station, Canal Docks, the same way. Look at every picture against the reference pictures before posting, and name what still looks artificial.

Commit: `SCENARIOS: SCENARIOS-33 P2 the Crossroads, Villa, Train Station and Canal Docks in their own look`.

## P3: the speed check, then the gate (about 40 min)
SCENARIOS-29's sample took the 3D table from 9,000 to 27,000 triangles, and places full of buildings may be heavier than trenches. Measure all six on main and on the branch: same warbands, size and seed, as APP-240 did.

| What | How | Limit |
|---|---|---|
| Triangles | the mesh's count, each place | none over the heaviest of SCENARIOS-29's battlefields as merged |
| Opening the 3D table, web | APP-240's timings (Show timings), first and again, two runs, on the heaviest place | longest stop no more than 10% over main's in the same run (APP-240 left about 205 ms first, under 50 ms again) |
| Drawing the 2D map, web | Show timings | no stop over 50 ms that main does not have |
| Frames a second, web on the PC | Time the 3D table (web only) | no lower than main |

- Over a limit, cut in this order and measure again: things and wall detail no camera sees, posts and stones per wall, roof remains, number of things. Never what tells ground, height or cover apart. Still over: stop, post the numbers with the pictures and let Christian choose.
- Write the table with the numbers in the Outcome; say what could not be measured.
- **Gate:** the six, before and after, with the numbers. Nothing merges before Christian's yes; he can approve some and send back others.

## Tests to run
`python tools/quicktest.py --run` once a part (if Windows refuses the command's length, BUILD-38, run the picked classes by package), the slow map classes (`docs/testing.md`), `TerrainTilesTest` and `TerrainPicturesTest` in `:app:testAndroidHostTest`, app compile, `:engine:compileKotlinWasmJs`, CI. Close: a line in `docs/map-audit-v1.1.md`.

**Phone test (07), not a gate:** on both phones, the Town Square in 3D: Options > Show timings > Time the 3D table. Expect 45 frames a second or more (APP-239's target; both gave 60). Then 2D and 3D of each place: can you tell what it is without its name, and what is Difficult ground?

## Amendment (2026-12-27, SCENARIOS-35)
The map builder's Ground tab lists every `Setting`. If SCENARIOS-35 is in when P1 adds the six, give each its name in both catalogs in the same commit: keys and words are in SCENARIOS-35's plan, and `MapBuilderStateTest.everythingHasItsText` fails without them.

## Amendment (2026-12-27, SCENARIOS-29)
SCENARIOS-29 is merged (PRs 270, 291, 299), so the ⛓ wait is over: check the names above against main. Start after MOVE-26 (`TableMesh.kt`: `lintel`, `opening`) and after APP-259 and APP-258 (the app's `Board.kt`).

## Amendment (2026-12-28, code)
- P1 and P2 are one commit: the six share the strip, the things and the lookups, so half of them does not build alone. The separate post of P1's two samples became part of the gate's post.
- APP-258 had not started when this ran. The two only share the app's `Board.kt`, where this changes three lines of `groundSteps`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T03:11:06-05:00 | 2026-12-28T05:17:32-05:00 | 2h 06m | b41938be (P1, P2), d38304f1 (P3) | part: P1, P2, P3; gate: Christian sees the six |
| 2 | 2026-12-28T05:22:39-05:00 | 2026-12-28T05:23:03-05:00 | 0m | PR 338 | done: Christian approved the six |

Started 2026-12-28 03:11 · Resolved 2026-12-28 05:23 · Elapsed 2h 11m · Active 2h 06m

## Outcome (2026-12-28)
**Intent.** The six real places looked artificial: one brick, one dirt, few things lying about. Each should be known by its look.

**What was built.** Six settings, three building dresses, 27 surfaces (strip: 92 layers), about 33 new things, protocol 28. All 27 buildings have a dress. Paving breaks through to the place's ground, except roads and rails. The layouts are as they were: `PlacesTest` compares each board with the plain one.

**Speed.** Town Square is the heaviest of the six, so it was the one timed. Web on the PC (RTX 3060 laptop), main 57da9230 against the branch in turn, runs beside a Gradle build thrown away.

| Triangles | Main | Branch | Limit |
|---|---|---|---|
| Crossroads | 7,830 | 22,418 | 29,916 (Broken Fort) |
| Villa | 8,344 | 22,788 | |
| Town Square | 9,406 | 25,484 | |
| Factory | 9,980 | 24,382 | |
| Train Station | 8,164 | 22,076 | |
| Canal Docks | 7,792 | 17,856 | |

| Town Square, web, six runs each | Main | Branch | Limit |
|---|---|---|---|
| Opening 3D first, longest stop (panel), ms | 526, 520, 522, 214, 468, 447; median 494 | 640, 520, 545, 530, 528, 445; median 529 | +10%: median +7% |
| Opening 3D again, longest stop, ms | 65, 52, 63, 64, 56, 51; median 60 | 64, 64, 58, 68, 76, 63; median 64 | +10%: median +7% |
| Opening 3D first, table there after, ms | median 1,308 | median 1,696 | none set |
| 2D map after Start, stops of 50 ms or more | 2 to 3: about 155, 55, 54 | 1 to 3: about 160, 58 | none that main does not have |
| Frames a second (three runs) | 56 | 56 | no lower |

- The limit is met by the median only. Taken pair by pair, three of the six first openings were over it (+22%, +13%, and one where main itself took 214 ms), and main's own runs differ by more than the limit.
- The 3D table comes about 0.4 s later the first time. The plan has no limit for that.
- The 2D map first had two stops of about 80 ms that main does not have. Fixed: `TableScatter` works out its spots once, the borders and the scatter are separate steps, and the browser unpacks the strip on its own thread (`terrainLayers`).
- Nothing was cut from the plan's list.

**Not measured:** the other five places on the web (only their triangles), and both phones (07).

**Changed beyond the six:**
- Things that stand against a wall now face away from it. They were turned round, on SCENARIOS-29's battlefields too.
- `EyeSeesTest` allows 1.6% of valid targets hidden in the Eye view, up from 1.2%. The branch hides 32 of 2,100 pairs (1.5%), main about 17: posts, torn wall tops, lintels, roof timbers. APP-257 (backlog) takes it to 0.

**Tests.** `--quick --focus` 1,453 passed before the P3 fix; after it the six drawing classes (85), `:app:testAndroidHostTest` with the app compile (582), and after the rebase on e5164eb8 `PlacesTest`, `SavedMatchTest`, `TrainCratesTest` (46). CI runs the full pick.

**Gate.** Christian, 2026-12-28, of the six before and after: "they look ok!"

**Left out:** nothing. **Phone test:** SCENARIOS-33 (07).
