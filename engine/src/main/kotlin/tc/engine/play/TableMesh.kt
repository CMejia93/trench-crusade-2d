package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Dress
import tc.engine.sim.FeatureKind
import tc.engine.sim.LandmarkShape
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Paved
import tc.engine.sim.Pavement
import tc.engine.sim.Pos
import tc.engine.sim.Setting
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainFeature
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The table as one triangle mesh for the HD-2D view, in table inches (x along the columns, y up, z along the rows). Colours are linear RGBA per
 * vertex: a tint and shade the app's lit material multiplies the surface's texture and the light by. Triangles wind counter-clockwise seen from the side their normal points to.
 * `glows` are cells that give off light (fire, lava): the app puts a warm point light and embers there.
 */
class TableMesh(
    val positions: FloatArray, val normals: FloatArray, val colors: FloatArray, val indices: IntArray, val glows: List<Pos>,
    /** APP-171: per vertex, where in its texture it lies (u, v in tiles, repeating) and the texture's layer ([Surface.ordinal]). */
    val surfaces: FloatArray,
    /** APP-246: what a slice through the table shows cut ([TableMeshes.caps]). */
    val solids: Solids = Solids.NONE,
    /** APP-257: which triangles are drawn-only things, in their order. */
    val named: List<Named> = emptyList(),
) {
    /** APP-257: what [EyeLines.aside] looks through. */
    val faces: Faces get() = Faces(positions, indices, named)
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = indices.size / 3
}

/**
 * APP-246: the solids that stand on the table, for the flat faces where it is sliced: the pieces have no bottom and nothing inside, so a cut one alone is a hole.
 * [bars], [BAR] numbers each: from (x, z) to (x, z) along its middle and its width across, then the heights of its foot and its top at both ends. [rounds], [ROUND] numbers
 * each: the middle (x, z), the radius, foot, top, and how many sides. Raised ground and what fills its cell are read from the board.
 */
class Solids(val bars: FloatArray, val rounds: FloatArray) {
    companion object { const val BAR = 9; const val ROUND = 6; val NONE = Solids(FloatArray(0), FloatArray(0)) }
}

/**
 * APP-171: the pixel-art surfaces of the table, in the order of the texture's layers (`tools/terrain/surfaces.py`, which draws them; the app's
 * `assets/terrain/terrain.json` lists them by [id]). A tile covers [TILE_INCHES] of table, so every piece has the same pixels to the inch.
 */
enum class Surface(val id: String) {
    EARTH("earth"), MUD("mud"), SCRUB("scrub"), DUCKBOARDS("duckboards"), REVETMENT("revetment"), SANDBAGS("sandbags"), SANDBAGS_TOP("sandbags-top"),
    BRICK("brick"), ASHLAR("ashlar"), ROCK("rock"), ROCK_SIDE("rock-side"), EARTH_SIDE("earth-side"), PLANKS("planks"), RUBBLE("rubble"), METAL("metal"),
    WIRE("wire"), SWAMP("swamp"), WATER("water"), LAVA("lava"), STATUE("statue"), HEDGE("hedge"),
    /** SCENARIOS-20: roads, tracks and floors ([tc.engine.sim.Pavement]). */
    COBBLES("cobbles"), ROAD("road"), RAILS("rails"), FLAGSTONES("flagstones"), FLOORBOARDS("floorboards"),
    /** SCENARIOS-29: poured concrete, and ground torn up by shells, dry. */
    CONCRETE("concrete"), CHURNED("churned"),
    /** SCENARIOS-29: the two grounds of each kind of place ([TableLook]), what its ruins were built of, roofs, and what lines a trench. */
    FOREST("forest"), FOREST_B("forest-b"), FARMYARD("farmyard"), FARMYARD_B("farmyard-b"), WETMUD("wetmud"), WETMUD_B("wetmud-b"), STONEDUST("stonedust"), STONEDUST_B("stonedust-b"),
    CLAY("clay"), CLAY_B("clay-b"), CHALK("chalk"), CHALK_B("chalk-b"), FIELDSTONE("fieldstone"), PLASTER("plaster"), LIMESTONE("limestone"), SHINGLES("shingles"), ROOFTILES("rooftiles"),
    CORRUGATED("corrugated"), TIMBERPANEL("timberpanel"), WATTLE("wattle"), STONERUBBLE("stonerubble"), BARK("bark"),
    /** SCENARIOS-33: the six real places: the two grounds of each, what they are paved with, their walls, a roof and what lines their trenches. */
    COUNTRY("country"), COUNTRY_B("country-b"), GARDEN("garden"), GARDEN_B("garden-b"), TOWN("town"), TOWN_B("town-b"), WORKS("works"), WORKS_B("works-b"), RAILYARD("railyard"), RAILYARD_B("railyard-b"),
    QUAYSIDE("quayside"), QUAYSIDE_B("quayside-b"), ROUNDSETTS("roundsetts"), FANSETTS("fansetts"), SQUAREFLAGS("squareflags"), BLUEBRICK("bluebrick"), IRONPLATE("ironplate"), PLATFORM("platform"), GRANITE("granite"),
    STUCCO("stucco"), PAINTED("painted"), SHOPFRONT("shopfront"), STATIONBRICK("stationbrick"), SLATE("slate"), DOORS("doors"), SLEEPERS("sleepers"), SHEETPILING("sheetpiling"),
    /** SCENARIOS-15: no repeating tiles but the pictures of [TrenchDecor], with clear pixels round them. */
    DECOR_FACE("decor-face"), DECOR_TOP("decor-top"),
    /** SCENARIOS-29: the pictures of [TableScatter], flat ones and upright ones, and the torn edges of the grounds ([TableGround.Fringe]), four rows to a layer. */
    BITS("bits"), SIDES("sides"), FRINGE_SHARED("fringe-shared"), FRINGE_FOREST("fringe-forest"), FRINGE_FARMYARD("fringe-farmyard"), FRINGE_WETMUD("fringe-wetmud"),
    FRINGE_STONEDUST("fringe-stonedust"), FRINGE_CLAY("fringe-clay"), FRINGE_CHALK("fringe-chalk"),
    /** SCENARIOS-33: more flat pictures, and the torn edges of the six real places' grounds, two places to a layer. */
    BITS2("bits2"), FRINGE_COUNTRY_GARDEN("fringe-country-garden"), FRINGE_TOWN_WORKS("fringe-town-works"), FRINGE_RAILYARD_QUAYSIDE("fringe-railyard-quayside");

    companion object { const val TILE_INCHES = 2.9 }
}

/** Builds [TableMesh]es from a [Board]. What each piece looks like (colours, prop shapes) lives here; nothing here changes the rules. */
object TableMeshes {
    /** How far the table's slab reaches below the ground, so its edge reads as a thick board. */
    const val BASE = -1.5

    /** SCENARIOS-10: the slab's bottom: [BASE] below the table, or below the floor of the deepest dug trench, so a trench at the edge shows its cut. */
    fun slabBottom(board: Board): Double {
        var low = 0
        for (y in 0 until board.height) for (x in 0 until board.width) low = minOf(low, board.groundAt(Pos(x, y)))
        return low + BASE
    }

    /** SCENARIOS-10: the timber revetment of a dug trench's walls. */
    private const val REVETMENT = 0x5C4530

    /** How thick a line piece nobody can stand on (wall, hedge, sandbags) is drawn, in inches: thinner than its cell (SCENARIOS-3). */
    const val THIN = 0.35

    /** SCENARIOS-6: how thick a masonry wall (a ruined building's) is drawn, in inches: brick or stone, thicker than a wall fragment, still inside its cell. */
    const val MASONRY_THICK = 0.6

    /** SIM-25: how high the cannon of a gun battery stands over the ground (the top of its barrel), and the middle of its muzzle. */
    const val GUN_TOP = 1.0
    const val GUN_MUZZLE = 0.78

    /** APP-160: a battery that has fired this Turn is darkened to 55% of its colour, as on the 2D map; vertex colours are linear, hence the power. */
    private val FIRED_TINT = DoubleArray(3) { 0.55.pow(2.2) }

    /** The top of what fills a cell, in inches: a wall or a tall full-cell piece by its top, anything else by where a model stands. */
    fun solidTop(board: Board, p: Pos): Double = column(board, p)?.top ?: board.heightAt(p).toDouble()

    /** APP-204: [solidTop] as the Eye view draws it: the ground on the cells drawn without their obstacle ([build]'s `over`). */
    fun shownTop(board: Board, p: Pos, over: Set<Pos>): Double = if (p in over) board.groundAt(p).toDouble() else solidTop(board, p)

    /** A full-cell solid piece (building wall, tower, landmark, altar, bare sight blocker): its top and colour. Null for ground and props. */
    private class Column(val top: Double, val color: Int)

    /** The top of what stands on cell [p] as the 3D table draws it (walls at their drawn height, lava walls none), in inches; the ground when nothing stands there. */
    fun drawnTop(board: Board, p: Pos): Double = column(board, p)?.top ?: board.groundAt(p).toDouble()

    private fun hash(p: Pos, salt: Int = 0): Double {
        var h = p.x * 73856093 xor (p.y * 19349663) xor (salt * 83492791)
        h = h xor (h ushr 13); h *= 1274126177; h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535.0
    }

    private fun column(board: Board, p: Pos): Column? {
        if (p.up != 0) return null               // MOVE-17: a deck's top is the height a model stands at on it
        val g = board.groundAt(p).toDouble()
        if (p in board.guns) return Column(g + GUN_TOP, 0x8A5A2B)
        if (p in board.pieces) return Column(g + 2.0, 0x3A1E26)
        val t = board.at(p)
        val kind = board.featureAt(p)?.kind
        if (board.isRim(p)) return null          // SCENARIOS-11: the rim is the zone trench's outer bank, earth at its ground's height, no column
        if (t == Terrain.WALL) {
            if (kind == FeatureKind.LAVA) return null
            val h = when (kind) {
                FeatureKind.TOWER, FeatureKind.LANDMARK -> board.landmarkAt(p)!!.foot        // SIM-68: as high as it blocks sight
                FeatureKind.RUINED_BUILDING, FeatureKind.RUINED_CORNER -> 2.5 + (hash(p, 1) * 5).toInt() * 0.5   // broken wall tops, 2.5" to 4.5"
                else -> 4.0
            }
            val stone = if (kind == FeatureKind.LANDMARK) 0x8C8577 else 0x6E665C
            return Column(g + h, stone)
        }
        if (t == Terrain.BLOCKER && board.lookAt(p) == Look.NONE) return Column(board.heightAt(p).toDouble(), 0x5C5348)
        return null
    }

    /** SCENARIOS-6 (Christian, 2026-12-21: "all elements seem too clean"): a cell's grime, darker and browner by a varying amount. */
    private fun grime(p: Pos): DoubleArray {
        // APP-171: the textures carry most of the dirt now; this only keeps two cells of the same piece from looking alike
        val k = 0.84 + 0.18 * hash(p, 11); val soot = if (hash(p, 12) > 0.8) 0.9 else 1.0
        return doubleArrayOf(k * soot, k * 0.97 * soot, k * 0.93 * soot)
    }

    /** SCENARIOS-6: how high a statue's plinth is drawn; the figure stands on it. */
    const val PLINTH = LandmarkShape.PLINTH

    /** SCENARIOS-20: a cell's ground from above: its surface, the plain colour that stands for, and the colour it is drawn in. */
    private class Ground(val surface: Surface, val plain: Int, val color: Int = plain)
    /** SCENARIOS-20: the ground of a piece with a [Dress]; null for any other, and for the parts of one that are drawn as usual. */
    private fun dressed(board: Board, p: Pos): Ground? {
        val f = board.featureAt(p); val g = board.groundAt(p)
        val place = TableLook.of(board)
        if (f?.dress == Dress.ICHOR_PIT) return if (board.at(p) == Terrain.DIFFICULT) Ground(Surface.WATER, 0x24393A, 0x5A1E22) else null      // SCENARIOS-27
        if (place != null) when (f?.dress) {
            // SCENARIOS-29: what was thrown up is the place's own ground; a dugout's roof is earth, not a box lid
            Dress.CRATER -> return Ground(place.b.surface, place.b.plain, shaded(place.b.plain, 1.0 - 0.13 * (-g).coerceIn(0, 3)))
            Dress.SPOIL -> if (g > 0) return Ground(place.a.surface, place.a.plain)
            Dress.STRONGPOINT -> if (g > 0) return TableLook.ground(board, p).let { Ground(it.surface, it.plain) }
            Dress.EMBANKMENT -> return Ground(Surface.RAILYARD, 0x57544E)          // SCENARIOS-34: ballast; broken masonry is Difficult ground, and the bank is Open (Rulebook p.84)
            else -> {}
        }
        return when (f?.dress) {
            Dress.CANAL -> if (board.at(p) == Terrain.TRENCH) Ground(Surface.WATER, 0x24393A) else null
            Dress.COAL -> Ground(Surface.RUBBLE, 0x6A5E50, 0x2E2B29)
            Dress.STONEWORK -> if (g > 0) (place?.stone?.first?.let { Ground(it.surface, it.plain) } ?: Ground(Surface.FLAGSTONES, 0x6E685D)) else null
            Dress.WINDMILL -> if (g in 1..4) Ground(Surface.FLAGSTONES, 0x6E685D) else if (g > 0) Ground(Surface.PLANKS, 0x7A5A34, 0x6A5238) else null
            Dress.WAGON -> if (g > 0) Ground(Surface.PLANKS, 0x7A5A34, 0x5E5044) else null
            Dress.WATER_TOWER, Dress.CRANE -> if (g > 0) Ground(Surface.PLANKS, 0x7A5A34) else null
            Dress.CRATER -> Ground(Surface.CHURNED, CHURNED, intArrayOf(CHURNED, 0x4A3F30, 0x393025, 0x2A231B)[(-g).coerceIn(0, 3)])          // darker the deeper it lies: it is read from above too
            Dress.EMBANKMENT -> Ground(Surface.RUBBLE, 0x6A5E50, 0x5A5248)
            Dress.SPOIL -> if (g > 0) Ground(Surface.CHURNED, CHURNED, 0x6E5F4B) else null
            Dress.FELLED_TREE -> Ground(Surface.SCRUB, 0x4B4B34)
            Dress.LANDSHIP -> if (g > 0) Ground(Surface.METAL, 0x4A4A3A) else null
            Dress.STRONGPOINT -> if (g > 0) Ground(Surface.PLANKS, 0x7A5A34, 0x6A5238) else null
            else -> null
        }
    }
    private fun shaded(rgb: Int, k: Double): Int {
        fun ch(shift: Int) = ((rgb shr shift and 0xFF) * k).toInt().coerceIn(0, 255) shl shift
        return ch(16) or ch(8) or ch(0)
    }
    /** SCENARIOS-29: the ground of [p] on a table with a setting, where it is not what every table has (mud, wire, water, a road): null for those. */
    private fun placed(board: Board, p: Pos): TableLook.Cloth? {
        if (TableLook.of(board) == null || p in board.fire || p in board.elements) return null
        val f = board.featureAt(p); val t = board.at(p); val g = board.groundAt(p)
        if (board.isRim(p)) return TableLook.ground(board, p)
        val ruin = if (TableLook.inRuin(board, p)) TableLook.ruin(board, p) else null
        return when {
            t == Terrain.WALL && f?.kind == FeatureKind.LAVA || f?.kind == FeatureKind.STREAM || f?.kind == FeatureKind.SWAMP || dressed(board, p) != null -> null
            ruin != null && g == 0 && (board.lookAt(p) == Look.MASONRY || t == Terrain.DIFFICULT) -> ruin.rubble
            t == Terrain.TRENCH -> if (TableLook.boarded(board, p)) null else TableLook.of(board)!!.b
            t == Terrain.DANGEROUS || t == Terrain.DIFFICULT || stairs(board, p) -> null
            g > 0 -> if (raisedSurface(board, p) == Surface.ROCK) null else TableLook.ground(board, p)
            else -> {
                // SCENARIOS-33: a paved place has its own paving, broken through to its ground here and there; a road and a track run on unbroken
                val v = paved(board, p); val place = TableLook.of(board)!!
                if (v == null || v.surface == Pavement.CHURNED) TableLook.ground(board, p)
                else place.paving[v.surface]?.let { if (it.surface == place.a.surface || f?.floor == null && TableLook.broken(board, p)) TableLook.ground(board, p) else it }
            }
        }
    }
    internal fun columned(board: Board, p: Pos): Boolean = p !in board.guns && column(board, p) != null
    internal fun groundCloth(board: Board, p: Pos): Pair<Surface, Int> = groundSurface(board, p)

    /** SCENARIOS-20: the same for the sides of its raised ground. */
    private fun dressedSide(dress: Dress?, place: TableLook.Place?): Ground? = when (dress) {
        Dress.STONEWORK, Dress.WINDMILL -> place?.stone?.second?.let { Ground(it.surface, it.plain) } ?: Ground(Surface.ASHLAR, 0x7A7268)
        Dress.WAGON -> Ground(Surface.PLANKS, 0x7A5A34, 0x6E3828)
        Dress.WATER_TOWER -> Ground(Surface.PLANKS, 0x7A5A34, 0x6A5644)
        Dress.CRANE -> Ground(Surface.METAL, 0x4A4A3A, 0x3E4444)
        Dress.LANDSHIP -> Ground(Surface.METAL, 0x4A4A3A)
        Dress.STRONGPOINT -> Ground(Surface.SANDBAGS, 0x9A8862)
        else -> null
    }

    /**
     * SCENARIOS-20: what the ground of cell [p] is laid with: a building's own floor, or the table's paving. Only flat ground at table level shows it, under a wall or
     * a barrel too, and not a stream's ford: mud, wire, a trench or a slope over a road is drawn as itself.
     */
    private fun paved(board: Board, p: Pos): Paved? {
        if (p.up != 0 || board.at(p) !in LAID || board.groundAt(p) != 0) return null
        val f = board.featureAt(p)
        if (f?.kind == FeatureKind.STREAM || f?.kind == FeatureKind.SWAMP) return null
        return f?.floor?.let { Paved(it) } ?: board.paving[p]
    }

    /** SCENARIOS-29: the plain colours of concrete and of churned ground. */
    internal const val CONCRETE = 0x78756C
    private const val CHURNED = 0x5C4E3C

    private val LAID = setOf(Terrain.OPEN, Terrain.COVER, Terrain.BLOCKER)

    /** SCENARIOS-20: the surface of a [Pavement] and the plain colour it stands for. */
    private fun paving(k: Pavement): Pair<Surface, Int> = when (k) {
        Pavement.COBBLES -> Surface.COBBLES to 0x5E584F
        Pavement.ROAD -> Surface.ROAD to 0x54483A
        Pavement.RAILS -> Surface.RAILS to 0x55504A
        Pavement.FLAGSTONES -> Surface.FLAGSTONES to 0x6E685D
        Pavement.FLOORBOARDS -> Surface.FLOORBOARDS to 0x5F4A32
        Pavement.LAWN -> Surface.SCRUB to 0x4B4B34
        Pavement.CONCRETE -> Surface.CONCRETE to CONCRETE
        Pavement.CHURNED -> Surface.CHURNED to CHURNED
    }

    /**
     * SCENARIOS-20: a road's ruts and a track's rails run down the middle of their strip: the middle of the lane cell [p] is in, in inches from the table's north edge,
     * or from its west edge when the strip runs north to south. A strip holds one lane for each 3" of its width. Null for any other ground.
     */
    fun lane(board: Board, p: Pos): Double? {
        val v = paved(board, p)?.takeIf { it.surface == Pavement.ROAD || it.surface == Pavement.RAILS } ?: return null
        val dx = if (v.turned) 1 else 0; val dy = 1 - dx
        // the strip as it was laid, under whatever stands on it
        fun run(k: Int): Int { var n = 0; while (board.paving[Pos(p.x + dx * k * (n + 1), p.y + dy * k * (n + 1))] == v) n++; return n }
        val before = run(-1); val wide = before + 1 + run(1)
        val each = wide / maxOf(1, (wide + 1) / 3).toDouble()
        return (if (v.turned) p.x else p.y) - before + (((before + 0.5) / each).toInt() + 0.5) * each
    }

