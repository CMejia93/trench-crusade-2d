# SCENARIOS-45: no door, window or hole of a building is shut by another piece

Written against a6768545. **Model:** [Opus]. **Size:** 1.5 to 2 hours Active, plus the games in the background; one PR. Compare SCENARIOS-16 (the map checks, 1 h 06 min), MOVE-26 (37 min).

**Collisions checked (a6768545):** SCENARIOS-41 (backlog): `MapValidator.kt` (`trenchWidths`) and `TableScatter.kt` (cut cells), other functions. SCENARIOS-42 (backlog): turned pieces reach past their cells, so it extends this check (amendment in its plan). SCENARIOS-43 (backlog) lays the same tables out again: it waits for this one (amendment). SCENARIOS-40 (backlog): `Places.kt`, another table. SIM-72, SCENARIOS-39 (backlog): measure the Tank Graveyard and the Gas Line, where the reading found nothing to move; if step 2 finds something there, move it before they measure. RULES-38, MOVE-25, MOVE-27 (quick findings): `GameMovement.kt`, other functions. APP-299 (being built, branch of its P1): no shared file. Open PRs 147 (APP-167) and 146 (APP-164): no shared file.

**Asked (Christian, 2027-01-02):** windows, holes and doors of buildings are blocked by other pieces or buildings. A way in or out may be blocked in part, never completely: the smallest model must still be able to vault over what is there.

**The rule.** An **opening** is a door, a window, a breach or a firing slit in a building's outer wall. It is **clear** when a model on the smallest base in `models.json` (25 mm) can go through it, from a cell inside where it can stand to open ground outside that leads on to a Deployment Zone, and back, with no Climb, no Fall and nothing Impassable in the way:
- things up to 1" high are vaulted, as Open terrain (Rulebook p.19, p.30): sandbags, a hedge, debris, the sill itself;
- a gap half the base wide is enough to pass (p.19, Moving through Openings);
- rubble, coal, mud and wire slow or hurt but do not block;
- one clear cell of an opening is enough; a deck over the opening that leads out on that level counts too (the Villa's terrace doors);
- the table's edge is no piece: an opening that faces only the edge is left out.

**Found by reading the layouts, not run.** Closed today:

| Table | Opening | Shut by |
|---|---|---|
| Town Square | the town hall's west window (14,7) and west breach (14,9) | the belfry stump, 5" high |
| Town Square | the town hall's east window (23,7) | the post office's wall |
| Town Square | the post office's west door (24,5) | the town hall's wall |
| Factory | the north hall's east door (19,10) | a crate stack, 3" high |
| Gun Line | the forester's house's south door and breach (11,9), (12,9) | shattered trunks, 3" high |
| any with a "Ruined hall", variant 2 | half of each window, (2,0) and its twin | its own 3" wall stub behind it |

Only blocked in part, and fine: the Villa's stables door (a 1" hedge), the Crossroads chapel's window (a hedge), the Factory's south hall (coal), the Villa's orangery (the pond). The random tables keep a cell free round each piece, so few should fail.

## Steps
1. **The check.** New `sim/Openings.kt`: `Openings.of(b: Board): List<Opening>` (piece, cells, side) and `Openings.shut(...)`, which gives each shut opening and the pieces that shut it.
   - An opening is a run of ground cells of one masonry piece (ruined building, corner ruin, tower, wall with a window, pillbox), passable and at most 1" high, with no cell of the piece on the outer side, and masonry over 1" at both ends, or at one end with the building's corner at the other. `Board.opening` is not changed: the drawing and the lintels read it, and it leaves out breaches, slits and runs of three.
   - Ways are found with the engine's own search, so bases, decks and corners that touch (`pinched`) count as in play. `probeReach` gets a mode that forbids Climbs and Falls but allows Dangerous ground. First one search from the zones that enters no opening; only for the openings it does not reach, one more that leaves out that building alone. Then the same through the opening to a cell inside where the base can stop.
2. **Every table.** `MapValidator.validate`: check `openings-clear`, hard, its cells the shut openings and its message the pieces. Run it over `Maps.all`, and each entry and size of `PieceCatalog` alone on an empty table. Whatever it finds beyond the table above is corrected as in step 3, and listed in the Outcome.
3. **Move what shuts them**, nothing else:
   - Town Square (`Places.kt`): "belfry" to (8, 5), which leaves a 1" alley; "post" to (24, 0), beside the lorry.
   - Factory: "crates" to (21, 9).
   - Gun Line (`Battlefields.kt`): "trunk-9" to (11, 11).
   - `TerrainPieces.objectiveRuin`, variant 2: the stub at (2, 1) and its twin go, the one at (1, 1) stays. A map saved before keeps its own cells and its `ref` (schema 4 stores both).
   - If one of these fails another check, the nearest spot that passes all of them.
4. **Random tables** (`MapGenerator`): the hard check makes it try again, as for the others. A preset in `Maps.generatedPresets` that fails gets the next seed that passes at its first attempt.
5. **Map builder.** `openings-clear` does **not** join `MapValidator.BLOCKING`: a player's own table with a shut door can be played and only gets a "⚠" line (Christian, 2027-01-02), and a tap on the line marks the opening. The built-in and random tables must pass it. Text in both catalogs, `ui.maps.check.openings-clear`: "A door, window or hole of a building is completely blocked by another piece" / "Otra pieza tapa por completo una puerta, ventana o brecha de un edificio". Maps saved before are checked again by themselves (`TableStore` keeps a state only for its own app version); a saved match still opens.
6. **What is only drawn.** `TableScatter` (~170): its `doors` also take the breaches and wide doors of `Openings.of`, so no barrel or cart is drawn in front of one.
7. **Measure** the Town Square, whose buildings move: 1,200 AI games of Elimination as SCENARIOS-38 did, sides swapped, in the background, never while an AI item measures on the same PC. **Aim:** sides less than 5% apart. If it misses, one more try with the belfry or the post office, then a finding. The others move by an inch or two and are not measured here (SCENARIOS-43 measures the Gun Line).

**Not changed:** pieces a rule places or moves during a match (Lordship of This World) follow that rule's own text.

## Tests
- `OpeningsTest`, Rulebook pages in the names: a door with a 3" stack against it is shut, with the stack one cell away clear; with sandbags 1" high against it clear, with a 2" barricade shut; two touching buildings shut each other's doors; a door into a pocket with no way out is shut; half a wide door is enough; wire and rubble do not shut; a deck that leads out counts; a stack inside, behind the door, shuts it; the table's edge is left out; the same answer turned half way round.
- `PlacesTest`, `MapGeneratorTest`: every table of `Maps.all` and 20 random seeds have no shut opening. Each catalogue piece by itself has none.
- `PlayableMapTest`: a player's table with a shut door is playable, and its warning marks that door; `MapIoTest`: a map with the old ruined hall opens as it was.
- `PlacesTest` (it tests the scatter): nothing drawn stands within a cell of a breach.
- **Speed:** `TableCheck.of` on the Town Square at most 20% slower than before.
- Run: `runtests.py --quick --focus`, `PlayerMapGameTest`, the app compile, `:app:testAndroidHostTest`, CI. **07:** nothing.

**Result to Christian:** the Town Square, the Factory and the Gun Line before and after, in 3D, and the list of everything else that moved.

## Amendment (2027-01-02, Christian's decision)
On maps players make, a completely shut opening only warns. Step 5 and the `PlayableMapTest` line are corrected in place: before, it blocked the table.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
