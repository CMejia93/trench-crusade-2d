package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.platform.concurrentMap
import tc.engine.platform.HashSet

/** A piece placed on the left half of the table; its half-turn twin lands on the right half, so neither side has the better ground. */
class Placement(
    val piece: Piece, val x: Int, val y: Int, val central: Boolean = false,
    /** A stable id for the feature (a half-turn pair gets `<id>-a` and `<id>-b`). Pieces without one are numbered by their place in the list. */
    val id: String? = null,
    /** Where the objective marker stands on this piece (table coordinates of the left-hand copy); null when the piece is not an objective. */
    val objective: Pos? = null,
    /** Painted exactly where it is, with no half-turn twin and no symmetry needed (every piece of a layout read from a file is single). */
    val single: Boolean = false,
    /** The id of the feature this piece is placed on top of (it may overlap that piece only). */
    val onTopOf: String? = null,
) {
    /** This placement with some of it changed (SCENARIOS-16). */
    fun with(piece: Piece = this.piece, x: Int = this.x, y: Int = this.y, central: Boolean = this.central, id: String? = this.id, objective: Pos? = this.objective,
             single: Boolean = this.single, onTopOf: String? = this.onTopOf) = Placement(piece, x, y, central, id, objective, single, onTopOf)
}

/**
 * A named table layout made of [TerrainPieces]. Every table of the collection is [W] x [H] inches: the book's 36" square, with a 6" Deployment Zone along
 * the left and the right edge and 24" between them (SCENARIOS-5; Rulebook p.79, p.93, p.96, p.98). Terrain may stand in the zones (p.77 only asks that
 * every model can leave its zone).
 */
class MapLayout(
    val id: String, val name: String, val w: Int, val h: Int, val placements: List<Placement>, blurb: String = "",
    /** The raised levels the table has (2 or 3 of them, the first at 3" or more): flat ground at these heights, besides the ground level at 0". */
    val levels: List<Int> = emptyList(),
    /** The scene the table shows, in a line. */
    scene: String = "",
    /** Why the pieces sit where they do: what each part of the table is for in play. */
    logic: String = "",
    /** The ids of the scenarios (game modes) the table is built to serve best. */
    val madeFor: Set<String> = emptySet(),
    /** True for a prebuilt tournament layout; false when the terrain is set up live, alternating, in the order of [Maps.setupPlan]. */
    val fixedTournamentLayout: Boolean = true,
    /** The generator profile and seed the table came from, if it was generated. */
    val profileId: String? = null,
    val seed: Long? = null,
    /** Objective markers of a table whose objectives are bare points (the legacy tables); tables with objective pieces carry them in their features. */
    val objectives: List<Pos> = emptyList(),
    /** SCENARIOS-5: how deep each Deployment Zone is (6" on the book's 36" table; 3" on a table saved before, 43" x 37"). */
    val zone: Int = Maps.ZONE,
    /** SCENARIOS-16: the map builder keeps the table the same turned half way round: every piece brings its twin ([MapEdit]). False when pieces are set one by one. */
    val mirror: Boolean = placements.none { it.single },
    /** SCENARIOS-20: the roads, tracks and paved ground, in layout cells, the later over the earlier: drawing only. */
    val paving: List<Paving> = emptyList(),
) {
    /** This layout with some of it changed, its texts kept as they are stored (SCENARIOS-16). */
    fun with(id: String = this.id, name: String = this.name, placements: List<Placement> = this.placements, levels: List<Int> = this.levels, mirror: Boolean = this.mirror, paving: List<Paving> = this.paving) =
        MapLayout(id, name, w, h, placements, blurbRaw, levels, sceneRaw, logicRaw, madeFor, fixedTournamentLayout, profileId, seed, objectives, zone, mirror, paving)

    /** The texts of a table of the collection are catalog keys (APP-64): the player reads them in the language in use; a generated or loaded table holds its own text. */
    internal val blurbRaw = blurb; internal val sceneRaw = scene; internal val logicRaw = logic
    private fun read(raw: String) = if (raw.startsWith("map.")) Tr.t(raw) else raw
    val blurb: String get() = read(blurbRaw)
    val scene: String get() = read(sceneRaw)
    val logic: String get() = read(logicRaw)
}

object Maps {
    /** SCENARIOS-5: 24" of table between the Deployment Zones, plus 6" of zone on each side: a 36" square (Rulebook p.79, p.93, p.96, p.98). */
    const val ZONE = 6
    const val PLAY = 24
    const val W = PLAY + 2 * ZONE
    const val H = 36

    // ---- SCENARIOS-7: the six new tables (Christian approved the designs, 2026-12-21): two per archetype (Rulebook p.32), real platforms to fight on
    // (p.29, Two (or More) Levels) and every objective protected, at least two kinds on each table. Pieces only in the 24" strip, so the zones stay
    // trench corridors (SCENARIOS-5, SCENARIOS-12). MOVE-17 P7: bridges join platforms 1"-5" apart, and duckboards cross the dug trenches (p.29).
    // SCENARIOS-14 (Christian, 2026-12-22): 2" of clear ground between every trench and the pieces, so nothing but craters stands within 2" of a zone (x from 8 to 27).

