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
    /** The ids of the scenarios (game modes) the table is built to serve, its home scenario first (SCENARIOS-21). */
    val madeFor: List<String> = emptyList(),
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
    /** SCENARIOS-24: the Deployment Zones are dug as trenches ([Maps.board]); false for a table whose zones hold only what its placements put there. */
    val digs: Boolean = true,
    /** SCENARIOS-29: the kind of place it is: drawing only ([Board.setting]). */
    val setting: Setting = Setting.PLAIN,
    /** SCENARIOS-28: how deep the right Deployment Zone is where the two differ ([Board.zoneRight]); [zone] is then the left one's. */
    val zoneRight: Int = zone,
) {
    /** This layout with some of it changed, its texts kept as they are stored (SCENARIOS-16). */
    fun with(id: String = this.id, name: String = this.name, placements: List<Placement> = this.placements, levels: List<Int> = this.levels, mirror: Boolean = this.mirror, paving: List<Paving> = this.paving, setting: Setting = this.setting) =
        MapLayout(id, name, w, h, placements, blurbRaw, levels, sceneRaw, logicRaw, madeFor, fixedTournamentLayout, profileId, seed, objectives, zone, mirror, paving, digs, setting, zoneRight)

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
    /** Rulebook p.93, Trench Raider: how many inches long a Trench section is at least. */
    private const val MIN_SECTION = 6
    const val PLAY = 24
    const val W = PLAY + 2 * ZONE
    const val H = 36

    private val TP = TerrainPieces
    private fun S(p: Piece, x: Int, y: Int, id: String? = null) = Placement(p, x, y, id = id)
    /** An objective piece, its marker at (mx, my) of it; `up` = 1 (MOVE-17) puts the marker on the deck there. */
    private fun O(p: Piece, x: Int, y: Int, mx: Int, my: Int, id: String, up: Int = 0) = Placement(p, x, y, id = id, objective = Pos(x + mx, y + my, up))
    /** SCENARIOS-24: [half] and the same turned half way round, every piece single, for a table whose sides differ elsewhere. */
    private fun bothSides(vararg half: Placement) = half.flatMap { p ->
        listOf(Placement(p.piece, p.x, p.y, id = "${p.id}-a", single = true), Placement(p.piece.rotated180(), W - p.piece.w - p.x, H - p.piece.h - p.y, id = "${p.id}-b", single = true))
    }
    private fun C(p: Piece, id: String, marker: Pos) = Placement(p, (W - p.w) / 2, (H - p.h) / 2, central = true, id = id, objective = marker)

    /** SCENARIOS-21: six real places, each built for one scenario ([Places]), in place of the six hand-made tables of SCENARIOS-7. */
    val places: List<MapLayout> get() = Places.all

    /**
     * SCENARIOS-24: Trench Warfare's own table (Rulebook p.82), a plain No Man's Land: no terrain in the left zone (the attacker's), and in the right one the defender's
     * three Trench sections, 8" long and 4" wide between their banks. The terrain between the zones is the same turned half way round.
     */
    val trenchLine = MapLayout(
        "trench-line", "Trench Line", W, H, (1..3).map { k -> Placement(TP.trenchWork(), W - ZONE, 13 * (k - 1), id = "$ZONE_TRENCH_ID$k", single = true) } + bothSides(
            S(TP.scaffoldTower(5, 5), 11, 20, "tower"),
            S(TP.gunDeck(6, 4), 10, 3, "deck"),
            S(TP.objectiveRuin(8, 6, 0, "Ruined farm"), 7, 10, "farm"),
            S(TP.sandbagsV(4), 8, 28, "bags"),
            S(TP.rubbleHeap(1, "Rubble spill"), 13, 29, "rubble"),
            S(TP.craterField(4, 3), 16, 0, "craters"),
        ),
        "map.trench_line_blurb", levels = listOf(3, 5),
        scene = "map.trench_line_scene", logic = "map.trench_line_logic", madeFor = listOf("IV"), mirror = false, digs = false, setting = Setting.FARMYARD,
    )
    /**
     * SCENARIOS-25: Armoured Train's own table (Rulebook p.84), a 48" square built by the 36" tables' rules, 6" zones too (Christian, 2026-12-26), so 36" lie between them.
     * The two embankments (12" x 20", 5" high), the bridge that joins them and the three wagons stand in the middle, as the map shows them. Beside the line are the small
     * station the train was making for and what the crash threw off it; the way along the train and the ways under the bridge stay open on both sides.
     */
    val armouredTrain = MapLayout(
        "derailed-train", "Derailed Train", 48, 48, listOf(
            S(TP.embankment(), 18, 0, "embankment"),
            S(TP.railwayWagon().turned(1), 22, 6, "wagon").with(onTopOf = "embankment"),
            Placement(TP.trainBridge(), 20, 20, central = true, id = "bridge"),
            Placement(TP.bridgeWagon(), 22, 20, central = true, id = "wagon-mid"),
            // on the embankments, level with the tracks: what the crash threw out of the train
            S(TP.boiler(3, "Engine boiler").turned(1), 23, 1, "boiler").with(onTopOf = "embankment"),
            S(TP.sandbagsV(4), 19, 8, "bank-bags").with(onTopOf = "embankment"),
            S(TP.barricadeV(3), 28, 7, "bank-planks").with(onTopOf = "embankment"),
            S(TP.supplyDump(), 26, 15, "bank-dump").with(onTopOf = "embankment"),
            S(TP.barrels(), 19, 16, "bank-barrels").with(onTopOf = "embankment"),
            // the station: its house, the platform beside the line, coal and a water tower for the engine
            S(PlacePieces.building("station-house"), 8, 1, "station"),
            S(TP.stationPlatform(8).turned(1), 14, 1, "platform"),
            S(TP.coalHeap(4), 9, 15, "coal"),
            S(TP.waterTower(), 13, 28, "tower"),
            // the crash and the fighting: a wagon that rolled down the bank, a ruined house, a gun deck, shell holes, wire and cover
            S(TP.wagonOnSide().turned(1), 14, 37, "fallen-wagon"),
            S(PlacePieces.building("gardeners-lodge").with(name = "Ruined house"), 8, 27, "house"),
            S(TP.gunDeck(6, 4).turned(1), 8, 38, "deck"),
            S(TP.craterField(4, 3), 13, 11, "craters"),
            S(TP.sandbagEmplacement(), 14, 16, "post"),
            S(TP.crateStack(), 14, 20, "crates"),
            S(TP.crateStack(), 13, 22, "stack"),       // the two stacks and their twins break the line of sight from zone to zone under the bridge
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 14, 33, "statue"),
            S(TP.wireField(4, 2), 8, 45, "wire"),
        ),
        "map.derailed_train_blurb", levels = listOf(3, 5, 8),
        scene = "map.derailed_train_scene", logic = "map.derailed_train_logic", madeFor = listOf("V"), setting = Setting.COUNTRY,
    )
    /**
     * SCENARIOS-26: Dragon Hunt's own table (Rulebook p.86), a plain No Man's Land 40" square with 28" between the zones. The two edges the Dragon comes on from are
     * clear in the middle, 5" and more is left between the pieces it cannot smash, and the zones are not dug: its 120mm base does not fit in a zone trench.
     */
    val scorchedFields = MapLayout(
        "scorched-fields", "Scorched Fields", 40, 40, listOf(
            S(TP.objectiveRuin(8, 6, 0, "Ruined farm"), 8, 8, "farm"),
            S(TP.scaffoldTower(5, 5), 25, 12, "tower"),
            S(TP.gunDeck(6, 4), 8, 33, "deck"),
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL), 19, 14),
            S(TP.sandbagsV(4), 17, 8),
            S(TP.rubbleHeap(1, "Rubble spill"), 15, 17),
            S(TP.supplyDump(), 9, 17),
            S(TP.craterField(4, 3), 18, 32),
        ),
        "map.scorched_fields_blurb", levels = listOf(3, 5),
        scene = "map.scorched_fields_scene", logic = "map.scorched_fields_logic", madeFor = listOf("VI"), digs = false, setting = Setting.CLAY,
    )
    /**
     * SCENARIOS-27: From Below's own table (Rulebook p.91), a No Man's Land 40" square with 28" between the zones: a quarry dug into what lies under it. The three Ichor
     * Pits are where the map shows them, with nothing within 1" of one.
     */
    val weepingQuarry = MapLayout(
        "weeping-quarry", "Weeping Quarry", 40, 40, listOf(
            S(TP.ichorPit(), 18, 5, "pit"),
            Placement(TP.ichorPit(), 18, 18, central = true, id = "pit-mid"),
            S(TP.mesa(6, 4, 3, "Quarry shelf"), 16, 11, "shelf"),
            S(TP.objectiveRuin(8, 6, 0, "Quarry house"), 8, 2, "house"),
            S(TP.scaffoldTower(5, 5), 9, 12, "scaffold"),
            S(TP.gunDeck(6, 4), 8, 32, "deck"),
            S(TP.masonryWall(6, 4), 14, 20, "wall"),
            S(TP.craterField(4, 3), 8, 21, "craters"),
            S(TP.supplyDump(), 10, 27, "dump"),
            S(TP.crateStack(), 15, 28, "stones"),
            S(TP.sandbagsV(4), 12, 17, "bags"),
            S(TP.masonryWall(6, 4), 24, 4, "screen"),
            S(TP.crateStack(), 18, 0, "blocks"),
            S(TP.crateStack(), 23, 23, "slabs"),
        ),
        "map.weeping_quarry_blurb", levels = listOf(3, 5),
        scene = "map.weeping_quarry_scene", logic = "map.weeping_quarry_logic", madeFor = listOf("VIII"), setting = Setting.STONE_DUST,
    )
    /**
     * SCENARIOS-28: Don't Breathe's own table (Rulebook p.94), 48" square, with the zones as deep as the book has them: the attacker's 10", bare; the defender's 18", with six
     * Trench sections and four pillboxes (its Bunkers) between them and nothing else; 20" of No Man's Land, the same turned half way round.
     */
    val gasLine: MapLayout = run {
        val left = 10; val right = 18; val side = 48
        val sections = listOf(0, 19, 38).flatMapIndexed { row, y -> listOf(31, 40).mapIndexed { col, x -> Placement(TP.trenchWork(), x, y, id = "$ZONE_TRENCH_ID${2 * row + col + 1}", single = true) } }
        val bunkers = listOf(12, 31).flatMapIndexed { row, y -> listOf(31, 40).mapIndexed { col, x -> Placement(BattlefieldPieces.pillbox(5, "Bunker").turned(3), x, y, id = "bunker-${2 * row + col + 1}", single = true) } }
        fun both(p: Placement) = listOf(Placement(p.piece, p.x, p.y, id = "${p.id}-a", single = true), Placement(p.piece.rotated180(), left + side - right - p.x - p.piece.w, side - p.y - p.piece.h, id = "${p.id}-b", single = true))
        MapLayout(
            "gas-line", "Gas Line", side, side, sections + bunkers + listOf(
                S(TP.objectiveRuin(8, 6, 0, "Ruined farm"), 11, 13, "farm"),
                S(TP.scaffoldTower(5, 5), 21, 20, "tower"),
                S(TP.gunDeck(6, 4), 12, 3, "deck"),
                S(TP.rubbleHeap(1, "Rubble spill"), 21, 3, "rubble"),
                S(TP.sandbagsV(4), 13, 22, "bags"),
                S(TP.craterField(4, 3), 21, 9, "craters"),
                S(PlacePieces.building("gardeners-lodge").with(name = "Ruined house"), 11, 30, "house"),
                S(BattlefieldPieces.shatteredTrunk(group = true), 18, 9, "trunks"),
            ).flatMap(::both),
            "map.gas_line_blurb", levels = listOf(3, 5),
            scene = "map.gas_line_scene", logic = "map.gas_line_logic", madeFor = listOf("X"), zone = left, mirror = false, digs = false, setting = Setting.WET_MUD, zoneRight = right,
        )
    }
    /** SCENARIOS-22: the tables of scenarios whose rules ask for what no other table has: plain ones, and III's shrine (SCENARIOS-31), where every base reaches the Reliquaries. */
    val scenarioTables: List<MapLayout> by lazy { listOf(Battlefields.pilgrimShrine, trenchLine, armouredTrain, scorchedFields, weepingQuarry, gasLine) }

    /** A generated table of the collection: a profile and a seed, with a name, texts (catalog keys) and a place of its own. Its seed gives a legal table at the first attempt. */
    class Preset(val id: String, val name: String, val profile: MapProfile, val seed: Long, /** SCENARIOS-34: no two alike. */ val setting: Setting)

    /**
     * SCENARIOS-7 P4: the generated No Man's Land tables (Rulebook p.32), on the book's 36" square. [Preset]'s first attempt is its table (`MapGeneratorTest` checks
     * that the validator accepts it), so listing the tables builds five layouts and validates none.
     */
    val generatedPresets: List<Preset> = listOf(
        Preset("burnt-convoy", "Burnt Convoy", MapProfile.SQUARE_36, 837, Setting.CLAY),
        Preset("angels-rest", "Angel's Rest", MapProfile.SQUARE_36, 478, Setting.STONE_DUST),
        Preset("four-towers", "Four Towers", MapProfile.SQUARE_36, 13773, Setting.WET_MUD),
        Preset("buried-sap", "Buried Sap", MapProfile.SQUARE_36.copy(trenchCorridors = 1), 12140, Setting.CHALK),
        Preset("smoke-hollow", "Redoubt Hollow", MapProfile.SQUARE_36.copy(smokeClouds = 2), 534, Setting.FOREST),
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
        return MapLayout(pr.id, pr.name, l.w, l.h, l.placements, key + "_blurb", l.levels, key + "_scene", l.logicRaw, l.madeFor, l.fixedTournamentLayout, l.profileId, l.seed, l.objectives, l.zone, l.mirror, l.paving, l.digs, pr.setting, l.zoneRight)
    }

    /** The table Claim No Man's Land is played on unless another is picked. */
    val defaultNoMansLand: MapLayout get() = Places.crossroads

    val generated: List<MapLayout> by lazy { generatedPresets.map { relabel(MapGenerator.build(it.profile, it.seed, 0)!!, it) } }

    val all: List<MapLayout> by lazy { places + scenarioTables + generated }
    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The objective markers of a table: those of its objective pieces, else the plain points the layout lists (empty when it has none). */
    fun objectivesOf(l: MapLayout): List<Pos> = board(l).objectiveFeatures.sortedBy { it.id }.map { it.objectiveMarker!! }.ifEmpty { l.objectives.map { toBoard(l, it) } }

    /** The tables built for a scenario (game mode): those it is the home of first. */
    fun madeFor(scenarioId: String): List<MapLayout> = all.filter { scenarioId in it.madeFor }.sortedBy { it.madeFor.first() != scenarioId }

    /**
     * Rulebook p.79, Scenario I's markers on a table with no objective pieces (a table loaded from a file): the Midpoint (the cell just past the centre of
     * the even 36" table) and four markers 6" from a zone and 6" from the top or bottom edge, point-symmetric. Layout coordinates.
     */
    val BOOK_OBJECTIVES = listOf(Pos(18, 18), Pos(12, 6), Pos(23, 6), Pos(12, 29), Pos(23, 29))

    /** The objectives of Scenario I on a table with no objective pieces: [BOOK_OBJECTIVES] on the board. */
    val noMansLandObjectives get() = BOOK_OBJECTIVES.map { toBoard(defaultNoMansLand, it) }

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

    /** Every straight run of [MIN_SECTION]" or more in [cells], along a column or a row, each as long as it goes. */
    internal fun straightRuns(cells: Set<Pos>): List<List<Pos>> = cells.sortedWith(compareBy({ it.x }, { it.y })).flatMap { c ->
        listOf(0 to 1, 1 to 0).mapNotNull { (dx, dy) ->
            if (Pos(c.x - dx, c.y - dy) in cells) null
            else generateSequence(c) { Pos(it.x + dx, it.y + dy) }.takeWhile { it in cells }.toList().takeIf { it.size >= MIN_SECTION }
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
                    require(decks.put(q, Deck(c.h, c.t, c.ob, c.look, c.post, c.solid)) == null) { "${l.id}: ${p.name} has a deck over another deck at $x,$y" }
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
        // SCENARIOS-38: trenches dug by a plan ([BattlefieldSets]) bend and join, so they name no row or column of their own: each straight run of their dug
        // cells is a Trench section (Rulebook p.93), across two pieces that meet too
        sections += straightRuns(drafts.filter { it.piece.featureKind == FeatureKind.TRENCH_CORRIDOR && it.piece.sectionRow == null && it.piece.sectionCol == null }
            .flatMapTo(HashSet()) { d -> d.cells.filter { it.up == 0 && t[it.y * l.w + it.x] == Terrain.TRENCH && ht[it.y * l.w + it.x] < 0 } })
        // SCENARIOS-5 P3: a book-deep zone (6") is dug as a trench (Rulebook p.31, p.77). SCENARIOS-12: the whole zone is its corridor, behind a parapet
        // added past the zone below. The trench breaks at two 3" gaps a quarter of the way in from each end, where models walk out on level ground, and on
        // the rows where a piece other than small scatter stands in either zone; scatter stands in the corridor ([isCorridorScatter]). A run under 6" stays open ground
        fun scatterAt(x: Int, y: Int) = owner[y * l.w + x].let { o -> o >= 0 && drafts[o].cells.all { it.x < l.zone || it.x >= l.w - l.zoneRight } && isCorridorScatter(drafts[o].piece) }
        fun pieceAt(x: Int, y: Int) = owner[y * l.w + x] >= 0 && !scatterAt(x, y)
        val trenchRuns = if (l.zone >= ZONE && l.digs) zoneTrenchRuns(l.h, l.zone) { y -> (0 until l.zone).any { x -> pieceAt(x, y) || pieceAt(l.w - 1 - x, l.h - 1 - y) } } else emptyList()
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
        if (rim == 0) return Board(l.w, l.h, t.toList(), ht.toList(), sections, ob.toList(), lk.toList(), features, smoke, ladders = ladders, zoneDepth = l.zone, decks = decks, paving = paved, setting = l.setting, zoneRight = l.zoneRight)
        // SCENARIOS-11: the battlefield is painted [rim] columns in from each side edge; the rim beyond it is the zone trench's outer bank, a 3" bank no
        // model enters (Terrain.WALL) and no part of the battlefield. SCENARIOS-12: [PARAPET] columns go in past each zone, before No Man's Land: the zone
        // trench's inner bank on its rows ([TerrainPieces.zoneParapet]); on the other rows level ground, or the piece that stands across the zone's front
        val par = parapetOf(l)
        val bw = l.w + 2 * rim + 2 * par
        // the layout column of each board column; -1 the rim, -2 the left parapet, -3 the right one
        val src = IntArray(bw) { -1 }
        run { var bx = rim; for (x in 0 until l.w) { if (x == l.zone || x == l.w - l.zoneRight) repeat(par) { src[bx++] = if (x == l.zone) -2 else -3 }; src[bx++] = x } }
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
            val zx = if (x == -2) l.zone - 1 else l.w - l.zoneRight     // the zone's front column beside it
            val sx = if (x == -2) l.zone else l.w - l.zoneRight - 1     // No Man's Land's column beside it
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
            val x = if (src[bx] == -2) l.zone else l.w - l.zoneRight
            paved[Pos(x, y)]?.let { if (paved[Pos(x - 1, y)] == it) wpaved[Pos(bx, y)] = it }
        }
        // a thick section stands on No Man's Land's first columns too
        wpaved.keys.removeAll(bank.keys)
        return Board(bw, l.h, wt, wh, sections.map { s -> s.map(::sh) }, wo, wl, wf, wsmoke, ladders = wladders, zoneDepth = l.zone, rim = rim, parapet = par, decks = decks.mapKeys { sh(it.key) }, paving = wpaved, setting = l.setting, zoneRight = l.zoneRight)
    }

    /** SCENARIOS-11: the rim a table of book zones (6") gets beyond each side edge of its battlefield, 2" (SCENARIOS-14); a table saved with 3" zones has none. */
    const val RIM = 2
    /** How high the rim stands: the zone trench's outer bank, as high as its inner bank (3"). */
    const val RIM_HEIGHT = 3
    fun rimOf(l: MapLayout): Int = if (l.zone >= ZONE) RIM else 0
    /** SCENARIOS-12 (Christian, 2026-12-21): the parapet between each book zone and No Man's Land, 2" wide (SCENARIOS-14) and [PARAPET_HEIGHT] high on the trench's rows. */
    const val PARAPET = 2
    const val PARAPET_HEIGHT = 3
    /** SCENARIOS-28: none on a table whose zones differ (X, Rulebook p.94): nothing is dug there and the 20" between its zones are the book's own. */
    fun parapetOf(l: MapLayout): Int = if (l.zone >= ZONE && l.zoneRight == l.zone) PARAPET else 0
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
        return Pos(p.x + r + (if (p.x >= l.zone) par else 0) + (if (p.x >= l.w - l.zoneRight) par else 0), p.y, p.up)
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

    /**
     * The gap rows of a zone trench on a table [h] high: two 3" gaps a quarter of the way in from each end, the same turned half way round. SCENARIOS-25: and one in the
     * middle where the bank between them would be longer than 12" (Rulebook p.31: a trench's raised ground is 4" to 12" long), on a 48" table. SCENARIOS-27: on a 40" one the two lie 1" further in, so that the middle bank is 12".
     */
    fun zoneTrenchGaps(h: Int): Set<Int> = (h / 4 + (if (h == 40) 1 else 0)).let { at -> (at until at + 3) + (if (h - 2 * (at + 3) > 12) ((h - 3) / 2 until h / 2) else IntRange.EMPTY) }.flatMap { listOf(it, h - 1 - it) }.toSet()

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
