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
)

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
) {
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

    /**
     * SCENARIOS-5: the hand-built tables were laid out on the old 43" x 37" table (37" between two 3" zones). They are moved onto the 36" square
     * centred: every piece 3" to the left, so it and its half-turn twin keep their places relative to the middle (the twin moves 4"), and a piece that
     * would hang over the bottom edge moves up to it. A piece that would then overlap one placed before it (pieces and twins moving 1" apart near the
     * middle) moves by the smallest step, at most 2", that clears it; a piece standing on another moves with it. Central pieces are placed on the new
     * table directly. SCENARIOS-7 replaces these tables.
     */
    private fun recentred(ps: List<Placement>): List<Placement> {
        val taken = HashSet<Pos>()
        val moved = HashMap<String, Pair<Int, Int>>()
        fun cells(p: Piece, x: Int, y: Int) = p.cells.keys.map { Pos(x + it.x, y + it.y) }
        fun twin(p: Piece, x: Int, y: Int) = p.cells.keys.map { Pos(W - 1 - (x + it.x), H - 1 - (y + it.y)) }
        fun free(c: List<Pos>) = c.all { it.x in 0 until W && it.y in 0 until H && it !in taken }
        for (pl in ps.filter { it.central }) taken += cells(pl.piece, pl.x, pl.y)
        val steps = listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, -1 to -1, 1 to -1, -1 to 1, 2 to 0, -2 to 0, 0 to 2, 0 to -2)
        return ps.map { pl ->
            if (pl.central) return@map pl
            val x0 = pl.x - 3; val y0 = minOf(pl.y, H - pl.piece.h)
            val (sx, sy) = pl.onTopOf?.let { moved[it] } ?: steps.firstOrNull { (dx, dy) ->
                val own = cells(pl.piece, x0 + dx, y0 + dy); val tw = twin(pl.piece, x0 + dx, y0 + dy)
                (pl.onTopOf != null || (free(own) && free(tw))) && own.none { it in tw }
            } ?: error("SCENARIOS-5: ${pl.piece.name} at ${pl.x},${pl.y} finds no place on the 36\" table")
            val x = x0 + sx; val y = y0 + sy
            pl.id?.let { moved[it] = sx to sy }
            if (pl.onTopOf == null) { taken += cells(pl.piece, x, y); taken += twin(pl.piece, x, y) }
            Placement(pl.piece, x, y, pl.central, pl.id, pl.objective?.let { Pos(it.x + x - pl.x, it.y + y - pl.y) }, pl.single, pl.onTopOf)
        }
    }

    private fun P(p: Piece, x: Int, y: Int) = Placement(p, x, y)
    private fun central(p: Piece, w: Int, h: Int): Placement {
        require((w - p.w) % 2 == 0 && (h - p.h) % 2 == 0) { "${p.name} cannot be centred on $w x $h" }
        return Placement(p, (w - p.w) / 2, (h - p.h) / 2, central = true)
    }

    /** Scenario I: the five objectives are kept clear; round them lie shell holes, wire, hedges, cover obstacles, wall fragments, a low rise (3") and a rock shelf (6"). */
    val noMansLand = MapLayout(
        "no-mans-land", "No Man's Land (legacy)", W, H,
        recentred(listOf(
            P(TerrainPieces.hill(9, 9, 3, "Low rise"), 4, 15),
            P(TerrainPieces.mesa(6, 4, 6, "Rock shelf"), 5, 2),
            P(TerrainPieces.craterField(7, 5), 15, 1),
            P(TerrainPieces.wireField(8, 2), 4, 26),
            P(TerrainPieces.barrels(), 8, 12),
            P(TerrainPieces.crates(2), 18, 13),
            P(TerrainPieces.rocks(), 17, 22),
            P(TerrainPieces.debris(), 4, 31),
            P(TerrainPieces.sandbagsV(4), 16, 29),
            P(TerrainPieces.ledgeWallV(5), 16, 13),
            P(TerrainPieces.wreck(), 9, 29),
            P(TerrainPieces.brokenWallV(4), 18, 6),
            P(TerrainPieces.pillar(), 12, 34),
            P(TerrainPieces.fenceV(6), 14, 31),
            P(TerrainPieces.rocks(), 19, 10),
            P(TerrainPieces.barricadeV(3), 19, 28),
        )),
        "map.shell_craters_wire_cover_and", levels = listOf(3, 6),
        scene = "map.the_churned_strip_between_two",
        logic = "map.the_five_objectives_sit_on",
        madeFor = setOf("I"),
        // SCENARIOS-5, Rulebook p.79: the Midpoint (the cell just past the centre of the even 36" table) and four markers 6" from a zone and 6" from the
        // top or bottom edge; the second pair stands 1" further in, where the re-centred pieces leave its 3" x 3" clear
        objectives = listOf(Pos(18, 18), Pos(12, 6), Pos(24, 7), Pos(11, 28), Pos(23, 29)),
    )

    /** Scenario IX: four trench sections of 8" (each side can raid the two that lie within 8" of the enemy's zone), a 12" ruined tower with a spiral stair, a ruined building with a 3" floor, wire, obstacles. */
    val trenchLine = MapLayout(
        "trench-line", "Trench Line", W, H,
        recentred(listOf(
            P(TerrainPieces.trenchSection(8), 3, 4),
            P(TerrainPieces.trenchSection(8), 3, 31),
            P(TerrainPieces.tower(7, 12), 14, 12),
            P(TerrainPieces.ruinedBuilding(), 4, 12),
            P(TerrainPieces.wireField(10, 3), 8, 22),
            P(TerrainPieces.craterField(6, 4), 18, 3),
            P(TerrainPieces.barrels(), 17, 9),
            P(TerrainPieces.rocks(), 9, 27),
            P(TerrainPieces.debris(), 4, 27),
            P(TerrainPieces.brokenWallV(6), 6, 20),
            P(TerrainPieces.wreck(), 15, 31),
            P(TerrainPieces.wallL(3, 2), 12, 34),
            P(TerrainPieces.pillar(), 4, 25),
            P(TerrainPieces.sandbagsV(6), 19, 24),
            P(TerrainPieces.fenceV(4), 12, 29),
            P(TerrainPieces.barricadeV(3), 13, 8),
        )),
        "map.four_trench_sections_a_ruined", levels = listOf(3, 12),
        scene = "map.a_shattered_front_line_two",
        logic = "map.the_trench_sections_lie_wholly",
        madeFor = setOf("IX"),
    )

    /** Scenario XII: a three-tier temple platform (3", 6", 9") in the middle, ruins, lava, a rise and obstacles either side. */
    val highlands = MapLayout(
        "highlands", "Ziggurat Highlands", W, H,
        recentred(listOf(
            central(TerrainPieces.ziggurat12x10(), W, H),
            P(TerrainPieces.hill(9, 9, 3, "Low rise"), 4, 3),
            P(TerrainPieces.lavaPool(6, 4), 5, 15),
            P(TerrainPieces.ruinedBuilding(), 4, 22),
            P(TerrainPieces.cornerRuin(), 3, 31),
            P(TerrainPieces.pillar(), 12, 13),
            P(TerrainPieces.barrels(), 12, 19),
            P(TerrainPieces.wreck(), 10, 34),
            P(TerrainPieces.craterField(8, 6), 14, 1),
            P(TerrainPieces.ledgeWallV(5), 17, 8),
            P(TerrainPieces.wireField(6, 2), 14, 26),
            P(TerrainPieces.landmark(1, "Wayside shrine"), 14, 30),
            P(TerrainPieces.rocks(), 16, 34),
            P(TerrainPieces.barricadeV(2), 3, 13),
            P(TerrainPieces.sandbagsV(4), 3, 17),
        )),
        "map.a_ziggurat_with_ruins_lava", levels = listOf(3, 6, 9),
        scene = "map.a_ruined_temple_platform_raised",
        logic = "map.with_no_objectives_and_no",
        madeFor = setOf("XII"),
    )

    /** A ruined village for skirmishes: ruined buildings, corner ruins, hedges, a stream with a bridge and a ford, obstacles. */
    val village = MapLayout(
        "village", "Ruined Village", W, H,
        recentred(listOf(
            P(TerrainPieces.ruinedBuilding(), 4, 3),
            P(TerrainPieces.ruinedBuilding(), 14, 10),
            P(TerrainPieces.cornerRuin(), 4, 14),
            P(TerrainPieces.mesa(6, 4, 6, "Rock shelf"), 12, 22),
            P(TerrainPieces.lowWallV(4), 4, 21),
            P(TerrainPieces.barrels(), 14, 3),
            P(TerrainPieces.barricadeV(3), 17, 4),
            P(TerrainPieces.rocks(), 18, 18),
            P(TerrainPieces.brokenWallV(5), 13, 32),
            P(TerrainPieces.crateStack(), 13, 20),
            P(TerrainPieces.wreck(), 9, 33),
            P(TerrainPieces.stream(14, 3, 9), 10, 15),
            P(TerrainPieces.columnRowV(2), 8, 10),
            P(TerrainPieces.sandbagsV(4), 8, 19),
            P(TerrainPieces.fenceV(4), 5, 33),
            P(TerrainPieces.craterField(6, 4), 3, 26),
        )),
        "map.ruined_buildings_with_floors_a", levels = listOf(3, 6),
        scene = "map.a_shelled_village_roofless_houses",
        logic = "map.buildings_stand_a_long_dash",
        madeFor = setOf("skirmish"),
    )

    /** Marshland: a river through the middle (Dangerous, with a bridge and a ford), swamps, a 4\" ridge and a 3\" knoll. */
    val marsh = MapLayout(
        "marsh", "Black Marsh", W, H,
        recentred(listOf(
            central(TerrainPieces.stream(H, 8, 26, river = true, width = 2), W, H),
            P(TerrainPieces.swamp(9, 7), 4, 3),
            P(TerrainPieces.swamp(11, 8), 4, 26),
            P(TerrainPieces.ridge(11), 5, 14),
            P(TerrainPieces.hill(7, 7, 3, "Knoll"), 13, 5),
            P(TerrainPieces.craterField(5, 4), 15, 30),
            P(TerrainPieces.barrels(), 16, 16),
            P(TerrainPieces.barricadeV(2), 3, 20),
            P(TerrainPieces.rocks(), 9, 20),
            P(TerrainPieces.ledgeWallV(4), 13, 17),
            P(TerrainPieces.wreck(), 16, 22),
            P(TerrainPieces.debris(), 15, 34),
            P(TerrainPieces.pillar(), 9, 12),
            P(TerrainPieces.sandbagsV(4), 24, 8),
        )),
        "map.a_river_with_a_bridge", levels = listOf(3, 4),
        scene = "map.marshland_cut_by_a_slow",
        logic = "map.the_river_splits_the_table",
        madeFor = setOf("skirmish"),
    )


    // ------------------------------------------------------------------ more tables for Scenario I (Claim No Man's Land): the five objectives stay on clear flat ground

    /** Scenario I: a pulled-back gun line. */
    val artilleryPark = MapLayout(
        "artillery-park", "Artillery Park", W, H,
        recentred(listOf(
            P(TerrainPieces.mesa(6, 4, 6, "Gun platform"), 5, 12),
            P(TerrainPieces.hill(9, 9, 3, "Spoil heap"), 4, 27),
            P(TerrainPieces.gunPit(), 11, 3),
            P(TerrainPieces.gunPit(), 13, 30),
            P(TerrainPieces.wireField(6, 2), 5, 5),
            P(TerrainPieces.barrels(), 9, 8),
            P(TerrainPieces.wreck("Limber"), 17, 12),
            P(TerrainPieces.craterField(5, 4), 15, 14),
            P(TerrainPieces.crateStack("Ammunition dump"), 18, 21),
            P(TerrainPieces.sandbagsV(4), 18, 24),
            P(TerrainPieces.barricadeV(3), 8, 23),
            P(TerrainPieces.rocks(), 3, 22),
            P(TerrainPieces.debris(), 4, 2),
            P(TerrainPieces.brokenWallV(5), 18, 32),
        )),
        "map.gun_pits_limbers_and_an", levels = listOf(3, 6),
        scene = "map.an_abandoned_artillery_park_behind",
        logic = "map.each_quarter_objective_has_a",
        madeFor = setOf("I"),
    )

    /** Scenario I: a hamlet at a crossroads. */
    val chapelCrossroads = MapLayout(
        "chapel-crossroads", "Chapel Crossroads", W, H,
        recentred(listOf(
            P(TerrainPieces.ruinedBuilding("Chapel"), 9, 17),
            P(TerrainPieces.mesa(6, 4, 6, "Graveyard terrace"), 4, 26),
            P(TerrainPieces.hill(9, 9, 3, "Orchard knoll"), 4, 3),
            P(TerrainPieces.cornerRuin("Farmhouse corner"), 16, 3),
            P(TerrainPieces.fenceV(7, "Lane fence"), 7, 12),
            P(TerrainPieces.lowWallV(8, "Lane hedge"), 19, 24),
            P(TerrainPieces.brokenWallV(5, "Churchyard wall"), 16, 11),
            P(TerrainPieces.pillar("Grave cross"), 10, 25),
            P(TerrainPieces.pillar("Grave cross"), 10, 27),
            P(TerrainPieces.pillar("Grave cross"), 11, 29),
            P(TerrainPieces.landmark(1, "Wayside shrine"), 15, 30),
            P(TerrainPieces.barrels(), 19, 14),
            P(TerrainPieces.debris(), 5, 21),
            P(TerrainPieces.barricadeV(2), 16, 33),
            P(TerrainPieces.rocks(), 14, 35),
        )),
        "map.a_ruined_chapel_with_a", levels = listOf(3, 6),
        scene = "map.a_hamlet_at_a_crossroads",
        logic = "map.the_chapel_stands_one_lane",
        madeFor = setOf("I"),
        // SCENARIOS-5: the re-centred pieces cover the No Man's Land spots, so this table carries its own, point-symmetric and nearest the book's (p.79)
        objectives = listOf(Pos(18, 18), Pos(11, 6), Pos(25, 6), Pos(10, 29), Pos(24, 29)),
    )

    /** Scenario I: flooded fields with dry causeways. */
    val drownedMeadows = MapLayout(
        "drowned-meadows", "Drowned Meadows", W, H,
        recentred(listOf(
            P(TerrainPieces.swamp(9, 6), 4, 4),
            P(TerrainPieces.swamp(8, 6), 4, 28),
            P(TerrainPieces.swamp(5, 7), 16, 2),
            P(TerrainPieces.swamp(5, 6), 17, 29),
            P(TerrainPieces.hill(9, 9, 3, "Dry knoll"), 4, 14),
            P(TerrainPieces.ridge(9, "Dyke"), 3, 24),
            P(TerrainPieces.lowWallV(8, "Field hedge"), 19, 10),
            P(TerrainPieces.fenceV(6, "Field fence"), 17, 16),
            P(TerrainPieces.debris(), 9, 11),
            P(TerrainPieces.barricadeV(2), 12, 23),
            P(TerrainPieces.barrels(), 18, 24),
            P(TerrainPieces.pillar("Gatepost"), 19, 22),
            P(TerrainPieces.brokenWallV(4), 21, 24),
            P(TerrainPieces.rocks(), 14, 32),
            P(TerrainPieces.wreck("Sunken barge"), 9, 35),
        )),
        "map.flooded_meadows_with_dry_causeways", levels = listOf(3, 4),
        scene = "map.flooded_water_meadows_after_the",
        logic = "map.the_swamps_dangerous_in_the",
        madeFor = setOf("I"),
        // SCENARIOS-5: the re-centred pieces cover the No Man's Land spots, so this table carries its own, point-symmetric and nearest the book's (p.79)
        objectives = listOf(Pos(17, 19), Pos(11, 6), Pos(24, 6), Pos(11, 29), Pos(24, 29)),
    )

    // ------------------------------------------------------------------ more tables for Scenario IX (Fields of Glory): raidable trenches, ground to dive from, ground worth a risk

    /** Scenario IX: a fortified strongpoint with a communication trench. */
    val redoubt = MapLayout(
        "redoubt", "The Redoubt", W, H,
        recentred(listOf(
            P(TerrainPieces.trenchSection(8), 3, 4),
            P(TerrainPieces.trenchSection(8), 3, 31),
            P(TerrainPieces.trenchBend(7, 5, "Communication trench"), 13, 11),
            P(TerrainPieces.ruinedBuilding("Command post"), 3, 14),
            P(TerrainPieces.tower(7, 12, "Observation tower"), 14, 22),
            P(TerrainPieces.wireField(2, 8), 11, 3),
            P(TerrainPieces.wireField(2, 8), 11, 26),
            P(TerrainPieces.craterField(6, 4), 14, 2),
            P(TerrainPieces.crateStack("Ammunition dump"), 17, 8),
            P(TerrainPieces.ledgeWallV(5), 6, 22),
            P(TerrainPieces.sandbagsV(6), 6, 7),
            P(TerrainPieces.barrels(), 8, 11),
            P(TerrainPieces.columnRowV(2), 9, 28),
            P(TerrainPieces.barricadeV(3), 16, 31),
            P(TerrainPieces.wreck(), 9, 35),
        )),
        "map.two_raidable_trench_sections_at", levels = listOf(3, 12),
        scene = "map.a_fortified_strongpoint_front_trenches",
        logic = "map.each_deployment_edge_has_two",
        madeFor = setOf("IX"),
    )

    /** Scenario IX: wire belts in front of the trenches. */
    val wireGardens = MapLayout(
        "wire-gardens", "Wire Gardens", W, H,
        recentred(listOf(
            P(TerrainPieces.trenchSection(8), 3, 6),
            P(TerrainPieces.trenchSection(8), 3, 29),
            P(TerrainPieces.wireField(3, 12), 11, 2),
            P(TerrainPieces.wireField(3, 12), 11, 23),
            P(TerrainPieces.hill(7, 7, 3, "Spoil bank"), 13, 15),
            P(TerrainPieces.cornerRuin(), 5, 12),
            P(TerrainPieces.cornerRuin(), 5, 21),
            P(TerrainPieces.mesa(6, 4, 6, "Observation post"), 16, 3),
            P(TerrainPieces.wallL(3, 2), 14, 12),
            P(TerrainPieces.sandbagsV(5), 20, 13),
            P(TerrainPieces.barrels(), 9, 9),
            P(TerrainPieces.rocks(), 15, 28),
            P(TerrainPieces.wreck(), 16, 24),
            P(TerrainPieces.craterField(6, 4), 15, 32),
        )),
        "map.wire_belts_guard_four_raidable", levels = listOf(3, 6),
        scene = "map.trenches_sunk_behind_thick_belts",
        logic = "map.a_wire_belt_dangerous_ground",
        madeFor = setOf("IX"),
    )

    // ------------------------------------------------------------------ more tables for Scenario XII (Great War): no Morale, points for kills, so tables that bring the two sides into the fight

    /** Scenario XII: a ruined cathedral. */
    val cathedral = MapLayout(
        "cathedral", "Cathedral Ruins", W, H,
        recentred(listOf(
            central(TerrainPieces.colonnade(12, "Nave colonnade", depth = 6), W, H),
            P(TerrainPieces.ruinedBuilding("Chapter house"), 4, 3),
            P(TerrainPieces.ruinedBuilding("Cloister"), 5, 28),
            P(TerrainPieces.cornerRuin("Transept"), 14, 8),
            P(TerrainPieces.mesa(6, 4, 6, "Choir loft"), 4, 14),
            P(TerrainPieces.brokenWallV(6, "Aisle wall"), 15, 22),
            P(TerrainPieces.columnRowV(2), 13, 15),
            P(TerrainPieces.debris(), 10, 12),
            P(TerrainPieces.rocks(), 10, 17),
            P(TerrainPieces.landmark(1, "Altar"), 11, 19),
            P(TerrainPieces.barrels(), 3, 24),
            P(TerrainPieces.barricadeV(2), 16, 2),
            P(TerrainPieces.sandbagsV(4), 19, 3),
            P(TerrainPieces.wreck("Fallen bell"), 17, 27),
            P(TerrainPieces.craterField(5, 4), 16, 30),
        )),
        "map.a_pillared_nave_across_the", levels = listOf(3, 6),
        scene = "map.a_cathedral_flattened_by_the",
        logic = "map.the_colonnade_fills_the_centre",
        madeFor = setOf("XII"),
    )

    /** Scenario XII: a rim of ridges round a chasm of hellfire. */
    val hellmouth = MapLayout(
        "hellmouth", "Hellmouth Rim", W, H,
        recentred(listOf(
            central(TerrainPieces.lavaPool(10, 8), W, H),
            P(TerrainPieces.ridge(11, "Brimstone rim"), 5, 10),
            P(TerrainPieces.ridge(9, "Brimstone rim"), 6, 25),
            P(TerrainPieces.hill(9, 9, 3, "Slag heap"), 4, 15),
            P(TerrainPieces.mesa(5, 3, 5, "Sulphur shelf"), 16, 2),
            P(TerrainPieces.lavaPool(6, 4), 5, 31),
            P(TerrainPieces.craterField(7, 5), 13, 30),
            P(TerrainPieces.brokenWallV(5), 14, 4),
            P(TerrainPieces.sandbagsV(4), 16, 22),
            P(TerrainPieces.wireField(5, 3), 3, 4),
            P(TerrainPieces.wreck(), 12, 35),
            P(TerrainPieces.wallL(3, 2), 11, 6),
            P(TerrainPieces.barrels(), 3, 26),
            P(TerrainPieces.rocks(), 13, 18),
            P(TerrainPieces.debris(), 18, 9),
        )),
        "map.a_lava_chasm_in_the", levels = listOf(3, 4, 5),
        scene = "map.a_chasm_of_hellfire_opened",
        logic = "map.the_impassable_chasm_in_the",
        madeFor = setOf("XII"),
    )

    // ------------------------------------------------------------------ more tables for plain skirmishes: balanced, with cover at every range

    /** Skirmish: an abandoned quarry. */
    val quarry = MapLayout(
        "quarry", "Quarry Works", W, H,
        recentred(listOf(
            P(TerrainPieces.mesa(6, 4, 6, "Quarry shelf"), 4, 3),
            P(TerrainPieces.mesa(7, 5, 3, "Spoil terrace"), 12, 2),
            P(TerrainPieces.hill(9, 9, 3, "Slag mound"), 10, 14),
            P(TerrainPieces.ruinedBuilding("Weigh house"), 4, 29),
            P(TerrainPieces.wreck("Mine cart"), 4, 23),
            P(TerrainPieces.wreck("Mine cart"), 8, 23),
            P(TerrainPieces.rocks("Boulders"), 3, 12),
            P(TerrainPieces.ledgeWallV(4), 15, 10),
            P(TerrainPieces.sandbagsV(5), 16, 23),
            P(TerrainPieces.barrels(), 15, 29),
            P(TerrainPieces.barricadeV(2), 17, 31),
            P(TerrainPieces.wallL(3, 2), 14, 33),
            P(TerrainPieces.pillar(), 19, 25),
            P(TerrainPieces.craterField(5, 4), 5, 18),
        )),
        "map.two_shelves_and_a_slag", levels = listOf(3, 6),
        scene = "map.an_abandoned_quarry_works_cut",
        logic = "map.short_fights_on_the_rock",
        madeFor = setOf("skirmish"),
    )

    /** Skirmish: a farmstead. */
    val farmstead = MapLayout(
        "farmstead", "Farmstead", W, H,
        recentred(listOf(
            P(TerrainPieces.ruinedBuilding("Barn"), 5, 4),
            P(TerrainPieces.cornerRuin("Farmhouse"), 5, 20),
            P(TerrainPieces.hill(9, 9, 3, "Hay field rise"), 11, 14),
            P(TerrainPieces.mesa(6, 4, 6, "Silo base"), 4, 28),
            P(TerrainPieces.lowWall(8, "Field boundary"), 14, 4),
            P(TerrainPieces.lowWallV(8, "Field boundary"), 14, 5),
            P(TerrainPieces.lowWall(6, "Garden hedge"), 11, 26),
            P(TerrainPieces.lowWallV(6, "Garden hedge"), 17, 24),
            P(TerrainPieces.stream(8, 2, 5), 13, 28),
            P(TerrainPieces.barrels(), 3, 16),
            P(TerrainPieces.barricadeV(2), 8, 12),
            P(TerrainPieces.rocks(), 19, 5),
            P(TerrainPieces.wreck("Hay cart"), 8, 15),
            P(TerrainPieces.crateStack("Feed sacks"), 11, 24),
            P(TerrainPieces.pillar("Gatepost"), 19, 12),
            P(TerrainPieces.debris(), 4, 12),
        )),
        "map.a_barn_and_a_farmhouse", levels = listOf(3, 6),
        scene = "map.a_farmstead_at_the_edge",
        logic = "map.the_buildings_sit_at_the",
        madeFor = setOf("skirmish"),
    )

    // ---- SCENARIOS-7: the six new tables (Christian approved the designs, 2026-12-21): two per archetype (Rulebook p.32), real platforms to fight on
    // (p.29, Two (or More) Levels) and every objective protected, at least two kinds on each table. Pieces only in the 24" strip, so the zones stay
    // trench corridors (SCENARIOS-5, SCENARIOS-12).

    private val TP = TerrainPieces
    private fun S(p: Piece, x: Int, y: Int, id: String? = null) = Placement(p, x, y, id = id)
    private fun O(p: Piece, x: Int, y: Int, mx: Int, my: Int, id: String) = Placement(p, x, y, id = id, objective = Pos(x + mx, y + my))
    private fun C(p: Piece, id: String, marker: Pos) = Placement(p, (W - p.w) / 2, (H - p.h) / 2, central = true, id = id, objective = marker)

    /** No Man's Land: a redoubt in the middle, bastions, scaffold towers and gun decks facing it; a sandbag ring and a ruined chapel at the quarters. */
    val gallowsRedoubt = MapLayout(
        "gallows-redoubt", "Gallows Redoubt", W, H, listOf(
            C(TP.redoubt(6), "obj-mid", Pos(18, 18)),
            O(TP.sandbagRing(7), 9, 3, 3, 3, "obj-q1"),
            O(TP.objectiveRuin(8, 6, 0, "Ruined chapel"), 8, 26, 4, 3, "obj-q2"),
            S(TP.bastion(7, 7), 6, 16, "bastion"),
            S(TP.gunDeck(6, 4), 7, 10, "deck"),
            S(TP.scaffoldTower(4, 5), 16, 9, "tower"),
            S(TP.wireField(7, 2), 8, 33),
            S(TP.craterField(4, 5), 16, 3),
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 6, 1),
            S(TP.smokeCloud(4, 3), 9, 23),
            S(TP.wreckedTank(), 13, 0),
            S(TP.supplyDump(), 13, 22),
        ),
        "map.gallows_redoubt_blurb", levels = listOf(3, 5, 6),
        scene = "map.gallows_redoubt_scene", logic = "map.gallows_redoubt_logic", madeFor = setOf("I", "skirmish"),
    )

    /** No Man's Land: 6" cinder shelves and 5" rock stacks (climbed only) round a burnt hall; a redoubt and a sandbag ring at the quarters. */
    val cinderShelf = MapLayout(
        "cinder-shelf", "Cinder Shelf", W, H, listOf(
            C(TP.objectiveRuin(8, 6, 2, "Ruined hall"), "obj-mid", Pos(18, 18)),
            O(TP.redoubt(7), 9, 3, 3, 3, "obj-q1"),
            O(TP.sandbagRing(5), 10, 27, 2, 2, "obj-q2"),
            S(TP.mesa(6, 4, 6, "Cinder shelf"), 6, 11, "shelf"),
            S(TP.scaffoldTower(4, 5, ladders = false), 17, 10, "stack"),     // 1" clear of the redoubt's parapet, so it is only climbed
            S(TP.gunDeck(6, 4), 16, 0, "deck"),
            S(TP.cornerRuin("Corner ruin", 0), 7, 21),
            S(TP.swamp(6, 4), 6, 32),
            S(TP.rubbleHeap(2, "Rubble corner"), 12, 10),
            S(TP.statue(TerrainPieces.StatueFigure.HORSEMAN, 2, 3), 6, 0),
            S(TP.smokeCloud(4, 3), 17, 5),
        ),
        "map.cinder_shelf_blurb", levels = listOf(3, 5, 6),
        scene = "map.cinder_shelf_scene", logic = "map.cinder_shelf_logic", madeFor = setOf("I", "XII"),
    )

    /** Decimated Ruins: a street of ruined barracks round a guildhall; scaffold towers and gun decks look down it. */
    val barracksRow = MapLayout(
        "barracks-row", "Barracks Row", W, H, listOf(
            C(TP.objectiveRuin(10, 8, 2, "Guildhall"), "obj-mid", Pos(18, 18)),
            O(TP.barracks(), 10, 4, 2, 2, "obj-q1"),
            O(TP.sandbagRing(7, gaps = 3), 9, 26, 3, 3, "obj-q2"),     // its east gap faces the barracks' wall, so a third gap opens to the north
            S(TP.cornerRuin("Corner ruin", 1), 6, 14),
            S(TP.scaffoldTower(4, 5), 16, 10, "tower"),
            S(TP.gunDeck(6, 4), 6, 10, "deck"),
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL, 2, 2, rubble = true), 12, 22),
            S(TP.rubbleHeap(1, "Rubble spill"), 8, 33),
            S(TP.fallenBeams(), 6, 22),
            S(TP.smokeCloud(4, 3), 13, 10),
            S(TP.wireField(4, 2), 14, 0),
        ),
        "map.barracks_row_blurb", levels = listOf(3, 5),
        scene = "map.barracks_row_scene", logic = "map.barracks_row_logic", madeFor = setOf("XII", "skirmish"),
    )

    /** Decimated Ruins: an abbey broken by shellfire: the altar dais in the middle, a chapter house and a refectory, bell-tower bases and fallen spires. */
    val shatteredAbbey = MapLayout(
        "shattered-abbey", "Shattered Abbey", W, H, listOf(
            C(TP.redoubt(6, "Altar dais"), "obj-mid", Pos(18, 18)),
            O(TP.objectiveRuin(8, 6, 1, "Chapter house"), 8, 3, 4, 3, "obj-q1"),
            O(TP.ruinedBuilding("Refectory"), 9, 25, 3, 4, "obj-q2"),
            S(TP.bastion(7, 7, 6, "Bell-tower base"), 6, 13, "bastion"),
            S(TP.gunDeck(6, 4), 6, 20, "deck"),
            S(TP.scaffoldTower(4, 5, ladders = false, name = "Fallen spire"), 11, 9, "tower"),
            S(TP.statue(TerrainPieces.StatueFigure.ANGEL), 13, 21),
            S(TP.rubbleHeap(1, "Rubble spill"), 6, 32),
            S(TP.smokeCloud(4, 3), 15, 11),
            S(TP.craterField(3, 4), 6, 27),
        ),
        "map.shattered_abbey_blurb", levels = listOf(3, 5, 6),
        scene = "map.shattered_abbey_scene", logic = "map.shattered_abbey_logic", madeFor = setOf("skirmish", "XII"),
    )

    /** Trench Lines: a trench dug 3" deep runs edge to edge in front of each zone; bastions and towers over a dugout ruin between them. */
    val forwardSaps = MapLayout(
        "forward-saps", "Forward Saps", W, H, listOf(
            C(TP.objectiveRuin(8, 6, 0, "Dugout ruin"), "obj-mid", Pos(18, 18)),
            O(TP.sandbagRing(5), 12, 4, 2, 2, "obj-q1"),
            O(TP.redoubt(6), 12, 26, 3, 3, "obj-q2"),
            S(TP.dugTrenchV(12, stepSouth = false), 8, 0, "trench-n"),
            S(TP.dugTrenchV(12, stepNorth = false, stepSouth = false), 8, 12, "trench-m"),
            S(TP.dugTrenchV(12, stepNorth = false), 8, 24, "trench-s"),
            S(TP.bastion(6, 5), 12, 10, "bastion"),
            S(TP.scaffoldTower(4, 5), 19, 10, "tower"),
            S(TP.wireField(2, 5), 12, 15),
            S(TP.statue(TerrainPieces.StatueFigure.SAINT), 12, 32),
            S(TP.smokeCloud(4, 3), 15, 22),
        ),
        "map.forward_saps_blurb", levels = listOf(3, 5, 6),
        scene = "map.forward_saps_scene", logic = "map.forward_saps_logic", madeFor = setOf("IX", "XII"),
    )

    /** Trench Lines: one trench line dug 3" deep crosses the table through a junction round a command post; bastions on the flanks. */
    val crossingSaps = MapLayout(
        "crossing-saps", "Crossing Saps", W, H, listOf(
            C(TP.junction(), "obj-mid", Pos(18, 18)),
            O(TP.sandbagRing(5), 8, 4, 2, 2, "obj-q1"),
            O(TP.objectiveRuin(8, 6, 1, "Ruined pumphouse"), 8, 26, 4, 3, "obj-q2"),
            S(TP.dugTrenchV(12, stepSouth = false), 15, 0, "trench-n"),
            S(TP.bastion(7, 7), 6, 12, "bastion"),
            S(TP.scaffoldTower(4, 5), 8, 19, "tower"),
            S(TP.gunDeck(6, 4), 6, 0, "deck"),
            S(TP.wireField(7, 2), 9, 33),
            S(TP.statue(TerrainPieces.StatueFigure.HORSEMAN, 2, 2), 10, 9),
            S(TP.craterField(4, 2), 12, 24),
            S(TP.smokeCloud(4, 3), 9, 23),
        ),
        "map.crossing_saps_blurb", levels = listOf(3, 5, 6),
        scene = "map.crossing_saps_scene", logic = "map.crossing_saps_logic", madeFor = setOf("IX", "skirmish"),
    )

    /** SCENARIOS-7: the new tables, in the order of its plan. */
    val newTables = listOf(gallowsRedoubt, cinderShelf, barracksRow, shatteredAbbey, forwardSaps, crossingSaps)

    /** The hand-built tables, kept as they were. */
    val handBuilt = listOf(
        noMansLand, artilleryPark, chapelCrossroads, drownedMeadows,
        trenchLine, redoubt, wireGardens,
        highlands, cathedral, hellmouth,
        village, marsh, quarry, farmstead,
    )

    /** The generated Claim No Man's Land tables: profile, seed and name. Each is rebuilt from its seed, so the quality report is the same every time. */
    class Preset(val id: String, val name: String, val profile: MapProfile, val seed: Long)
    /**
     * SCENARIOS-5: none for now. The five presets (Broken Halls, Cinder Rise, Wire and Rubble, Sunken Lane, Smokescreen; profile 43" x 37", seeds 1-5)
     * cannot be generated on the book's 36" table (see [MapProfile.SQUARE_36]), so they are out of the picker until SCENARIOS-7 replaces them.
     */
    val generatedPresets: List<Preset> = emptyList()

    private val generatedCache = concurrentMap<String, MapGenSuccess>()

    /** The accepted result for a preset (generated on first use, then kept). */
    fun generate(pr: Preset): MapGenSuccess = generatedCache.getOrPut(pr.id) {
        when (val r = MapGenerator.generate(pr.profile, pr.seed)) {
            is MapGenSuccess -> MapGenSuccess(r.profile, r.seed, r.attempts, relabel(r.layout, pr), r.report)
            is MapGenFailure -> error("preset ${pr.id} could not be generated: $r")
        }
    }
    private fun relabel(l: MapLayout, pr: Preset) = MapLayout(pr.id, pr.name, l.w, l.h, l.placements, l.blurbRaw, l.levels, l.sceneRaw, l.logicRaw, l.madeFor, l.fixedTournamentLayout, l.profileId, l.seed, l.objectives, l.zone)

    /** The table Claim No Man's Land is played on unless another is picked: the first preset, or (SCENARIOS-5, none for now) the hand-built No Man's Land. */
    val defaultNoMansLand: MapLayout by lazy { generatedPresets.firstOrNull()?.let { generate(it).layout } ?: noMansLand }

    val generated: List<MapLayout> by lazy { generatedPresets.map { generate(it).layout } }

    val all: List<MapLayout> by lazy { generated + handBuilt + newTables }
    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The objective markers of a table: those of its objective pieces, else the plain points the layout lists (empty when it has none). */
    fun objectivesOf(l: MapLayout): List<Pos> = board(l).objectiveFeatures.sortedBy { it.id }.map { it.objectiveMarker!! }.ifEmpty { l.objectives.map { toBoard(l, it) } }

    /** The tables built for a scenario (game mode), best known first. */
    fun madeFor(scenarioId: String): List<MapLayout> = all.filter { scenarioId in it.madeFor }

    /** The objectives of Scenario I: the middle of the table and one in each quarter. Point-symmetric. */
    val noMansLandObjectives get() = noMansLand.objectives.map { toBoard(noMansLand, it) }

    fun board(l: MapLayout): Board {
        val n = l.w * l.h
        val t = Array(n) { Terrain.OPEN }; val ht = IntArray(n); val ob = IntArray(n); val lk = Array(n) { Look.NONE }
        val owner = IntArray(n) { -1 }
        val smoke = HashSet<Pos>()
        val ladders = HashSet<Pos>()   // MOVE-5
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
        for ((k, pl) in l.placements.withIndex()) {
            val base = pl.id ?: "f${k + 1}"
            if (pl.central || pl.single) {
                if (pl.central) require(pl.piece.isPointSymmetric) { "${l.id}: ${pl.piece.name} is not symmetric" }
                paint(pl.piece, pl.x, pl.y, base, null, pl.objective, pl.onTopOf)
            } else {
                paint(pl.piece, pl.x, pl.y, "$base-a", base, pl.objective, pl.onTopOf?.let { "$it-a".takeIf { _ -> l.placements.any { q -> q.id == it && !q.central && !q.single } } ?: it })
                val twinMarker = pl.objective?.let { Pos(l.w - 1 - it.x, l.h - 1 - it.y) }
                paint(pl.piece.rotated180(), l.w - pl.piece.w - pl.x, l.h - pl.piece.h - pl.y, "$base-b", base, twinMarker, pl.onTopOf?.let { "$it-b".takeIf { _ -> l.placements.any { q -> q.id == it && !q.central && !q.single } } ?: it })
            }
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
            val maxH = d.cells.maxOfOrNull { c -> ht[c.y * l.w + c.x] + ob[c.y * l.w + c.x] } ?: 0
            TerrainFeature(d.id, d.piece.featureKind, d.piece.name, d.cells, d.marker, d.fixed || d.marker != null, d.onTopOf, d.pairId, rank[i], (rank[i] - 1) % 2, maxH)
        }
        val rim = rimOf(l)
        if (rim == 0) return Board(l.w, l.h, t.toList(), ht.toList(), sections, ob.toList(), lk.toList(), features, smoke, ladders = ladders, zoneDepth = l.zone)
        // SCENARIOS-11: the battlefield is painted [rim] columns in from each side edge; the rim beyond it is the zone trench's outer bank, a 3" bank no
        // model enters (Terrain.WALL) and no part of the battlefield. SCENARIOS-12: a [PARAPET] column goes in past each zone, before No Man's Land: the zone
        // trench's inner bank on its rows ([TerrainPieces.zoneParapet]); on the other rows level ground, or the piece that stands across the zone's front
        val par = parapetOf(l)
        val bw = l.w + 2 * rim + 2 * par
        // the layout column of each board column; -1 the rim, -2 the left parapet, -3 the right one
        val src = IntArray(bw) { -1 }
        run { var bx = rim; for (x in 0 until l.w) { if (x == l.zone || x == l.w - l.zone) repeat(par) { src[bx++] = if (x == l.zone) -2 else -3 }; src[bx++] = x } }
        val toBoard = IntArray(l.w); for (bx in 0 until bw) if (src[bx] >= 0) toBoard[src[bx]] = bx
        fun sh(p: Pos) = Pos(toBoard[p.x], p.y)
        val wt = ArrayList<Terrain>(bw * l.h); val wh = ArrayList<Int>(bw * l.h); val wo = ArrayList<Int>(bw * l.h); val wl = ArrayList<Look>(bw * l.h)
        val bank = HashMap<Pos, Int>()          // parapet cells on the trench rows, by board cell: their height
        val parapets = ArrayList<TerrainFeature>()
        for ((k, run) in trenchRuns.withIndex()) {
            val p = TerrainPieces.zoneParapet(run.last - run.first + 1)
            val id = "$ZONE_PARAPET_ID${k + 1}"
            val left = (0 until bw).filter { src[it] == -2 }; val right = (0 until bw).filter { src[it] == -3 }
            val ca = left.flatMap { x -> run.map { y -> Pos(x, y).also { c -> bank[c] = p.cells.getValue(Pos(0, y - run.first)).h } } }.toSet()
            val cb = right.flatMap { x -> run.map { y -> Pos(x, l.h - 1 - y).also { c -> bank[c] = p.cells.getValue(Pos(0, y - run.first)).h } } }.toSet()
            parapets += TerrainFeature("$id-a", FeatureKind.RAISED_GROUND, p.name, ca, null, true, null, id, drafts.size + 2 * k + 1, 0, PARAPET_HEIGHT)
            parapets += TerrainFeature("$id-b", FeatureKind.RAISED_GROUND, p.name, cb, null, true, null, id, drafts.size + 2 * k + 2, 1, PARAPET_HEIGHT)
        }
        val stretched = HashMap<Int, MutableSet<Pos>>()          // a piece standing across the zone's front takes the parapet cell between its halves
        for (y in 0 until l.h) for (bx in 0 until bw) {
            val x = src[bx]
            val c = Pos(bx, y)
            if (x >= 0) { val i = y * l.w + x; wt += t[i]; wh += ht[i]; wo += ob[i]; wl += lk[i]; continue }
            if (x == -1) { wt += Terrain.WALL; wh += RIM_HEIGHT; wo += 0; wl += Look.NONE; continue }
            bank[c]?.let { h -> wt += Terrain.OPEN; wh += h; wo += 0; wl += Look.NONE; continue }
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
        return Board(bw, l.h, wt, wh, sections.map { s -> s.map(::sh) }, wo, wl, wf, wsmoke, ladders = wladders, zoneDepth = l.zone, rim = rim, parapet = par)
    }

    /** SCENARIOS-11: the rim a table of book zones (6") gets beyond each side edge of its battlefield, 1"; a table saved with 3" zones has none. */
    const val RIM = 1
    /** How high the rim stands: the zone trench's outer bank, as high as its inner bank (3"). */
    const val RIM_HEIGHT = 3
    fun rimOf(l: MapLayout): Int = if (l.zone >= ZONE) RIM else 0
    /** SCENARIOS-12 (Christian, 2026-12-21): the parapet between each book zone and No Man's Land, 1" wide and [PARAPET_HEIGHT] high on the trench's rows. */
    const val PARAPET = 1
    const val PARAPET_HEIGHT = 3
    fun parapetOf(l: MapLayout): Int = if (l.zone >= ZONE) PARAPET else 0
    /** SCENARIOS-12: the board cell of a layout cell (the rim, and a parapet past each zone, added). */
    fun toBoard(l: MapLayout, p: Pos): Pos {
        val r = rimOf(l); val par = parapetOf(l)
        return Pos(p.x + r + (if (p.x >= l.zone) par else 0) + (if (p.x >= l.w - l.zone) par else 0), p.y)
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
