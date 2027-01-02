package tc.engine.sim

import kotlinx.serialization.Serializable

/**
 * What a terrain feature is, for gameplay (v1.1 terrain families). The kind says nothing about how it is drawn: colours, textures and props
 * belong to the app, and never change movement, cover or Line of Sight.
 */
enum class FeatureKind {
    RUINED_BUILDING, RUINED_CORNER, TOWER,
    /** v1.1's generalisation of the hill: any ground raised above its surroundings, with explicit slopes, steps and sheer sides. */
    RAISED_GROUND,
    /** A 2"-4" wide corridor between two pieces of raised ground (v1.1). Legacy sections made of bare TRENCH cells are also tagged so. */
    TRENCH_CORRIDOR,
    CRATER_FIELD, BARBED_WIRE, SWAMP, STREAM, LAVA, LANDMARK,
    /** Hedges, low walls and sandbags (linear terrain up to 2" high: Cover, no sight blocking). */
    LINEAR_COVER, COVER_CLUSTER,
    /** Wall fragments, pillars, wrecks, crate stacks up to 3" high: Cover and block sight. */
    SIGHT_BLOCKER,
    /** A Line-of-Sight overlay: blocks sight regardless of height, never affects movement and gives no Cover. */
    SMOKE,
    OTHER;

    /** True for the pieces a v1.1 setup counts as "major": they shape the routes of the table. */
    val major: Boolean get() = this in setOf(RUINED_BUILDING, RUINED_CORNER, TOWER, RAISED_GROUND, TRENCH_CORRIDOR, CRATER_FIELD, BARBED_WIRE, SWAMP, STREAM, LAVA, LANDMARK)
    val hazard: Boolean get() = this in setOf(CRATER_FIELD, BARBED_WIRE, SWAMP, STREAM, LAVA)

    companion object {
        /** Classifies a piece from what it is made of, with its name as the tie-breaker. */
        fun of(p: Piece): FeatureKind {
            p.kind?.let { return it }
            val cs = p.cells.values
            if (cs.isNotEmpty() && cs.all { it.smoke }) return SMOKE
            val n = p.name.lowercase()
            fun has(vararg k: String) = k.any { n.contains(it) }
            val walls = cs.count { it.t == Terrain.WALL }
            val raised = cs.count { it.h > 0 }
            val tall = cs.count { it.t == Terrain.BLOCKER }
            val low = cs.count { it.t == Terrain.COVER }
            val diff = cs.count { it.t == Terrain.DIFFICULT }
            val dang = cs.count { it.t == Terrain.DANGEROUS }
            val trench = cs.count { it.t == Terrain.TRENCH }
            return when {
                has("tower") -> TOWER
                has("corner") -> RUINED_CORNER
                has("building", "hall", "chapel", "barn", "farmhouse", "silo") -> RUINED_BUILDING
                trench > 0 || has("trench") -> TRENCH_CORRIDOR
                has("stream", "river") -> STREAM
                has("lava", "chasm") -> LAVA
                has("shrine", "statue", "landmark") -> LANDMARK
                has("wire") -> BARBED_WIRE
                has("swamp", "lake", "pond") -> SWAMP
                has("crater", "shell") -> CRATER_FIELD
                raised > 0 && raised * 2 >= cs.size -> RAISED_GROUND
                walls > 0 && walls * 2 >= cs.size && raised == 0 -> if (has("lava")) LAVA else LANDMARK
                tall > 0 && tall >= low -> SIGHT_BLOCKER
                low > 0 && (p.w == 1 || p.h == 1 || has("hedge", "sandbag", "low wall")) -> LINEAR_COVER
                low > 0 -> COVER_CLUSTER
                dang > diff && dang > 0 -> BARBED_WIRE
                diff > 0 -> CRATER_FIELD
                raised > 0 -> RAISED_GROUND
                else -> OTHER
            }
        }
    }
}

/**
 * One terrain feature of a table, with a stable id and an explicit boundary (the cells it occupies, in table coordinates). The cell grid is what
 * movement and Line of Sight read; the feature layer says which cells belong together, what the piece is, which are objectives and who placed it.
 */
@Serializable data class TerrainFeature(
    val id: String,
    val kind: FeatureKind,
    val name: String,
    /** The boundary: every cell of the piece. For a smoke cloud, the cells it covers. */
    val cells: Set<Pos>,
    /** The objective marker, a point placed on the piece; null when the feature is not an objective. The whole piece is the objective area. */
    val objectiveMarker: Pos? = null,
    /** Objective pieces, scenario terrain and pieces with another piece on top of them cannot be moved or removed (v1.1). */
    val fixed: Boolean = false,
    /** The id of the feature this piece stands on, when it was placed on top of another piece. */
    val placedOnId: String? = null,
    /** The id both halves of a half-turn pair share. */
    val pairId: String? = null,
    /** Position in the terrain setup (1 = first piece placed). */
    val setupOrder: Int = 0,
    /** The player (0 or 1) who places it in an alternating setup. */
    val placedBy: Int = 0,
    val maxHeight: Int = 0,
    val tags: Set<String> = emptySet(),
    /** APP-201: the quarter turns clockwise its piece was given ([Piece.turn]): which way it faces. 0 on a table saved before this. */
    val turn: Int = 0,
    /** SCENARIOS-20: what the floor of a building is laid with ([Piece.floor]), or null for bare ground. */
    val floor: Pavement? = null,
    /** SCENARIOS-20: what the piece is drawn as ([Piece.dress]). */
    val dress: Dress? = null,
) {
    val isObjective: Boolean get() = objectiveMarker != null
    val x: Int get() = cells.minOf { it.x }
    val y: Int get() = cells.minOf { it.y }
    val w: Int get() = cells.maxOf { it.x } - x + 1
    val h: Int get() = cells.maxOf { it.y } - y + 1
    /** Square inches on the table; a deck and the cell under it count once (MOVE-17). */
    val area: Int get() = if (cells.none { it.up != 0 }) cells.size else cells.mapTo(HashSet()) { it.flat }.size
}

