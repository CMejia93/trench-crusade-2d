package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.FeatureKind
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = indices.size / 3
}

/**
 * APP-171: the pixel-art surfaces of the table, in the order of the texture's layers (`tools/terrain/surfaces.py`, which draws them; the app's
 * `assets/terrain/terrain.json` lists them by [id]). A tile covers [TILE_INCHES] of table, so every piece has the same pixels to the inch.
 */
enum class Surface(val id: String) {
    EARTH("earth"), MUD("mud"), SCRUB("scrub"), DUCKBOARDS("duckboards"), REVETMENT("revetment"), SANDBAGS("sandbags"), SANDBAGS_TOP("sandbags-top"),
    BRICK("brick"), ASHLAR("ashlar"), ROCK("rock"), ROCK_SIDE("rock-side"), EARTH_SIDE("earth-side"), PLANKS("planks"), RUBBLE("rubble"), METAL("metal"),
    WIRE("wire"), SWAMP("swamp"), WATER("water"), LAVA("lava"), STATUE("statue"), HEDGE("hedge"),
    /** SCENARIOS-15: no repeating tiles but the pictures of [TrenchDecor], with clear pixels round them. */
    DECOR_FACE("decor-face"), DECOR_TOP("decor-top");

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
                FeatureKind.TOWER -> 7.0
                FeatureKind.LANDMARK -> if (statueOf(board, p) != null) PLINTH else 3.0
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

    private val VEHICLES = setOf(Look.TANK, Look.TRUCK, Look.GUN)

    /** SCENARIOS-6: the look of the wrecked vehicle a cell belongs to, when it is part of a placed piece (a bare cell draws its own fragment). */
    private fun vehicleOf(board: Board, p: Pos): Look? = board.lookAt(p).takeIf { it in VEHICLES && board.obstacleAt(p) > 0 && board.featureAt(p) != null }