    /** The colour of a cell's ground (sRGB, 0xRRGGBB), by what it is. */
    private fun groundColor(board: Board, p: Pos): Int {
        val kind = board.featureAt(p)?.kind
        val t = board.at(p)
        return when {
            p in board.fire -> 0x5A2A14
            p in board.elements -> when (board.elements[p]) { "FIRE" -> 0x5A2A14; "GAS" -> 0x46562A; else -> 0x5A5E64 }
            t == Terrain.WALL && kind == FeatureKind.LAVA -> 0xFF5A14
            placed(board, p) != null -> placed(board, p)!!.plain.let { if (t == Terrain.TRENCH) shaded(it, 0.86) else it }
            dressed(board, p) != null -> dressed(board, p)!!.color
            kind == FeatureKind.STREAM || kind == FeatureKind.SWAMP -> if (t == Terrain.OPEN) 0x3E3526 else 0x24393A
            t == Terrain.DANGEROUS -> 0x4A2A22
            t == Terrain.DIFFICULT -> 0x3A3020
            t == Terrain.TRENCH -> 0x4A3624
            stairs(board, p) -> 0x7E766A
            paved(board, p) != null -> paving(paved(board, p)!!.surface).second
            board.groundAt(p) > 0 -> 0x6A5B46
            else -> 0x4E4232
        }
    }

    private val ROCKY = listOf("rock", "shelf", "crag", "cliff")
    private val GRASSY = listOf("hill", "knoll", "mound", "scrub", "grass", "brush", "wood", "copse")

    /** APP-171: what a cell's ground is made of, seen from above, with the plain colour its texture stands for ([Builder.skin]). */
    private fun groundSurface(board: Board, p: Pos): Pair<Surface, Int> {
        val f = board.featureAt(p); val t = board.at(p); val c = groundColor(board, p)
        return when {
            p in board.fire || p in board.elements -> Surface.EARTH to 0x4E4232
            t == Terrain.WALL && f?.kind == FeatureKind.LAVA -> Surface.LAVA to 0xE05010      // a little brighter than drawn: it glows
            placed(board, p) != null -> placed(board, p)!!.let { it.surface to it.plain }
            dressed(board, p) != null -> dressed(board, p)!!.let { it.surface to it.plain }
            t == Terrain.OPEN && (f?.kind == FeatureKind.STREAM || f?.kind == FeatureKind.SWAMP) -> Surface.MUD to c      // a ford
            f?.kind == FeatureKind.STREAM -> Surface.WATER to c
            f?.kind == FeatureKind.SWAMP -> Surface.SWAMP to c
            t == Terrain.DANGEROUS && f?.kind != FeatureKind.CRATER_FIELD -> Surface.WIRE to c
            t == Terrain.DANGEROUS || t == Terrain.DIFFICULT -> Surface.MUD to 0x3A3020
            t == Terrain.TRENCH -> Surface.DUCKBOARDS to c
            stairs(board, p) -> Surface.ASHLAR to 0x7E766A
            board.groundAt(p) > 0 -> (raisedSurface(board, p) ?: Surface.EARTH) to 0x5E503E
            else -> paved(board, p)?.let { paving(it.surface) } ?: (Surface.EARTH to c)
        }
    }

    /** SCENARIOS-18: raised ground inside a ruin is stone, its stairs or a floor filled in under them, never earth. */
    private fun stairs(board: Board, p: Pos): Boolean = board.groundAt(p) > 0 && board.featureAt(p)?.kind.let { it == FeatureKind.RUINED_BUILDING || it == FeatureKind.RUINED_CORNER }

    /** APP-171: rock for a rock shelf, scrub for a hill, by the piece's name; null for any other raised ground (earth). */
    private fun raisedSurface(board: Board, p: Pos): Surface? {
        val n = board.featureAt(p)?.takeIf { it.kind == FeatureKind.RAISED_GROUND }?.name?.lowercase() ?: return null
        return if (ROCKY.any { it in n }) Surface.ROCK else if (GRASSY.any { it in n }) Surface.SCRUB else null
    }

    /** APP-171: which way the trench at [p] runs, so its duckboards lie across it: the longer of the two rows of trench cells through it. */
    private fun trenchRunsNorthSouth(board: Board, p: Pos): Boolean {
        fun run(dx: Int, dy: Int): Int { var q = p; var n = 0; while (board.inBounds(q) && board.at(q) == Terrain.TRENCH) { n++; q = Pos(q.x + dx, q.y + dy) }; return n }
        return run(0, -1) + run(0, 1) > run(-1, 0) + run(1, 0)
    }

    /** Whether the surface [s] of cell [p]'s ground is laid a quarter round: duckboards across their trench; APP-201: wire and water along the longer side of their piece. */
    private fun groundTurned(board: Board, p: Pos, s: Surface): Boolean = when (s) {
        Surface.DUCKBOARDS -> !trenchRunsNorthSouth(board, p)
        Surface.WIRE, Surface.WATER -> board.featureAt(p)?.let { it.h > it.w } ?: false
        else -> paved(board, p)?.turned ?: false
    }

    /** APP-171: a full-cell solid piece ([Column]), top and sides: brick for ruins, iron for an altar, dressed stone for the rest; broken tops show rubble. */
    private fun columnSurfaces(board: Board, p: Pos): Pair<Surface, Surface> {
        val kind = board.featureAt(p)?.kind
        return when {
            p in board.pieces -> Surface.METAL to Surface.METAL
            kind == FeatureKind.RUINED_BUILDING || kind == FeatureKind.RUINED_CORNER -> Surface.RUBBLE to Surface.BRICK
            board.featureAt(p)?.dress == Dress.CHIMNEY -> Surface.BRICK to Surface.BRICK
            kind == FeatureKind.LANDMARK || board.at(p) == Terrain.BLOCKER -> Surface.ASHLAR to Surface.ASHLAR
            else -> Surface.RUBBLE to Surface.ASHLAR
        }
    }

    private fun columnSkin(b: Builder, board: Board, p: Pos, rgb: Int) = columnSurfaces(board, p).let { (t, s) -> b.skin(t, s, if (p in board.pieces) 0x4A3A3A else rgb) }

    /** APP-171: what cell [p] is made of seen from above, for the 2D map: a wall's top or the ground (not what stands on it), and whether its boards, wire or ripples are turned a quarter. */
    fun fromAbove(board: Board, p: Pos): Pair<Surface, Boolean> =
        if (column(board, p) != null && p !in board.guns) columnSurfaces(board, p).first to false
        else groundSurface(board, p).first.let { it to groundTurned(board, p, it) }

    /** APP-171: the top of an obstacle with this [look]. */
    fun obstacleTop(look: Look): Surface = skinOf(look).first

    /** APP-61: the colour of the dust a shot raises from cell [p]: stone from a wall or a tall piece, earth from the ground; null from lava. */
    fun dustColour(board: Board, p: Pos): Int? = when {
        column(board, p) != null -> STONE_DUST
        board.at(p) == Terrain.WALL && !board.isRim(p) -> null
        else -> EARTH_DUST
    }
    const val STONE_DUST = 0xA09A90
    const val EARTH_DUST = 0x9A7B58

    private fun linear(rgb: Int, k: Double = 1.0): FloatArray {
        fun ch(v: Int) = ((v / 255.0).pow(2.2) * k).toFloat().coerceIn(0f, 4f)
        return floatArrayOf(ch(rgb shr 16 and 0xFF), ch(rgb shr 8 and 0xFF), ch(rgb and 0xFF), 1f)
    }

    /** APP-257: [aside]: the drawn-only things left out ([named]). */
    private class Builder(private val aside: Set<Trim> = emptySet()) {
        private val names = ArrayList<Named>()
        /** APP-257: [draw]s the thing [trim], which the rules see past: its triangles are noted, or it is left out. Whatever comes after sets its own skin. */
        inline fun named(trim: Trim, draw: () -> Unit) {
            if (trim in aside) return
            val from = idx.size / 3; draw(); if (idx.size / 3 > from) names += Named(trim, from, idx.size / 3)
        }
        /** The same for terrain drawn a little higher than the rules' [height]: when it is in the way it is drawn again no higher than that (`true`). */
        inline fun lowered(trim: Trim, height: Double, draw: (Boolean) -> Unit) {
            val from = idx.size / 3; val low = trim in aside; draw(low); if (!low) names += Named(trim, from, idx.size / 3, height)
        }
        val pos = Floats(); val nrm = Floats(); val col = Floats(); val idx = Ints()
        /** SCENARIOS-6: grime and soot laid over everything drawn while it is set (red, green, blue factors), so no piece looks factory-clean. */
        var tint: DoubleArray? = null
        private val srf = Floats()
        private val bars = Floats(1 shl 10); private val rounds = Floats(1 shl 8)
        /** APP-246: notes a solid for the slice through the table ([Solids]); whatever is drawn face by face says so itself. */
        fun solid(x0: Double, z0: Double, x1: Double, z1: Double, wide: Double, foot0: Double, foot1: Double, top0: Double, top1: Double) {
            for (v in doubleArrayOf(x0, z0, x1, z1, wide, foot0, foot1, top0, top1)) bars += v.toFloat()
        }
        fun round(x: Double, z: Double, r: Double, foot: Double, top: Double, sides: Int) { for (v in doubleArrayOf(x, z, r, foot, top, sides.toDouble())) rounds += v.toFloat() }
        private var top = Surface.EARTH; private var side = Surface.EARTH_SIDE; private var plain = linear(0x4E4232)
        private var turnTop = false; private var turnSide = false; private var lane: Double? = null

        /**
         * APP-171: what the faces drawn from here on are made of: [top] for those that face up or down, [side] for the rest. [rgb] is the plain colour the
         * texture stands for: a face in that colour shows the texture as drawn, one in another colour is tinted by the difference. Boards and courses run
         * across (left to right); [turnTop] and [turnSide] turn them a quarter. [lane]: where the middle of the texture lies across them on the top ([TableMeshes.lane]).
         */
        fun skin(top: Surface, side: Surface, rgb: Int, turnTop: Boolean = false, turnSide: Boolean = false, lane: Double? = null) {
            this.lane = lane; this.top = top; this.side = side; plain = linear(rgb); this.turnTop = turnTop; this.turnSide = turnSide
        }

        /** Where a point of a face with normal [n] lies in its texture: from its place on the table, so the density is the same on every piece. */
        private fun surfaceAt(p: V3, n: V3) {
            val up = abs(n.y) > 0.7
            val across = sqrt(n.x * n.x + n.z * n.z)
            val u = if (up) p.x else (p.x * n.z - p.z * n.x) / across      // along the face, left to right seen from outside
            val v = if (up) p.z else -p.y / across                         // down the face, along its slope
            val turn = if (up) turnTop else turnSide
            srf += ((if (turn) v else u) / Surface.TILE_INCHES).toFloat(); val mid = lane
            srf += (if (up && mid != null) ((if (turn) u else v) - mid) / Surface.TILE_INCHES + 0.5 else (if (turn) u else v) / Surface.TILE_INCHES).toFloat()
            srf += (if (up) top else side).ordinal.toFloat()
        }

        /** A flat four-sided face with the given outward normal; the corners may come in either order around the face. */
        fun quad(a: V3, b: V3, c: V3, d: V3, n: V3, color: FloatArray, light: ((V3) -> Double)? = null) {
            val face = (b - a) cross (c - a)
            val pts = if ((face dot n) >= 0) listOf(a, b, c, d) else listOf(a, d, c, b)
            val base = pos.size / 3
            for (p in pts) {
                pos += p.x.toFloat(); pos += p.y.toFloat(); pos += p.z.toFloat()
                nrm += n.x.toFloat(); nrm += n.y.toFloat(); nrm += n.z.toFloat()
                val t = tint; val k = light?.invoke(p) ?: 1.0
                for (i in 0..3) col += if (i < 3) (color[i] / maxOf(plain[i], 0.002f) * (t?.get(i) ?: 1.0) * k).toFloat().coerceIn(0f, 4f) else color[i]
                surfaceAt(p, n)
            }
            // a face of three corners, two of the four being one, needs one triangle
            if (pts[1] != pts[2]) { idx += base; idx += base + 1; idx += base + 2 }
            if (pts[2] != pts[3]) { idx += base; idx += base + 2; idx += base + 3 }
        }

        /**
         * SCENARIOS-15: one picture of [layer] on a flat face: [x], [y], [w] and [h] are its place there in texels, [a] to [d] the face's corners from the
         * picture's upper left clockwise, [n] the way it faces.
         */
        fun picture(layer: Surface, x: Double, y: Double, w: Double, h: Double, a: V3, b: V3, c: V3, d: V3, n: V3, shade: Double, light: ((V3) -> Double)? = null) {
            val base = pos.size / 3
            for ((p, u, v) in listOf(Triple(a, x, y), Triple(b, x + w, y), Triple(c, x + w, y + h), Triple(d, x, y + h))) {
                pos += p.x.toFloat(); pos += p.y.toFloat(); pos += p.z.toFloat()
                nrm += n.x.toFloat(); nrm += n.y.toFloat(); nrm += n.z.toFloat()
                val k = (shade * (light?.invoke(p) ?: 1.0)).toFloat(); for (i in 0..2) col += k
                col += 1f
                srf += (u / TrenchDecor.TILE).toFloat(); srf += (v / TrenchDecor.TILE).toFloat(); srf += layer.ordinal.toFloat()
            }
            val out = (((b - a) cross (c - a)) dot n) >= 0
            for (i in if (out) intArrayOf(0, 1, 2, 0, 2, 3) else intArrayOf(0, 2, 1, 0, 3, 2)) idx += base + i
        }

        /** An axis-aligned box without its bottom; sides a little darker, as if shaded from the sky. */
        fun box(x0: Double, x1: Double, y0: Double, y1: Double, z0: Double, z1: Double, rgb: Int) {
            solid(x0, (z0 + z1) / 2, x1, (z0 + z1) / 2, z1 - z0, y0, y0, y1, y1)
            val top = linear(rgb); val side = linear(rgb, 0.8)
            quad(V3(x0, y1, z0), V3(x1, y1, z0), V3(x1, y1, z1), V3(x0, y1, z1), V3(0.0, 1.0, 0.0), top)
            quad(V3(x0, y0, z0), V3(x0, y1, z0), V3(x0, y1, z1), V3(x0, y0, z1), V3(-1.0, 0.0, 0.0), side)
            quad(V3(x1, y0, z0), V3(x1, y1, z0), V3(x1, y1, z1), V3(x1, y0, z1), V3(1.0, 0.0, 0.0), side)
            quad(V3(x0, y0, z0), V3(x1, y0, z0), V3(x1, y1, z0), V3(x0, y1, z0), V3(0.0, 0.0, -1.0), side)
            quad(V3(x0, y0, z1), V3(x1, y0, z1), V3(x1, y1, z1), V3(x0, y1, z1), V3(0.0, 0.0, 1.0), side)
        }

        /** An upright eight-sided drum (a barrel), centred on (cx, cz). */
        fun drum(cx: Double, cz: Double, r: Double, y0: Double, y1: Double, rgb: Int) {
            val side = linear(rgb); val top = linear(rgb, 1.15)
            val n = 8; round(cx, cz, r, y0, y1, n)
            fun at(i: Int) = (2 * PI * i / n).let { V3(cx + r * cos(it), 0.0, cz + r * sin(it)) }
            for (i in 0 until n) {
                val a = at(i); val b = at(i + 1)
                val mid = (2 * PI * (i + 0.5) / n).let { V3(cos(it), 0.0, sin(it)) }
                quad(V3(a.x, y0, a.z), V3(b.x, y0, b.z), V3(b.x, y1, b.z), V3(a.x, y1, a.z), mid, side)
            }
            // a domed lid, so nothing on it reads as a floor (one triangle a side, the quad's second one is empty)
            val rise = r * WholePiece.Drum.DOME; val tip = V3(cx, y1 + rise, cz)
            for (i in 0 until n) {
                val a = at(i); val b = at(i + 1); val va = V3(a.x, y1, a.z); val vb = V3(b.x, y1, b.z)
                quad(va, vb, tip, tip, up((vb - va) cross (tip - va)), top)
            }
        }

        /**
         * APP-234: a twelve-sided barrel [len] long and at most [r] thick each side of its axis, from the middle of its foot at [foot] along [axis] (a unit vector):
         * a round belly, narrower at both ends, two iron hoops, and at each end that shows a lid sunk under its rim. Rim and lid slope a little: nothing on
         * it is a floor. Leaves the barrel's own skin set ([staves]).
         */
        fun barrel(foot: V3, axis: V3, len: Double, r: Double, rgb: Int, bothEnds: Boolean = false) {
            val u = (if (axis.y > 0.7) V3(1.0, 0.0, 0.0) else V3(0.0, 1.0, 0.0)); val v = axis cross u
            val n = 12
            fun dir(i: Double) = (2 * PI * i / n).let { u * cos(it) + v * sin(it) }
            fun ring(from: Double, r0: Double, to: Double, r1: Double, rgb: Int, k: Double, out: Boolean, lid: Boolean = false) {
                val c = linear(rgb, k)
                for (i in 0 until n) {
                    val a = dir(i.toDouble()); val b = dir(i + 1.0); val mid = dir(i + 0.5)
                    // the face's normal: square to its slope, outward for the belly, along the axis for a lid
                    val slope = (axis * (to - from) + mid * (r1 - r0)); val m = (mid - slope * ((mid dot slope) / (slope dot slope)))
                    val nn = if (lid) (axis - slope * ((axis dot slope) / (slope dot slope))).unit().let { if (out) it else it * -1.0 } else m.unit() * (if (out) 1.0 else -1.0)
                    quad(foot + axis * from + a * r0, foot + axis * from + b * r0, foot + axis * to + b * r1, foot + axis * to + a * r1, nn, c)
                }
            }
            val end = r * 0.82; val hoop = r * 0.95
            if (axis.y > 0.7) round(foot.x, foot.z, r, foot.y, foot.y + len, n)       // one on its side is lower than any slice goes through
            staves(axis.y > 0.7)
            ring(0.0, end, len * 0.16, hoop, rgb, 0.85, true)
            ring(len * 0.25, r * 0.985, len * 0.5, r, rgb, 1.0, true); ring(len * 0.5, r, len * 0.75, r * 0.985, rgb, 1.0, true)
            ring(len * 0.84, hoop, len, end, rgb, 0.95, true)
            fun lid(at: Double, inward: Double, up: Boolean) {
                val rim = end - 0.05; val low = at + inward * 0.07
                ring(at, end, at + inward * 0.015, rim, rgb, 1.3, up, lid = true)
                ring(at + inward * 0.015, rim, low, rim, rgb, 0.5, false)
                ring(low, rim, at + inward * 0.04, 0.0, rgb, 1.15, up, lid = true)
            }
            lid(len, -1.0, true); if (bothEnds) lid(0.0, 1.0, false)
            skin(Surface.METAL, Surface.METAL, IRON)
            ring(len * 0.16, hoop, len * 0.25, r * 0.985, IRON, 0.8, true); ring(len * 0.75, r * 0.985, len * 0.84, hoop, IRON, 0.8, true)
            staves(true)
        }

        private fun staves(upright: Boolean) = skin(Surface.PLANKS, Surface.PLANKS, STAVES, turnSide = upright)

        /** The unit normal along `n` that points up. */
        private fun up(n: V3): V3 = n.unit().let { if (it.y < 0) V3(-it.x, -it.y, -it.z) else it }