/**
 * SCENARIOS-20: what a road, a square or a floor is made of. Drawing only: a paved cell plays exactly as the bare ground it is, and nothing in movement, cover or
 * sight reads it. [ROAD] and [RAILS] run along their rectangle, the wheel ruts or the track down its middle.
 */
@Serializable enum class Pavement { COBBLES, ROAD, RAILS, FLAGSTONES, FLOORBOARDS, LAWN, /** SCENARIOS-29; add new ones at the end: a saved match names them by their place. */ CONCRETE, CHURNED }

/**
 * SCENARIOS-20: what a piece is drawn as when its cells do not say: the roof of a wagon and the top of a platform are raised ground alike, and a canal is a trench
 * faced in stone. Drawing only.
 */
@Serializable enum class Dress { WAGON, STONEWORK, WATER_TOWER, CHIMNEY, COAL, CRANE, CANAL, BARGE, FOUNTAIN, WINDMILL,
    /** SCENARIOS-29 ([BattlefieldPieces]). */
    PILLBOX, GUN_PIT, FELLED_TREE, CRATER, LANDSHIP, SPOIL, STRONGPOINT,
    /** SCENARIOS-25: a railway embankment; its sides are Open terrain in every game ([Board.openSides]). */
    EMBANKMENT,
    /** SCENARIOS-29: what a ruin was, on a table with a [Setting]: field stone, plaster over brick, factory brick, dressed stone; and two landmarks. New ones at the end. */
    COTTAGE, FARMHOUSE, FACTORY, CHURCH, FORT, CROSS, SHRINE,
    /** SCENARIOS-27: a pit of ichor (VIII, Rulebook p.91). */
    ICHOR_PIT,
    /** SCENARIOS-33: what a building of the six real places was: a stuccoed villa, a painted townhouse with a shop below, a railway's brick house. */
    VILLA, TOWNHOUSE, STATION,
    /** SCENARIOS-31: a row of graves: each cell of its low wall is a headstone. */
    GRAVES,
    /** APP-299: the kinds of a wreck, a gun, a wagon and a machine ([WreckShapes]): tanks, a lorry; guns as wrecks and in their pits; a gun deck; what a wagon carried; what stands in a factory. */
    LIGHT_TANK, HEAVY_TANK, TANK_HUNTER, LORRY, MACHINE_GUN, MACHINE_GUN_PIT, MORTAR, MORTAR_PIT, GREAT_GUN, GREAT_GUN_PIT, GUN_DECK, STORES, TOOLS, FURNACE, ENGINE, PIPES, SILO, BLAST_FURNACE, WALKWAY,
    /** APP-299: the kinds of ammunition boxes and of crates ([StoreShapes]), and a landship as low as a tank. */
    ROUNDS, ROUNDS_OPEN, GRENADES, GRENADES_OPEN, SHELL_BOXES, SHELL_BOXES_OPEN, CRATE, CRATE_SLATTED, CRATE_CHEST, CRATE_OPEN, CRATE_BANDED, LANDSHIP_WRECK,
    /** APP-299: which kind of column. */
    COLUMN_PLAIN, COLUMN_FLUTED, COLUMN_SQUARE, COLUMN_CLUSTERED, COLUMN_DRUMS;

    /** A gun that stands whole in its pit. */
    val pit: Boolean get() = this == GUN_PIT || this == MACHINE_GUN_PIT || this == MORTAR_PIT || this == GREAT_GUN_PIT }

/**
 * SCENARIOS-29 (Christian, 2026-12-26: "all tables have the same terrain texture"): the kind of place a table is: its ground, what its ruins were built of, what its trenches are
 * lined with and what lies about. Drawing only. [PLAIN] is a table drawn as before. Add new ones at the end: a saved match names them by their place.
 */
@Serializable enum class Setting { PLAIN, FOREST, FARMYARD, WET_MUD, STONE_DUST, CLAY, CHALK,
    /** SCENARIOS-33: the six real places ([Places]), paved most of them. */
    COUNTRY, GARDEN, TOWN, WORKS, RAILYARD, QUAYSIDE;

    /** One of the real places, whose walls stand a little under their height. */
    internal val paved: Boolean get() = ordinal in COUNTRY.ordinal..QUAYSIDE.ordinal }

/** SCENARIOS-20: a cell's paving ([Board.paving]). [turned]: its road, track or boards run north to south, not west to east. */
@Serializable data class Paved(val surface: Pavement, val turned: Boolean = false)

/** SCENARIOS-20: a paved rectangle of a [MapLayout], in its cells. A later one lies over an earlier one. */
@Serializable data class Paving(val surface: Pavement, val x: Int, val y: Int, val w: Int, val h: Int, val turned: Boolean = false)

/** One step of a terrain setup: which feature, placed by which player. */
data class SetupStep(val order: Int, val featureId: String, val player: Int)