    /**
     * SCENARIOS-6: a wrecked vehicle drawn once over its [cells], along their longer side: a tank (tracks, a hull with its glacis, the turret knocked askew and
     * its barrel drooping), a burnt-out transport (chassis, a scorched cab, the bed's sides and bare hoops, a wheel off), or a field gun (a split trail, the
     * shield, the barrel nosed into the ground, a wheel lying flat). Nothing reaches above the cells' obstacle height.
     */
    private fun vehicle(b: Builder, board: Board, look: Look, cells: List<Pos>) {
        val x0 = cells.minOf { it.x }.toDouble(); val x1 = cells.maxOf { it.x } + 1.0
        val z0 = cells.minOf { it.y }.toDouble(); val z1 = cells.maxOf { it.y } + 1.0
        val cx = (x0 + x1) / 2; val cz = (z0 + z1) / 2
        val ns = z1 - z0 > x1 - x0
        val len = maxOf(x1 - x0, z1 - z0) / 2; val wid = minOf(x1 - x0, z1 - z0) / 2
        val g = board.groundAt(cells.first()).toDouble(); val oh = cells.maxOf { board.obstacleAt(it) }.toDouble()
        // a box from a0 to a1 along the vehicle and c0 to c1 across it
        fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, rgb: Int) =
            if (ns) b.box(cx + c0, cx + c1, g + y0, g + y1, cz + a0, cz + a1, rgb) else b.box(cx + a0, cx + a1, g + y0, g + y1, cz + c0, cz + c1, rgb)
        // an upright slab along the vehicle with a sloping top, at `c` across it, `t` thick
        fun slope(a0: Double, a1: Double, c: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int) =
            b.slab(ns, (if (ns) cz else cx) + a0, (if (ns) cz else cx) + a1, (if (ns) cx else cz) + c, t, g + y0, tops.map { g + it }, rgb)
        b.skin(Surface.METAL, Surface.METAL, 0x4A4A3A)
        when (look) {
            Look.TANK -> {
                val steel = 0x4A4A3A; val rust = 0x5A3A26; val track = 0x26231F
                for (side in listOf(-1.0, 1.0)) box(-len + 0.05, len - 0.05, 0.0, 1.0, side * wid - (if (side < 0) -0.05 else 0.45), side * wid + (if (side < 0) 0.45 else -0.05), track)
                box(-len + 0.35, len - 0.6, 0.5, 1.7, -wid + 0.45, wid - 0.45, steel)
                slope(len - 0.6, len - 0.1, 0.0, wid * 2 - 0.9, 0.5, listOf(1.7, 0.9), rust)             // the glacis
                box(-len + 0.6, 0.4, 1.7, oh * 0.82, -0.7, 0.75, rust)                                     // the turret, knocked off-centre
                slope(0.4, len + 0.3 - 0.35, 0.1, 0.18, oh * 0.62, listOf(oh * 0.74, oh * 0.5), steel)       // the barrel, drooping
                slope(-len + 0.8, -len + 1.4, 0.4, 0.1, oh * 0.82, listOf(oh, oh * 0.86), 0x3A3A30)        // a blown hatch, standing up
            }
            Look.TRUCK -> {
                val burnt = 0x3A2E26; val rust = 0x6A4430
                box(-len + 0.1, len - 0.1, 0.25, 0.5, -wid + 0.25, wid - 0.25, 0x2A2420)                  // the chassis
                box(len - 1.3, len - 0.15, 0.5, oh * 0.9, -wid + 0.2, wid - 0.2, burnt)                   // the scorched cab
                for (side in listOf(-1.0, 1.0)) slope(-len + 0.15, len - 1.4, side * (wid - 0.25), 0.08, 0.5, listOf(1.2, 1.0, 0.75), rust)   // the bed's sides, buckled
                for (k in 0..2) { val a = -len + 0.5 + k * 1.0; slope(a, a + 0.08, 0.0, wid * 2 - 0.4, 1.0, listOf(oh, oh * 0.92), 0x2A2420) }   // bare hoops
                for (a in listOf(-len + 0.7, len - 0.8)) for (side in listOf(-1.0, 1.0)) if (!(a > 0 && side > 0)) box(a - 0.3, a + 0.3, 0.0, 0.6, side * wid - (if (side < 0) -0.02 else 0.22), side * wid + (if (side < 0) 0.22 else -0.02), 0x1E1C1A)
                b.drum(if (ns) cx + wid + 0.3 else cx + len - 0.8, if (ns) cz + len - 0.8 else cz + wid + 0.3, 0.3, g, g + 0.12, 0x1E1C1A)   // a wheel off, lying flat
            }
            else -> {
                val iron = 0x4E4A40; val wood = 0x5A4028
                slope(-len + 0.1, 0.2, -0.25, 0.14, 0.0, listOf(0.1, 0.7), wood)                            // the split trail, one leg
                slope(-len + 0.4, 0.2, 0.3, 0.14, 0.0, listOf(0.15, 0.6), wood)                             // and the other
                slope(0.1, 0.25, 0.0, wid * 2 - 0.5, 0.2, listOf(oh, oh * 0.8), iron)                       // the shield, its top torn
                slope(0.25, len - 0.1, 0.0, 0.16, 0.0, listOf(0.9, 0.25), 0x6A5A40)                       // the barrel, nosed into the ground
                box(-0.2, 0.2, 0.0, 1.0, -wid + 0.05, -wid + 0.2, 0x3A2A1E)                                  // a wheel on its axle
                b.drum(if (ns) cx + wid - 0.4 else cx + 0.6, if (ns) cz + 0.6 else cz + wid - 0.4, 0.38, g, g + 0.1, 0x3A2A1E)   // the other, lying flat
            }
        }
    }

    /** SCENARIOS-6: how high a statue's plinth is drawn; the figure stands on it. */
    const val PLINTH = 1.4

    /** SCENARIOS-6: the figure on a statue's plinth (a Landmark whose name says statue or angel, [TerrainPieces.statue]), or null for any other cell. */
    private fun statueOf(board: Board, p: Pos): TerrainPieces.StatueFigure? {
        val f = board.featureAt(p) ?: return null
        if (f.kind != FeatureKind.LANDMARK) return null
        val n = f.name.lowercase()
        return when {
            "angel" in n -> TerrainPieces.StatueFigure.ANGEL
            "equestrian" in n || "horse" in n -> TerrainPieces.StatueFigure.HORSEMAN
            "statue" in n -> TerrainPieces.StatueFigure.SAINT
            else -> null
        }
    }

    /**
     * SCENARIOS-6: the figure on a statue's plinth, centred on the plinth's Impassable cells [cells]: a robed saint with a halo, an angel with one wing broken
     * off, or a horseman (along the plinth's long side). Weathered stone.
     */
    private fun statue(b: Builder, board: Board, figure: TerrainPieces.StatueFigure, cells: List<Pos>) {
        val x0 = cells.minOf { it.x }.toDouble(); val x1 = cells.maxOf { it.x } + 1.0
        val z0 = cells.minOf { it.y }.toDouble(); val z1 = cells.maxOf { it.y } + 1.0
        val cx = (x0 + x1) / 2; val cz = (z0 + z1) / 2
        val y = board.groundAt(cells.first()) + PLINTH
        val stone = 0xA49E92; val dark = 0x8A8478
        b.skin(Surface.STATUE, Surface.STATUE, stone)
        when (figure) {
            TerrainPieces.StatueFigure.SAINT -> {
                b.box(cx - 0.42, cx + 0.42, y, y + 0.9, cz - 0.32, cz + 0.32, dark)               // the hem of the robe
                b.box(cx - 0.32, cx + 0.32, y + 0.9, y + 1.8, cz - 0.24, cz + 0.24, stone)        // the body
                b.box(cx - 0.42, cx + 0.42, y + 1.45, y + 1.75, cz - 0.2, cz + 0.2, stone)        // arms folded in prayer
                b.box(cx - 0.17, cx + 0.17, y + 1.8, y + 2.2, cz - 0.17, cz + 0.17, stone)        // the head
                b.slab(true, cz - 0.34, cz + 0.34, cx - 0.2, 0.06, y + 1.85, listOf(y + 2.3, y + 2.45, y + 2.3), 0xB8B09C)   // the halo behind it
            }
            TerrainPieces.StatueFigure.ANGEL -> {
                b.box(cx - 0.36, cx + 0.36, y, y + 1.0, cz - 0.28, cz + 0.28, dark)
                b.box(cx - 0.28, cx + 0.28, y + 1.0, y + 1.8, cz - 0.22, cz + 0.22, stone)
                b.box(cx - 0.15, cx + 0.15, y + 1.8, y + 2.15, cz - 0.15, cz + 0.15, stone)
                // the wings behind the shoulders, rising outward; the right one snapped off short
                b.slab(true, cz - 0.95, cz - 0.2, cx - 0.24, 0.08, y + 1.1, listOf(y + 2.6, y + 2.2, y + 1.9), 0xB0AA9E)
                b.slab(true, cz + 0.2, cz + 0.5, cx - 0.24, 0.08, y + 1.2, listOf(y + 1.9, y + 1.75), 0xB0AA9E)
            }
            TerrainPieces.StatueFigure.HORSEMAN -> {
                val ns = z1 - z0 > x1 - x0                                     // the horse stands along the plinth's long side
                fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, rgb: Int) =
                    if (ns) b.box(cx + c0, cx + c1, y0, y1, cz + a0, cz + a1, rgb) else b.box(cx + a0, cx + a1, y0, y1, cz + c0, cz + c1, rgb)
                for (a in listOf(-0.75, 0.55)) for (c in listOf(-0.22, 0.12)) box(a, a + 0.18, y, y + 0.8, c, c + 0.1, dark)   // legs
                box(-0.85, 0.8, y + 0.8, y + 1.35, -0.25, 0.25, stone)          // the body
                box(0.7, 1.0, y + 1.2, y + 1.9, -0.13, 0.13, stone)             // the neck
                box(0.85, 1.25, y + 1.75, y + 2.05, -0.12, 0.12, stone)         // the head
                box(-0.25, 0.15, y + 1.35, y + 2.1, -0.2, 0.2, dark)            // the rider
                box(-0.15, 0.08, y + 2.1, y + 2.4, -0.12, 0.12, stone)          // his head
                box(0.0, 0.85, y + 1.9, y + 1.98, 0.2, 0.26, 0xB8B09C)          // a raised sword
            }
        }
    }

    /** The colour of a cell's ground (sRGB, 0xRRGGBB), by what it is. */
    private fun groundColor(board: Board, p: Pos): Int {
        val kind = board.featureAt(p)?.kind
        val t = board.at(p)
        return when {
            p in board.fire -> 0x5A2A14
            p in board.elements -> when (board.elements[p]) { "FIRE" -> 0x5A2A14; "GAS" -> 0x46562A; else -> 0x5A5E64 }
            t == Terrain.WALL && kind == FeatureKind.LAVA -> 0xFF5A14
            kind == FeatureKind.STREAM || kind == FeatureKind.SWAMP -> if (t == Terrain.OPEN) 0x3E3526 else 0x24393A
            t == Terrain.DANGEROUS -> 0x4A2A22
            t == Terrain.DIFFICULT -> 0x3A3020
            t == Terrain.TRENCH -> 0x4A3624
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
            t == Terrain.OPEN && (f?.kind == FeatureKind.STREAM || f?.kind == FeatureKind.SWAMP) -> Surface.MUD to c      // a ford
            f?.kind == FeatureKind.STREAM -> Surface.WATER to c
            f?.kind == FeatureKind.SWAMP -> Surface.SWAMP to c
            t == Terrain.DANGEROUS && f?.kind != FeatureKind.CRATER_FIELD -> Surface.WIRE to c
            t == Terrain.DANGEROUS || t == Terrain.DIFFICULT -> Surface.MUD to 0x3A3020
            t == Terrain.TRENCH -> Surface.DUCKBOARDS to c
            board.groundAt(p) > 0 -> (raisedSurface(board, p) ?: Surface.EARTH) to 0x5E503E
            else -> Surface.EARTH to c
        }
    }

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

    /** APP-171: a full-cell solid piece ([Column]), top and sides: brick for ruins, iron for an altar, dressed stone for the rest; broken tops show rubble. */
    private fun columnSurfaces(board: Board, p: Pos): Pair<Surface, Surface> {
        val kind = board.featureAt(p)?.kind
        return when {
            p in board.pieces -> Surface.METAL to Surface.METAL
            kind == FeatureKind.RUINED_BUILDING || kind == FeatureKind.RUINED_CORNER -> Surface.RUBBLE to Surface.BRICK
            kind == FeatureKind.LANDMARK || board.at(p) == Terrain.BLOCKER -> Surface.ASHLAR to Surface.ASHLAR
            else -> Surface.RUBBLE to Surface.ASHLAR
        }
    }

    private fun columnSkin(b: Builder, board: Board, p: Pos, rgb: Int) = columnSurfaces(board, p).let { (t, s) -> b.skin(t, s, if (p in board.pieces) 0x4A3A3A else rgb) }

    /** APP-171: what cell [p] is made of seen from above, for the 2D map: a wall's top or the ground (not what stands on it), and whether its boards are turned a quarter. */
    fun fromAbove(board: Board, p: Pos): Pair<Surface, Boolean> =
        if (column(board, p) != null && p !in board.guns) columnSurfaces(board, p).first to false
        else groundSurface(board, p).first.let { it to (it == Surface.DUCKBOARDS && !trenchRunsNorthSouth(board, p)) }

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

    private class Builder {
        val pos = ArrayList<Float>(); val nrm = ArrayList<Float>(); val col = ArrayList<Float>(); val idx = ArrayList<Int>()
        /** SCENARIOS-6: grime and soot laid over everything drawn while it is set (red, green, blue factors), so no piece looks factory-clean. */
        var tint: DoubleArray? = null
        private val srf = ArrayList<Float>()
        private var top = Surface.EARTH; private var side = Surface.EARTH_SIDE; private var plain = linear(0x4E4232)
        private var turnTop = false; private var turnSide = false

        /**
         * APP-171: what the faces drawn from here on are made of: [top] for those that face up or down, [side] for the rest. [rgb] is the plain colour the
         * texture stands for: a face in that colour shows the texture as drawn, one in another colour is tinted by the difference. Boards and courses run
         * across (left to right); [turnTop] and [turnSide] turn them a quarter.
         */
        fun skin(top: Surface, side: Surface, rgb: Int, turnTop: Boolean = false, turnSide: Boolean = false) {
            this.top = top; this.side = side; plain = linear(rgb); this.turnTop = turnTop; this.turnSide = turnSide
        }

        /** Where a point of a face with normal [n] lies in its texture: from its place on the table, so the density is the same on every piece. */
        private fun surfaceAt(p: V3, n: V3) {
            val up = abs(n.y) > 0.7
            val across = sqrt(n.x * n.x + n.z * n.z)
            val u = if (up) p.x else (p.x * n.z - p.z * n.x) / across      // along the face, left to right seen from outside
            val v = if (up) p.z else -p.y / across                         // down the face, along its slope
            val turn = if (up) turnTop else turnSide
            srf += ((if (turn) v else u) / Surface.TILE_INCHES).toFloat(); srf += ((if (turn) u else v) / Surface.TILE_INCHES).toFloat()
            srf += (if (up) top else side).ordinal.toFloat()
        }

        /** A flat four-sided face with the given outward normal; the corners may come in either order around the face. */
        fun quad(a: V3, b: V3, c: V3, d: V3, n: V3, color: FloatArray) {
            val face = (b - a) cross (c - a)
            val pts = if ((face dot n) >= 0) listOf(a, b, c, d) else listOf(a, d, c, b)
            val base = pos.size / 3
            for (p in pts) {
                pos += p.x.toFloat(); pos += p.y.toFloat(); pos += p.z.toFloat()
                nrm += n.x.toFloat(); nrm += n.y.toFloat(); nrm += n.z.toFloat()
                val t = tint
                for (i in 0..3) col += if (i < 3) (color[i] / maxOf(plain[i], 0.002f) * (t?.get(i) ?: 1.0)).toFloat().coerceIn(0f, 4f) else color[i]
                surfaceAt(p, n)
            }
            idx += base; idx += base + 1; idx += base + 2
            idx += base; idx += base + 2; idx += base + 3
        }

        /**
         * SCENARIOS-15: one picture of [layer] on a flat face: [x], [y], [w] and [h] are its place there in texels, [a] to [d] the face's corners from the
         * picture's upper left clockwise, [n] the way it faces.
         */
        fun picture(layer: Surface, x: Double, y: Double, w: Double, h: Double, a: V3, b: V3, c: V3, d: V3, n: V3, shade: Double) {
            val base = pos.size / 3
            for ((p, u, v) in listOf(Triple(a, x, y), Triple(b, x + w, y), Triple(c, x + w, y + h), Triple(d, x, y + h))) {
                pos += p.x.toFloat(); pos += p.y.toFloat(); pos += p.z.toFloat()
                nrm += n.x.toFloat(); nrm += n.y.toFloat(); nrm += n.z.toFloat()
                for (i in 0..2) col += shade.toFloat()
                col += 1f
                srf += (u / TrenchDecor.TILE).toFloat(); srf += (v / TrenchDecor.TILE).toFloat(); srf += layer.ordinal.toFloat()
            }
            val out = (((b - a) cross (c - a)) dot n) >= 0
            for (i in if (out) intArrayOf(0, 1, 2, 0, 2, 3) else intArrayOf(0, 2, 1, 0, 3, 2)) idx += base + i
        }

        /** An axis-aligned box without its bottom; sides a little darker, as if shaded from the sky. */
        fun box(x0: Double, x1: Double, y0: Double, y1: Double, z0: Double, z1: Double, rgb: Int) {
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
            val n = 8
            fun at(i: Int) = (2 * PI * i / n).let { V3(cx + r * cos(it), 0.0, cz + r * sin(it)) }
            for (i in 0 until n) {
                val a = at(i); val b = at(i + 1)
                val mid = (2 * PI * (i + 0.5) / n).let { V3(cos(it), 0.0, sin(it)) }
                quad(V3(a.x, y0, a.z), V3(b.x, y0, b.z), V3(b.x, y1, b.z), V3(a.x, y1, a.z), mid, side)
            }
            // a domed lid, so nothing on it reads as a floor (one triangle a side, the quad's second one is empty)
            val rise = r * 0.4; val tip = V3(cx, y1 + rise, cz)
            for (i in 0 until n) {
                val a = at(i); val b = at(i + 1); val va = V3(a.x, y1, a.z); val vb = V3(b.x, y1, b.z)
                quad(va, vb, tip, tip, up((vb - va) cross (tip - va)), top)
            }
        }

        /** The unit normal along `n` that points up. */
        private fun up(n: V3): V3 = n.unit().let { if (it.y < 0) V3(-it.x, -it.y, -it.z) else it }

        /**
         * SCENARIOS-3: an upright slab with an uneven top, without its bottom: from `s0` to `s1` along its run (z when `ns`, else x), `t` thick round `mid`
         * across it. `tops` are the heights of its top edge at equal steps along the run; neighbours that differ give a top with no flat place on it.
         */
        fun slab(ns: Boolean, s0: Double, s1: Double, mid: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int) {
            val top = linear(rgb); val side = linear(rgb, 0.8)
            fun at(s: Double, y: Double, across: Double) = if (ns) V3(across, y, s) else V3(s, y, across)
            val lo = mid - t / 2; val hi = mid + t / 2
            val out = if (ns) V3(1.0, 0.0, 0.0) else V3(0.0, 0.0, 1.0); val along = if (ns) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0)
            fun back(v: V3) = V3(-v.x, -v.y, -v.z)
            val n = tops.size - 1
            for (i in 0 until n) {
                val a = s0 + (s1 - s0) * i / n; val b = s0 + (s1 - s0) * (i + 1) / n
                val ha = tops[i]; val hb = tops[i + 1]
                val p = at(a, ha, lo); val q = at(b, hb, lo); val r = at(b, hb, hi)
                quad(p, q, r, at(a, ha, hi), up((q - p) cross (r - p)), top)
                quad(at(a, y0, lo), at(b, y0, lo), at(b, hb, lo), at(a, ha, lo), back(out), side)
                quad(at(a, y0, hi), at(b, y0, hi), at(b, hb, hi), at(a, ha, hi), out, side)
            }
            quad(at(s0, y0, lo), at(s0, y0, hi), at(s0, tops.first(), hi), at(s0, tops.first(), lo), back(along), side)
            quad(at(s1, y0, lo), at(s1, y0, hi), at(s1, tops.last(), hi), at(s1, tops.last(), lo), along, side)
        }

        fun build(glows: List<Pos>) = TableMesh(pos.toFloatArray(), nrm.toFloatArray(), col.toFloatArray(), idx.toIntArray(), glows, srf.toFloatArray())
    }

    /**
     * MOVE-17: `decks` false leaves the decks out (the switch shows the ground under them). APP-204: `over`: the cells drawn without the obstacle on them, their
     * ground only (the Eye view's, [EyeCamera.leftOut]); a wreck with a cell in it is not drawn whole, its other cells each show a fragment, since they still hide.
     */
    fun build(board: Board, decks: Boolean = true, fired: Set<Pos> = emptySet(), over: Set<Pos> = emptySet()): TableMesh {
        val b = Builder()
        val glows = ArrayList<Pos>()
        fun inside(p: Pos) = board.inBounds(p)
        // what a neighbour's side face must reach down to: its ground or its column, or the slab's bottom off the table
        // a gun battery (SIM-25) is no column: the ground goes on under its plinth
        fun solid(p: Pos) = if (p in board.guns || p in over) null else column(board, p)
        val bottom = slabBottom(board)
        fun topOf(p: Pos): Double = if (!inside(p)) bottom else solid(p)?.top ?: board.groundAt(p).toDouble()
        val wrecks = board.features.map { f -> f to f.cells.filter { vehicleOf(board, it) != null } }.filter { it.second.isNotEmpty() }
        val broken = if (over.isEmpty()) emptySet() else wrecks.filter { (_, cells) -> cells.any { it in over } }.flatMapTo(HashSet()) { it.second }

        for (y in 0 until board.height) for (x in 0 until board.width) {
            val p = Pos(x, y)
            val g = board.groundAt(p).toDouble()
            val col = solid(p)
            val top = col?.top ?: g
            val x0 = x.toDouble(); val x1 = x + 1.0; val z0 = y.toDouble(); val z1 = y + 1.0
            val kind = board.featureAt(p)?.kind
            if (board.ablaze(p) || (board.at(p) == Terrain.WALL && kind == FeatureKind.LAVA)) glows += p

            // the top: a column's cap, or the ground (duckboards across a trench, slight unevenness elsewhere)
            if (col != null) { b.tint = grime(p); columnSkin(b, board, p, col.color) }
            else groundSurface(board, p).let { (s, c) -> b.skin(s, Surface.EARTH_SIDE, c, turnTop = s == Surface.DUCKBOARDS && !trenchRunsNorthSouth(board, p)) }
            val shade = if (col != null) 1.1 else 0.96 + 0.06 * hash(p) + (if ((x + y) % 2 == 0) 0.03 else 0.0)
            b.quad(V3(x0, top, z0), V3(x1, top, z0), V3(x1, top, z1), V3(x0, top, z1), TableCamera.UP, linear(col?.color ?: groundColor(board, p), shade))

            // sides facing lower neighbours (cliffs, wall faces, the table's edge)
            val sideRgb = col?.color ?: if (g > 0) 0x4A3E30 else 0x2E261C
            if (col == null) b.skin(Surface.EARTH, if (g > 0 && raisedSurface(board, p) == Surface.ROCK) Surface.ROCK_SIDE else Surface.EARTH_SIDE, sideRgb)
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
                if (col == null && inside(q) && board.at(q) == Terrain.TRENCH && (low < 0 || Maps.isZoneTrench(board.featureAt(q)))) {
                    // SCENARIOS-10: the wall of a dug trench is revetted, boards held by posts down to the floor;
                    // SCENARIOS-11: so are the zone trench's banks toward its corridor, the rim's included (SCENARIOS-12: and the parapet's)
                    b.skin(Surface.EARTH, Surface.REVETMENT, REVETMENT)
                    b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(REVETMENT, 0.9))
                    b.skin(Surface.EARTH, Surface.EARTH_SIDE, sideRgb)
                } else b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(sideRgb, 0.85))
                if (p in board.ladders && top - low > 1) {
                    ladder(b, a, c, n, low, top)
                    if (col != null) columnSkin(b, board, p, col.color) else b.skin(Surface.EARTH, if (raisedSurface(board, p) == Surface.ROCK) Surface.ROCK_SIDE else Surface.EARTH_SIDE, sideRgb)
                }
            }

            b.tint = null
            // what stands on the cell, weathered (SCENARIOS-6); a wrecked vehicle is drawn whole, once, below
            val oh = board.obstacleAt(p).toDouble()
            if (col == null && oh > 0 && p !in over && (vehicleOf(board, p) == null || p in broken)) { b.tint = grime(p); prop(b, board, p, g, oh); b.tint = null }
        }
        if (decks) for ((p, d) in board.decks) deck(b, board, p, d, over)
        for (i in TrenchDecor.of(board)) decor(b, board, i)
        // SCENARIOS-6: each wrecked tank, transport and field gun over its cells
        for ((_, cells) in wrecks) if (cells.first() !in broken) { b.tint = grime(cells.first()); vehicle(b, board, board.lookAt(cells.first()), cells); b.tint = null }
        // SCENARIOS-6: the figure on each statue's plinth
        for (f in board.features) if (f.kind == FeatureKind.LANDMARK) {
            val plinth = f.cells.filter { board.at(it) == Terrain.WALL }
            if (plinth.isNotEmpty()) statueOf(board, plinth.first())?.let { statue(b, board, it, plinth) }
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
        return b.build(glows)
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
    private fun masonry(b: Builder, p: Pos, g: Double, oh: Double, ns: Boolean, along: Boolean, across: Boolean, j: Double, body: () -> Unit) {
        body()
        if (along && across) return                     // a corner: the two arms are enough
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

    /** MOVE-17: the timber of a deck's planks and posts. */
    private const val PLANKS = 0x7D6444
    private const val POST = 0x5A452E
    /**
     * MOVE-17: the deck on cell [p]: planks laid across its run, an edge where it ends, its underside, a post down to the ground at its outer sides where one holds
     * it up (none where the wall under it reaches it), the ladder on a side it can be climbed from, and the rail or sandbags on it. It is part of the terrain
     * mesh, so APP-50's see-through cut opens it over a model under it.
     */
    private fun deck(b: Builder, board: Board, p: Pos, d: Deck, over: Set<Pos>) {
        fun below(q: Pos) = if (q in over) board.groundAt(q).toDouble() else drawnTop(board, q)
        val top = d.h.toDouble(); val low = top - Deck.THICKNESS
        val x0 = p.x.toDouble(); val x1 = x0 + 1; val z0 = p.y.toDouble(); val z1 = z0 + 1
        fun joins(dx: Int, dy: Int) = board.decks[p.step(dx, dy)]?.h == d.h
        // SCENARIOS-16: a walkway at most 2" wide that is longer north to south runs that way at its full width too (a catwalk or bridge turned a quarter)
        val walk = board.featureAt(p)?.cells?.filter { it.up == p.up }.orEmpty()
        val turned = walk.isNotEmpty() && (walk.maxOf { it.x } - walk.minOf { it.x }).let { wide -> wide <= 1 && walk.maxOf { it.y } - walk.minOf { it.y } > wide }
        val ns = turned || (joins(0, -1) || joins(0, 1)) && !(joins(-1, 0) || joins(1, 0))
        b.tint = grime(p)
        b.skin(Surface.PLANKS, Surface.PLANKS, PLANKS, turnTop = !ns)
        b.quad(V3(x0, top, z0), V3(x1, top, z0), V3(x1, top, z1), V3(x0, top, z1), TableCamera.UP, linear(PLANKS, if (d.t == Terrain.DIFFICULT) 0.7 else 1.0))
        b.quad(V3(x0, low, z0), V3(x1, low, z0), V3(x1, low, z1), V3(x0, low, z1), V3(0.0, -1.0, 0.0), linear(PLANKS, 0.45))
        val ground = below(p.flat); val half = 0.08
        var ladder = p in board.ladders; var posts = d.post && ground < low - 1e-9
        val sides = listOf(
            Triple(p.step(-1, 0), V3(-1.0, 0.0, 0.0), V3(x0, 0.0, z0) to V3(x0, 0.0, z1)), Triple(p.step(1, 0), V3(1.0, 0.0, 0.0), V3(x1, 0.0, z0) to V3(x1, 0.0, z1)),
            Triple(p.step(0, -1), V3(0.0, 0.0, -1.0), V3(x0, 0.0, z0) to V3(x1, 0.0, z0)), Triple(p.step(0, 1), V3(0.0, 0.0, 1.0), V3(x0, 0.0, z1) to V3(x1, 0.0, z1)))
        // the ladder goes up the end of the walkway, not its long side
        for ((s, n, e) in if (turned) sides.takeLast(2) + sides.take(2) else sides) {
            if (board.decks[s]?.h == d.h) continue
            val (a, c) = e
            b.skin(Surface.PLANKS, Surface.PLANKS, PLANKS)
            b.quad(V3(a.x, low, a.z), V3(c.x, low, c.z), V3(c.x, top, c.z), V3(a.x, top, a.z), n, linear(PLANKS, 0.65))
            val side = s.flat
            if (ladder && board.inBounds(side) && top - below(side) > 1) { ladder(b, a, c, n, below(side), top); ladder = false }
            if (d.post && ground < low - 1e-9) {
                val cx = (a.x + c.x) / 2 - n.x * half * 1.5; val cz = (a.z + c.z) / 2 - n.z * half * 1.5
                b.skin(Surface.PLANKS, Surface.PLANKS, PLANKS, turnSide = true)
                b.box(cx - half, cx + half, ground, low, cz - half, cz + half, POST); posts = false
            }
        }
        if (posts) b.box(x0 + 0.5 - half, x0 + 0.5 + half, ground, low, z0 + 0.5 - half, z0 + 0.5 + half, POST)
        if (d.ob > 0 && p !in over) prop(b, board, p, top, d.ob.toDouble())
        b.tint = null
    }

    /** APP-171: the looks whose boards or staves stand upright. */
    private val UPRIGHT = setOf(Look.BARREL, Look.PLANKS)

    /** APP-171: what a prop is made of: its top, its sides and the plain colour the textures stand for ([Builder.skin]). */
    private fun skinOf(look: Look): Triple<Surface, Surface, Int> = when (look) {
        Look.BARREL -> Triple(Surface.PLANKS, Surface.PLANKS, 0x7A4A2C)
        Look.CRATES, Look.CRATE_STACK, Look.PLANKS, Look.FENCE, Look.BUNKS -> Triple(Surface.PLANKS, Surface.PLANKS, 0x7A5A34)
        Look.BEAMS, Look.CART -> Triple(Surface.PLANKS, Surface.PLANKS, 0x6A4C2C)
        Look.ROCKS -> Triple(Surface.ROCK, Surface.ROCK_SIDE, 0x6A655C)
        Look.DEBRIS -> Triple(Surface.RUBBLE, Surface.RUBBLE, 0x5E5246)
        Look.HEDGE -> Triple(Surface.HEDGE, Surface.HEDGE, 0x2F4424)
        Look.SANDBAGS -> Triple(Surface.SANDBAGS_TOP, Surface.SANDBAGS, 0x9A8862)
        Look.STONE_WALL -> Triple(Surface.ASHLAR, Surface.ASHLAR, 0x7A7268)
        Look.MASONRY -> Triple(Surface.RUBBLE, Surface.BRICK, 0x8A7F70)
        Look.PILLAR -> Triple(Surface.ASHLAR, Surface.ASHLAR, 0x8A8276)
        Look.LEDGE -> Triple(Surface.ASHLAR, Surface.ASHLAR, 0x857C70)
        Look.AMMO, Look.SHELLS, Look.TANK, Look.TRUCK, Look.GUN, Look.WRECK -> Triple(Surface.METAL, Surface.METAL, 0x4A4A3A)
        Look.NONE -> Triple(Surface.RUBBLE, Surface.RUBBLE, 0x6A5E50)
    }

    /** The prop on a cover or sight-blocking cell, by its look; `g` is the ground under it and `oh` its height. */
    private fun prop(b: Builder, board: Board, p: Pos, g: Double, oh: Double) {
        val x0 = p.x.toDouble(); val z0 = p.y.toDouble()
        val cx = x0 + 0.5; val cz = z0 + 0.5
        val ns = board.runsNorthSouth(p)
        val j = hash(p, 2)
        // the same line going on into the next cell
        fun mate(dx: Int, dy: Int) = p.step(dx, dy).let { q ->
            board.inBounds(q) && board.obstacleAt(q) > 0 && board.featureAt(q) == board.featureAt(p) && board.lookAt(q) == board.lookAt(p) }
        val n = mate(0, -1); val s = mate(0, 1); val w = mate(-1, 0); val e = mate(1, 0)
        /**
         * SCENARIOS-3: a line piece nobody stands on, as a slab `t` thick (thinner than its cell) with a broken top: it dips by about `dip` of its height and
         * falls away at a loose end. Where the line turns, an arm goes from the middle of the cell to each side it goes on to.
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
            } else if (ns) arm(true, z0, z0 + 1, !n, !s) else arm(false, x0, x0 + 1, !w, !e)
        }
        // a box whose top slopes down to `k` of its height
        fun tilted(ax: Double, bx: Double, az: Double, bz: Double, y0: Double, y1: Double, k: Double, rgb: Int) =
            b.slab(false, ax, bx, (az + bz) / 2, bz - az, y0, listOf(y1, y0 + (y1 - y0) * k), rgb)
        skinOf(board.lookAt(p)).let { (t, s0, c) -> b.skin(t, s0, c, turnTop = ns, turnSide = board.lookAt(p) in UPRIGHT) }
        when (board.lookAt(p)) {
            Look.BARREL -> {
                b.drum(cx - 0.12, cz - 0.1, 0.32, g, g + oh - 0.128, 0x6B3A22)      // its lid domes up to the full height
                if (j > 0.5) b.drum(cx + 0.24, cz + 0.24, 0.22, g, g + oh * 0.7, 0x4F5A4A)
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
            Look.DEBRIS -> {
                b.box(cx - 0.45, cx + 0.1, g, g + oh * 0.5, cz - 0.2, cz + 0.4, 0x4A4038)
                b.box(cx - 0.1, cx + 0.45, g, g + oh, cz - 0.42, cz + 0.05, 0x5E5246)
            }
            Look.HEDGE -> run(THIN, 0.18, 0x2F4424)
            Look.SANDBAGS -> run(THIN, 0.15, 0x9A8862)
            Look.STONE_WALL -> run(THIN, 0.14, 0x7A7268)
            Look.MASONRY -> masonry(b, p, g, oh, ns, n || s, w || e, j) { run(MASONRY_THICK, 0.24, 0x8A7F70) }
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
            Look.TANK, Look.TRUCK, Look.GUN -> {
                // a fragment of a wreck on a bare cell (a placed piece is drawn whole by [vehicle]): torn plates leaning on each other
                tilted(cx - 0.4, cx + 0.1, cz - 0.35, cz + 0.3, g, g + oh, 0.6, 0x4A4A3A)
                tilted(cx - 0.05, cx + 0.42, cz - 0.1, cz + 0.4, g, g + oh * 0.6, 0.5, 0x5A3A26)
            }
            Look.PILLAR -> tilted(cx - 0.28, cx + 0.28, cz - 0.28, cz + 0.28, g, g + oh, 0.85, 0x8A8276)      // snapped off at a slant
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