        /**
         * SCENARIOS-3: an upright slab with an uneven top, without its bottom: from `s0` to `s1` along its run (z when `ns`, else x), `t` thick round `mid`
         * across it. `tops` are the heights of its top edge at equal steps along the run; neighbours that differ give a top with no flat place on it.
         */
        fun slab(ns: Boolean, s0: Double, s1: Double, mid: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int) =
            if (ns) slab(mid, s0, mid, s1, t, y0, tops, rgb) else slab(s0, mid, s1, mid, t, y0, tops, rgb)

        /** SCENARIOS-29: a low heap or a filled sack from [s0] to [s1] along the line at [mid]: flat on top, its sides and ends rounded off. Cheaper than a [slab]. */
        fun pillow(ns: Boolean, s0: Double, s1: Double, mid: Double, wide: Double, y: Double, h: Double, rgb: Int, /** Whether its ends show down to the ground; they do not against the next one in a row. */ first: Boolean = true, last: Boolean = true) {
            // sides that stand almost straight up to [m], then a rounded shoulder over to a small flat top
            val e = minOf(0.13, (s1 - s0) * 0.27); val i = wide * 0.27; val m = h * 0.6; val f = 0.02; val lo = mid - wide / 2; val hi = mid + wide / 2; val top = linear(rgb, 1.04); val side = linear(rgb, 0.84)
            fun v(s: Double, o: Double, up: Double) = if (ns) V3(o, y + up, s) else V3(s, y + up, o)
            val out = if (ns) V3(0.8, 0.6, 0.0) else V3(0.0, 0.6, 0.8); val back = if (ns) V3(-0.8, 0.6, 0.0) else V3(0.0, 0.6, -0.8); val fwd = if (ns) V3(0.0, 0.5, 0.86) else V3(0.86, 0.5, 0.0); val aft = if (ns) V3(0.0, 0.5, -0.86) else V3(-0.86, 0.5, 0.0)
            quad(v(s0 + e, lo + i, h), v(s1 - e, lo + i, h), v(s1 - e, hi - i, h), v(s0 + e, hi - i, h), TableCamera.UP, top)
            val round = linear(rgb, 0.96)
            quad(v(s0 + f, lo, m), v(s1 - f, lo, m), v(s1 - e, lo + i, h), v(s0 + e, lo + i, h), back, round); quad(v(s0 + f, hi, m), v(s1 - f, hi, m), v(s1 - e, hi - i, h), v(s0 + e, hi - i, h), out, round)
            quad(v(s0 + f, lo, m), v(s0 + f, hi, m), v(s0 + e, hi - i, h), v(s0 + e, lo + i, h), aft, round); quad(v(s1 - f, lo, m), v(s1 - f, hi, m), v(s1 - e, hi - i, h), v(s1 - e, lo + i, h), fwd, round)
            quad(v(s0 + f, lo, 0.0), v(s1 - f, lo, 0.0), v(s1 - f, lo, m), v(s0 + f, lo, m), if (ns) V3(-1.0, 0.0, 0.0) else V3(0.0, 0.0, -1.0), side); quad(v(s0 + f, hi, 0.0), v(s1 - f, hi, 0.0), v(s1 - f, hi, m), v(s0 + f, hi, m), if (ns) V3(1.0, 0.0, 0.0) else V3(0.0, 0.0, 1.0), side)
            if (first) quad(v(s0 + f, lo, 0.0), v(s0 + f, hi, 0.0), v(s0 + f, hi, m), v(s0 + f, lo, m), if (ns) V3(0.0, 0.0, -1.0) else V3(-1.0, 0.0, 0.0), side)
            if (last) quad(v(s1 - f, lo, 0.0), v(s1 - f, hi, 0.0), v(s1 - f, hi, m), v(s1 - f, lo, m), if (ns) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0), side)
        }

        /** APP-201: the same from ([x0], [z0]) to ([x1], [z1]), whichever way that runs. With [deep] a beam that thick, its underside following its top but not below `y0`. */
        fun slab(x0: Double, z0: Double, x1: Double, z1: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int, deep: Double? = null) {
            val top = linear(rgb); val side = linear(rgb, 0.8)
            val along = V3(x1 - x0, 0.0, z1 - z0).unit(); val out = V3(along.z, 0.0, -along.x)
            val n = tops.size - 1; val lo = -t / 2; val hi = t / 2
            fun at(i: Int, y: Double, across: Double) = V3(x0 + (x1 - x0) * i / n + out.x * across, y, z0 + (z1 - z0) * i / n + out.z * across)
            fun foot(i: Int) = if (deep == null) y0 else maxOf(y0, tops[i] - deep)
            for (i in 0 until n) {
                val ha = tops[i]; val hb = tops[i + 1]; val la = foot(i); val lb = foot(i + 1)
                val p = at(i, ha, lo); val q = at(i + 1, hb, lo); val r = at(i + 1, hb, hi)
                val m0 = at(i, 0.0, 0.0); val m1 = at(i + 1, 0.0, 0.0); solid(m0.x, m0.z, m1.x, m1.z, t, la, lb, ha, hb)
                quad(p, q, r, at(i, ha, hi), up((q - p) cross (r - p)), top)
                quad(at(i, la, lo), at(i + 1, lb, lo), at(i + 1, hb, lo), at(i, ha, lo), out * -1.0, side)
                quad(at(i, la, hi), at(i + 1, lb, hi), at(i + 1, hb, hi), at(i, ha, hi), out, side)
                if (deep != null) quad(at(i, la, lo), at(i + 1, lb, lo), at(i + 1, lb, hi), at(i, la, hi), up((q - p) cross (r - p)) * -1.0, side)
            }
            quad(at(0, foot(0), lo), at(0, foot(0), hi), at(0, tops.first(), hi), at(0, tops.first(), lo), along * -1.0, side)
            quad(at(n, foot(n), lo), at(n, foot(n), hi), at(n, tops.last(), hi), at(n, tops.last(), lo), along, side)
        }