    private val TP = TerrainPieces
    private fun S(p: Piece, x: Int, y: Int, id: String? = null) = Placement(p, x, y, id = id)
    /** An objective piece, its marker at (mx, my) of it; `up` = 1 (MOVE-17) puts the marker on the deck there. */
    private fun O(p: Piece, x: Int, y: Int, mx: Int, my: Int, id: String, up: Int = 0) = Placement(p, x, y, id = id, objective = Pos(x + mx, y + my, up))
    private fun C(p: Piece, id: String, marker: Pos) = Placement(p, (W - p.w) / 2, (H - p.h) / 2, central = true, id = id, objective = marker)

    /** No Man's Land: a redoubt in the middle, bastions, scaffold towers and gun decks facing it; a sandbag ring and a ruined chapel at the quarters. */
    val gallowsRedoubt = MapLayout(
        "gallows-redoubt", "Gallows Redoubt", W, H, listOf(
            C(TP.redoubt(6), "obj-mid", Pos(18, 18)),
            O(TP.sandbagRing(5), 11, 4, 2, 2, "obj-q1"),
            O(TP.objectiveRuin(8, 6, 0, "Ruined chapel"), 10, 27, 4, 3, "obj-q2"),
            S(TP.bastion(6, 6), 8, 19, "bastion"),
            S(TP.gunDeck(6, 4), 9, 10, "deck"),
            S(TP.scaffoldTower(4, 5), 17, 10, "tower"),
            S(TP.bridge(2, 2, 4), 15, 11, "bridge"),                      // gun deck to tower
            S(TP.bridge(1, 2, 4, vertical = true), 17, 14, "bridge-mid"),  // tower to redoubt
            S(TP.wireField(7, 2), 10, 34),
            S(TP.craterField(4, 5), 7, 4),
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 9, 1),
            S(TP.wreckedTank(), 13, 0),
            S(TP.supplyDump(), 11, 15),
        ),
        "map.gallows_redoubt_blurb", levels = listOf(3, 5, 6),
        scene = "map.gallows_redoubt_scene", logic = "map.gallows_redoubt_logic", madeFor = setOf("I", "III", "skirmish"),
    )

    /** No Man's Land: 6" cinder shelves and 5" rock stacks (no ladders: climbed, or crossed to by a bridge) round a burnt hall; a redoubt and a sandbag ring at the quarters. */
    val cinderShelf = MapLayout(
        "cinder-shelf", "Cinder Shelf", W, H, listOf(
            C(TP.objectiveRuin(8, 6, 2, "Ruined hall"), "obj-mid", Pos(18, 18)),
            O(TP.redoubt(6), 9, 4, 3, 3, "obj-q1"),
            O(TP.sandbagRing(5), 10, 26, 2, 2, "obj-q2"),
            S(TP.mesa(6, 4, 6, "Cinder shelf"), 9, 10, "shelf"),
            S(TP.scaffoldTower(4, 5, ladders = false), 16, 10, "stack"),     // sheer all round, so it is climbed or crossed to
            S(TP.bridge(1, 2, 5), 15, 11, "bridge"),                      // shelf to stack
            S(TP.gunDeck(6, 4), 20, 0, "deck"),
            S(TP.cornerRuin("443.34", "43112", 2 to 2), 8, 19, "ruin"),
            S(TP.swamp(6, 4), 18, 32),
            S(TP.rubbleHeap(2, "Rubble corner"), 16, 5),
            S(TP.statue(TerrainPieces.StatueFigure.HORSEMAN, 2, 3), 9, 0),
        ),
        "map.cinder_shelf_blurb", levels = listOf(3, 5, 6),
        scene = "map.cinder_shelf_scene", logic = "map.cinder_shelf_logic", madeFor = setOf("I", "III", "XII"),
    )

    /** Decimated Ruins: a street of ruined barracks round a guildhall; scaffold towers and gun decks look down it. */
    val barracksRow = MapLayout(
        "barracks-row", "Barracks Row", W, H, listOf(
            C(TP.objectiveRuin(10, 8, 2, "Guildhall"), "obj-mid", Pos(18, 18)),
            O(TP.barracks(deck = true), 9, 2, 2, 2, "obj-q1", up = 1),
            O(TP.sandbagRing(7, gaps = 3), 10, 26, 3, 3, "obj-q2"),    // its east gap faces the barracks' wall, so a third gap opens to the north
            S(TP.cornerRuin("Corner ruin", 2), 8, 12),
            S(TP.scaffoldTower(4, 5), 15, 9, "tower"),
            S(TP.gunDeck(6, 4), 9, 8, "deck"),
            S(TP.bridge(1, 1, 4), 11, 7, "bridge"),                       // gun deck to the barracks' upper floor, over the breach in its wall
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL, 2, 2), 12, 23),
            S(TP.rubbleHeap(1, "Rubble spill"), 10, 33),
            S(TP.fallenBeams(), 26, 12),
            S(TP.wireField(4, 2), 14, 0),
        ),
        "map.barracks_row_blurb", levels = listOf(3, 5),
        scene = "map.barracks_row_scene", logic = "map.barracks_row_logic", madeFor = setOf("XII", "VII", "skirmish"),
    )

    /** Decimated Ruins: an abbey broken by shellfire: the altar dais in the middle, a chapter house and a refectory, bell-tower bases and fallen spires. */
    val shatteredAbbey = MapLayout(
        "shattered-abbey", "Shattered Abbey", W, H, listOf(
            C(TP.redoubt(6, "Altar dais"), "obj-mid", Pos(18, 18)),
            O(TP.objectiveRuin(8, 6, 1, "Chapter house"), 10, 5, 4, 3, "obj-q1"),
            O(TP.ruinedBuilding("Refectory"), 9, 24, 3, 4, "obj-q2"),
            S(TP.bastion(6, 6, 6, "Bell-tower base"), 8, 12, "bastion"),
            S(TP.gunDeck(6, 4), 8, 19, "deck"),
            S(TP.bridge(1, 1, 3), 14, 20, "bridge"),                      // gun deck to altar dais
            S(TP.scaffoldTower(4, 5, ladders = false, name = "Fallen spire"), 11, 0, "tower"),
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL), 19, 22),
            S(TP.rubbleHeap(1, "Rubble spill"), 11, 33),
            S(TP.craterField(3, 4), 7, 32),
        ),
        "map.shattered_abbey_blurb", levels = listOf(3, 5, 6),
        scene = "map.shattered_abbey_scene", logic = "map.shattered_abbey_logic", madeFor = setOf("skirmish", "VII", "XII"),
    )

    /** Trench Lines: a trench dug 3" deep runs edge to edge in front of each zone; bastions and towers over a dugout ruin between them. */
    val forwardSaps = MapLayout(
        "forward-saps", "Forward Saps", W, H, listOf(
            C(TP.objectiveRuin(8, 6, 0, "Dugout ruin"), "obj-mid", Pos(18, 18)),
            O(TP.sandbagRing(5), 12, 3, 2, 2, "obj-q1"),
            O(TP.redoubt(6), 12, 28, 3, 3, "obj-q2"),
            S(TP.dugTrenchV(12, stepSouth = false), 8, 0, "trench-n"),
            S(TP.dugTrenchV(12, stepNorth = false, stepSouth = false), 8, 12, "trench-m"),
            S(TP.dugTrenchV(12, stepNorth = false), 8, 24, "trench-s"),
            S(TP.bastion(6, 5), 13, 9, "bastion"),
            S(TP.scaffoldTower(4, 5), 20, 9, "tower"),
            S(TP.bridge(1, 2, 5), 19, 10, "bridge"),                      // bastion to tower
            S(TP.bridge(2, 2, 0), 8, 9, "boards-n"),                      // duckboards over the trench, in front of the zone's two gaps
            S(TP.bridge(2, 2, 0), 8, 25, "boards-s"),
            S(TP.wireField(2, 5), 12, 16),
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 20, 34),
        ),
        "map.forward_saps_blurb", levels = listOf(3, 5, 6),
        scene = "map.forward_saps_scene", logic = "map.forward_saps_logic", madeFor = setOf("IX", "XII"),
    )

    /** Trench Lines: one trench line dug 3" deep crosses the table through a junction round a command post; bastions on the flanks. */
    val crossingSaps = MapLayout(
        "crossing-saps", "Crossing Saps", W, H, listOf(
            C(TP.junction(), "obj-mid", Pos(18, 18)),
            O(TP.sandbagRing(5), 8, 3, 2, 2, "obj-q1"),
            O(TP.objectiveRuin(8, 6, 1, "Ruined pumphouse"), 9, 25, 4, 3, "obj-q2"),
            S(TP.dugTrenchV(12, stepSouth = false), 15, 0, "trench-n"),
            S(TP.bastion(5, 5, 5), 8, 12, "bastion"),                     // 5" across: all the room between the zone's wall and the trench
            S(TP.scaffoldTower(4, 5), 8, 19, "tower"),
            S(TP.gunDeck(6, 4), 9, 32, "deck"),
            S(TP.catwalk(3, 1, 3), 14, 17, "catwalk"),                    // from the table over the trench to the command post
            S(TP.bridge(2, 2, 0), 15, 9, "boards"),                       // duckboards over the trench
            S(TP.wireField(5, 2), 8, 0),
            S(TP.statue(TerrainPieces.StatueFigure.HORSEMAN, 2, 2), 8, 9),
            S(TP.craterField(4, 2), 13, 22),
        ),
        "map.crossing_saps_blurb", levels = listOf(3, 5),
        scene = "map.crossing_saps_scene", logic = "map.crossing_saps_logic", madeFor = setOf("IX", "skirmish"),
    )

    /** SCENARIOS-7: the tables of the collection, in the order of its plan (the 19 older tables were removed in its P3). */
    val newTables = listOf(gallowsRedoubt, cinderShelf, barracksRow, shatteredAbbey, forwardSaps, crossingSaps)

    /**
     * SCENARIOS-22: Hunt for Heroes' own table (Rulebook p.80), a plain No Man's Land that holds what the scenario asks for: four ruined buildings on its four
     * objectives, at (18,8), (18,28), (11,18) and (25,18) from the top left corner. SCENARIOS-20 and SCENARIOS-21 give the scenario a place of its own later.
     */
    val brokenManors = MapLayout(
        "broken-manors", "Broken Manors", W, H, listOf(
            O(TP.objectiveRuin(8, 6, 1, "Ruined manor"), 14, 5, 4, 3, "obj-q1"),
            O(TP.objectiveRuin(8, 6, 0, "Ruined chapel"), 8, 15, 3, 3, "obj-q2"),
            S(TP.gunDeck(6, 4), 8, 0, "deck"),
            S(TP.scaffoldTower(4, 5), 24, 9, "tower"),
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL), 16, 13),
            S(TP.sandbagsV(4), 10, 7),
            S(TP.supplyDump(), 24, 3),
            S(TP.rubbleHeap(1, "Rubble spill"), 9, 12),
        ),
        "map.broken_manors_blurb", levels = listOf(3, 5),
        scene = "map.broken_manors_scene", logic = "map.broken_manors_logic", madeFor = setOf("II"),
    )

    /**
     * SCENARIOS-22: The High Ground's own table (Rulebook p.96-97), a plain one that holds what the scenario asks for: five pieces 3" or more apart on its five
     * objectives, at (10,10), (26,10), (10,26), (26,26) and (18,18): four 5" tall and the middle one 6". SCENARIOS-20 and SCENARIOS-21 give it a place of its own later.
     */
    val fiveSummits = MapLayout(
        "five-summits", "Five Summits", W, H, listOf(
            C(TP.scaffoldTower(6, 6, name = "High scaffold"), "obj-mid", Pos(18, 18)),
            O(TP.scaffoldTower(5, 5), 8, 7, 2, 3, "obj-q1"),
            O(TP.scaffoldTower(5, 5), 8, 24, 2, 2, "obj-q2"),
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 17, 9),
            S(TP.sandbagsV(4), 10, 16),
            S(TP.rubbleHeap(2, "Rubble corner"), 15, 4),
            S(TP.supplyDump(), 9, 1),
            S(TP.craterField(4, 3), 16, 0),
            S(TP.gunDeck(6, 4), 20, 0, "deck"),
        ),
        "map.five_summits_blurb", levels = listOf(3, 5, 6),
        scene = "map.five_summits_scene", logic = "map.five_summits_logic", madeFor = setOf("XI"),
    )
    /** SCENARIOS-22: the plain tables of scenarios whose rules ask for pieces no other table has. */
    val scenarioTables = listOf(brokenManors, fiveSummits)

    /** A generated table of the collection: a profile and a seed, with a name and texts of its own (catalog keys). Its seed gives a legal table at the first attempt. */
    class Preset(val id: String, val name: String, val profile: MapProfile, val seed: Long)

    /**
     * SCENARIOS-7 P4: the generated No Man's Land tables (Rulebook p.32), on the book's 36" square. [Preset]'s first attempt is its table (`MapGeneratorTest` checks
     * that the validator accepts it), so listing the tables builds five layouts and validates none.
     */
    val generatedPresets: List<Preset> = listOf(
        Preset("burnt-convoy", "Burnt Convoy", MapProfile.SQUARE_36, 837),
        Preset("angels-rest", "Angel's Rest", MapProfile.SQUARE_36, 478),
        Preset("four-towers", "Four Towers", MapProfile.SQUARE_36, 13773),
        Preset("buried-sap", "Buried Sap", MapProfile.SQUARE_36.copy(trenchCorridors = 1), 12140),
        Preset("smoke-hollow", "Redoubt Hollow", MapProfile.SQUARE_36.copy(smokeClouds = 2), 534),
    )

    private val generatedCache = concurrentMap<String, MapGenSuccess>()

    /** A preset's table with the validator's report (made on first use, then kept). */
    fun generate(pr: Preset): MapGenSuccess = generatedCache.getOrPut(pr.id) {
        when (val r = MapGenerator.generate(pr.profile, pr.seed)) {
            is MapGenSuccess -> MapGenSuccess(r.profile, r.seed, r.attempts, relabel(r.layout, pr), r.report)
            is MapGenFailure -> error("preset ${pr.id} could not be generated: $r")
        }
    }
    private fun relabel(l: MapLayout, pr: Preset): MapLayout {
        val key = "map." + pr.id.replace('-', '_')
        return MapLayout(pr.id, pr.name, l.w, l.h, l.placements, key + "_blurb", l.levels, key + "_scene", l.logicRaw, l.madeFor, l.fixedTournamentLayout, l.profileId, l.seed, l.objectives, l.zone, l.mirror, l.paving)
    }

    /** The table Claim No Man's Land is played on unless another is picked. */
    val defaultNoMansLand: MapLayout get() = gallowsRedoubt

    val generated: List<MapLayout> by lazy { generatedPresets.map { relabel(MapGenerator.build(it.profile, it.seed, 0)!!, it) } }

    val all: List<MapLayout> by lazy { newTables + scenarioTables + generated }
    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The objective markers of a table: those of its objective pieces, else the plain points the layout lists (empty when it has none). */
    fun objectivesOf(l: MapLayout): List<Pos> = board(l).objectiveFeatures.sortedBy { it.id }.map { it.objectiveMarker!! }.ifEmpty { l.objectives.map { toBoard(l, it) } }

    /** The tables built for a scenario (game mode), best known first. */
    fun madeFor(scenarioId: String): List<MapLayout> = all.filter { scenarioId in it.madeFor }

    /**
     * Rulebook p.79, Scenario I's markers on a table with no objective pieces (a table loaded from a file): the Midpoint (the cell just past the centre of
     * the even 36" table) and four markers 6" from a zone and 6" from the top or bottom edge, point-symmetric. Layout coordinates.
     */
    val BOOK_OBJECTIVES = listOf(Pos(18, 18), Pos(12, 6), Pos(23, 6), Pos(12, 29), Pos(23, 29))

    /** The objectives of Scenario I on a table with no objective pieces: [BOOK_OBJECTIVES] on the board. */
    val noMansLandObjectives get() = BOOK_OBJECTIVES.map { toBoard(gallowsRedoubt, it) }

    /** SCENARIOS-16: one piece as it stands on the table (layout coordinates), by its feature's id: a half-turn pair of the layout is two of them. */
    internal class Stand(val id: String, val piece: Piece, val x: Int, val y: Int, val pairId: String?, val marker: Pos?, val onTopOf: String?, val of: Placement, val twin: Boolean = false) {
        /** Its cells on the table, each with what it is there. */
        val cells: List<Pair<Pos, Cell>> by lazy { piece.cells.map { (p, c) -> Pos(x + p.x, y + p.y, p.up) to c } }
    }

    /** The pieces of a layout as they stand on the table, in the order they are painted: each pair's own piece, then its twin turned half way round. */
    internal fun stands(l: MapLayout): List<Stand> {
        val pairs = l.placements.filter { !it.central && !it.single }.mapNotNull { it.id }.toSet()
        return l.placements.withIndex().flatMap { (k, pl) ->
            val base = pl.id ?: "f${k + 1}"
            fun on(half: String) = pl.onTopOf?.let { if (it in pairs) "$it-$half" else it }
            if (pl.central || pl.single) listOf(Stand(base, pl.piece, pl.x, pl.y, null, pl.objective, pl.onTopOf, pl))
            else listOf(Stand("$base-a", pl.piece, pl.x, pl.y, base, pl.objective, on("a"), pl),
                Stand("$base-b", pl.piece.rotated180(), l.w - pl.piece.w - pl.x, l.h - pl.piece.h - pl.y, base, pl.objective?.let { Pos(l.w - 1 - it.x, l.h - 1 - it.y, it.up) }, on("b"), pl, twin = true))
        }
    }

    fun board(l: MapLayout): Board {
        val n = l.w * l.h
        val t = Array(n) { Terrain.OPEN }; val ht = IntArray(n); val ob = IntArray(n); val lk = Array(n) { Look.NONE }
        val owner = IntArray(n) { -1 }
        val smoke = HashSet<Pos>()
        val ladders = HashSet<Pos>()   // MOVE-5
        val decks = LinkedHashMap<Pos, Deck>()   // MOVE-17
        val sections = ArrayList<List<Pos>>()
        class Draft(val id: String, val piece: Piece, val pairId: String?, val marker: Pos?, val onTopOf: String?) { val cells = LinkedHashSet<Pos>(); var fixed = false }
        val drafts = ArrayList<Draft>()
        fun paint(p: Piece, ox: Int, oy: Int, id: String, pairId: String?, marker: Pos?, onTopOf: String?) {
            val d = Draft(id, p, pairId, marker, onTopOf)
            val base = onTopOf?.let { b -> drafts.indexOfFirst { it.id == b }.also { require(it >= 0) { "${l.id}: $id stands on $b, which is not placed before it" } } }
            val idx = drafts.size
            drafts += d
            val isSmoke = p.featureKind == FeatureKind.SMOKE
            for ((pos, c) in p.cells) {
                val x = ox + pos.x; val y = oy + pos.y
                require(x in 0 until l.w && y in 0 until l.h) { "${l.id}: ${p.name} leaves the table at $x,$y" }
                val i = y * l.w + x
                // MOVE-17: a deck goes over whatever stands there, its own piece or another; two decks never share a cell
                if (pos.up != 0) {
                    val q = Pos(x, y, 1)
                    require(decks.put(q, Deck(c.h, c.t, c.ob, c.look, c.post)) == null) { "${l.id}: ${p.name} has a deck over another deck at $x,$y" }
                    if (c.ladder) ladders += q
                    d.cells += q
                    continue
                }
                if (isSmoke) { smoke += Pos(x, y); d.cells += Pos(x, y); continue }
                if (base != null) {
                    require(owner[i] == base || owner[i] < 0) { "${l.id}: ${p.name} overlaps another piece than $onTopOf at $x,$y" }
                    if (c == Cell(Terrain.OPEN)) continue          // a plain-ground filler cell leaves the piece underneath as it is
                    t[i] = c.t; ht[i] = ht[i] + c.h; ob[i] = c.ob; lk[i] = c.look
                    if (c.ladder) ladders += Pos(x, y) else ladders -= Pos(x, y)
                    owner[i] = idx; d.cells += Pos(x, y)
                    drafts[base].fixed = true
                } else {
                    require(owner[i] < 0) { "${l.id}: ${p.name} overlaps another piece at $x,$y" }
                    owner[i] = idx; d.cells += Pos(x, y)
                    t[i] = c.t; ht[i] = c.h; ob[i] = c.ob; lk[i] = c.look
                    if (c.ladder) ladders += Pos(x, y)
                }
            }
            if (marker != null) {
                require(marker in d.cells) { "${l.id}: the objective marker $marker is not on ${p.name}" }
                require(t[marker.y * l.w + marker.x] != Terrain.WALL) { "${l.id}: the objective marker $marker is inside a wall" }
                d.fixed = true
            }
            p.sectionRow?.let { r -> sections += (0 until p.w).map { Pos(ox + it, oy + r) } }
            p.sectionCol?.let { k -> sections += (0 until p.h).map { Pos(ox + k, oy + it) } }    // SCENARIOS-10: a north-south trench
        }
        for (s in stands(l)) {
            if (s.of.central) require(s.piece.isPointSymmetric) { "${l.id}: ${s.piece.name} is not symmetric" }
            paint(s.piece, s.x, s.y, s.id, s.pairId, s.marker, s.onTopOf)
        }
        // SCENARIOS-5 P3: a book-deep zone (6") is dug as a trench (Rulebook p.31, p.77). SCENARIOS-12: the whole zone is its corridor, behind a parapet
        // added past the zone below. The trench breaks at two 3" gaps a quarter of the way in from each end, where models walk out on level ground, and on
        // the rows where a piece other than small scatter stands in either zone; scatter stands in the corridor ([isCorridorScatter]). A run under 6" stays open ground
        fun scatterAt(x: Int, y: Int) = owner[y * l.w + x].let { o -> o >= 0 && drafts[o].cells.all { it.x < l.zone || it.x >= l.w - l.zone } && isCorridorScatter(drafts[o].piece) }
        fun pieceAt(x: Int, y: Int) = owner[y * l.w + x] >= 0 && !scatterAt(x, y)
        val trenchRuns = if (l.zone >= ZONE) zoneTrenchRuns(l.h, l.zone) { y -> (0 until l.zone).any { x -> pieceAt(x, y) || pieceAt(l.w - 1 - x, l.h - 1 - y) } } else emptyList()
        for ((k, run) in trenchRuns.withIndex()) {
            val len = run.last - run.first + 1
            val holesL = HashSet<Pos>(); val holesR = HashSet<Pos>()
            for (dy in 0 until len) for (x in 0 until l.zone) {
                if (owner[(run.first + dy) * l.w + x] >= 0) holesL += Pos(x, dy)
                if (owner[(l.h - 1 - run.first - dy) * l.w + (l.w - 1 - x)] >= 0) holesR += Pos(x, dy)
            }
            val id = "$ZONE_TRENCH_ID${k + 1}"
            paint(TerrainPieces.zoneTrench(len, l.zone, holes = holesL), 0, run.first, "$id-a", id, null, null); drafts.last().fixed = true
            val pr = TerrainPieces.zoneTrench(len, l.zone, holes = holesR).rotated180()
            paint(pr, l.w - pr.w, l.h - pr.h - run.first, "$id-b", id, null, null); drafts.last().fixed = true
            val mid = l.zone / 2          // the corridor's middle column, a Trench section for Trench Raider (Rulebook p.93)
            sections += run.filter { Pos(mid, it - run.first) !in holesL }.map { Pos(mid, it) }
            sections += run.filter { Pos(mid, it - run.first) !in holesR }.map { Pos(l.w - 1 - mid, l.h - 1 - it) }
        }
        // setup order: the objective pieces first (the rulebook's first five pieces cover the objectives), then the large pieces, smoke last; players alternate
        val order = drafts.indices.sortedWith(compareBy<Int>(
            { if (drafts[it].marker != null) 0 else if (drafts[it].piece.featureKind == FeatureKind.SMOKE) 2 else 1 },
            { if (drafts[it].marker != null) 0 else -drafts[it].cells.size }, { drafts[it].id },
        ))
        val rank = IntArray(drafts.size); order.forEachIndexed { r, i -> rank[i] = r + 1 }
        val features = drafts.mapIndexed { i, d ->
            val maxH = d.cells.maxOfOrNull { c -> if (c.up != 0) decks.getValue(c).let { it.h + it.ob } else ht[c.y * l.w + c.x] + ob[c.y * l.w + c.x] } ?: 0
            TerrainFeature(d.id, d.piece.featureKind, d.piece.name, d.cells, d.marker, d.fixed || d.marker != null, d.onTopOf, d.pairId, rank[i], (rank[i] - 1) % 2, maxH, turn = d.piece.turn, floor = d.piece.floor, dress = d.piece.dress)
        }
        // SCENARIOS-20: paved ground, kept under the pieces that stand on it but not on a zone trench
        val dug = features.filter(::isZoneTrench).flatMapTo(HashSet()) { it.cells }
        val paved = HashMap<Pos, Paved>()
        for (r in l.paving) for (y in r.y until r.y + r.h) for (x in r.x until r.x + r.w) Pos(x, y).let { if (x in 0 until l.w && y in 0 until l.h && it !in dug) paved[it] = Paved(r.surface, r.turned) }
        val rim = rimOf(l)
        if (rim == 0) return Board(l.w, l.h, t.toList(), ht.toList(), sections, ob.toList(), lk.toList(), features, smoke, ladders = ladders, zoneDepth = l.zone, decks = decks, paving = paved)
        // SCENARIOS-11: the battlefield is painted [rim] columns in from each side edge; the rim beyond it is the zone trench's outer bank, a 3" bank no
        // model enters (Terrain.WALL) and no part of the battlefield. SCENARIOS-12: [PARAPET] columns go in past each zone, before No Man's Land: the zone
        // trench's inner bank on its rows ([TerrainPieces.zoneParapet]); on the other rows level ground, or the piece that stands across the zone's front
        val par = parapetOf(l)
        val bw = l.w + 2 * rim + 2 * par
        // the layout column of each board column; -1 the rim, -2 the left parapet, -3 the right one
        val src = IntArray(bw) { -1 }
        run { var bx = rim; for (x in 0 until l.w) { if (x == l.zone || x == l.w - l.zone) repeat(par) { src[bx++] = if (x == l.zone) -2 else -3 }; src[bx++] = x } }
        val toBoard = IntArray(l.w); for (bx in 0 until bw) if (src[bx] >= 0) toBoard[src[bx]] = bx
        fun sh(p: Pos) = Pos(toBoard[p.x], p.y, p.up)
        val wt = ArrayList<Terrain>(bw * l.h); val wh = ArrayList<Int>(bw * l.h); val wo = ArrayList<Int>(bw * l.h); val wl = ArrayList<Look>(bw * l.h)
        val bank = HashMap<Pos, Cell>()         // the parapets' cells on the trench rows, by board cell
        val parapets = ArrayList<TerrainFeature>()
        // SCENARIOS-14: a section 3" or 4" thick stands on No Man's Land's first columns too, where 2" in front of it stays clear on both sides of the table
        fun reach(x: Int, y: Int): List<Int> = listOf(y * l.w + x, (l.h - 1 - y) * l.w + (l.w - 1 - x))
        val decked = decks.keys.map { it.y * l.w + it.x }.toSet(); val smoked = smoke.map { it.y * l.w + it.x }.toSet()
        fun room(run: IntRange): Int = (1..MAX_WALL - par).takeWhile { e ->
            run.all { y -> reach(l.zone + e - 1, y).all { i -> owner[i] < 0 && i !in decked && i !in smoked } } &&
                (run.first - TRENCH_CLEAR..run.last + TRENCH_CLEAR).filter { it in 0 until l.h }.all { y -> (0 until e + TRENCH_CLEAR).all { dx -> reach(l.zone + dx, y).all { i ->
                    (owner[i] < 0 || !needsClearGround(drafts[owner[i]].piece.featureKind)) && i !in decked } } }
        }.lastOrNull() ?: 0
        val thick = wallThickness(l.id, trenchRuns.map { par + room(it) }, par)
        for ((k, run) in trenchRuns.withIndex()) {
            val p = TerrainPieces.zoneParapet(run.last - run.first + 1, thick[k])
            val id = "$ZONE_PARAPET_ID${k + 1}"
            val x0 = rim + l.zone
            for ((c, cell) in p.cells) { bank[Pos(x0 + c.x, run.first + c.y)] = cell; bank[Pos(bw - 1 - x0 - c.x, l.h - 1 - run.first - c.y)] = cell }
            val ca = p.cells.keys.map { Pos(x0 + it.x, run.first + it.y) }.toSet()
            val cb = ca.map { Pos(bw - 1 - it.x, l.h - 1 - it.y) }.toSet()
            parapets += TerrainFeature("$id-a", FeatureKind.RAISED_GROUND, p.name, ca, null, true, null, id, drafts.size + 2 * k + 1, drafts.size % 2, p.cells.values.maxOf { it.h + it.ob })
            parapets += TerrainFeature("$id-b", FeatureKind.RAISED_GROUND, p.name, cb, null, true, null, id, drafts.size + 2 * k + 2, (drafts.size + 1) % 2, p.cells.values.maxOf { it.h + it.ob })
        }
        val stretched = HashMap<Int, MutableSet<Pos>>()          // a piece standing across the zone's front takes the parapet cells between its halves
        for (y in 0 until l.h) for (bx in 0 until bw) {
            val x = src[bx]
            val c = Pos(bx, y)
            bank[c]?.let { w -> wt += w.t; wh += w.h; wo += w.ob; wl += w.look; continue }
            if (x >= 0) { val i = y * l.w + x; wt += t[i]; wh += ht[i]; wo += ob[i]; wl += lk[i]; continue }
            if (x == -1) { wt += Terrain.WALL; wh += RIM_HEIGHT; wo += 0; wl += Look.NONE; continue }
            val zx = if (x == -2) l.zone - 1 else l.w - l.zone          // the zone's front column beside it
            val sx = if (x == -2) l.zone else l.w - l.zone - 1          // No Man's Land's column beside it
            val o = owner[y * l.w + zx]
            if (o >= 0 && o == owner[y * l.w + sx]) {
                val i = y * l.w + zx; wt += t[i]; wh += ht[i]; wo += ob[i]; wl += lk[i]; stretched.getOrPut(o) { HashSet() } += c
            } else { wt += Terrain.OPEN; wh += 0; wo += 0; wl += Look.NONE }
        }
        val wf = features.mapIndexed { i, f -> f.copy(cells = f.cells.map(::sh).toSet() + (stretched[i] ?: emptySet()), objectiveMarker = f.objectiveMarker?.let(::sh)) } + parapets
        val wsmoke = smoke.map(::sh).toSet()
        val wladders = ladders.map(::sh).toSet()
        // a road goes on over the level ground between a zone and No Man's Land where it is paved on both sides
        val wpaved = paved.entries.associateTo(HashMap()) { (p, v) -> sh(p) to v }
        for (y in 0 until l.h) for (bx in 0 until bw) if ((src[bx] == -2 || src[bx] == -3) && Pos(bx, y) !in bank) {
            val x = if (src[bx] == -2) l.zone else l.w - l.zone
            paved[Pos(x, y)]?.let { if (paved[Pos(x - 1, y)] == it) wpaved[Pos(bx, y)] = it }
        }
        // a thick section stands on No Man's Land's first columns too
        wpaved.keys.removeAll(bank.keys)
        return Board(bw, l.h, wt, wh, sections.map { s -> s.map(::sh) }, wo, wl, wf, wsmoke, ladders = wladders, zoneDepth = l.zone, rim = rim, parapet = par, decks = decks.mapKeys { sh(it.key) }, paving = wpaved)
    }

    /** SCENARIOS-11: the rim a table of book zones (6") gets beyond each side edge of its battlefield, 2" (SCENARIOS-14); a table saved with 3" zones has none. */
    const val RIM = 2
    /** How high the rim stands: the zone trench's outer bank, as high as its inner bank (3"). */
    const val RIM_HEIGHT = 3
    fun rimOf(l: MapLayout): Int = if (l.zone >= ZONE) RIM else 0
    /** SCENARIOS-12 (Christian, 2026-12-21): the parapet between each book zone and No Man's Land, 2" wide (SCENARIOS-14) and [PARAPET_HEIGHT] high on the trench's rows. */
    const val PARAPET = 2
    const val PARAPET_HEIGHT = 3
    fun parapetOf(l: MapLayout): Int = if (l.zone >= ZONE) PARAPET else 0
    /** SCENARIOS-14 (Christian, 2026-12-22): a section of parapet is 2"-4" thick ([wallThickness]); what is over [PARAPET] stands on No Man's Land. */
    const val MAX_WALL = 4
    /** SCENARIOS-14 (Christian, 2026-12-22): the clear ground, in inches, kept between a trench (a zone's wall or a dug one) and any other terrain. */
    const val TRENCH_CLEAR = 2
    /** SCENARIOS-14: craters and smoke stand up from nothing, so they may come nearer to a trench than [TRENCH_CLEAR]; every other kind may not. */
    fun needsClearGround(k: FeatureKind): Boolean = k != FeatureKind.SMOKE && k != FeatureKind.CRATER_FIELD
    /**
     * SCENARIOS-14: how thick each section of a table's parapet is, one plain rectangle a trench run ([most]: the thickest each has room for). The sections
     * take 2", 3" and 4" in an order read off the table's [id], so a table is always the same: of the orders, the one that gives the most wall in its room.
     */
    fun wallThickness(id: String, most: List<Int>, least: Int = PARAPET): List<Int> {
        val seed = id.fold(7) { h, c -> (h * 31 + c.code) and 0xFFFFFF }
        val orders = listOf(listOf(2, 3, 4), listOf(3, 4, 2), listOf(4, 2, 3), listOf(4, 3, 2), listOf(2, 4, 3), listOf(3, 2, 4)).let { o -> o.indices.map { o[(it + seed) % o.size] } }
        fun of(o: List<Int>) = most.mapIndexed { k, m -> minOf(o[k % 3], m).coerceAtLeast(least) }
        return orders.map(::of).maxByOrNull { it.sum() } ?: emptyList()
    }
    /** SCENARIOS-12: the board cell of a layout cell (the rim, and a parapet past each zone, added). */
    fun toBoard(l: MapLayout, p: Pos): Pos {
        val r = rimOf(l); val par = parapetOf(l)
        return Pos(p.x + r + (if (p.x >= l.zone) par else 0) + (if (p.x >= l.w - l.zone) par else 0), p.y, p.up)
    }
    /** SCENARIOS-12: the id prefix of the parapets' features, "zone-parapet-1-a" and its twin "zone-parapet-1-b". */
    const val ZONE_PARAPET_ID = "zone-parapet-"
    /** True for a cell of a parapet (SCENARIOS-12). */
    fun isParapet(f: TerrainFeature?): Boolean = f != null && f.id.startsWith(ZONE_PARAPET_ID)
    /** SCENARIOS-12 P1: the kinds of small scatter that may stand in a zone trench's corridor without breaking it. */
    val CORRIDOR_SCATTER = setOf(FeatureKind.COVER_CLUSTER, FeatureKind.LINEAR_COVER, FeatureKind.SIGHT_BLOCKER)
    /** SCENARIOS-12 P1 (Christian: "still can add little boxes"): a piece of at most 2" x 2" and 2" high, crates or a sandbag stub, of a [CORRIDOR_SCATTER] kind. */
    fun isCorridorScatter(p: Piece): Boolean = p.w <= 2 && p.h <= 2 && p.featureKind in CORRIDOR_SCATTER && p.cells.values.all { it.h + it.ob <= 2 }

    /** SCENARIOS-5 P3: the id prefix of the zone trench's features, "zone-trench-1-a" and its twin "zone-trench-1-b". */
    const val ZONE_TRENCH_ID = "zone-trench-"

    /** The gap rows of a zone trench on a table [h] high: two 3" gaps a quarter of the way in from each end, the same turned half way round. */
    fun zoneTrenchGaps(h: Int): Set<Int> = (h / 4 until h / 4 + 3).flatMap { listOf(it, h - 1 - it) }.toSet()

    /** The rows of the left zone's trench runs: rows clear of [blocked] rows and the gaps, in runs of at least 6. */
    fun zoneTrenchRuns(h: Int, zone: Int, blocked: (Int) -> Boolean): List<IntRange> {
        val gaps = zoneTrenchGaps(h)
        val out = ArrayList<IntRange>(); var start = -1
        for (y in 0..h) {
            val ok = y < h && y !in gaps && !blocked(y)
            if (ok && start < 0) start = y
            if (!ok && start >= 0) { if (y - start >= 6) out += start until y; start = -1 }
        }
        return out
    }

    /** True for a cell of a zone trench (SCENARIOS-5 P3). */
    fun isZoneTrench(f: TerrainFeature?): Boolean = f != null && f.id.startsWith(ZONE_TRENCH_ID)

    /** The terrain setup of a table as an alternating placement plan: the five objective pieces first, then the rest. */
    fun setupPlan(b: Board): List<SetupStep> = b.features.sortedBy { it.setupOrder }.map { SetupStep(it.setupOrder, it.id, it.placedBy) }
}