        fun build(glows: List<Pos>) = TableMesh(pos.toArray(), nrm.toArray(), col.toArray(), idx.toArray(), glows, srf.toArray(), Solids(bars.toArray(), rounds.toArray()), names)
    }

    /** SCENARIOS-29: numbers put one after another without a box around each: a mesh has half a million. */
    private class Floats(room: Int = 1 shl 14) { private var a = FloatArray(room); var size = 0; private set
        operator fun plusAssign(v: Float) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
        fun toArray() = a.copyOf(size) }
    private class Ints { private var a = IntArray(1 shl 14); var size = 0; private set
        operator fun plusAssign(v: Int) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
        fun toArray() = a.copyOf(size) }

    private const val ROWS_A_STEP = 16

    /** APP-246: the decks of [board] that [shown] says are drawn, alone: a few thousand corners, so they come and go without the rest of the table being built again. */
    fun decks(board: Board, over: Set<Pos> = emptySet(), aside: Set<Trim> = emptySet(), shown: (Pos) -> Boolean = { true }): TableMesh {
        val b = Builder(aside)
        for ((p, d) in board.decks) if (shown(p)) deck(b, board, p, d, over)
        return b.build(emptyList())
    }

    /** APP-246: how far over the ceiling the slice lies, clear of ground just as high, and what must be left over it for something that only begins there to be marked. */
    private const val SLICE = 0.01
    private const val WORTH = 0.3
    /** The slice's colour: dark, so that it reads as the inside of something; the terrain material hatches it. */
    private const val SLICED = 0x48423D

    /**
     * APP-246: the flat faces where the ceiling, [ceiling] inches up, cuts through what is drawn: the raised ground and the cells filled with something higher, and
     * [solids]; one that stands on ground as high as the ceiling shows where it stands. Empty when nothing is cut. [over] as in [build].
     */
    fun caps(board: Board, solids: List<Solids>, ceiling: Int, over: Set<Pos> = emptySet()): TableMesh {
        val b = Builder(); val c = ceiling.toDouble(); val y = c + SLICE; val dark = linear(SLICED)
        b.skin(Surface.RUBBLE, Surface.RUBBLE, 0xFFFFFF)   // white: the corners get the colour itself, as the material leaves the texture out
        fun face(p: V3, q: V3, r: V3, s: V3) = b.quad(p, q, r, s, TableCamera.UP, dark)
        fun high(p: Pos) = (if (p in board.guns || p in over) board.groundAt(p).toDouble() else drawnTop(board, p)) > c
        for (z in 0 until board.height) {
            var x = 0
            while (x < board.width) {
                val from = x
                while (x < board.width && high(Pos(x, z))) x++
                if (x > from) face(V3(from.toDouble(), y, z.toDouble()), V3(x.toDouble(), y, z.toDouble()), V3(x.toDouble(), y, z + 1.0), V3(from.toDouble(), y, z + 1.0)) else x++
            }
        }
        /** Whether something from [foot] up to [top] is cut: through its middle, or it begins at the ceiling and goes on far enough. */
        fun cut(foot: Double, top: Double) = foot <= c + 1e-6 && top > c + (if (foot < c - 1e-6) SLICE else WORTH)
        for (s in solids) {
            val a = s.bars
            for (i in a.indices step Solids.BAR) {
                val x0 = a[i].toDouble(); val z0 = a[i + 1].toDouble(); val x1 = a[i + 2].toDouble(); val z1 = a[i + 3].toDouble(); val half = a[i + 4] / 2.0
                val f0 = a[i + 5].toDouble(); val f1 = a[i + 6].toDouble(); val h0 = a[i + 7].toDouble(); val h1 = a[i + 8].toDouble()
                if (!cut(minOf(f0, f1), maxOf(h0, h1))) continue
                // the part of its length where the ceiling is between its foot and its top, both of which may slope
                var from = 0.0; var to = 1.0
                fun keep(v0: Double, v1: Double) { if (v0 < 0) from = maxOf(from, if (v1 <= 0) 1.0 else v0 / (v0 - v1)) else if (v1 < 0) to = minOf(to, v0 / (v0 - v1)) }
                keep(h0 - c, h1 - c); keep(c - f0, c - f1)
                val long = sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0))
                if (to - from < 1e-3 || long < 1e-6) continue
                val ox = (z1 - z0) / long * half; val oz = -(x1 - x0) / long * half
                fun at(k: Double, o: Double) = V3(x0 + (x1 - x0) * k + ox * o, y, z0 + (z1 - z0) * k + oz * o)
                face(at(from, -1.0), at(to, -1.0), at(to, 1.0), at(from, 1.0))
            }
            val r = s.rounds
            for (i in r.indices step Solids.ROUND) {
                if (!cut(r[i + 3].toDouble(), r[i + 4].toDouble())) continue
                val n = r[i + 5].toInt(); val mid = V3(r[i].toDouble(), y, r[i + 1].toDouble())
                fun at(k: Int) = (2 * PI * k / n).let { V3(mid.x + r[i + 2] * cos(it), y, mid.z + r[i + 2] * sin(it)) }
                for (k in 0 until n) face(mid, at(k), at(k + 1), at(k + 1))
            }
        }
        return b.build(emptyList())
    }

    /**
     * MOVE-17: `decks` false leaves the decks out (the switch shows the ground under them). APP-204: `over`: the cells drawn without the obstacle on them, their
     * ground only (the Eye view's, [EyeCamera.leftOut]); a [WholePiece] with a cell in it is not drawn whole, its other cells each show a fragment, since they still hide.
     * APP-257: `aside`: the drawn-only things left out because they hide the aimed target ([EyeLines.aside]).
     */
    fun build(board: Board, decks: Boolean = true, fired: Set<Pos> = emptySet(), over: Set<Pos> = emptySet(), aside: Set<Trim> = emptySet()): TableMesh = parts(board, decks, fired, over, aside).last()!!

    /** APP-240: how many steps [parts] takes for [board]. */
    fun steps(board: Board): Int = (board.height + ROWS_A_STEP - 1) / ROWS_A_STEP + 1
    /** APP-240: [build] in steps for a page with one thread: a null after each [ROWS_A_STEP] rows of cells, and last the mesh. */
    fun parts(board: Board, decks: Boolean = true, fired: Set<Pos> = emptySet(), over: Set<Pos> = emptySet(), aside: Set<Trim> = emptySet()): Sequence<TableMesh?> = sequence {
        val b = Builder(aside)
        val glows = ArrayList<Pos>()
        fun inside(p: Pos) = board.inBounds(p)
        // what a neighbour's side face must reach down to: its ground or its column, or the slab's bottom off the table
        // a gun battery (SIM-25) is no column: the ground goes on under its plinth
        fun solid(p: Pos) = if (p in board.guns || p in over) null else column(board, p)
        val bottom = slabBottom(board)
        fun topOf(p: Pos): Double = if (!inside(p)) bottom else solid(p)?.top ?: board.groundAt(p).toDouble()
        val whole = WholePiece.of(board).filter { w -> over.isEmpty() || w.cells.none { it in over } }
        val drawnWhole = whole.filter { !it.onPlinth }.flatMapTo(HashSet()) { it.cells }
        // SCENARIOS-29: on a table with a setting the ground's light changes slowly over it, and it is darker at the foot of what stands on it
        val place = TableLook.of(board)
        fun light(q: V3): Double {
            val x = (q.x + 0.5).toInt(); val z = (q.z + 0.5).toInt(); var shut = 0
            for (dz in -1..0) for (dx in -1..0) Pos(x + dx, z + dz).let { if (inside(it) && maxOf(topOf(it), board.groundAt(it) + (if (it in over) 0.0 else board.obstacleAt(it).toDouble())) > q.y + 0.6) shut++ }
            return TableLook.light(q.x, q.z) * (1 - 0.1 * shut)
        }
        val lit: ((V3) -> Double)? = if (place == null) null else ::light

        for (y in 0 until board.height) for (x in 0 until board.width) {
            if (x == 0 && y > 0 && y % ROWS_A_STEP == 0) yield(null)
            val p = Pos(x, y)
            val g = board.groundAt(p).toDouble()
            val col = solid(p)
            val top = col?.top ?: g
            val x0 = x.toDouble(); val x1 = x + 1.0; val z0 = y.toDouble(); val z1 = y + 1.0
            val kind = board.featureAt(p)?.kind
            if (board.ablaze(p) || (board.at(p) == Terrain.WALL && kind == FeatureKind.LAVA)) glows += p

            // the top: a column's cap, or the ground (duckboards across a trench, slight unevenness elsewhere)
            if (col != null) { b.tint = grime(p); columnSkin(b, board, p, col.color) }
            else groundSurface(board, p).let { (s, c) -> b.skin(s, Surface.EARTH_SIDE, c, turnTop = groundTurned(board, p, s), lane = lane(board, p)) }
            val shade = if (col != null) 1.1 else if (place != null) (if (groundSurface(board, p).first == Surface.MUD && TableLook.lone(board, p)) 0.6 else 1.0) else 0.96 + 0.06 * hash(p) + (if ((x + y) % 2 == 0) 0.03 else 0.0)
            b.quad(V3(x0, top, z0), V3(x1, top, z0), V3(x1, top, z1), V3(x0, top, z1), TableCamera.UP, linear(col?.color ?: groundColor(board, p), shade), if (col == null) lit else null)

            // sides facing lower neighbours (cliffs, wall faces, the table's edge)
            val stone = stairs(board, p)
            val sideRgb = col?.color ?: if (stone) 0x6E665C else if (g > 0) 0x4A3E30 else 0x2E261C
            val banks = place != null && col == null && !stone && raisedSurface(board, p) != Surface.ROCK
            val sideOf = if (stone) Surface.ASHLAR else if (g > 0 && raisedSurface(board, p) == Surface.ROCK) Surface.ROCK_SIDE else Surface.EARTH_SIDE
            val worn = if (col == null && g > 0) (if (place != null && board.featureAt(p)?.dress == Dress.STRONGPOINT) place.facing.cloth.let { Ground(it.surface, it.plain) } else dressedSide(board.featureAt(p)?.dress, place)) else null
            fun sideSkin() = if (worn != null) b.skin(Surface.EARTH, worn.surface, worn.plain) else b.skin(Surface.EARTH, sideOf, sideRgb)
            if (col == null) sideSkin()
            val sides = listOf(
                Triple(Pos(x - 1, y), V3(-1.0, 0.0, 0.0), listOf(V3(x0, 0.0, z0), V3(x0, 0.0, z1))),
                Triple(Pos(x + 1, y), V3(1.0, 0.0, 0.0), listOf(V3(x1, 0.0, z0), V3(x1, 0.0, z1))),
                Triple(Pos(x, y - 1), V3(0.0, 0.0, -1.0), listOf(V3(x0, 0.0, z0), V3(x1, 0.0, z0))),
                Triple(Pos(x, y + 1), V3(0.0, 0.0, 1.0), listOf(V3(x0, 0.0, z1), V3(x1, 0.0, z1))),
            )
            for ((q, n, e) in sides) {
                val low = topOf(q)
                if (low >= top) continue
                val (a, c) = e
                if (col == null && inside(q) && shelled(board, p) && top - low >= 2) {
                    battered(b, board, place!!, p, q, n, a, c, low, top); skirt(b, board, place, p, q, n, a, c, low, top); sideSkin()
                } else if (banks) {
                    // SCENARIOS-29: earth in the place's own colour, darker toward its foot, its turf or mud torn along the lip; a trench is lined as the place lined its own
                    val trench = inside(q) && board.at(q) == Terrain.TRENCH && (low < 0 || Maps.isZoneTrench(board.featureAt(q))); val canal = trench && board.featureAt(q)?.dress == Dress.CANAL
                    val lined = trench || board.featureAt(p)?.dress == Dress.STRONGPOINT
                    val cloth = if (canal) place!!.stone?.second ?: TableLook.Cloth(Surface.ASHLAR, 0x6E665C) else if (lined || Maps.isParapet(board.featureAt(p)) && TableLook.noise(if (n.x != 0.0) y + 0.5 else x + 0.5, (if (n.x != 0.0) x else y) * 3.0, 3.1, 66) > 0.56) TableLook.lining(place!!, if (n.x != 0.0) y else x, (if (n.x != 0.0) x else y) * 2 + (if (n.x + n.z > 0) 1 else 0)) else worn?.let { TableLook.Cloth(it.surface, it.plain) } ?: TableLook.Cloth(Surface.EARTH_SIDE, 0x4A3E30)
                    b.skin(Surface.EARTH, cloth.surface, cloth.plain)
                    val tone = if (cloth.surface == Surface.EARTH_SIDE) place!!.earth else worn?.takeIf { !lined }?.color ?: cloth.plain
                    b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(tone, 0.95)) { v -> TableLook.light(v.x, v.z) * (if (v.y > low + 0.01) 1.0 else 0.62) }
                    if (inside(q)) { bank(b, board, place!!, p, q, n, a, c, low, top, lined && !canal); skirt(b, board, place, p, q, n, a, c, low, top) }
                    b.skin(Surface.EARTH, cloth.surface, cloth.plain)
                } else if (col == null && inside(q) && board.at(q) == Terrain.TRENCH && (low < 0 || Maps.isZoneTrench(board.featureAt(q)))) {
                    // SCENARIOS-10: the wall of a dug trench is revetted, boards held by posts down to the floor;
                    // SCENARIOS-11: so are the zone trench's banks toward its corridor, the rim's included (SCENARIOS-12: and the parapet's)
                    // SCENARIOS-20: a canal's are dressed stone
                    val (lining, tone) = if (board.featureAt(q)?.dress == Dress.CANAL) Surface.ASHLAR to 0x6E665C else Surface.REVETMENT to REVETMENT
                    b.skin(Surface.EARTH, lining, tone)
                    b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(tone, 0.9))
                    sideSkin()
                } else b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(worn?.color ?: sideRgb, 0.85))
                if (p in board.ladders && top - low > 1) {
                    b.named(Trim(Trim.Kind.LADDER, p, if (n.x != 0.0) (if (n.x > 0) 1 else 0) else (if (n.z > 0) 3 else 2))) { ladder(b, a, c, n, low, top) }
                    if (col != null) columnSkin(b, board, p, col.color) else sideSkin()
                }
            }

            b.tint = null
            // what stands on the cell, weathered (SCENARIOS-6); a piece that is one thing on several cells is drawn once, below
            val oh = board.obstacleAt(p).toDouble()
            if (col == null && oh > 0 && p !in over && p !in drawnWhole) { b.tint = grime(p); prop(b, board, p, g, oh); b.tint = null }
        }
        yield(null)
        if (place != null) torn(b, board, over, ::light)
        for (y in 0 until board.height) for (x in 0 until board.width) for ((dx, dy) in listOf(1 to 0, 0 to 1)) lintel(b, board, Pos(x, y), dx, dy, over)
        if (decks) for ((p, d) in board.decks) deck(b, board, p, d, over)
        for ((n, i) in TrenchDecor.of(board).withIndex()) b.named(Trim(Trim.Kind.TRENCH, i.cell, n)) { decor(b, board, i) }
        val loose = TableScatter.of(board)
        for ((n, i) in loose.flat.withIndex()) b.named(Trim(Trim.Kind.LITTER, Pos(i.x.toInt(), i.z.toInt()), n)) { flat(b, i, lit) }
        for (i in loose.sides) if (i.on !in over) b.named(i.trim) { upright(b, i) }
        // SCENARIOS-6, APP-201: each wrecked vehicle, cart and wreck, the fallen beams and the statues' figures
        if (place != null) for (f in board.features) if (f.dress == Dress.PILLBOX) leaning(b, board, f)
        // what leans on a piece goes with it: all of the thing, not only the part over that cell
        val bare = over.filter { board.obstacleAt(it) > 0 }
        val fell = if (bare.isEmpty()) emptySet() else loose.things.filter { t -> bare.any { t.reaches(it) } }.mapTo(HashSet()) { it.cells.first() }
        for (w in whole + loose.things.filter { it.cells.first() !in fell }) {
            if (!w.onPlinth) b.tint = grime(w.cells.first())
            b.skin(w.surface, w.surface, w.plain, turnTop = w.turned, turnSide = w.upright)
            fun part(i: WholePiece.Part) = when (i) {
                is WholePiece.Box -> b.box(i.x0, i.x1, i.y0, i.y1, i.z0, i.z1, i.rgb)
                is WholePiece.Slab -> b.slab(i.x0, i.z0, i.x1, i.z1, i.thick, i.y0, i.tops, i.rgb, i.deep)
                is WholePiece.Drum -> b.drum(i.x, i.z, i.r, i.y0, i.y1, i.rgb)
            }
            // APP-257: a thing that lies about goes whole, a dressed piece only the beam or the post that is in the way
            val trim = w.trim
            if (trim == null) w.parts.forEach(::part) else if (trim.kind == Trim.Kind.THING) b.named(trim) { w.parts.forEach(::part) }
            else for ((n, i) in w.parts.withIndex()) {
                val name = trim.copy(n = trim.n * 1000 + n); val roof = w.roof
                // over a slit or a door, and what stands on the roof
                if (roof == null || i.top > roof + 0.05 || i is WholePiece.Box && i.y0 > 1 && (i.y0 < WholePiece.EAVES || board.heightAt(Pos(((i.x0 + i.x1) / 2).toInt(), ((i.z0 + i.z1) / 2).toInt())) < roof)) b.named(name) { part(i) } else if (i !is WholePiece.Box || i.top <= roof) part(i)
                else b.lowered(name, roof) { low -> part(if (low) WholePiece.Box(i.x0, i.x1, i.z0, i.z1, i.y0, roof - 0.01, i.rgb) else i) }
            }
            b.tint = null
        }
        // each gun is two cells by two: the first cell left, row by row, is always one's top-left
        val left = board.guns.toMutableSet()
        while (left.isNotEmpty()) {
            val p = left.minWith(compareBy({ it.y }, { it.x }))
            left -= setOf(p, Pos(p.x + 1, p.y), Pos(p.x, p.y + 1), Pos(p.x + 1, p.y + 1))
            if (p in fired) b.tint = FIRED_TINT
            cannon(b, p.x + 1.0, p.y + 1.0, board.groundAt(p).toDouble(), p.x + 1 < board.width / 2f)
            b.tint = null
        }
        yield(b.build(glows))
    }

    /** SCENARIOS-15: one thing in a trench: a picture on the wall, leaning on it or flat on the floor, or a box or drum of pictures at most 1/2" high. */
    private fun decor(b: Builder, board: Board, i: TrenchDecor.Item) {
        val k = i.kind; val face = k.face; val top = k.top
        // the corridor side of the wall, seen from the corridor: `s` to the right along it, `o` out from it, `h` over the floor
        val right = V3(-i.wy.toDouble(), 0.0, i.wx.toDouble()); val left = right * -1.0; val out = V3(-i.wx.toDouble(), 0.0, -i.wy.toDouble())
        fun at(s: Double, o: Double, h: Double) = V3(i.x, i.floor + h, i.y) + right * s + out * o
        val half = TrenchDecor.inches(face?.w ?: top.w) / 2; val high = k.height
        val gap = TrenchDecor.GAP; val deep = TrenchDecor.inches(top.h)
        fun side(x: Double, w: Double, p: V3, q: V3, n: V3, shade: Double) {      // the box's side from floor corner p to q
            val rise = V3(0.0, high, 0.0)
            b.picture(Surface.DECOR_FACE, face!!.x + x, face.y.toDouble(), w, face.h.toDouble(), p + rise, q + rise, q, p, n, shade)
        }
        fun lid(half: Double, h: Double) = b.picture(Surface.DECOR_TOP, top.x.toDouble(), top.y.toDouble(), top.w.toDouble(), top.h.toDouble(),
            at(-half, gap, h), at(half, gap, h), at(half, gap + deep, h), at(-half, gap + deep, h), TableCamera.UP, 1.0)
        when (k.form) {
            TrenchDecor.Form.HUNG, TrenchDecor.Form.LEANING -> {
                val o = TrenchDecor.PROUD; val foot = if (k.form == TrenchDecor.Form.LEANING) k.foot else o
                // a sign's arrow points along the wall toward the middle of the table, never off it: its picture is mirrored where it would
                val away = k == TrenchDecor.Kind.SIGN && (V3(board.width / 2.0 - i.x, 0.0, board.height / 2.0 - i.y) dot right) < 0
                b.picture(Surface.DECOR_FACE, face!!.x.toDouble() + (if (away) face.w else 0), face.y.toDouble(), if (away) -face.w.toDouble() else face.w.toDouble(), face.h.toDouble(),
                    at(-half, o, high), at(half, o, high), at(half, foot, k.low), at(-half, foot, k.low),
                    (out * (high - k.low) + V3(0.0, foot - o, 0.0)).unit(), if (k == TrenchDecor.Kind.LANTERN) 1.4 else 1.0)
            }
            TrenchDecor.Form.FLAT -> lid(half, TrenchDecor.PROUD)
            TrenchDecor.Form.BOX -> {
                lid(half, high)
                side(0.0, face!!.w.toDouble(), at(-half, gap + deep, 0.0), at(half, gap + deep, 0.0), out, 0.9)
                side(0.0, top.h.toDouble(), at(half, gap + deep, 0.0), at(half, gap, 0.0), right, 0.75)
                side(0.0, top.h.toDouble(), at(-half, gap, 0.0), at(-half, gap + deep, 0.0), left, 0.75)
            }
            TrenchDecor.Form.DRUM -> {
                val r = deep / 2; val n = 8; val slice = 2 * r * sin(PI / n) * TrenchDecor.TILE / Surface.TILE_INCHES
                lid(r, high)
                fun rim(j: Double) = (2 * PI * j / n).let { at(r * cos(it), gap + r + r * sin(it), 0.0) }
                for (j in 0 until n) side(j * slice, slice, rim(j + 1.0), rim(j.toDouble()), (2 * PI * (j + 0.5) / n).let { right * cos(it) + out * sin(it) }, 0.85)
            }
        }
    }

    /**
     * SIM-25: a Grand Cannon gun battery, the same gun as on the 2D map: a stone plinth as wide as its 50mm base round ([cx], [cz]), a wooden carriage and a bronze
     * barrel that points to the enemy's edge ([right] or left).
     */
    private fun cannon(b: Builder, cx: Double, cz: Double, g: Double, right: Boolean) {
        val bronze = 0x8A5A2B; val brass = 0xC9A24B; val wood = 0x2A1D14
        val d = if (right) 1.0 else -1.0
        // a box from x0 to x1 along the barrel, counted from the middle towards the muzzle
        fun part(x0: Double, x1: Double, y0: Double, y1: Double, z: Double, half: Double, rgb: Int) =
            b.box(cx + minOf(d * x0, d * x1), cx + maxOf(d * x0, d * x1), g + y0, g + y1, cz + z - half, cz + z + half, rgb)
        // the round plinth, as three flat slabs
        b.skin(Surface.ASHLAR, Surface.ASHLAR, 0x5A5248)
        for ((w, h) in listOf(0.97 to 0.42, 0.72 to 0.72, 0.42 to 0.97)) b.box(cx - w, cx + w, g, g + 0.12, cz - h, cz + h, 0x4A4238)
        b.skin(Surface.PLANKS, Surface.PLANKS, 0x5E4428)
        for (s in listOf(-1.0, 1.0)) {
            part(-0.6, 0.45, 0.1, 0.72, s * 0.34, 0.08, wood)          // the carriage's cheeks
            part(-0.2, 0.3, 0.1, 0.62, s * 0.5, 0.07, 0x5E4428)        // and its wheels
        }
        b.skin(Surface.METAL, Surface.METAL, 0x4A4A3A)
        part(-0.65, 0.8, GUN_MUZZLE - 0.2, GUN_TOP - 0.02, 0.0, 0.2, bronze)
        part(-0.3, -0.18, GUN_MUZZLE - 0.22, GUN_TOP - 0.01, 0.0, 0.23, brass)
        part(0.76, 0.95, GUN_MUZZLE - 0.24, GUN_TOP, 0.0, 0.25, brass)
        part(-0.82, -0.65, GUN_MUZZLE - 0.08, GUN_MUZZLE + 0.08, 0.0, 0.08, bronze)
    }

    /**
     * MOVE-5: a wooden ladder against the face from `a` to `c` (its foot edge, facing `n`), from `low` to `top`: two rails over the middle of the face and a
     * rung every half inch, standing a little proud of it.
     */
    private fun ladder(b: Builder, a: V3, c: V3, n: V3, low: Double, top: Double) {
        val wood = 0x7A5634; val rung = 0x8E6A42
        b.skin(Surface.PLANKS, Surface.PLANKS, wood)
        val out0 = 0.01; val out1 = 0.07                      // how far in front of the face
        fun along(k: Double) = V3(a.x + (c.x - a.x) * k, 0.0, a.z + (c.z - a.z) * k)
        fun slab(k0: Double, k1: Double, y0: Double, y1: Double, rgb: Int) {
            val p0 = along(k0); val p1 = along(k1)
            val xs = listOf(p0.x, p1.x, p0.x + n.x * out0, p0.x + n.x * out1); val zs = listOf(p0.z, p1.z, p0.z + n.z * out0, p0.z + n.z * out1)
            // the slab spans k0..k1 along the face and out0..out1 out from it
            val x0 = if (n.x != 0.0) minOf(xs[2], xs[3]) else minOf(xs[0], xs[1]); val x1 = if (n.x != 0.0) maxOf(xs[2], xs[3]) else maxOf(xs[0], xs[1])
            val z0 = if (n.z != 0.0) minOf(zs[2], zs[3]) else minOf(zs[0], zs[1]); val z1 = if (n.z != 0.0) maxOf(zs[2], zs[3]) else maxOf(zs[0], zs[1])
            b.box(x0, x1, y0, y1, z0, z1, rgb)
        }
        slab(0.28, 0.34, low, top + 0.2, wood); slab(0.66, 0.72, low, top + 0.2, wood)
        var y = low + 0.4
        while (y < top) { slab(0.34, 0.66, y, y + 0.08, rung); y += 0.5 }
    }

    /**
     * SCENARIOS-6: a masonry wall cell: the thick wall itself ([body], a slab with a broken top) and on some cells of a straight run a buttress against one face, its top sloping down from three quarters of the wall's height. `along`: the line goes on
     * north or south of the cell; `across`: east or west.
     */
    private fun masonry(b: Builder, p: Pos, g: Double, oh: Double, ns: Boolean, along: Boolean, across: Boolean, j: Double, cast: Boolean, body: () -> Unit) {
        body()
        if (cast || along && across) return                     // a corner: the two arms are enough
        val x0 = p.x.toDouble(); val z0 = p.y.toDouble()
        val mid = if (ns) x0 + 0.5 else z0 + 0.5; val start = if (ns) z0 else x0
        // stones fallen from the broken top, at its foot on one side
        if (j < 0.55) {
            val side = if (hash(p, 8) > 0.5) 1.0 else -1.0
            b.slab(ns, start + 0.12 + 0.4 * j, start + 0.42 + 0.4 * j, mid + side * (MASONRY_THICK / 2 + 0.1), 0.18, g, listOf(g + 0.24, g + 0.08), 0x6E665C)
        }
        // a buttress on about one cell in four, on the side the hash picks
        if (j > 0.72) {
            val side = if (hash(p, 7) > 0.5) 1.0 else -1.0
            val c = start + 0.5
            b.slab(ns, c - 0.16, c + 0.16, mid + side * (MASONRY_THICK / 2 + 0.09), 0.18, g, listOf(g + oh * 0.75, g + oh * 0.55), 0x7E7466)
        }
    }

    /** SCENARIOS-18: how thick a lintel is; its underside is at least 2.6" up, over any model's head. */
    const val LINTEL = 0.3

    /**
     * SCENARIOS-18: the stone over the [Board.opening] beside [p], level with the lower of its two ends, so a door or a window reads as one. It is drawn only: the rules
     * see and move through the opening whatever the height, so a shot from high up can pass where the lintel is; nobody climbs up through it, so there is none where a ladder
     * goes up (MOVE-26, [Board.underLintel]).
     */
    private fun lintel(b: Builder, board: Board, p: Pos, dx: Int, dy: Int, over: Set<Pos>) {
        val cells = board.opening(p, dx, dy); if (cells.isEmpty() || board.laddered(cells)) return
        val end = cells.last().step(dx, dy)
        if (over.isNotEmpty() && (p in over || end in over || cells.any { it in over })) return
        val g = board.groundAt(p).toDouble(); val top = g + minOf(board.obstacleAt(p), board.obstacleAt(end)) + 0.03
        // it lies 0.2" into the wall at both ends and stands a little proud of its faces
        val x0 = if (dx != 0) p.x + 0.8 else p.x + 0.5; val z0 = if (dy != 0) p.y + 0.8 else p.y + 0.5
        val ruin = if (TableLook.inRuin(board, p)) TableLook.ruin(board, p) else null
        val name = Trim(Trim.Kind.LINTEL, p, dy)
        if (ruin != null) { b.named(name) { span(b, board, p, dx, dy, cells, g, top, ruin) }; return }
        b.tint = grime(p); b.skin(Surface.ASHLAR, Surface.ASHLAR, 0x8A8276, turnTop = dy != 0)
        b.named(name) { b.slab(x0, z0, x0 + dx * (cells.size + 0.4), z0 + dy * (cells.size + 0.4), MASONRY_THICK + 0.08, g, listOf(top, top), 0x8A8276, deep = LINTEL) }
        b.tint = null
    }

    // ---------- SCENARIOS-29: what a table with a setting has more of ----------
    /** A picture's place in its layer, on a flat face, in the direction [ux], [uz] along its upper edge from ([x], [z]). */
    private fun flat(b: Builder, i: TableGround.Flat, light: ((V3) -> Double)?) {
        val w = TrenchDecor.inches(i.rect.w) / 2; val h = TrenchDecor.inches(i.rect.h) / 2; val (ux, uz) = QUARTERS[i.turn]
        fun at(u: Double, v: Double) = V3(i.x + ux * u - uz * v, i.y + 0.012 + i.lift, i.z + uz * u + ux * v)
        b.picture(i.layer, i.rect.x.toDouble(), i.rect.y.toDouble(), i.rect.w.toDouble(), i.rect.h.toDouble(), at(-w, -h), at(w, -h), at(w, h), at(-w, h), TableCamera.UP, 1.05, light)
    }
    private val QUARTERS = listOf(1.0 to 0.0, 0.0 to 1.0, -1.0 to 0.0, 0.0 to -1.0)
    /** An upright picture, seen from both sides. */
    private fun upright(b: Builder, i: TableScatter.Side) {
        val along = V3(i.x1 - i.x0, 0.0, i.z1 - i.z0); val n = V3(along.z, 0.0, -along.x).unit(); val r = i.rect
        val a = V3(i.x0, i.y1, i.z0); val c = V3(i.x1, i.y1, i.z1); val d = V3(i.x1, i.y0, i.z1); val e = V3(i.x0, i.y0, i.z0)
        for (k in listOf(1.0, -1.0)) b.picture(Surface.SIDES, r.x.toDouble(), r.y.toDouble(), r.w.toDouble(), r.h.toDouble(), a, c, d, e, n * k, 0.95)
    }

    /** The torn edges where one ground meets another ([TableLook.fringes]). */
    private fun torn(b: Builder, board: Board, over: Set<Pos>, light: (V3) -> Double) {
        val deep = TrenchDecor.TILE / TableGround.ROWS.toDouble(); val px = TrenchDecor.TILE / Surface.TILE_INCHES
        for (f in TableLook.fringes(board)) {
            if (f.on in over && board.obstacleAt(f.on) > 0) continue       // a cell shown without what stands on it is bare ground
            val y = board.groundAt(f.on) + 0.004 + 0.002 * (if (f.dx != 0) (f.dx + 1) / 2 else 2 + (f.dy + 1) / 2)       // two that meet in a corner do not flicker
            val x0 = f.on.x + (if (f.dx > 0) 1.0 else 0.0); val z0 = f.on.y + (if (f.dy > 0) 1.0 else 0.0); val u = (if (f.dx != 0) f.on.y else f.on.x) * px
            val along = if (f.dx != 0) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0); val into = V3(-f.dx.toDouble(), 0.0, -f.dy.toDouble())
            val a = V3(x0, y, z0); val c = a + along
            b.named(Trim(Trim.Kind.FRINGE, f.on, if (f.dx != 0) (f.dx + 1) / 2 else 2 + (f.dy + 1) / 2)) { b.picture(f.layer, u, f.row * deep + 0.6, px, deep - 1, a, c, c + into * f.deep, a + into * f.deep, TableCamera.UP, 1.0, light) }
        }
    }

    /** How high bag [k] of the two on a cell's lip lies: at most 0.1", so that it does not hide what the rules see over the lip (APP-250). */
    private fun lipBag(p: Pos, k: Int): Double = 0.07 + 0.015 * hash(p, 80 + k) + (if (hash(p, 90 + k) > 0.6) 0.015 else 0.0)

    /**
     * The upper part of a bank or a trench's wall, from [a] to [c] on cell [p], down to [q]: its ground hangs torn over the edge; a lined one ([lined]) has posts proud of
     * its lining and, on stretches, bags on its lip, low ones: they give no more cover than the bank itself. APP-250: nothing on the lip stands more than 0.1" over it.
     */
    private fun bank(b: Builder, board: Board, place: TableLook.Place, p: Pos, q: Pos, n: V3, a: V3, c: V3, low: Double, top: Double, lined: Boolean) {
        val px = TrenchDecor.TILE / Surface.TILE_INCHES; val deep = TrenchDecor.TILE / TableGround.ROWS.toDouble()
        val ns = n.x != 0.0; val along = if (ns) p.y else p.x; val line = (if (ns) p.x else p.y) * 2 + (if (n.x + n.z > 0) 1 else 0)
        val way = if (ns) (if (n.x > 0) 1 else 0) else (if (n.z > 0) 3 else 2)
        TableLook.edge(place, groundSurface(board, p).first, line)?.let { (layer, row) -> b.named(Trim(Trim.Kind.HEM, p, way)) {
            val hang = minOf(if (lined) 0.36 else 0.62, (top - low) * 0.8); val o = n * 0.012
            b.picture(layer, along * px, row * deep + 0.6, px, deep - 1, V3(a.x, top + 0.004, a.z) + o, V3(c.x, top + 0.004, c.z) + o, V3(c.x, top - hang, c.z) + o * 2.0, V3(a.x, top - hang, a.z) + o * 2.0, n, 0.9, null)
        } }
        if (!lined || top - low < 1.5) return
        if (along % 2 == 0) b.named(Trim(Trim.Kind.POST, p, way)) {
            // a post a little out of true, its head over the lip
            val at = (if (ns) a.z else a.x) + 0.12 + 0.2 * hash(p, 71); val head = top + 0.03 + 0.07 * hash(p, 72); val o = if (n.x + n.z > 0) 1.0 else -1.0; val edge = if (ns) a.x else a.z
            b.skin(Surface.PLANKS, Surface.PLANKS, 0x7A5A34, turnSide = true)
            if (ns) b.box(minOf(edge, edge + o * 0.09), maxOf(edge, edge + o * 0.09), low, head, at, at + 0.12, place.facing.post) else b.box(at, at + 0.12, low, head, minOf(edge, edge + o * 0.09), maxOf(edge, edge + o * 0.09), place.facing.post)
        }
        val free = board.obstacleAt(p) == 0 && p !in board.ladders && board.deckOver(p) == null && board.at(p) != Terrain.WALL || board.isRim(p)
        if (free && TableLook.noise(along + 0.5, line * 5.0, 2.6, 73) > 0.42) b.named(Trim(Trim.Kind.BAGS, p, way)) {
            val mid = (if (ns) a.x else a.z) - (if (n.x + n.z > 0) 0.2 else -0.2); val s = (if (ns) a.z else a.x)
            b.skin(Surface.SANDBAGS_TOP, Surface.SANDBAGS, 0x9A8862, turnTop = ns)
            // two bags to an inch, one here and there on the others, some split
            for (k in 0 until 2) { val h = lipBag(p, k); val w = hash(p, 84 + k) * 0.05
                b.pillow(ns, s + k / 2.0, s + (k + 1) / 2.0, mid + w - 0.025, 0.29, top, h, 0x8A7A5A, k == 0, k == 1) }
        } else if (free && hash(p, 75) > 0.45) b.named(Trim(Trim.Kind.LUMP, p, way)) {
            // where no bags lie the lip is lumps of thrown-up earth, no two alike
            val mid = (if (ns) a.x else a.z) - (if (n.x + n.z > 0) 0.24 else -0.24); val s = (if (ns) a.z else a.x) + 0.3 * hash(p, 76)
            b.skin(groundSurface(board, p).first, groundSurface(board, p).first, place.a.plain); b.pillow(ns, s, s + 0.45 + 0.4 * hash(p, 77), mid, 0.42, top, 0.05 + 0.05 * hash(p, 78), place.a.plain)
        }
    }

    /**
     * SCENARIOS-29: earth that ran down the wall between [a] and [c] and lies at its foot, a low skirt of it, higher here and gone there: no way up, and no cover. None
     * where someone walks in the bottom of a trench, or by a ladder.
     */
    private fun skirt(b: Builder, board: Board, place: TableLook.Place, p: Pos, q: Pos, n: V3, a: V3, c: V3, low: Double, top: Double) {
        if (top - low < 1 || p in board.ladders || q in board.ladders || board.obstacleAt(q) > 0 || board.at(q) == Terrain.WALL || board.at(q) == Terrain.TRENCH || board.isRim(q)) return
        val ns = n.x != 0.0; val along = if (ns) p.y else p.x; val line = (if (ns) p.x else p.y) * 2 + (if (n.x + n.z > 0) 1 else 0)
        fun high(at: Double) = ((TableLook.noise(at, line * 7.0, 1.7, 65) - 0.3) * (if (top - low > 1) 1.25 else 0.7)).coerceIn(0.0, 0.48)
        b.skin(place.a.surface, Surface.EARTH_SIDE, place.a.plain)
        b.named(Trim(Trim.Kind.SKIRT, p, if (ns) (if (n.x > 0) 1 else 0) else (if (n.z > 0) 3 else 2))) { for (k in 0..1) {
            val h0 = high(along + k * 0.5); val h1 = high(along + (k + 1) * 0.5); if (h0 + h1 < 0.06) continue
            fun v(t: Double, y: Double, o: Double) = V3(a.x + (c.x - a.x) * t, low + y, a.z + (c.z - a.z) * t) + n * o
            b.quad(v(k * 0.5, h0, 0.015), v((k + 1) * 0.5, h1, 0.015), v((k + 1) * 0.5, 0.012, 0.06 + h1 * 0.75), v(k * 0.5, 0.012, 0.06 + h0 * 0.75), (n + TableCamera.UP).unit(), linear(place.earth, 1.5)) { q3 -> TableLook.light(q3.x, q3.z) }
        } }
    }

    /** SCENARIOS-29: whether [p] is dressed stone of a fort the guns broke open. */
    private fun shelled(board: Board, p: Pos): Boolean = board.setting == Setting.STONE_DUST && board.featureAt(p)?.dress == Dress.STONEWORK

    /** A shell's hole in a wall: its middle [at] along the wall and [y] up, how far it reaches, and whether brick or earth shows in it. */
    private class Hit(val at: Double, val y: Double, val r: Double, val brick: Boolean)
    private fun hits(line: Int, low: Double, top: Double, from: Int): List<Hit> = (from / 3 - 1..from / 3 + 1).mapNotNull { k ->
        if (TableLook.hash(k, line, 201) < 0.12) null
        else Hit(k * 3 + 0.4 + 2.2 * TableLook.hash(k, line, 202), low + 1.3 + (top - low - 2.0) * TableLook.hash(k, line, 203), 0.5 + 0.85 * TableLook.hash(k, line, 204), TableLook.hash(k, line, 205) > 0.35)
    }

    /**
     * SCENARIOS-29: a face of a fort's wall after the bombardment: holes where shells struck, a hand deep, the brick lining or the earth fill bare in them; soot over them,
     * moss and damp at the foot, blocks fallen below and the coping gone in places. Nowhere a way up or through, and the top stays where the rules have it.
     */
    private fun battered(b: Builder, board: Board, place: TableLook.Place, p: Pos, q: Pos, n: V3, a: V3, c: V3, low: Double, top: Double) {
        val ns = n.x != 0.0; val along = if (ns) p.y else p.x; val line = (if (ns) p.x else p.y) * 2 + (if (n.x + n.z > 0) 1 else 0); val deep = 0.22
        fun goesOn(k: Int): Boolean { val u = if (ns) p.step(0, k) else p.step(k, 0); val w = if (ns) q.step(0, k) else q.step(k, 0); return board.inBounds(u) && board.inBounds(w) && board.groundAt(u) == board.groundAt(p) && shelled(board, u) && board.groundAt(w) < board.groundAt(p) }
        val before = goesOn(-1); val after = goesOn(1); val hits = if (p in board.ladders) emptyList() else hits(line, low, top, along)
        /** The hole at [s] along the wall: from where to where it is open, in courses of a brick; null where the wall stands. */
        fun hole(s: Double): Triple<Double, Double, Hit>? {
            if (s < along && !before || s > along + 1 && !after || s - along < 0.25 && !before || along + 1 - s < 0.25 && !after) return null
            val u = floor(s).toInt().let { if (ns) Pos(p.x, it) else Pos(it, p.y) }; if (u in board.ladders) return null
            val h = hits.filter { kotlin.math.abs(it.at - s) < it.r }.maxByOrNull { it.r - kotlin.math.abs(it.at - s) } ?: return null
            val half = kotlin.math.sqrt(h.r * h.r - (h.at - s) * (h.at - s)); val i = floor(s * 4).toInt()
            fun course(y: Double) = floor(y * 5 + 0.5) / 5
            val lo = maxOf(low + 0.5, course(h.y - half * (0.7 + 0.5 * TableLook.hash(i, line, 206)))); val hi = minOf(top - 0.3, course(h.y + half * (0.8 + 0.5 * TableLook.hash(i, line, 207))))
            return if (hi - lo < 0.25) null else Triple(lo, hi, h)
        }
        fun v(s: Double, y: Double, o: Double = 0.0) = (if (ns) V3(a.x, y, s) else V3(s, y, a.z)) + n * o
        fun tone(s: Double, y: Double): Double {
            val soot = hits.maxOfOrNull { h -> val dx = (s - h.at) / (h.r + 0.45); val dy = (y - h.y - 0.35) / (h.r + (if (y > h.y) 1.3 else 0.5)); (1 - dx * dx - dy * dy).coerceIn(0.0, 1.0) } ?: 0.0
            return (0.8 + 0.3 * TableLook.noise(s, y + line * 9, 1.7, 208)) * (1 - 0.78 * soot) * (if (y < low + 0.01) 0.7 else 1.0)
        }
        val stone = 0x7A7268; val light: (V3) -> Double = { w -> tone(if (ns) w.z else w.x, w.y) }
        fun wall(s0: Double, s1: Double, y0: Double, y1: Double) {
            if (y1 - y0 < 0.01) return
            // damp and moss climb from the foot, here more and there less
            val damp = low + 0.5 + 0.9 * TableLook.noise(s0, line * 3.0, 1.5, 209); val green = TableLook.noise(s0, line * 5.0, 2.2, 210) > 0.42
            b.skin(Surface.EARTH, Surface.ASHLAR, stone)
            if (green && y0 < damp && y1 > damp) { b.quad(v(s0, y0), v(s1, y0), v(s1, damp), v(s0, damp), n, linear(0x64644C), light); b.quad(v(s0, damp), v(s1, damp), v(s1, y1), v(s0, y1), n, linear(stone, 0.95), light) }
            else { val m = if (y1 - y0 > 2.4) (y0 + y1) / 2 else y1; b.quad(v(s0, y0), v(s1, y0), v(s1, m), v(s0, m), n, linear(stone, 0.95), light); if (m < y1) b.quad(v(s0, m), v(s1, m), v(s1, y1), v(s0, y1), n, linear(stone, 0.95), light) }
        }
        val holes = List(6) { hole(along + (it - 0.5) / 4) }
        if (holes.subList(1, 5).all { it == null }) for (k in 0..1) wall(along + k * 0.5, along + (k + 1) * 0.5, low, top)
        else for (k in 0..3) {
            val s0 = along + k / 4.0; val s1 = s0 + 0.25; val h = holes[k + 1]
            if (h == null) { wall(s0, s1, low, top); continue }
            val (lo, hi, hit) = h; wall(s0, s1, low, lo); wall(s0, s1, hi, top)
            if (hit.brick) b.skin(Surface.RUBBLE, Surface.BRICK, 0x6E4A3C) else b.skin(Surface.RUBBLE, Surface.EARTH_SIDE, 0x4A3E30)
            val fill = if (hit.brick) 0x7E4E3C else place.earth
            b.quad(v(s0, lo, -deep), v(s1, lo, -deep), v(s1, hi, -deep), v(s0, hi, -deep), n, linear(fill)) { w -> if (w.y > hi - 0.01) 0.25 else 0.7 }
            b.skin(Surface.STONERUBBLE, Surface.STONERUBBLE, 0x7C7260); b.quad(v(s0, lo), v(s1, lo), v(s1, lo, -deep), v(s0, lo, -deep), TableCamera.UP, linear(0x7C7260, 0.9))
            // the broken ends of the courses beside it
            for ((s, m, way) in listOf(Triple(s0, holes[k], 1.0), Triple(s1, holes[k + 2], -1.0))) for ((y0, y1) in if (m == null) listOf(lo to hi) else listOf(lo to minOf(hi, m.first), maxOf(lo, m.second) to hi)) if (y1 - y0 > 0.01)
                b.quad(v(s, y0), v(s, y0, -deep), v(s, y1, -deep), v(s, y1), if (ns) V3(0.0, 0.0, way) else V3(way, 0.0, 0.0), linear(0x7C7260, 0.62))
        }
        val way = if (ns) (if (n.x > 0) 1 else 0) else (if (n.z > 0) 3 else 2)
        // the coping: stones along the lip, some gone where a shell struck near it
        val open = board.obstacleAt(p) == 0 && p !in board.ladders
        if (open) for (k in 0..1) {
            val s = along + k * 0.5; if (hits.any { it.y + it.r > top - 0.7 && kotlin.math.abs(it.at - s - 0.25) < it.r + 0.2 } || TableLook.hash((s * 2).toInt(), line, 211) < 0.3) continue
            val h = 0.07 + 0.13 * TableLook.hash((s * 2).toInt(), line, 212); val mid = (if (ns) a.x else a.z) - (n.x + n.z) * 0.15
            b.named(Trim(Trim.Kind.COPING, p, way * 2 + k)) { b.skin(Surface.ASHLAR, Surface.ASHLAR, stone, turnTop = ns); b.slab(ns, s + 0.02, s + 0.48, mid, 0.26, top, listOf(top + h, top + h * 0.85), 0x8A8172) }
        }
        // what fell lies below, low and loose
        if (q in board.ladders || board.obstacleAt(q) > 0 || board.at(q) != Terrain.OPEN || board.isRim(q)) return
        val near = hits.any { it.at > along - 0.6 && it.at < along + 1.6 }
        for (k in 0 until if (near) 4 else 1) {
            if (TableLook.hash(along * 5 + k, line, 213) > (if (near) 0.8 else 0.4)) continue
            val s = along + 0.15 + 0.7 * TableLook.hash(along * 5 + k, line, 214); val o = 0.22 + 0.5 * TableLook.hash(along * 5 + k, line, 215); val z = 0.12 + 0.14 * TableLook.hash(along * 5 + k, line, 216); val t = 6.28 * TableLook.hash(along * 5 + k, line, 217); val m = v(s, 0.0, o)
            if (k % 3 == 2) b.skin(Surface.BRICK, Surface.BRICK, 0x6E4A3C) else b.skin(Surface.ASHLAR, Surface.ASHLAR, stone)
            b.named(Trim(Trim.Kind.CHIPS, p, 10 + way * 4 + k)) { b.slab(m.x - z * cos(t), m.z - z * sin(t), m.x + z * cos(t), m.z + z * sin(t), z * 1.5, low, listOf(low + z * 1.7, low + z * 1.1), if (k % 3 == 2) 0x74483A else 0x857C6D) }
        }
    }

    /** SCENARIOS-29: a heap of loose ground, seven-sided and no two alike: [r] inches across its foot from the middle, [h] high. */
    private fun mound(b: Builder, cx: Double, cz: Double, r: Double, y: Double, h: Double, rgb: Int, p: Pos, salt: Int) {
        b.round(cx, cz, r * 0.6, y, y + h * 0.9, 7)
        val sides = 7; val turn = hash(p, salt) * 6.28; val lean = r * 0.22; val lx = cos(turn) * lean; val lz = sin(turn) * lean
        fun at(i: Int, k: Double, up: Double, off: Double) = (2 * PI * (i % sides) / sides + turn).let { t -> val w = r * k * (0.8 + 0.36 * hash(p, salt + 1 + i % sides)); V3(cx + w * cos(t) + lx * off, y + up * (0.9 + 0.2 * hash(p, salt + 9 + i % sides)), cz + w * sin(t) + lz * off) }
        for (i in 0 until sides) {
            val m = 2 * PI * (i + 0.5) / sides + turn; val out = V3(cos(m), 0.0, sin(m))
            b.quad(at(i, 1.0, 0.0, 0.0), at(i + 1, 1.0, 0.0, 0.0), at(i + 1, 0.6, h * 0.42, 0.5), at(i, 0.6, h * 0.42, 0.5), (out + TableCamera.UP).unit(), linear(rgb, 0.84)) { v -> if (v.y < y + 0.01) 0.7 else 1.0 }
            b.quad(at(i, 0.6, h * 0.42, 0.5), at(i + 1, 0.6, h * 0.42, 0.5), at(i + 1, 0.24, h * 0.86, 1.0), at(i, 0.24, h * 0.86, 1.0), (out + TableCamera.UP * 0.8).unit(), linear(rgb, 0.95))
            val peak = V3(cx + lx, y + h, cz + lz); b.quad(at(i, 0.24, h * 0.86, 1.0), at(i + 1, 0.24, h * 0.86, 1.0), peak, peak, TableCamera.UP, linear(rgb, 1.03))
        }
    }

    /**
     * SCENARIOS-29: the lip of a mine's crater on cell [p]: what came down where it fell. Heaps broad or steep, of chalk or of the dark soil over it, slabs of chalk on end,
     * and out of them the timbers and iron of the trench that stood here. Each cell has something as high as the Cover it gives.
     */
    private fun upheaval(b: Builder, place: TableLook.Place, p: Pos, g: Double, high: Double) {
        val cx = p.x + 0.5; val cz = p.y + 0.5; val kind = hash(p, 220); val dark = TableLook.noise(cx, cz, 2.3, 221) > 0.5; val turn = hash(p, 222) * 6.28
        val main = if (dark) place.b else place.a; val other = if (dark) place.a else place.b
        fun skin(c: TableLook.Cloth) = b.skin(c.surface, c.surface, c.plain)
        val sx = cos(turn) * 0.24; val sz = sin(turn) * 0.24
        // one bank under them all, so the heaps are of a piece; the highest is 1.27 times what the rules say (APP-257)
        b.lowered(Trim(Trim.Kind.WALLTOP, p), g + high) { low -> val oh = if (low) high * 0.78 else high; skin(place.b); mound(b, cx, cz, 0.92, g, oh * 0.34, place.b.plain, p, 270)
        when {
            kind < 0.4 -> { skin(main); mound(b, cx, cz, 0.8, g, oh * (1.0 + 0.16 * hash(p, 223)), main.plain, p, 230); if (hash(p, 224) > 0.4) { skin(other); mound(b, cx + sx * 1.5, cz + sz * 1.5, 0.3, g, oh * 0.42, other.plain, p, 250) } }
            kind < 0.72 -> { skin(main); mound(b, cx - sx, cz - sz, 0.66, g, oh * 1.04, main.plain, p, 230); skin(other); mound(b, cx + sx * 1.2, cz + sz * 1.2, 0.56, g, oh * (0.5 + 0.25 * hash(p, 225)), other.plain, p, 250) }
            else -> {
                // slabs of the bed itself, thrown up on end, in a low heap
                skin(place.b); mound(b, cx, cz, 0.62, g, oh * 0.42, place.b.plain, p, 230); b.skin(Surface.CHALK, Surface.CHALK, 0xA8A292)
                for (k in 0..2) { val t = turn + k * 1.9; val r = 0.2; val x = cx + r * cos(t); val z = cz + r * sin(t); val w = 0.2 + 0.1 * hash(p, 226 + k); val h = oh * listOf(1.06, 0.78, 0.6)[k]; b.slab(x - w * sin(t), z + w * cos(t), x + w * sin(t), z - w * cos(t), 0.17 + 0.08 * k, g, listOf(g + h * 0.72, g + h, g + h * 0.8), 0xA49C88) }
            }
        } }
        // buried in it: a beam or two aslant, a sheet of trench iron
        val find = hash(p, 227); val t = turn + 1.1
        if (find < 0.42) b.named(Trim(Trim.Kind.CHIPS, p, 30)) {
            b.skin(Surface.PLANKS, Surface.PLANKS, 0x7A5A34)
            b.slab(cx - 0.5 * cos(t), cz - 0.5 * sin(t), cx + 0.62 * cos(t), cz + 0.62 * sin(t), 0.14, g, listOf(g + high * 0.35, g + high * (1.1 + 0.35 * hash(p, 228))), 0x5A452E, 0.14)
            if (find < 0.2) b.slab(cx + 0.45 * sin(t), cz - 0.45 * cos(t), cx - 0.4 * sin(t), cz + 0.4 * cos(t), 0.12, g, listOf(g + high * 0.3, g + high * 0.95), 0x463524, 0.12)
        } else if (find > 0.76) b.named(Trim(Trim.Kind.CHIPS, p, 30)) {
            b.skin(Surface.CORRUGATED, Surface.CORRUGATED, 0x6A5C4E)
            b.slab(cx - 0.42 * cos(t), cz - 0.42 * sin(t), cx + 0.4 * cos(t), cz + 0.4 * sin(t), 0.05, g, listOf(g + high * 0.8, g + high * 1.28, g + high * 1.12), 0x74624F)
        }
    }

    /**
     * SCENARIOS-29: the outer walls of a pillbox, leaning in under the lip of its roof: as wide as its footprint at the ground, [LEAN] inches less at the top. The slits and
     * the doors are cut where the rules have them.
     */
    private fun leaning(b: Builder, board: Board, f: TerrainFeature) {
        val cells = f.cells.filter { it.up == 0 }.map { it.flat }.toSet(); val x0 = cells.minOf { it.x }; val x1 = cells.maxOf { it.x } + 1; val z0 = cells.minOf { it.y }; val z1 = cells.maxOf { it.y } + 1; val roof = 2.8
        b.skin(Surface.CONCRETE, Surface.CONCRETE, CONCRETE)
        fun lean(y: Double) = WholePiece.LEAN * y / roof
        for (p in cells) for ((dx, dy) in SIDES4) {
            if (p.step(dx, dy) in cells) continue
            val ns = dx != 0; val n = V3(dx.toDouble(), 0.12, dy.toDouble()).unit(); val s0 = (if (ns) p.y else p.x).toDouble(); val lo = if (ns) z0 else x0; val hi = if (ns) z1 else x1
            /** The wall's face [s] along it and [y] up; it leans in at the corners too. [inner] is where the wall behind it stands. */
            fun v(s: Double, y: Double, inner: Boolean = false): V3 {
                val k = if (inner) WholePiece.LEAN else lean(y); val at = s.coerceIn(lo + lean(y), hi - lean(y))
                return if (ns) V3(if (dx > 0) x1 - k else x0 + k, y, at) else V3(at, y, if (dy > 0) z1 - k else z0 + k)
            }
            fun face(y0: Double, y1: Double) = b.quad(v(s0, y0), v(s0 + 1, y0), v(s0 + 1, y1), v(s0, y1), n, linear(CONCRETE)) { q -> if (q.y < 0.01) 0.66 else 1.0 }
            val ob = board.obstacleAt(p)
            val sill = ob.toDouble(); val head = if (ob > 0) WholePiece.SLIT else 2.6
            // the shell between the leaning face and the wall behind it
            val out = 0.3; val mid = if (ns) (if (dx > 0) x1 - out else x0 + out) else if (dy > 0) z1 - out else z0 + out; val foot = if (ob >= 3) 0.0 else head
            if (ns) b.solid(mid, s0, mid, s0 + 1, 0.2, foot, foot, roof, roof) else b.solid(s0, mid, s0 + 1, mid, 0.2, foot, foot, roof, roof)
            if (ob >= 3) { face(0.0, 1.4); face(1.4, roof); continue }
            if (ob > 0) { face(0.0, sill); b.quad(v(s0, sill), v(s0 + 1, sill), v(s0 + 1, sill, true), v(s0, sill, true), TableCamera.UP, linear(CONCRETE)) }
            b.named(Trim(Trim.Kind.LINTEL, p, 4 + dx + 2 * dy)) { face(head, roof); b.quad(v(s0, head), v(s0 + 1, head), v(s0 + 1, head, true), v(s0, head, true), V3(0.0, -1.0, 0.0), linear(CONCRETE, 0.5)) }
            for ((s, side) in listOf(s0 to 1.0, s0 + 1 to -1.0)) b.quad(v(s, sill), v(s, sill, true), v(s, head, true), v(s, head), if (ns) V3(0.0, 0.0, side) else V3(side, 0.0, 0.0), linear(CONCRETE, 0.7))
        }
    }
    private val SIDES4 = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    /** A tree the shells left: a trunk that leans and tapers, torn off in long splinters, its roots in the ground and a stub or two of its boughs. */
    private fun shattered(b: Builder, cx: Double, cz: Double, g: Double, oh: Double, p: Pos) {
        val sides = 6; val lean = 0.13; val la = 6.28 * hash(p, 160); val turn = 6.28 * hash(p, 161)
        b.skin(Surface.BARK, Surface.BARK, 0x4A3D30)
        val rings = listOf(0.0 to 0.34, 0.16 to 0.24, 0.76 to 0.18)
        (lean * 0.45).let { b.round(cx + it * cos(la), cz + it * sin(la), 0.2, g, g + oh * 0.95, sides) }
        fun at(i: Int, y: Double, r: Double) = (2 * PI * i / sides + turn).let { V3(cx + r * cos(it) + lean * y * cos(la), g + oh * y, cz + r * sin(it) + lean * y * sin(la)) }
        for ((k, ring) in rings.withIndex()) if (k + 1 < rings.size) { val (y0, r0) = ring; val (y1, r1) = rings[k + 1]
            for (i in 0 until sides) { val m = 2 * PI * (i + 0.5) / sides + turn; b.quad(at(i, y0, r0), at(i + 1, y0, r0), at(i + 1, y1, r1), at(i, y1, r1), V3(cos(m), 0.0, sin(m)), linear(0x4A3D30, if (k == 0) 0.75 else 1.0)) } }
        // the splinters: each side of the trunk ends in a point of its own height, pale wood within
        for (i in 0 until sides) { val m = 2 * PI * (i + 0.5) / sides + turn; val tip = 0.8 + 0.2 * (if (i == (hash(p, 162) * 6.9).toInt()) 1.0 else hash(p, 163 + i) * 0.8); val out = V3(cos(m), 0.0, sin(m))
            val a = at(i, 0.76, 0.18); val c = at(i + 1, 0.76, 0.18); val t = V3((a.x + c.x) / 2, g + oh * tip, (a.z + c.z) / 2)
            b.quad(a, c, t, t, out, linear(0x4A3D30)); b.quad(a, c, t, t, out * -1.0, linear(0x9A845E)) }
        for (i in 0..3) { val m = turn + i * 1.57 + hash(p, 170 + i); b.slab(cx + 0.2 * cos(m), cz + 0.2 * sin(m), cx + 0.48 * cos(m), cz + 0.48 * sin(m), 0.13, g, listOf(g + 0.3, g + 0.04), 0x40352A) }
        for (i in 0..1) if (hash(p, 174 + i) > 0.35) { val m = turn + 2.0 + i * 2.6; val y = g + oh * (0.42 + 0.2 * i); val k = lean * (0.42 + 0.2 * i); val x = cx + k * cos(la); val z = cz + k * sin(la)
            // a bough ends over its own cell, not in what stands beside the trunk
            fun room(way: Double, off: Double) = if (abs(way) < 1e-6) 1.0 else (0.44 - off * (if (way > 0) 1 else -1)) / abs(way)
            val far = minOf(0.55, room(cos(m), x - cx), room(sin(m), z - cz))
            b.slab(x + 0.12 * cos(m), z + 0.12 * sin(m), x + far * cos(m), z + far * sin(m), 0.09, g, listOf(y, y + 0.32), 0x4A3D30, deep = 0.1) }
    }

    /** SCENARIOS-33: how high a shop's timber front stands, its fascia included ([Surface.SHOPFRONT]). */
    private const val SHOP = 2.17

    /** A wall of a ruin as its builders made it and the shells left it: a skyline in courses, tallest at its corners, stones at its foot, the marks of its kind. */
    private fun ruined(b: Builder, board: Board, p: Pos, g: Double, oh: Double, r: TableLook.Ruin) {
        val cx = p.x + 0.5; val cz = p.y + 0.5; val t = MASONRY_THICK; val half = t / 2
        val n = mate(board, p, 0, -1); val s = mate(board, p, 0, 1); val w = mate(board, p, -1, 0); val e = mate(board, p, 1, 0)
        val corner = (n || s) && (w || e); val whole = holdsLintel(board, p); val f = board.featureAt(p); val tall = oh > 1.0
        // SCENARIOS-33: a real place has many houses, so their walls end at the height the rules give or a little under: a model seen over a wall shows over it
        val paved = TableLook.of(board)?.paving?.isNotEmpty() == true
        var level = false          // APP-257: no higher than the rules say
        /** The wall's top [at] inches along the line. */
        fun top(ns: Boolean, at: Double): Double {
            val line = if (ns) p.x else p.y + 100
            var d = TableLook.skyline(r, oh, line, at) - (if (paved && tall) r.course else 0.0)
            if (corner && tall) d = maxOf(d, 0.0) + r.course; if (whole) d = maxOf(d, 0.05)
            // it comes down in steps to a loose end, never so low that it looks like a way through
            val a0 = if (ns) p.y else p.x; val before = if (ns) n else w; val after = if (ns) s else e
            if (tall && !corner && !whole) { val loose = minOf(if (before) 9.0 else at - a0, if (after) 9.0 else a0 + 1 - at); if (loose < 0.75) d = minOf(d, 0.0) - oh * 0.2 * (1 - loose / 0.75) }
            return g + oh + (if (paved || level) minOf(d, -0.03) else d)
        }
        fun arm(ns: Boolean, from: Double, to: Double) {
            val mid = if (ns) cx else cz; val steps = maxOf(1, ((to - from) * 4 + 0.5).toInt()); val each = (to - from) / steps
            val h = List(steps) { top(ns, from + (it + 0.5) * each) }
            val face = linear(r.hue, 0.86); val cap = linear(r.rubble.plain, 1.05)
            fun v(at: Double, y: Double, o: Double) = if (ns) V3(mid + o, y, at) else V3(at, y, mid + o)
            val out = if (ns) V3(1.0, 0.0, 0.0) else V3(0.0, 0.0, 1.0); val fwd = if (ns) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0)
            val burnt = r === TableLook.FORT
            // smoke went up the walls of a fort that burned; a works' are black with years of it
            val smoke = if (burnt) 0.72 else if (board.setting == Setting.WORKS) 0.5 else 0.0
            val dirt: (V3) -> Double = { q -> (if (q.y < g + 0.01) 0.62 else 1.0) * (if (smoke > 0 && q.y > g + 0.5) 1 - smoke * ((TableLook.noise(q.x, q.z, 2.6, 218) - 0.36) * 3).coerceIn(0.0, 1.0) else 1.0) }
            /** Whether the room lies on that side: a fort's walls are stone outside and brick within. */
            fun within(o: Double): Boolean { val k = o.toInt(); if (corner) return if (ns) (if (k > 0) e else w) else (if (k > 0) s else n); val q = if (ns) p.step(k, 0) else p.step(0, k); return board.inBounds(q) && board.featureAt(q) === f && board.obstacleAt(q) == 0 }
            var k = -1
            while (k + 1 < steps) {
                val first = k + 1; k = first; while (k + 1 < steps && h[k + 1] == h[first]) k++       // a stretch of one height is one face
                val x0 = from + first * each; val x1 = from + (k + 1) * each
                if (ns) b.solid(mid, x0, mid, x1, t, g, g, h[k], h[k]) else b.solid(x0, mid, x1, mid, t, g, g, h[k], h[k])
                b.skin(r.rubble.surface, r.wall.surface, r.rubble.plain, turnTop = ns)
                b.quad(v(x0, h[k], -half), v(x1, h[k], -half), v(x1, h[k], half), v(x0, h[k], half), TableCamera.UP, cap)
                b.skin(r.rubble.surface, r.wall.surface, r.wall.plain)
                for (o in listOf(-1.0, 1.0)) {
                    val brick = burnt && within(o); if (brick) b.skin(r.rubble.surface, Surface.BRICK, 0x6E4A3C)
                    // SCENARIOS-33: a shop's timber front on the street side of some of its walls
                    val front = if (r.shop && tall && !corner && !within(o) && minOf(h[k], g + 9) > g + SHOP + 0.3 && TableLook.noise(from, mid * 3.0, 2.4, 330) > 0.36) g + SHOP else g
                    if (front > g) { b.skin(r.rubble.surface, Surface.SHOPFRONT, 0x46483A); b.quad(v(x0, g, o * half), v(x1, g, o * half), v(x1, front, o * half), v(x0, front, o * half), out * o, linear(r.front, 0.9), dirt); b.skin(r.rubble.surface, r.wall.surface, r.wall.plain) }
                    b.quad(v(x0, front, o * half), v(x1, front, o * half), v(x1, h[k], o * half), v(x0, h[k], o * half), out * o, if (brick) linear(0x7A4E3E, 0.9) else face, dirt)
                    if (brick) b.skin(r.rubble.surface, r.wall.surface, r.wall.plain)
                }
                if (k + 1 < steps && h[k] != h[k + 1]) { val up = h[k] > h[k + 1]; b.quad(v(x1, minOf(h[k], h[k + 1]), -half), v(x1, minOf(h[k], h[k + 1]), half), v(x1, maxOf(h[k], h[k + 1]), half), v(x1, maxOf(h[k], h[k + 1]), -half), fwd * (if (up) 1.0 else -1.0), face) }
            }
            b.quad(v(from, g, -half), v(from, g, half), v(from, h.first(), half), v(from, h.first(), -half), fwd * -1.0, face, dirt)
            b.quad(v(to, g, -half), v(to, g, half), v(to, h.last(), half), v(to, h.last(), -half), fwd, face, dirt)
        }
        val ns = if (n || s) true else if (w || e) false else board.runsNorthSouth(p)
        b.lowered(Trim(Trim.Kind.WALLTOP, p), g + oh) { low -> level = low; if (corner) {
            arm(true, if (n) p.y.toDouble() else cz - half, if (s) p.y + 1.0 else cz + half)
            if (w) arm(false, p.x.toDouble(), cx - half); if (e) arm(false, cx + half, p.x + 1.0)
        } else if (ns) arm(true, p.y.toDouble(), p.y + 1.0) else arm(false, p.x.toDouble(), p.x + 1.0) }

        // stones and bricks at its foot, more under a loose end
        val loose = !corner && !(if (ns) n && s else w && e)
        b.skin(r.rubble.surface, r.wall.surface, r.rubble.plain)
        for (k in 0 until if (loose) 6 else 3) {
            if (hash(p, 100 + k) > 0.72) continue
            val a = -0.42 + 0.84 * hash(p, 110 + k); val o = (half + 0.03 + 0.12 * hash(p, 120 + k)) * (if (hash(p, 130 + k) > 0.5) 1 else -1); val z = 0.07 + 0.1 * hash(p, 140 + k)
            val x = if (ns) cx + o else cx + a; val y = if (ns) cz + a else cz + o
            b.named(Trim(Trim.Kind.CHIPS, p, k)) { b.slab(x - z, y - z * (hash(p, 150 + k) - 0.5), x + z, y + z * (hash(p, 150 + k) - 0.5), z * 1.5, g, listOf(g + z * 1.5, g + z * 1.05), if (r.paint != null) r.rubble.plain else r.wall.plain) }
        }
        if (!tall || corner) { if (corner && r.roof != null && oh >= 3) b.named(Trim(Trim.Kind.ROOF, p)) { roof(b, board, p, g + oh, if (w) -1 else 1, if (n) -1 else 1, r) }; return }
        val a0 = if (ns) p.y else p.x; val mid = if (ns) cx else cz
        if (r.piers && a0 % 3 == 0 && !loose) {
            // piers up the wall; a church's step back toward the top
            b.skin(r.wall.surface, r.wall.surface, r.wall.plain)
            for (o in listOf(-1.0, 1.0)) { b.slab(ns, a0 + 0.32, a0 + 0.68, mid + o * (half + 0.06), 0.12, g, listOf(g + oh * 0.8, g + oh * 0.74), shaded(r.hue, 1.08)); b.slab(ns, a0 + 0.3, a0 + 0.7, mid + o * (half + 0.09), 0.18, g, listOf(g + oh * 0.36, g + oh * 0.3), r.hue) }
        }
        if (r.chimney && f != null && p == chimney(board, f.cells)) b.named(Trim(Trim.Kind.CHIMNEY, p)) {
            val high = g + oh + 0.75; b.skin(Surface.BRICK, Surface.BRICK, 0x7C5142)
            b.box(cx - 0.36, cx + 0.36, g, high, cz - 0.36, cz + 0.36, 0x6E4A3C); b.box(cx - 0.42, cx + 0.42, high - 0.22, high - 0.08, cz - 0.42, cz + 0.42, 0x7E5646)
            b.box(cx - 0.2, cx - 0.02, high, high + 0.16, cz - 0.12, cz + 0.1, 0x5A3A2C)
        }
    }

    /** Where the chimney of the house on [cells] stands: in a tall stretch of its wall, away from corners and openings. */
    private fun chimney(board: Board, cells: Set<Pos>): Pos? = cells.filter { p -> p.up == 0 && board.lookAt(p) == Look.MASONRY && board.obstacleAt(p) >= 3 && !holdsLintel(board, p) &&
        (mate(board, p, 0, -1) && mate(board, p, 0, 1)) != (mate(board, p, -1, 0) && mate(board, p, 1, 0)) }.maxWithOrNull(compareBy({ board.obstacleAt(it) }, { hash(it, 75) }))

    /** What is left of a roof over the corner [p] of a house, the room lying toward [dx], [dy]: rafters rising inward from the wall at [y], some of its tiles still on them. All of it is over a model's head. */
    private fun roof(b: Builder, board: Board, p: Pos, y: Double, dx: Int, dy: Int, r: TableLook.Ruin) {
        if (hash(p, 76) < 0.3 || (0..2).any { i -> (0..2).any { k -> board.deckOver(Pos(p.x + dx * i, p.y + dy * k)) != null } }) return
        // the rafters lie on the wall that runs along x and rise away from it
        val x = p.x + 0.5; val z = p.y + 0.5; val rise = 0.55; val back = 0.45
        fun slope(x0: Double, wide: Double, from: Double, to: Double, up: Double, deep: Double, rgb: Int) =
            b.slab(x0, z - dy * from, x0, z + dy * to, wide, y - 0.6, listOf(y + up - from * rise, y + up + to * rise), rgb, deep = deep)
        b.skin(Surface.PLANKS, Surface.PLANKS, 0x7A5A34)
        for (k in 0..3) slope(x + dx * (0.05 + k * 0.5), 0.09, back, 1.0 + 0.7 * hash(p, 77 + k), 0.12, 0.1, 0x3E2E20)
        b.slab(x - dx * 0.2, z + dy * 0.55, x + dx * 1.7, z + dy * 0.55, 0.08, y, listOf(y + 0.5, y + 0.46), 0x3E2E20, deep = 0.08)
        val roof = r.roof ?: return; b.skin(roof.surface, roof.surface, roof.plain)
        for (k in 0..3) { val far = listOf(1.05, 0.8, 0.45, 0.1)[k] * (0.7 + 0.5 * hash(p, 85 + k)); if (far > 0.12) slope(x + dx * (0.02 + k * 0.36), 0.36, back + 0.08, far, 0.2, 0.05, shaded(roof.plain, 0.92 + 0.12 * hash(p, 86 + k))) }
    }

    /** What spans a door or a window of a ruin: a timber beam in a house, else an arch of its stone, and in a works the stubs of its bars. All over a model's head but the bars' tips. */
    private fun span(b: Builder, board: Board, p: Pos, dx: Int, dy: Int, cells: List<Pos>, g: Double, top: Double, r: TableLook.Ruin) {
        val x0 = if (dx != 0) p.x + 0.8 else p.x + 0.5; val z0 = if (dy != 0) p.y + 0.8 else p.y + 0.5; val long = cells.size + 0.4
        fun at(k0: Double, k1: Double, thick: Double, tops: List<Double>, rgb: Int, deep: Double) = b.slab(x0 + dx * k0, z0 + dy * k0, x0 + dx * k1, z0 + dy * k1, thick, g, tops, rgb, deep = deep)
        if (r.timber) { b.skin(Surface.PLANKS, Surface.PLANKS, 0x7A5A34); at(-0.1, long + 0.1, MASONRY_THICK + 0.1, listOf(top, top - 0.05), 0x5E4830, 0.26) }
        else { b.skin(r.wall.surface, r.wall.surface, r.wall.plain, turnTop = dy != 0); at(0.0, long, MASONRY_THICK + 0.06, listOf(top, top), shaded(r.wall.plain, 1.1), LINTEL) }
        val open = cells.size.toDouble()
        if (r.arches && top - g > 2.9) for (k in listOf(0.0, 1.0)) {
            // the haunches of the arch, in the upper corners of the opening
            fun haunch(wide: Double, down: Double) { val a = 0.2 + (if (k == 0.0) 0.0 else open - wide); at(a, a + wide, MASONRY_THICK - 0.04, listOf(top - LINTEL + 0.02, top - LINTEL + 0.02), r.wall.plain, down) }
            val room = top - LINTEL + 0.02 - g - 2.52          // nothing lower than a head, over an opening in a 3" wall too
            haunch(0.14 * open, minOf(0.5, room)); haunch(0.26 * open, minOf(0.26, room * 0.6))
        }
        if (r.bars && board.obstacleAt(cells.first()) == 1) {
            val rect = TableScatter.BARS; val h = 0.9; val y = top - LINTEL; val w = TrenchDecor.inches(rect.w)
            upright(b, TableScatter.Side(TrenchDecor.Rect(rect.x, rect.y, minOf(rect.w, (rect.w * open / w).toInt()), rect.h), x0 + dx * 0.2, z0 + dy * 0.2, x0 + dx * (0.2 + open), z0 + dy * (0.2 + open), y - h, y))
        }
    }

    /** SCENARIOS-18: whether the wall cell [p] holds a lintel on some side: it then stands whole, with no steps down toward the opening. */
    private fun holdsLintel(board: Board, p: Pos): Boolean = SIDES.any { (dx, dy) -> board.opening(p, dx, dy).isNotEmpty() }
    private val SIDES = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

    /** APP-234: the wood of a barrel's staves and the iron of its hoops. */
    private const val STAVES = 0x7A4A2C
    private const val IRON = 0x4A4A3A

    /** MOVE-17: the timber of a deck's planks and posts. */
    private const val PLANKS = 0x7D6444
    private const val POST = 0x5A452E
    /** SCENARIOS-18: how thick the beam under a floor that rests on a wall is. */
    private const val BEAM = 0.18
    /**
     * MOVE-17: the deck on cell [p]: planks laid across its run, an edge where it ends, its underside, a post down to the ground at its outer sides where one holds
     * it up (none where the wall under it reaches it), the ladder on a side it can be climbed from, and the rail or sandbags on it. It is part of the terrain
     * mesh, so APP-50's see-through cut opens it over a model under it. SCENARIOS-18: a side along a masonry wall as high as its underside rests on that wall: no
     * post on that cell, the boards go on to the wall's face, and a beam under them, across the whole floor, is let into it.
     */
    private fun deck(b: Builder, board: Board, p: Pos, d: Deck, over: Set<Pos>) {
        fun below(q: Pos) = if (q in over) board.groundAt(q).toDouble() else drawnTop(board, q)
        val top = d.h.toDouble(); val low = d.low
        val x0 = p.x.toDouble(); val x1 = x0 + 1; val z0 = p.y.toDouble(); val z1 = z0 + 1
        fun joins(dx: Int, dy: Int) = board.decks[p.step(dx, dy)]?.h == d.h
        // SCENARIOS-16: a walkway at most 2" wide that is longer north to south runs that way at its full width too (a catwalk or bridge turned a quarter)
        val walk = board.featureAt(p)?.cells?.filter { it.up == p.up }.orEmpty()
        val turned = walk.isNotEmpty() && (walk.maxOf { it.x } - walk.minOf { it.x }).let { wide -> wide <= 1 && walk.maxOf { it.y } - walk.minOf { it.y } > wide }
        val ns = turned || (joins(0, -1) || joins(0, 1)) && !(joins(-1, 0) || joins(1, 0))
        // whether the deck on [q] rests on a masonry wall that runs along its side `dx`, `dy`
        fun rests(q: Pos, dx: Int, dy: Int): Boolean = q.flat.step(dx, dy).let { w -> board.inBounds(w) && w !in over && board.lookAt(w) == Look.MASONRY && board.heightAt(w) >= low &&
            (mate(board, w, dy, dx) || mate(board, w, -dy, -dx)) }
        val reach = (1 - MASONRY_THICK) / 2
        fun toWall(dx: Int, dy: Int) = if (!joins(dx, dy) && rests(p, dx, dy)) reach else 0.0
        val ax = x0 - toWall(-1, 0); val bx = x1 + toWall(1, 0); val az = z0 - toWall(0, -1); val bz = z1 + toWall(0, 1)
        if (cast(board, p) && d.ob == 0 && TableLook.of(board) != null) for ((dx, dy) in SIDES) if (!joins(dx, dy) && hash(p, 91 + dx + 2 * dy) > 0.42) b.named(Trim(Trim.Kind.BAGS, p, 4 + dx + 2 * dy)) {
            // SCENARIOS-29: bags on the edge of a pillbox's roof, as low as those on a trench's lip
            b.skin(Surface.SANDBAGS_TOP, Surface.SANDBAGS, 0x9A8862, turnTop = dx != 0)
            for (k in 0 until 2) { val h = lipBag(p, k); val s = (if (dx != 0) z0 else x0) + k / 2.0
                b.pillow(dx != 0, s, s + 0.5, (if (dx != 0) x0 else z0) + 0.5 + (dx + dy) * 0.3, 0.29, top, h, 0x8A7A5A) }
        }
        val boards = deckSurface(board, p); val tone = if (boards == Surface.CONCRETE) CONCRETE else PLANKS
        val body = if (d.solid > 0) dressedSide(board.featureAt(p)?.dress, TableLook.of(board)) else null          // SCENARIOS-25: the sides of a wagon on a bridge
        b.tint = grime(p)
        b.skin(boards, boards, tone, turnTop = !ns)
        b.quad(V3(ax, top, az), V3(bx, top, az), V3(bx, top, bz), V3(ax, top, bz), TableCamera.UP, linear(tone, if (d.t == Terrain.DIFFICULT) 0.7 else 1.0))
        b.quad(V3(ax, low, az), V3(bx, low, az), V3(bx, low, bz), V3(ax, low, bz), V3(0.0, -1.0, 0.0), linear(tone, 0.45))
        // the beam: down the column of the floor when a wall stands at an end of it, else along the row
        fun wallAlong(dx: Int, dy: Int): Boolean { var q = p; while (board.decks[q.step(dx, dy)]?.h == d.h) q = q.step(dx, dy); return rests(q, dx, dy) }
        val down = wallAlong(0, -1) || wallAlong(0, 1)
        if (down || wallAlong(-1, 0) || wallAlong(1, 0)) {
            b.skin(boards, boards, tone)
            // from inside the wall, or the edge of the cell
            fun box(x0: Double, x1: Double, z0: Double, z1: Double) {
                b.box(x0, x1, low - BEAM, low, z0, z1, POST)
                b.quad(V3(x0, low - BEAM, z0), V3(x1, low - BEAM, z0), V3(x1, low - BEAM, z1), V3(x0, low - BEAM, z1), V3(0.0, -1.0, 0.0), linear(POST, 0.6))
            }
            val inWall = 0.1; fun into(at: Double, edge: Double) = if (at < edge) at - inWall else if (at > edge) at + inWall else at
            if (down) box(x0 + 0.5 - BEAM / 2, x0 + 0.5 + BEAM / 2, into(az, z0), into(bz, z1)) else box(into(ax, x0), into(bx, x1), z0 + 0.5 - BEAM / 2, z0 + 0.5 + BEAM / 2)
        }
        val ground = below(p.flat); val half = 0.08
        var ladder = p in board.ladders
        // a cell that rests on a wall needs no post on its open sides either: the wall and the beam carry it
        val held = SIDES.any { (dx, dy) -> !joins(dx, dy) && rests(p, dx, dy) }; var posts = d.post && !held && ground < low - 1e-9
        val sides = listOf(
            Triple(p.step(-1, 0), V3(-1.0, 0.0, 0.0), V3(x0, 0.0, z0) to V3(x0, 0.0, z1)), Triple(p.step(1, 0), V3(1.0, 0.0, 0.0), V3(x1, 0.0, z0) to V3(x1, 0.0, z1)),
            Triple(p.step(0, -1), V3(0.0, 0.0, -1.0), V3(x0, 0.0, z0) to V3(x1, 0.0, z0)), Triple(p.step(0, 1), V3(0.0, 0.0, 1.0), V3(x0, 0.0, z1) to V3(x1, 0.0, z1)))
        // the ladder goes up the end of the walkway, not its long side
        for ((s, n, e) in if (turned) sides.takeLast(2) + sides.take(2) else sides) {
            val dx = n.x.toInt(); val dy = n.z.toInt()
            b.skin(boards, boards, tone)
            fun edge(a: V3, c: V3) = b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(body?.color ?: tone, if (body != null) 1.0 else 0.65))
            if (board.decks[s]?.h == d.h) {
                // the end of the boards that reach a wall, where the next cell's do not
                if (dx != 0) { if (az < z0 && !rests(s, 0, -1)) edge(V3(e.first.x, 0.0, az), V3(e.first.x, 0.0, z0)); if (bz > z1 && !rests(s, 0, 1)) edge(V3(e.first.x, 0.0, z1), V3(e.first.x, 0.0, bz)) }
                else { if (ax < x0 && !rests(s, -1, 0)) edge(V3(ax, 0.0, e.first.z), V3(x0, 0.0, e.first.z)); if (bx > x1 && !rests(s, 1, 0)) edge(V3(x1, 0.0, e.first.z), V3(bx, 0.0, e.first.z)) }
                continue
            }
            val (a, c) = e
            if (dx != 0) (if (dx < 0) ax else bx).let { edge(V3(it, 0.0, az), V3(it, 0.0, bz)) } else (if (dy < 0) az else bz).let { edge(V3(ax, 0.0, it), V3(bx, 0.0, it)) }
            if (rests(p, dx, dy)) continue
            val side = s.flat
            fun foot() = board.decks[s]?.takeIf { it.h < d.h }?.h?.toDouble() ?: below(side)       // SCENARIOS-25: down to the bridge, not to the ground under it
            if (ladder && board.inBounds(side) && top - foot() > 1) { b.named(Trim(Trim.Kind.LADDER, p)) { ladder(b, a, c, n, foot(), top) }; ladder = false }
            if (d.post && !held && ground < low - 1e-9) {
                val cx = (a.x + c.x) / 2 - n.x * half * 1.5; val cz = (a.z + c.z) / 2 - n.z * half * 1.5
                b.skin(boards, boards, tone, turnSide = true)
                b.named(Trim(Trim.Kind.POST, p, 4 + (dx + 1) + 3 * (dy + 1))) { b.box(cx - half, cx + half, ground, low, cz - half, cz + half, POST) }; posts = false
            }
        }
        if (posts) b.named(Trim(Trim.Kind.POST, p, 8)) { b.box(x0 + 0.5 - half, x0 + 0.5 + half, ground, low, z0 + 0.5 - half, z0 + 0.5 + half, POST) }
        if (d.ob > 0 && p !in over) prop(b, board, p, top, d.ob.toDouble())
        b.tint = null
    }

    /** APP-171: the looks whose boards or staves stand upright. */
    private val UPRIGHT = setOf(Look.BARREL, Look.PLANKS)

    /** APP-171: what a prop is made of: its top, its sides and the plain colour the textures stand for ([Builder.skin]). */
    private fun skinOf(look: Look): Triple<Surface, Surface, Int> = when (look) {
        Look.BARREL -> Triple(Surface.PLANKS, Surface.PLANKS, STAVES)
        Look.CRATES, Look.CRATE_STACK, Look.PLANKS, Look.FENCE, Look.BUNKS -> Triple(Surface.PLANKS, Surface.PLANKS, 0x7A5A34)
        Look.BEAMS, Look.CART, Look.WAGON -> Triple(Surface.PLANKS, Surface.PLANKS, 0x6A4C2C)
        Look.ROCKS -> Triple(Surface.ROCK, Surface.ROCK_SIDE, 0x6A655C)
        Look.DEBRIS -> Triple(Surface.RUBBLE, Surface.RUBBLE, 0x5E5246)
        Look.HEDGE -> Triple(Surface.HEDGE, Surface.HEDGE, 0x2F4424)
        Look.SANDBAGS -> Triple(Surface.SANDBAGS_TOP, Surface.SANDBAGS, 0x9A8862)
        Look.STONE_WALL -> Triple(Surface.ASHLAR, Surface.ASHLAR, 0x7A7268)
        Look.MASONRY -> Triple(Surface.RUBBLE, Surface.BRICK, 0x8A7F70)
        Look.PILLAR -> Triple(Surface.ASHLAR, Surface.ASHLAR, 0x8A8276)
        Look.TRUNK -> Triple(Surface.PLANKS, Surface.PLANKS, 0x7A5A34)
        Look.TANK_TRAP -> Triple(Surface.METAL, Surface.METAL, 0x4A4A3A)
        Look.LEDGE -> Triple(Surface.ASHLAR, Surface.ASHLAR, 0x857C70)
        Look.AMMO, Look.SHELLS, Look.TANK, Look.TRUCK, Look.GUN, Look.WRECK, Look.BOILER -> Triple(Surface.METAL, Surface.METAL, 0x4A4A3A)
        Look.NONE -> Triple(Surface.RUBBLE, Surface.RUBBLE, 0x6A5E50)
    }

    /** SCENARIOS-29: the same for what stands on cell [p]: a pillbox's walls are concrete, a crater's lip is torn earth. */
    private fun skinAt(board: Board, p: Pos): Triple<Surface, Surface, Int> = when {
        cast(board, p) && board.lookAt(p) == Look.MASONRY -> Triple(Surface.CONCRETE, Surface.CONCRETE, CONCRETE)
        board.featureAt(p)?.dress == Dress.CRATER -> Triple(Surface.CHURNED, Surface.EARTH_SIDE, 0x5E5246)
        else -> skinOf(board.lookAt(p))
    }
    /** SCENARIOS-29: whether [p] is part of a pillbox, cast in one piece: no broken tops, no fallen stones, no boards. */
    private fun cast(board: Board, p: Pos): Boolean = board.featureAt(p)?.dress == Dress.PILLBOX
    /** What the deck on [p] is laid with, for the 2D map too. */
    fun deckSurface(board: Board, p: Pos): Surface = if (cast(board, p)) Surface.CONCRETE else Surface.PLANKS

    /** The next cell of the same line, `dx`, `dy` from [p] ([Board.lineGoesOn]). */
    private fun mate(board: Board, p: Pos, dx: Int, dy: Int): Boolean = board.lineGoesOn(p, dx, dy)

    /**
     * APP-234: whether the wall on cell [p] is drawn with a broken top; every other cell of a wall has a level one. Broken cells come in stretches of one to
     * three along the wall, only where it [mayBreak]. At a loose end the wall is broken as far as its steps down.
     */
    internal fun brokenTop(board: Board, p: Pos): Boolean {
        if (!mayBreak(board, p)) return false
        val ns = mate(board, p, 0, -1) || mate(board, p, 0, 1)
        // the line is cut into lengths of four cells, the first of each always whole, so no stretch runs into the next
        val line = if (ns) Pos(p.x, 0) else Pos(0, p.y); val at = (if (ns) p.y else p.x) + (hash(line, if (ns) 21 else 22) * 3.99).toInt()
        val cut = if (ns) Pos(p.x, at / 4) else Pos(at / 4, p.y); val salt = if (ns) 23 else 26
        if (hash(cut, salt) > BROKEN) return false
        val long = 1 + (hash(cut, salt + 1) * 2.99).toInt(); val from = 1 + (hash(cut, salt + 2) * (3.99 - long)).toInt()
        return at % 4 in from until from + long
    }
    /** How many of the four-cell lengths of a wall have a broken stretch in them. */
    private const val BROKEN = 0.9

    /** APP-234: a cell of a wall that can have a [brokenTop]: not a corner, a wall of one cell, the sill of a window or the end that holds a [lintel]. */
    internal fun mayBreak(board: Board, p: Pos): Boolean {
        if (!board.inBounds(p) || board.obstacleAt(p) == 0 || board.lookAt(p).let { it != Look.MASONRY && it != Look.STONE_WALL } || cast(board, p)) return false
        val ns = mate(board, p, 0, -1) || mate(board, p, 0, 1); val ew = mate(board, p, -1, 0) || mate(board, p, 1, 0)
        if (ns == ew || holdsLintel(board, p)) return false
        // the sill of a window: the cells beyond both ends of its row are higher
        val h = board.heightAt(p)
        fun higherBeyond(side: Int): Boolean {
            val dx = if (ns) 0 else side; val dy = if (ns) side else 0; var q = p
            while (mate(board, q, dx, dy)) { q = q.step(dx, dy); if (board.heightAt(q) != h) return board.heightAt(q) > h }
            return false
        }
        return !(higherBeyond(-1) && higherBeyond(1))
    }

    /** SCENARIOS-31: a grave as high as the Cover it gives, facing west and east: a round-topped stone, a cross or a stone broken by splinters ([kind], 0 to 1), its slab and earth before it. */
    private fun headstone(b: Builder, cx: Double, cz: Double, g: Double, oh: Double, kind: Double) {
        val pale = 0x9A917C; val dark = 0x7E7662; val at = cx - 0.3
        b.skin(Surface.LIMESTONE, Surface.LIMESTONE, pale)
        b.box(at - 0.14, at + 0.14, g, g + 0.14, cz - 0.42, cz + 0.42, dark)
        if (kind < 0.4) b.slab(true, cz - 0.36, cz + 0.36, at, 0.16, g, listOf(oh * 0.8, oh * 0.95, oh, oh * 0.95, oh * 0.8).map { g + it }, pale)
        else if (kind < 0.75) {
            b.slab(true, cz - 0.1, cz + 0.1, at, 0.16, g, listOf(g + oh, g + oh), pale)
            b.box(at - 0.075, at + 0.075, g + oh * 0.58, g + oh * 0.76, cz - 0.34, cz + 0.34, pale)
        } else b.slab(true, cz - 0.36, cz + 0.36, at, 0.16, g, listOf(oh * 0.86, oh, oh * 0.6, oh * 0.68, oh * 0.42).map { g + it }, dark)
        b.box(cx - 0.12, cx + 0.44, g, g + 0.09, cz - 0.3, cz + 0.3, dark)
    }

    /** The prop on a cover or sight-blocking cell, by its look; `g` is the ground under it and `oh` its height. */
    private fun prop(b: Builder, board: Board, p: Pos, g: Double, oh: Double) {
        val x0 = p.x.toDouble(); val z0 = p.y.toDouble()
        val cx = x0 + 0.5; val cz = z0 + 0.5
        val ns = board.runsNorthSouth(p)
        val j = hash(p, 2)
        // the same line going on into the next cell
        val n = mate(board, p, 0, -1); val s = mate(board, p, 0, 1); val w = mate(board, p, -1, 0); val e = mate(board, p, 1, 0)
        val corners = board.cornersJoined(p)
        /**
         * SCENARIOS-3: a hedge, as a slab `t` thick (thinner than its cell) with a broken top: it dips by about `dip` of its height and
         * falls away at a loose end. Where the line turns, an arm goes from the middle of the cell to each side it goes on to.
         * APP-201: and a slanting one to each corner where it goes on in the cell beyond that corner only (a curve).
         */
        fun run(t: Double, dip: Double, rgb: Int) {
            val low = g + oh * (1 - dip); val end = g + oh * (1 - 2 * dip); val mid = g + oh * (1 - dip * (1.1 + 0.3 * j)); val rest = g + oh * (1 - dip * 0.3 * j)
            fun arm(north: Boolean, from: Double, to: Double, loose0: Boolean, loose1: Boolean) =
                b.slab(north, from, to, if (north) cx else cz, t, g, listOf(if (loose0) end else low, g + oh, mid, rest, if (loose1) end else low), rgb)
            if ((n || s) && (w || e)) {
                if (n) arm(true, z0, cz + t / 2, false, false)
                if (s) arm(true, cz - t / 2, z0 + 1, false, false)
                if (w) arm(false, x0, cx + t / 2, false, false)
                if (e) arm(false, cx - t / 2, x0 + 1, false, false)
            } else if (corners.isEmpty() || n || s || w || e) { if (ns) arm(true, z0, z0 + 1, !n, !s) else arm(false, x0, x0 + 1, !w, !e) }
            // the end of a curve reaches back across its cell, any other arm just past the middle
            val alone = corners.size == 1 && !(n || s || w || e); val back = if (alone) 0.3 else t / 4
            for ((dx, dy) in corners) b.slab(cx - dx * back, cz - dy * back, cx + dx * 0.5, cz + dy * 0.5, t, g, listOf(if (alone) end else rest, g + oh, mid, low), rgb)
        }
        /**
         * APP-234: a wall or sandbags, `t` thick, squared: its top is level from edge to edge, so a line of one height has one straight top and cells of
         * different heights meet in an upright step. A loose end comes down in `steps` steps `step` high and `wide` long. A [brokenTop] cell dips, by about
         * `dip` of its height at most, between edges level with its whole neighbours'. Turns and curves as in [run].
         */
        fun squared(t: Double, rgb: Int, step: Double, wide: Double, steps: Int, dip: Double = 0.0) {
            val top = g + oh
            // a level top is dressed like the wall's face; rubble shows only where it is broken
            if (board.lookAt(p) == Look.MASONRY) skinAt(board, p).let { (_, side, c) -> b.skin(side, side, c, turnTop = ns) }
            fun level(north: Boolean, from: Double, to: Double, h: Double) = b.slab(north, from, to, if (north) cx else cz, t, g, listOf(h, h), rgb)
            // `count` steps down at the loose end `at`, whose wall lies toward `into` (1 or -1)
            fun stairs(north: Boolean, at: Double, into: Int, count: Int) {
                for (k in 0 until count) (at + into * k * wide).let { level(north, minOf(it, it + into * wide), maxOf(it, it + into * wide), top - (count - k) * step) }
            }
            fun slope(from: Double, to: Double, tops: List<Double>) = b.slab(ns, from, to, if (ns) cx else cz, t, g, tops, rgb)
            // from `from` to `to` along the line; `steps0` and `steps1` steps down at its ends
            fun arm(north: Boolean, from: Double, to: Double, steps0: Int = 0, steps1: Int = 0) {
                stairs(north, from, 1, steps0); stairs(north, to, -1, steps1); level(north, from + steps0 * wide, to - steps1 * wide, top)
            }
            if ((n || s) && (w || e)) {
                arm(true, if (n) z0 else cz - t / 2, if (s) z0 + 1 else cz + t / 2)
                if (w) arm(false, x0, cx - t / 2)
                if (e) arm(false, cx + t / 2, x0 + 1)
            } else if (brokenTop(board, p)) {
                skinOf(board.lookAt(p)).let { (over, side, c) -> b.skin(over, side, c, turnTop = ns) }
                val (q0, q1) = if (ns) p.step(0, -1) to p.step(0, 1) else p.step(-1, 0) to p.step(1, 0)
                val from = if (ns) z0 else x0; val loose0 = !(if (ns) n else w); val loose1 = !(if (ns) s else e); val ends = steps * wide
                fun edge(q: Pos) = if (brokenTop(board, q) && board.heightAt(q) == board.heightAt(p)) top - oh * dip * 0.6 else top
                val deep = top - oh * dip * (0.7 + 0.3 * j)
                if (loose0) { stairs(ns, from, 1, steps); slope(from + ends, from + 1, listOf(top, deep, edge(q1))) }
                else if (loose1) { stairs(ns, from + 1, -1, steps); slope(from, from + 1 - ends, listOf(edge(q0), deep, top)) }
                else slope(from, from + 1, listOf(edge(q0)) + listOf(top, deep, top - oh * dip * 0.3 * j).let { if (hash(p, 9) > 0.5) it else it.reversed() } + edge(q1))
            } else if (corners.isEmpty() || n || s || w || e) {
                // toward a curve the arm ends just past the middle, where the slanting one takes over
                fun curve(side: Int) = corners.any { (dx, dy) -> (if (ns) dy else dx) == side }
                fun end(joined: Boolean, side: Int) = if (joined || curve(side) || board.opening(p, if (ns) 0 else side, if (ns) side else 0).isNotEmpty()) 0 else steps
                val from = if (ns) z0 else x0; val before = if (ns) n else w; val after = if (ns) s else e
                val lo = if (!before && curve(-1)) 0.5 - t / 2 else 0.0; val hi = if (!after && curve(1)) 0.5 + t / 2 else 1.0
                arm(ns, from + lo, from + hi, end(before, -1), end(after, 1))
            }
            val alone = corners.size == 1 && !(n || s || w || e)
            for ((dx, dy) in corners) {
                fun part(k0: Double, k1: Double, h: Double) = b.slab(cx + dx * k0, cz + dy * k0, cx + dx * k1, cz + dy * k1, t, g, listOf(h, h), rgb)
                if (alone) { part(-0.3, -0.05, top - step); part(-0.05, 0.5, top) } else part(-t / 4, 0.5, top)
            }
        }
        // a box whose top slopes down to `k` of its height
        fun tilted(ax: Double, bx: Double, az: Double, bz: Double, y0: Double, y1: Double, k: Double, rgb: Int) =
            b.slab(false, ax, bx, (az + bz) / 2, bz - az, y0, listOf(y1, y0 + (y1 - y0) * k), rgb)
        skinAt(board, p).let { (t, s0, c) -> b.skin(t, s0, c, turnTop = ns, turnSide = board.lookAt(p) in UPRIGHT) }
        when (board.lookAt(p)) {
            Look.BARREL -> {
                // one barrel to an inch of height, each one on another a little askew; beside some a small one, or one on its side
                val count = maxOf(1, oh.toInt()); val each = oh / count; val mx = cx - 0.12; val mz = cz - 0.12
                for (i in 0 until count) (0.035 * (i % 2)).let { b.barrel(V3(mx + it, g + i * each, mz - it), TableCamera.UP, each, 0.33, if (i % 2 == 0) 0x7A4A2C else 0x6B3A22) }
                if (j > 0.83) b.barrel(V3(cx + 0.25, g, cz + 0.25), TableCamera.UP, 0.5, 0.18, 0x4F5A4A)
                else if (j > 0.66) sqrt(0.5).let { d -> b.barrel(V3(cx + 0.25 - 0.17 * d, g + 0.16, cz + 0.25 + 0.17 * d), V3(d, 0.0, -d), 0.34, 0.16, 0x6B3A22, bothEnds = true) }
            }
            Look.CRATES -> {
                tilted(cx - 0.44, cx + 0.12, cz - 0.4, cz + 0.16, g, g + oh * 0.55, 0.8, 0x7A5A34)      // lids askew: crossed, not stood on
                tilted(cx - 0.1, cx + 0.44, cz - 0.08, cz + 0.44, g, g + oh, 0.88, 0x8A6A3E)
            }
            Look.CRATE_STACK -> {
                b.box(cx - 0.42, cx + 0.42, g, g + oh * 0.5, cz - 0.42, cz + 0.42, 0x7A5A34)
                b.box(cx - 0.42, cx + 0.42, g + oh * 0.5, g + oh, cz - 0.42, cz + 0.42, 0x8A6A3E) // flat top over the whole cell: models stand on it (MOVE-7)
            }
            Look.ROCKS -> {
                b.box(cx - 0.42, cx + 0.05, g, g + oh * (0.7 + 0.3 * j), cz - 0.35, cz + 0.1, 0x6A655C)
                b.box(cx - 0.05, cx + 0.4, g, g + oh * 0.6, cz - 0.05, cz + 0.42, 0x5A564F)
                b.box(cx + 0.05, cx + 0.35, g, g + oh * 0.35, cz - 0.4, cz - 0.15, 0x77716A)
            }
            Look.DEBRIS -> if (board.featureAt(p)?.dress == Dress.CRATER && board.setting == Setting.CHALK) upheaval(b, TableLook.of(board)!!, p, g, oh)
            else if (TableLook.of(board) != null) {
                // SCENARIOS-29: clods or stones heaped on each other, one of them as high as the Cover it gives: a great crater's lip of earth, else what the ruins here are made of
                val place = TableLook.of(board)!!; val heap = if (board.featureAt(p)?.dress == Dress.CRATER) place.a else place.ruin.rubble; b.skin(heap.surface, heap.surface, heap.plain); val at = 0.2 * j - 0.1
                b.pillow(true, z0 - 0.04, z0 + 1.04, cx + at * 0.5, 1.04, g, oh * 0.45, heap.plain); b.pillow(j > 0.5, (if (j > 0.5) z0 else x0) + 0.02, (if (j > 0.5) z0 else x0) + 0.98, (if (j > 0.5) cx else cz) + at, 0.84, g, oh * 0.78, heap.plain)
                b.pillow(j <= 0.5, (if (j <= 0.5) z0 else x0) + 0.12 + at, (if (j <= 0.5) z0 else x0) + 0.88 + at, if (j <= 0.5) cx else cz, 0.66, g, oh, heap.plain)
                // SCENARIOS-34: the slice under low decks goes through the heap too (APP-246)
                if (j <= 0.5) b.solid(cx, z0 + 0.12 + at, cx, z0 + 0.88 + at, 0.66, g, g, g + oh, g + oh) else b.solid(x0 + 0.12 + at, cz, x0 + 0.88 + at, cz, 0.66, g, g, g + oh, g + oh)
            } else {
                b.box(cx - 0.45, cx + 0.1, g, g + oh * 0.5, cz - 0.2, cz + 0.4, 0x4A4038)
                b.box(cx - 0.1, cx + 0.45, g, g + oh, cz - 0.42, cz + 0.05, 0x5E5246)
            }
            Look.HEDGE -> run(THIN, 0.18, 0x2F4424)
            Look.SANDBAGS -> squared(THIN, 0x9A8862, oh.coerceAtMost(1.0) * 0.33, 0.3, 1)
            Look.STONE_WALL -> if (board.featureAt(p)?.dress == Dress.GRAVES) headstone(b, cx, cz, g, oh, hash(p, 3)) else squared(THIN, 0x7A7268, oh * 0.1, 0.22, if (j > 0.5) 2 else 1, 0.1)
            Look.MASONRY -> if (TableLook.ruin(board, p) != null) ruined(b, board, p, g, oh, TableLook.ruin(board, p)!!) else masonry(b, p, g, oh, ns, n || s, w || e, j, cast(board, p)) { squared(MASONRY_THICK, skinAt(board, p).third, oh * 0.09, 0.22, if (j > 0.5) 2 else 1, 0.12) }
            Look.BUNKS -> {
                // a wooden bunk frame: two posts at each end and a sagging, tilted board, so nothing on it reads as a floor
                for (k in listOf(0.12, 0.78)) b.slab(ns, (if (ns) z0 else x0) + k, (if (ns) z0 else x0) + k + 0.1, if (ns) cx - 0.3 else cz - 0.3, 0.1, g, listOf(g + oh, g + oh * 0.9), 0x5E4428)
                tilted(cx - 0.45, cx + 0.45, cz - 0.1, cz + 0.4, g + oh * 0.3, g + oh * 0.8, 0.45, 0x7A5A34)
            }
            Look.BEAMS -> {
                // charred timbers lying across each other at a slant
                b.slab(ns, if (ns) z0 else x0, (if (ns) z0 else x0) + 1, if (ns) cx - 0.15 else cz - 0.15, 0.22, g, listOf(g + oh * 0.55, g + oh), 0x3A2A1E)
                b.slab(!ns, if (ns) x0 + 0.1 else z0 + 0.1, if (ns) x0 + 0.9 else z0 + 0.9, if (ns) cz + 0.2 else cx + 0.2, 0.2, g, listOf(g + oh * 0.7, g + oh * 0.45), 0x4A3424)
            }
            Look.CART -> {
                // a cart on its side: the bed as an upright slab with a broken top, a wheel lying flat in front of it (tilted)
                b.slab(ns, if (ns) z0 else x0, (if (ns) z0 else x0) + 1, if (ns) cx + 0.15 else cz + 0.15, 0.25, g, listOf(g + oh * 0.8, g + oh, g + oh * 0.85), 0x6A4C2C)
                if (j > 0.4) b.drum(cx - 0.18, cz - 0.18, 0.28, g, g + 0.1, 0x3A2A1E) else tilted(cx - 0.4, cx - 0.05, cz - 0.4, cz - 0.1, g, g + oh * 0.5, 0.6, 0x5E4428)
            }
            Look.AMMO -> {
                // olive ammunition boxes, one on another, their lids askew
                tilted(cx - 0.4, cx + 0.3, cz - 0.3, cz + 0.05, g, g + oh * 0.55, 0.75, 0x4A5636)
                tilted(cx - 0.3, cx + 0.38, cz + 0.08, cz + 0.4, g, g + oh, 0.8, 0x56623E)
            }
            Look.SHELLS -> {
                // brass shell cases, two upright (domed noses up to the full height), one on its side
                b.drum(cx - 0.2, cz - 0.15, 0.12, g, g + oh - 0.048, 0xA08040)
                b.drum(cx + 0.05, cz - 0.22, 0.1, g, g + oh * 0.8, 0x8A6A34)
                b.slab(ns, (if (ns) z0 else x0) + 0.3, (if (ns) z0 else x0) + 0.8, if (ns) cx + 0.25 else cz + 0.25, 0.18, g, listOf(g + 0.22, g + 0.16), 0x9A7A3A)
            }
            Look.TANK, Look.TRUCK, Look.GUN, Look.WAGON, Look.BOILER -> {
                // a fragment of a wreck on a bare cell (a placed piece is drawn whole, [WholePiece]): torn plates leaning on each other
                tilted(cx - 0.4, cx + 0.1, cz - 0.35, cz + 0.3, g, g + oh, 0.6, 0x4A4A3A)
                tilted(cx - 0.05, cx + 0.42, cz - 0.1, cz + 0.4, g, g + oh * 0.6, 0.5, 0x5A3A26)
            }
            Look.PILLAR -> tilted(cx - 0.28, cx + 0.28, cz - 0.28, cz + 0.28, g, g + oh, 0.85, 0x8A8276)      // snapped off at a slant
            Look.TRUNK -> if (TableLook.of(board) != null) shattered(b, cx, cz, g, oh, p) else {
                // the trunk, split at the top into splinters of uneven length, on the stubs of its roots
                b.drum(cx, cz, 0.3, g, g + oh * 0.55, 0x4A3B2C); b.drum(cx + 0.02, cz - 0.02, 0.24, g + oh * 0.5, g + oh * 0.74, 0x54432F)
                b.slab(ns, (if (ns) cz else cx) - 0.2, (if (ns) cz else cx) + 0.12, (if (ns) cx else cz) - 0.06, 0.14, g + oh * 0.6, listOf(g + oh, g + oh * 0.8), 0x7A6242)
                b.slab(!ns, (if (ns) cx else cz) - 0.18, (if (ns) cx else cz) + 0.2, (if (ns) cz else cx) + 0.08, 0.1, g + oh * 0.6, listOf(g + oh * 0.76, g + oh * (0.84 + 0.1 * j)), 0x6A5438)
                for ((dx, dz) in listOf(-1 to -1, 1 to 1, if (j > 0.5) 1 to -1 else -1 to 1)) b.slab(cx + dx * 0.12, cz + dz * 0.12, cx + dx * 0.4, cz + dz * 0.4, 0.14, g, listOf(g + 0.42, g + 0.06), 0x3E3226)
                if (j > 0.35) b.slab(cx, cz, cx + (if (hash(p, 5) > 0.5) 0.46 else -0.46), cz + 0.2, 0.1, g + oh * 0.4, listOf(g + oh * 0.5, g + oh * 0.66), 0x4A3B2C, deep = 0.12)
            }
            Look.TANK_TRAP -> {
                // three girders bolted across each other, each with one end on the ground
                b.slab(cx - 0.38, cz - 0.38, cx + 0.38, cz + 0.38, 0.13, g, listOf(g + 0.13, g + oh), 0x5A3E2C, deep = 0.13)
                b.slab(cx - 0.38, cz + 0.38, cx + 0.38, cz - 0.38, 0.13, g, listOf(g + oh * 0.94, g + 0.13), 0x4A4038, deep = 0.13)
                b.slab(cx - 0.42, cz + 0.04, cx + 0.42, cz - 0.04, 0.12, g, listOf(g + oh * 0.72, g + oh * 0.36), 0x63452F, deep = 0.12)
            }
            Look.PLANKS -> {
                // four upright boards of uneven length, sawn at a slant, on a cross rail
                val start = if (ns) z0 else x0; val mid = if (ns) cx else cz
                for (i in 0 until 4) {
                    val h = if (i == (j * 4).toInt().coerceAtMost(3)) oh else oh * (0.78 + 0.18 * hash(p, 10 + i))
                    b.slab(ns, start + i * 0.25 + 0.02, start + i * 0.25 + 0.23, mid, 0.1, g, listOf(g + h, g + h * 0.92), if (i % 2 == 0) 0x7A5A34 else 0x8A6A3E)
                }
                b.slab(ns, start, start + 1, mid + 0.1, 0.08, g + oh * 0.38, listOf(g + oh * 0.45, g + oh * 0.65), 0x5E4428)
            }
            Look.FENCE -> {
                // two posts and two rails; a rail of some cells has dropped at one end
                val start = if (ns) z0 else x0; val mid = if (ns) cx else cz
                for (k in listOf(0.1, 0.6)) b.slab(ns, start + k, start + k + 0.14, mid, 0.14, g, listOf(g + oh, g + oh * 0.86), 0x6A4C2C)
                fun rail(y: Double, drop: Double) {
                    // sloping all along, and deeper than it drops, so its underside stays below its top
                    b.slab(ns, start, start + 1, mid + 0.09, 0.06, g + oh * (y - drop - 0.1), listOf(g + oh * y, g + oh * (y - drop)), 0x80603A)
                }
                rail(0.82, if (j > 0.6) 0.35 else 0.15); rail(0.42, 0.15)
            }
            Look.LEDGE -> if (ns) b.box(cx - 0.48, cx + 0.48, g, g + oh, z0, z0 + 1, 0x857C70) else b.box(x0, x0 + 1, g, g + oh, cz - 0.48, cz + 0.48, 0x857C70)   // flat: stood on
            Look.WRECK -> {
                b.box(cx - 0.48, cx + 0.48, g, g + oh * 0.55, cz - 0.48, cz + 0.48, 0x4A3A30)
                b.box(cx - 0.44, cx + 0.44, g + oh * 0.55, g + oh, cz - 0.44, cz + 0.44, 0x3A2E26) // flat top over the whole cell (MOVE-7)
            }
            Look.NONE -> b.box(cx - 0.4, cx + 0.4, g, g + oh, cz - 0.4, cz + 0.4, 0x6A5E50)
        }
    }
}
