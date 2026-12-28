package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Dress
import tc.engine.sim.Look
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainFeature
import tc.engine.sim.TerrainPieces.StatueFigure
import kotlin.math.abs

/**
 * APP-201: a terrain piece that is one thing on several cells (a wrecked vehicle or gun, a cart, a wreck, fallen beams, the figure on a statue's plinth), drawn once
 * over them and facing the way the piece was turned ([TerrainFeature.turn]). Plain data in table inches (x along the columns, y up, z along the rows), so the 3D table
 * ([TableMeshes]) and the 2D map show the same thing. Looks only: the rules read the cells.
 */
class WholePiece private constructor(
    /** The cells it is drawn over, instead of a fragment on each; a statue's are its plinth's, which are drawn under it. */
    val cells: List<Pos>,
    /** What it is made of, and the plain colour that surface stands for. */
    val surface: Surface, val plain: Int,
    /** Its boards run down the table, not across. */
    val turned: Boolean,
    /** A figure standing on [cells], or parts of a building added to them (SCENARIOS-20): the cells are drawn as they are. */
    val onPlinth: Boolean,
    val parts: List<Part>,
    /** SCENARIOS-29: its boards and grain run up and down: posts. */
    val upright: Boolean = false,
) {
    /** One solid of a piece, in its own colour. [top] is its highest point; a drum's lid domes up [Drum.DOME] of its radius over its rim. */
    /** Whether any of it lies over the cell [p]. */
    internal fun reaches(p: Pos): Boolean = parts.any { i -> when (i) {
        is Box -> i.x1 > p.x && i.x0 < p.x + 1 && i.z1 > p.y && i.z0 < p.y + 1
        is Slab -> { val t = i.thick / 2; maxOf(i.x0, i.x1) + t > p.x && minOf(i.x0, i.x1) - t < p.x + 1 && maxOf(i.z0, i.z1) + t > p.y && minOf(i.z0, i.z1) - t < p.y + 1 }
        is Drum -> i.x + i.r > p.x && i.x - i.r < p.x + 1 && i.z + i.r > p.y && i.z - i.r < p.y + 1
    } }

    sealed interface Part { val rgb: Int; val top: Double }
    class Box(val x0: Double, val x1: Double, val z0: Double, val z1: Double, val y0: Double, val y1: Double, override val rgb: Int) : Part { override val top get() = y1 }
    /**
     * An upright slab from ([x0], [z0]) to ([x1], [z1]), [thick] across, with the heights [tops] at equal steps along its upper edge. It stands on [y0]; a [deep] one is a
     * beam that thick from top to bottom, clear of [y0] where it rises.
     */
    class Slab(val x0: Double, val z0: Double, val x1: Double, val z1: Double, val thick: Double, val y0: Double, val tops: List<Double>, override val rgb: Int, val deep: Double? = null) : Part { override val top get() = tops.max() }
    class Drum(val x: Double, val z: Double, val r: Double, val y0: Double, val y1: Double, override val rgb: Int) : Part {
        override val top get() = y1 + r * DOME
        companion object { const val DOME = 0.4 }
    }

    /**
     * The drawing board of a piece: `a` runs along it from its back to its front and `c` across it, both from its middle, and [q] quarters clockwise turn that onto
     * the table. Heights count from [y].
     */
    private class Pen(cells: List<Pos>, val q: Int, val y: Double) {
        private val x0 = cells.minOf { it.x }; private val x1 = cells.maxOf { it.x } + 1; private val z0 = cells.minOf { it.y }; private val z1 = cells.maxOf { it.y } + 1
        private val cx = (x0 + x1) / 2.0; private val cz = (z0 + z1) / 2.0
        /** Half its length and half its width. */
        val len = (if (q % 2 == 0) x1 - x0 else z1 - z0) / 2.0
        val wid = (if (q % 2 == 0) z1 - z0 else x1 - x0) / 2.0
        val parts = ArrayList<Part>()
        /** The middles of the cells, as the piece sees them. */
        val own: List<Pair<Double, Double>> = cells.map { p -> val x = p.x + 0.5 - cx; val z = p.y + 0.5 - cz; when (q) { 0 -> x to z; 1 -> z to -x; 2 -> -x to -z; else -> -z to x } }

        private fun x(a: Double, c: Double) = cx + when (q) { 0 -> a; 1 -> -c; 2 -> -a; else -> c }
        private fun z(a: Double, c: Double) = cz + when (q) { 0 -> c; 1 -> a; 2 -> -c; else -> -a }

        fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, rgb: Int) {
            val xa = x(a0, c0); val xb = x(a1, c1); val za = z(a0, c0); val zb = z(a1, c1)
            parts += Box(minOf(xa, xb), maxOf(xa, xb), minOf(za, zb), maxOf(za, zb), y + y0, y + y1, rgb)
        }
        fun beam(a0: Double, c0: Double, a1: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int, deep: Double? = null) {
            parts += Slab(x(a0, c0), z(a0, c0), x(a1, c1), z(a1, c1), t, y + y0, tops.map { y + it }, rgb, deep)
        }
        /** A slab along the piece at `c` across it, and one across it at `a`. */
        fun slope(a0: Double, a1: Double, c: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int, deep: Double? = null) = beam(a0, c, a1, c, t, y0, tops, rgb, deep)
        fun across(a: Double, c0: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, rgb: Int) = beam(a, c0, a, c1, t, y0, tops, rgb)
        fun drum(a: Double, c: Double, r: Double, y0: Double, y1: Double, rgb: Int) { parts += Drum(x(a, c), z(a, c), r, y + y0, y + y1, rgb) }

        fun piece(cells: List<Pos>, surface: Surface, plain: Int, onPlinth: Boolean = false) = WholePiece(cells, surface, plain, q % 2 == 1, onPlinth, parts)
    }

    companion object {
        /** SCENARIOS-29: how far in the walls of a pillbox lean, in inches, and how high its slits reach. */
        const val LEAN = 0.4
        const val SLIT = 1.75
        private val VEHICLES = setOf(Look.TANK, Look.TRUCK, Look.GUN)
        private val LOOKS = VEHICLES + setOf(Look.BEAMS, Look.CART, Look.WRECK, Look.WAGON, Look.BOILER)

        // the last table worked out: the views ask again for the same board each time they are drawn
        private var last: Pair<Board, List<WholePiece>>? = null

        /** SCENARIOS-29: a thing that is no piece ([TableScatter]): drawn over cell [at], known to no rule. */
        internal fun loose(at: Pos, surface: Surface, plain: Int, turned: Boolean, parts: List<Part>, upright: Boolean = false) = WholePiece(listOf(at), surface, plain, turned, true, parts, upright)

        /** The whole pieces of [board]. A cell with such a look that is in no piece, or in one of another shape (two beams in a ruin), is not among them. */
        fun of(board: Board): List<WholePiece> {
            last?.let { (b, l) -> if (b === board) return l }
            return board.features.flatMap { f -> pieces(board, f) }.also { last = board to it }
        }

        private fun pieces(board: Board, f: TerrainFeature): List<WholePiece> {
            StatueFigure.of(f.kind, f.name)?.let { figure ->
                val plinth = f.cells.filter { it.up == 0 && board.at(it) == Terrain.WALL }
                return if (plinth.isEmpty()) emptyList() else listOf(statue(board, figure, plinth, f.turn))
            }
            return dressed(board, f) + f.cells.filter { it.up == 0 && board.obstacleAt(it) > 0 && board.lookAt(it) in LOOKS }.groupBy { board.lookAt(it) }.mapNotNull { (look, cells) -> piece(board, look, cells, f.turn, f.dress) }
        }

        private fun piece(board: Board, look: Look, cells: List<Pos>, turn: Int, dress: Dress? = null): WholePiece? {
            val g = board.groundAt(cells.first()).toDouble(); val oh = cells.maxOf { board.obstacleAt(it) }.toDouble()
            // the way it was turned; a piece whose cells lie another way (one of a table saved before pieces had a turn) is turned on until it lies along them
            val pen = (0..3).map { Pen(cells, (turn + it).mod(4), g) }.firstOrNull { it.fits(look) } ?: return null
            when (look) {
                Look.BEAMS -> { pen.beams(oh); return pen.piece(cells, Surface.PLANKS, 0x6A4C2C) }
                Look.WAGON -> { pen.brokenWagon(oh); return pen.piece(cells, Surface.PLANKS, 0x7A5A34) }
                Look.BOILER -> pen.boiler(oh)
                Look.CART -> { pen.cart(oh); return pen.piece(cells, Surface.PLANKS, 0x6A4C2C) }
                Look.WRECK -> pen.wreck(oh)
                Look.TANK -> pen.tank(oh)
                Look.TRUCK -> pen.transport(oh)
                else -> if (dress == Dress.GUN_PIT) pen.fieldGun(oh) else pen.gun(oh)
            }
            return pen.piece(cells, Surface.METAL, 0x4A4A3A)
        }

        /** Whether the cells lie as the drawing of [look] does. */
        private fun Pen.fits(look: Look): Boolean = when (look) {
            in VEHICLES, Look.BOILER -> len >= wid
            Look.WAGON -> len > wid && wid == 2.0
            Look.CART -> wid == 0.5 && len >= 1 && own.size == (2 * len).toInt()
            // four cells in a row and two beside its middle
            Look.BEAMS -> len == 2.0 && wid == 1.0 && own.size == 6 && own.count { it.second > 0 } == 4 && own.all { (a, c) -> c > 0 || abs(a) < 1 }
            // a whole row, and one beside it that stops short of the front
            else -> wid == 1.0 && len > wid && own.count { it.second < 0 } == (2 * len).toInt() &&
                own.filter { it.second > 0 }.map { it.first }.let { r -> r.isNotEmpty() && r.min() == 0.5 - len && r.size < 2 * len && r.max() - r.min() == r.size - 1.0 }
        }

        /** SCENARIOS-20: what is added to the cells of a piece with a [Dress], by what it is made of. Looks only: a crane's arm and a mill's sails stop nobody. */
        private fun dressed(board: Board, f: TerrainFeature): List<WholePiece> {
            val cells = f.cells.filter { it.up == 0 || f.dress == Dress.BARGE || f.dress == Dress.WAGON }.map { it.flat }.ifEmpty { return emptyList() }
            val out = ArrayList<WholePiece>()
            fun made(of: Surface, plain: Int, y: Double = 0.0, draw: Pen.() -> Unit) { out += Pen(cells, f.turn, y).also(draw).piece(cells, of, plain, onPlinth = true) }
            fun wood(draw: Pen.() -> Unit) = made(Surface.PLANKS, 0x7A5A34, draw = draw)
            fun iron(draw: Pen.() -> Unit) = made(Surface.METAL, 0x4A4A3A, draw = draw)
            /** A band round the whole piece; its roof stays in sight on the 2D map. */
            fun Pen.band(y0: Double, y1: Double, out: Double, rgb: Int) {
                for (s in listOf(-1.0, 1.0)) { box(-len - out, len + out, y0, y1, s * (wid - 0.02), s * (wid + out), rgb); box(s * (len - 0.02), s * (len + out), y0, y1, -wid, wid, rgb) }
            }
            when (f.dress) {
                // SCENARIOS-25: the track along the top, sleepers under two rails; the wagon on it stands over its middle
                Dress.EMBANKMENT -> {
                    val y = board.groundAt(cells.first()).toDouble()
                    // the inches of it with no wagon on them: seen from above, the wagon hides the track
                    val open = cells.map { board.featureAt(it) === f }
                    fun Pen.track(draw: (Double) -> Unit) = own.forEachIndexed { i, (a, c) -> if (a == 0.5 && open[i]) draw(c) }
                    made(Surface.PLANKS, 0x7A5A34, y) { track { c -> box(-1.5, 1.5, 0.0, 0.07, c - 0.2, c + 0.2, 0x3E3022) } }
                    made(Surface.METAL, 0x4A4A3A, y) { track { c -> for (s in listOf(-1.0, 1.0)) box(s - 0.06, s + 0.06, 0.07, 0.2, c - 0.5, c + 0.5, 0x55504A) } }
                }
                Dress.WAGON -> {
                    val y = f.cells.first().let { board.heightAt(it) - 3.0 }                                  // SCENARIOS-25: it may stand on an embankment or a bridge
                    fun wood(draw: Pen.() -> Unit) = made(Surface.PLANKS, 0x7A5A34, y, draw)
                    fun iron(draw: Pen.() -> Unit) = made(Surface.METAL, 0x4A4A3A, y, draw)
                    wood { for (s in listOf(-1.0, 1.0)) { box(-1.0, 1.0, 0.72, 2.7, s * wid, s * (wid + 0.07), 0x54291E); box(-0.04, 0.04, 0.72, 2.7, s * wid, s * (wid + 0.1), 0x2E2019) } }
                    iron {
                        band(0.0, 0.62, 0.03, 0x25221F); band(2.86, 2.97, 0.05, 0x3A3430)
                        for (s in listOf(-1.0, 1.0)) {
                            for (a in listOf(-3.9, -2.6, 2.6, 3.9)) box(a - 0.05, a + 0.05, 0.62, 2.86, s * wid, s * (wid + 0.05), 0x3A3430)
                            box(-1.9, 1.9, 2.7, 2.78, s * wid, s * (wid + 0.09), 0x55504A)                    // the rail its door slides on
                            for (a in listOf(-2.9, -1.9, 1.9, 2.9)) wheel(a, 0.4, 0.4, s * (wid + 0.02), s * (wid + 0.12), 0x4A4038)
                        }
                        for (e in listOf(-1.0, 1.0)) for (c in listOf(-1.1, 1.1)) box(e * len, e * (len + 0.16), 0.75, 1.0, c - 0.14, c + 0.14, 0x55504A)   // buffers
                    }
                }
                Dress.WATER_TOWER -> iron {
                    for (y in listOf(0.7, 2.0, 3.3, 4.6)) band(y, y + 0.14, 0.04, 0x54402F)
                    box(len, len + 0.7, 2.4, 2.62, -1.2, -0.95, 0x4A4A3A); box(len + 0.5, len + 0.7, 1.7, 2.4, -1.2, -0.95, 0x4A4A3A)      // the spout
                }
                Dress.CRANE -> iron {
                    for (a in listOf(-1.0, 1.0)) for (c in listOf(-1.0, 1.0)) box(a * (len - 0.3), a * (len + 0.05), 0.0, 4.95, c * (wid - 0.3), c * (wid + 0.05), 0x5A4A38)
                    band(4.6, 4.92, 0.04, 0x5A4A38)
                    for (s in listOf(-1.0, 1.0)) { slope(-len + 0.2, len - 0.2, s * (wid + 0.02), 0.06, 0.0, listOf(0.5, 4.6), 0x6A5640, 0.24); slope(-len + 0.2, len - 0.2, s * (wid + 0.02), 0.06, 0.0, listOf(4.6, 0.5), 0x6A5640, 0.24) }
                    box(len - 0.75, len - 0.3, 5.0, 7.3, -0.22, 0.22, 0x5A4A38)                                 // the mast, on the deck's edge
                    slope(len - 1.7, len + 3.0, 0.0, 0.26, 5.0, listOf(6.5, 9.0), 0x6A5640, 0.26)               // the arm over the quay
                    box(len + 2.74, len + 2.8, 4.6, 8.7, -0.03, 0.03, 0x2A2826); box(len + 2.6, len + 2.94, 4.25, 4.6, -0.12, 0.12, 0x3A3632)     // its cable and hook
                }
                Dress.BARGE -> wood {
                    box(-len + 0.12, len - 0.12, -1.3, -0.26, -wid + 0.12, wid - 0.12, 0x4A3A2A)              // the hull under the deck
                    for (s in listOf(-1.0, 1.0)) { box(-len, len, -0.3, 0.1, s * (wid - 0.1), s * wid, 0x3E2F22); box(s * (len - 0.1), s * len, -0.3, 0.1, -wid, wid, 0x3E2F22) }
                }
                Dress.WINDMILL -> {
                    wood {
                        val a = len + 0.22
                        beam(a, -2.3, a, 2.3, 0.14, 0.0, listOf(1.7, 6.7), 0x5E4630, 0.24)                    // a whole arm, and one snapped off
                        beam(a, -1.9, a, 0.4, 0.14, 0.0, listOf(6.3, 3.9), 0x5E4630, 0.24)
                        for (k in 0..4) { val c = 0.8 + k * 0.32; val y = 4.2 + c * 1.087; beam(a, c - 0.35, a, c + 0.45, 0.06, 0.0, listOf(y + 0.42, y - 0.42), 0x7A6040, 0.1) }     // the slats of one sail
                    }
                    iron { box(len, len + 0.4, 3.95, 4.45, -0.25, 0.25, 0x3A3632) }
                }
                Dress.CHIMNEY -> made(Surface.BRICK, 0x8A7F70, board.groundAt(cells.first()) + TableMeshes.PLINTH) {
                    val red = 0x8A7F70
                    box(-1.1, 1.1, 0.0, 1.6, -1.1, 1.1, red); box(-0.95, 0.95, 1.6, 4.0, -0.95, 0.95, red); box(-1.03, 1.03, 1.55, 1.8, -1.03, 1.03, 0x9A8F80)
                    box(-0.62, 0.62, 4.0, 4.02, -0.62, 0.62, 0x120F0D)                                          // the flue
                    box(-0.95, 0.95, 4.0, 4.7, -0.95, -0.62, red); box(-0.95, -0.62, 4.0, 5.5, -0.95, 0.35, red); box(0.62, 0.95, 4.0, 4.35, -0.95, 0.5, red); box(-0.95, -0.3, 4.0, 4.4, 0.62, 0.95, red)
                }
                Dress.FOUNTAIN -> {
                    val y = board.groundAt(cells.first()) + TableMeshes.BASIN
                    made(Surface.WATER, 0x24393A, y) { box(-len + 0.25, len - 0.25, 0.0, 0.08, -wid + 0.25, wid - 0.25, 0x24393A) }
                    made(Surface.STATUE, 0xA49E92, y) {
                        val pale = 0xA49E92
                        for (s in listOf(-1.0, 1.0)) { box(-len, len, 0.0, 0.32, s * (wid - 0.26), s * wid, pale); box(s * (len - 0.26), s * len, 0.0, 0.32, -wid, wid, pale) }
                        drum(0.0, 0.0, 0.3, 0.0, 1.2, 0x8A8478); drum(0.0, 0.0, 0.8, 1.15, 1.32, pale); drum(0.0, 0.0, 0.16, 1.3, 2.1, 0x8A8478)
                    }
                }
                // lumps of coal, more of them toward the middle
                Dress.COAL -> made(Surface.ROCK, 0x6A655C) {
                    box(-len + 0.1, len - 0.1, 0.0, 0.04, -wid + 0.1, wid - 0.1, 0x1B1A19)
                    for ((i, at) in own.withIndex()) for (k in 0..2) {
                        val (a, c) = at; val far = maxOf(abs(a) / len, abs(c) / wid); val h = 0.12 + 0.42 * (1 - far) - 0.05 * k
                        val o = ((i * 7 + k * 5) % 11) / 11.0 - 0.5; val u = ((i * 5 + k * 3) % 7) / 7.0 - 0.5
                        beam(a + o * 0.5 - 0.2, c + u * 0.6 - 0.12, a + o * 0.5 + 0.2, c + u * 0.6 + 0.12 * (k - 1), 0.42, 0.0, listOf(h, h * 0.7), if ((i + k) % 3 == 0) 0x33302E else 0x242220)
                    }
                }
                // SCENARIOS-29
                Dress.PILLBOX -> made(Surface.CONCRETE, TableMeshes.CONCRETE) {
                    // walls as thick as their cells, cast in one with the edge of the roof; it runs on over the slits and the doors
                    val roof = 3.04; val themed = TableLook.of(board) != null
                    for ((i, at) in own.withIndex()) {
                        val (a, c) = at; val ob = board.obstacleAt(cells[i]); val rgb = if ((i * 7) % 5 == 0) 0x6E6B62 else if ((i * 3) % 4 == 0) 0x7E7B71 else TableMeshes.CONCRETE
                        val low = if (ob >= 3) 0.0 else if (ob > 0) (if (themed) SLIT else 2.3) else if (abs(a) > len - 1 || abs(c) > wid - 1) (if (themed) 2.6 else 2.7) else continue
                        // SCENARIOS-29: the outer faces lean, drawn by the table; the wall behind them stands as far in as they do at the top
                        val k = if (themed) LEAN else 0.0; val a0 = maxOf(a - 0.5, -len + k); val a1 = minOf(a + 0.5, len - k); val c0 = maxOf(c - 0.5, -wid + k); val c1 = minOf(c + 0.5, wid - k)
                        box(a0, a1, low, if (themed) 2.8 else roof, c0, c1, rgb)
                        if (themed) box(a - 0.5, a + 0.5, 2.78, roof, c - 0.5, c + 0.5, rgb)
                        if (ob in 1..2) box(a0, a1, 0.0, ob + 0.02, c0, c1, rgb)
                    }
                    if (themed) {
                        // SCENARIOS-29: the lip of its roof slab, and the cross its garrison cast on it
                        for (s in listOf(-1.0, 1.0)) { box(-len - 0.1, len + 0.1, 2.78, 3.08, s * (wid - 0.02), s * (wid + 0.1), 0x6A675E); box(s * (len - 0.02), s * (len + 0.1), 2.78, 3.08, -wid, wid, 0x6A675E) }
                        box(len - 0.62, len - 0.36, 3.04, 4.0, -0.13, 0.13, 0x7E7B71); box(len - 0.6, len - 0.38, 3.52, 3.74, -0.4, 0.4, 0x7E7B71)
                    }
                }

                Dress.FELLED_TREE -> wood {
                    val bark = 0x3E3226; val wood = 0x4A3B2C; val pale = 0x8A7450
                    box(-len + 0.05, -len + 0.3, 0.0, 0.95, -0.55, 0.45, bark)                                 // the roots, torn out of the ground
                    beam(-len + 0.1, 0.3, -len + 0.5, 0.85, 0.12, 0.0, listOf(0.7, 0.1), bark); beam(-len + 0.1, -0.4, -len + 0.5, -0.9, 0.12, 0.0, listOf(0.6, 0.1), bark)
                    beam(-len + 0.25, 0.0, 0.3, 0.1, 0.5, 0.0, listOf(0.6, 0.55, 0.48), wood); beam(0.3, 0.1, len - 0.5, -0.1, 0.3, 0.0, listOf(0.48, 0.3), wood)
                    for (k in 0 until (2 * len).toInt() - 1) {                                                   // branches to both sides, longest in the middle of the crown
                        val a = -len * 0.35 + k * (len * 1.25) / (2 * len - 1); val s = if (k % 2 == 0) 1.0 else -1.0; val far = 0.9 - 0.12 * (k % 3)
                        beam(a, 0.0, minOf(len - 0.05, a + 0.75), s * far, 0.13, 0.0, listOf(0.45, 0.62 + 0.12 * (k % 3)), if (k % 3 == 0) bark else wood, 0.13)
                        beam(minOf(len - 0.4, a + 0.4), s * far * 0.5, minOf(len - 0.05, a + 0.5), s * minOf(0.95, far + 0.05), 0.08, 0.0, listOf(0.5, 0.2), bark, 0.08)
                    }
                    box(-len * 0.35, -len * 0.35 + 0.16, 0.5, 0.6, -0.12, 0.2, pale)                             // where a shell cut it
                }
                Dress.LANDSHIP -> iron {
                    val steel = 0x4A4A3A; val rust = 0x5A3A26; val track = 0x2A2723; val out = 0.28
                    for (s in listOf(-1.0, 1.0)) {
                        // a track frame down each side, cut away at the foot of its nose and tail, its links standing proud of it
                        box(-len + 0.9, len - 1.4, 0.0, 0.9, s * (wid - 0.02), s * (wid + out), track); box(-len + 0.35, len - 0.6, 0.9, 1.9, s * (wid - 0.02), s * (wid + out), steel)
                        box(-len, len + 0.25, 1.9, 4.2, s * (wid - 0.02), s * (wid + out), steel); box(-len + 0.5, len - 0.3, 4.2, 4.94, s * (wid - 0.02), s * (wid + out), track)
                        var a = -len + 0.7
                        while (a < len - 0.6) { box(a, a + 0.22, 4.3, 4.98, s * (wid + out - 0.02), s * (wid + out + 0.07), 0x3A352E); box(a + 0.3, a + 0.52, 0.0, 0.8, s * (wid + out - 0.02), s * (wid + out + 0.07), 0x3A352E); a += 0.7 }
                        box(len - 0.02, len + 0.3, 2.0, 4.3, s * (wid - 0.7), s * wid, track)                    // the horns of its nose
                        // the sponson and its gun, the one on the ladder's side torn off
                        if (s < 0) { box(-0.9, 1.3, 1.5, 3.4, s * (wid + out), s * (wid + 0.72), rust); box(1.3, 2.7, 2.3, 2.58, s * (wid + 0.4), s * (wid + 0.62), steel) }
                        else { box(0.4, 2.2, 1.6, 3.3, s * (wid + out), s * (wid + out + 0.03), 0x17120F); box(0.2, 2.4, 3.3, 3.5, s * (wid + out), s * (wid + out + 0.1), rust) }
                    }
                    box(-1.2, 0.2, 5.0, 5.05, -0.9, 0.7, rust); box(1.4, 2.4, 5.0, 5.04, -0.5, 0.5, 0x1C1814)      // plates and an open hatch on the roof
                    box(-len - 0.14, -len + 0.02, 0.2, 4.9, -0.95, -0.05, track)                                 // the broken track, hanging from the tail and lying out behind it
                    beam(-len - 1.3, -0.5, -len - 0.1, -0.5, 0.86, 0.0, listOf(0.12, 0.2, 1.3), track, 0.16)
                    for (k in 0..5) box(-len - 0.2, -len - 0.12, 0.5 + k * 0.75, 0.62 + k * 0.75, -0.98, -0.02, 0x4A4038)
                }
                Dress.SPOIL -> made(Surface.EARTH_SIDE, 0x4A3E30) {
                    for (s in listOf(-1.0, 1.0)) { box(-len + 1.1, len + 0.3, 0.0, 0.8, s * (wid - 0.02), s * (wid + 0.3), 0x4A3E30); box(-len + 2.3, len + 0.14, 0.8, 2.2, s * (wid - 0.02), s * (wid + 0.14), 0x54462F) }
                    box(len - 0.02, len + 0.3, 0.0, 1.0, -wid, wid, 0x4A3E30); box(len - 0.02, len + 0.15, 1.0, 2.8, -wid + 0.6, wid - 0.9, 0x54462F)
                    beam(len - 1.6, wid + 0.2, len + 0.1, wid + 0.45, 0.16, 0.0, listOf(1.9, 0.2), 0x6A4C2C, 0.16)    // a pit prop thrown out with the earth
                }
                // SCENARIOS-29: one of a broken outline, on a table with a setting, has only the posts its walls are drawn with
                Dress.STRONGPOINT -> if (TableLook.of(board) == null || cells.size == f.w * f.h) wood {
                    val post = 0x4E3B27; val top = cells.maxOf { board.groundAt(it) }.toDouble()
                    for (s in listOf(-1.0, 1.0)) box(len - 0.1, len + 0.08, 0.0, top, s * (wid - 0.1), s * (wid + 0.08), post)
                    for (y in listOf(top * 0.32, top * 0.68)) { box(len, len + 0.07, y, y + 0.2, -wid, wid, post); box(-len, len, y, y + 0.2, -wid - 0.07, -wid, post) }
                    box(-len - 0.08, -len + 0.1, 0.0, top, -wid - 0.08, -wid + 0.1, post)
                }
                // SCENARIOS-27: a kerb of quarry stone round the ichor, flat enough to step over, and a boulder at each corner
                Dress.ICHOR_PIT -> made(Surface.ROCK, 0x6A655C) {
                    val stone = 0x6A655C; val dark = 0x565148
                    for (s in listOf(-1.0, 1.0)) {
                        box(-1.05, 1.05, 0.0, 0.16, s * (wid - 0.08) - 0.1, s * (wid - 0.08) + 0.1, stone); box(s * (len - 0.08) - 0.1, s * (len - 0.08) + 0.1, 0.0, 0.16, -1.05, 1.05, stone)
                        for (e in listOf(-1.0, 1.0)) { box(e * (len - 0.95) - 0.28, e * (len - 0.95) + 0.28, 0.0, 0.3, s * (wid - 0.95) - 0.22, s * (wid - 0.95) + 0.22, dark); box(e * (len - 0.5) - 0.18, e * (len - 0.5) + 0.18, 0.0, 0.2, s * (wid - 0.45) - 0.16, s * (wid - 0.45) + 0.16, stone) }
                    }
                }
                Dress.CROSS -> made(Surface.LIMESTONE, 0x8E8570) {
                    // a tall stone cross on a stepped base, chipped by splinters, the stones of its foot fallen about
                    val pale = 0x8E8570; val dark = 0x7E7662
                    box(-len + 0.12, len - 0.12, 0.3, 0.55, -wid + 0.12, wid - 0.12, dark); box(-len + 0.34, len - 0.34, 0.55, 0.85, -wid + 0.34, wid - 0.34, pale)
                    beam(0.0, -0.26, 0.0, 0.26, 0.46, 0.85, listOf(1.5, 1.5), pale); beam(0.0, -0.13, 0.0, 0.13, 0.22, 1.5, listOf(3.55, 3.5), pale)
                    beam(0.0, -0.82, 0.0, 0.62, 0.2, 0.0, listOf(2.95, 2.95), pale, 0.26); beam(0.0, 0.62, 0.0, 0.78, 0.2, 0.0, listOf(2.95, 2.75), dark, 0.18)       // one arm broken short
                    beam(len - 0.5, wid - 0.4, len - 0.1, wid - 0.1, 0.3, 0.0, listOf(0.5, 0.34), dark); beam(-len + 0.1, -wid + 0.3, -len + 0.4, -wid + 0.1, 0.24, 0.0, listOf(0.5, 0.42), pale)
                }
                Dress.SHRINE -> {
                    // a wooden shrine under a pitched roof, a great shell standing in it
                    wood {
                        val oak = 0x5E4A32; val a = len - 0.14; val c = wid - 0.14
                        for (s in listOf(-1.0, 1.0)) for (e in listOf(-1.0, 1.0)) box(e * a - 0.09, e * a + 0.09, 0.3, 2.2, s * c - 0.09, s * c + 0.09, oak)
                        box(-a - 0.05, -a + 0.05, 0.3, 2.2, -c, c, 0x6E5638); for (s in listOf(-1.0, 1.0)) { box(-a, a, 0.3, 0.75, s * c - 0.05, s * c + 0.05, 0x6E5638); box(-a, a, 1.95, 2.2, s * c - 0.07, s * c + 0.07, oak) }
                        box(-0.5, 0.5, 0.3, 0.6, -0.5, 0.5, 0x7A6040)
                    }
                    made(Surface.ROOFTILES, 0x74432F) { for (s in listOf(-1.0, 1.0)) beam(0.0, 0.0, 0.0, s * (wid + 0.12), 2 * len + 0.2, 2.0, listOf(3.05, 2.12), 0x74432F, 0.1) }
                    iron { drum(0.0, 0.0, 0.3, 0.6, 1.35, 0x5A5E4C); drum(0.0, 0.0, 0.2, 1.35, 1.65, 0x6A6E58); drum(0.0, 0.0, 0.31, 0.72, 0.82, 0xA08040); box(len + 0.05, len + 0.1, 2.2, 2.75, -0.04, 0.04, 0x8E8A7E); box(len + 0.05, len + 0.1, 2.5, 2.58, -0.16, 0.16, 0x8E8A7E) }
                }
                Dress.STONEWORK, Dress.CANAL, Dress.GUN_PIT, Dress.CRATER, Dress.COTTAGE, Dress.FARMHOUSE, Dress.FACTORY, Dress.CHURCH, Dress.FORT, Dress.VILLA, Dress.TOWNHOUSE, Dress.STATION, Dress.GRAVES, null -> {}
            }
            return out
        }

        /** A wheel on edge, [r] in radius about ([a], [y]), its faces at [c0] and [c1] across the piece. */
        private fun Pen.wheel(a: Double, y: Double, r: Double, c0: Double, c1: Double, rgb: Int) {
            box(a - r, a + r, y - r * 0.45, y + r * 0.45, c0, c1, rgb); box(a - r * 0.45, a + r * 0.45, y - r, y + r, c0, c1, rgb); box(a - r * 0.75, a + r * 0.75, y - r * 0.75, y + r * 0.75, c0, c1, rgb)
        }

        /** SCENARIOS-20: a wagon on its side, broken in two: its roof to one side, the frame and the wheels to the other. */
        private fun Pen.brokenWagon(oh: Double) {
            val red = 0x6E3828; val dark = 0x2A2522; val rust = 0x54402F
            for (s in listOf(-1.0, 1.0)) {
                val k = if (s < 0) 0.0 else 0.12                                                                 // one half lies a little askew
                box(s * 1.1, s * (len - 0.05), 0.0, oh, -1.25 + k, wid - 0.15 - k, red)
                box(s * 1.02, s * 1.1, 0.25, oh - 0.3, -1.0 + k, wid - 0.4 - k, 0x17120F)                       // the dark inside
                slope(s * 1.1, s * 1.9, wid - 0.1 - k, 0.12, 0.0, listOf(oh * 0.35, oh * 0.9), 0x5E5044)        // the roof, torn at the break
                box(s * 1.8, s * (len - 0.05), 0.0, oh * 0.97, wid - 0.15 - k, wid - 0.03 - k, 0x5E5044)
                box(s * 1.2, s * (len - 0.1), 0.35, oh - 0.35, -1.5 + k, -1.25 + k, dark)                       // the frame
                for (y in listOf(0.6, oh - 0.6)) wheel(s * (len - 1.0), y, 0.42, -1.85 + k, -1.5 + k, rust)
                for (a in listOf(1.7, 2.6, 3.5)) box(s * (a - 0.05), s * (a + 0.05), 0.0, oh + 0.0, -1.29 + k, wid - 0.02 - k, dark)
            }
        }

        /** SCENARIOS-20: a boiler torn from its bed: the barrel in hoops, the firebox at its back, a stub of pipe. */
        private fun Pen.boiler(oh: Double) {
            val iron = 0x4A4A3A; val rust = 0x5C402C
            box(-len + 0.7, len - 0.2, oh * 0.08, oh * 0.92, -0.5, 0.5, iron); box(-len + 0.7, len - 0.2, oh * 0.24, oh * 0.76, -0.85, 0.85, iron); box(-len + 0.7, len - 0.2, oh * 0.15, oh * 0.85, -0.7, 0.7, iron)
            for (a in listOf(-len + 1.1, 0.35, len - 0.45)) { box(a - 0.07, a + 0.07, oh * 0.06, oh * 0.95, -0.54, 0.54, rust); box(a - 0.07, a + 0.07, oh * 0.22, oh * 0.78, -0.9, 0.9, rust) }
            box(-len + 0.06, -len + 0.8, 0.0, oh, -0.9, 0.9, 0x3A3630)                                         // the firebox
            box(-len + 0.02, -len + 0.06, oh * 0.2, oh * 0.55, -0.35, 0.35, 0x17120F)
            box(len - 0.2, len - 0.12, oh * 0.35, oh * 0.65, -0.35, 0.35, 0x2A2622)
            for (a in listOf(-0.1, len - 0.8)) box(a, a + 0.25, 0.0, oh * 0.3, -0.75, 0.75, 0x3A2E26)           // its cradles
        }

        /** SCENARIOS-6: a wrecked tank: tracks, a hull with its glacis, the turret knocked askew and its barrel drooping. */
        private fun Pen.tank(oh: Double) {
            val steel = 0x4A4A3A; val rust = 0x5A3A26; val track = 0x26231F
            box(-len + 0.05, len - 0.05, 0.0, 1.0, -wid + 0.05, -wid + 0.45, track)
            box(-len + 0.05, len - 0.05, 0.0, 1.0, wid - 0.45, wid - 0.05, track)
            box(-len + 0.35, len - 0.6, 0.5, 1.7, -wid + 0.45, wid - 0.45, steel)
            slope(len - 0.6, len - 0.1, 0.0, wid * 2 - 0.9, 0.5, listOf(1.7, 0.9), rust)             // the glacis
            box(-len + 0.6, 0.4, 1.7, oh * 0.82, -0.7, 0.75, rust)                                     // the turret, knocked off-centre
            slope(0.4, len - 0.05, 0.1, 0.18, oh * 0.62, listOf(oh * 0.74, oh * 0.5), steel)            // the barrel, drooping
            slope(-len + 0.8, -len + 1.4, 0.4, 0.1, oh * 0.82, listOf(oh, oh * 0.86), 0x3A3A30)        // a blown hatch, standing up
        }

        /** SCENARIOS-6: a burnt-out transport: chassis, a scorched cab, the bed's sides and bare hoops, a wheel off. */
        private fun Pen.transport(oh: Double) {
            val burnt = 0x3A2E26; val rust = 0x6A4430; val tyre = 0x1E1C1A
            box(-len + 0.1, len - 0.1, 0.25, 0.5, -wid + 0.25, wid - 0.25, 0x2A2420)                  // the chassis
            box(len - 1.3, len - 0.15, 0.5, oh * 0.9, -wid + 0.2, wid - 0.2, burnt)                   // the scorched cab
            for (side in listOf(-1.0, 1.0)) slope(-len + 0.15, len - 1.4, side * (wid - 0.25), 0.08, 0.5, listOf(1.2, 1.0, 0.75), rust)   // the bed's sides, buckled
            for (k in 0..2) { val a = -len + 0.5 + k * 1.0; slope(a, a + 0.08, 0.0, wid * 2 - 0.4, 1.0, listOf(oh, oh * 0.92), 0x2A2420) }   // bare hoops
            for (a in listOf(-len + 0.7, len - 0.8)) {
                box(a - 0.3, a + 0.3, 0.0, 0.6, -wid + 0.02, -wid + 0.22, tyre)
                if (a < 0) box(a - 0.3, a + 0.3, 0.0, 0.6, wid - 0.22, wid - 0.02, tyre)
            }
            drum(len - 0.8, wid + 0.3, 0.3, 0.0, 0.12, tyre)                                           // a wheel off, lying flat
        }

        /** SCENARIOS-6: a wrecked field gun: a split trail, the shield, the barrel nosed into the ground, a wheel lying flat. */
        private fun Pen.gun(oh: Double) {
            val iron = 0x4E4A40; val wood = 0x5A4028
            slope(-len + 0.1, 0.2, -0.25, 0.14, 0.0, listOf(0.1, 0.7), wood)                            // the split trail, one leg
            slope(-len + 0.4, 0.2, 0.3, 0.14, 0.0, listOf(0.15, 0.6), wood)                             // and the other
            slope(0.1, 0.25, 0.0, wid * 2 - 0.5, 0.2, listOf(oh, oh * 0.8), iron)                       // the shield, its top torn
            slope(0.25, len - 0.1, 0.0, 0.16, 0.0, listOf(0.9, 0.25), 0x6A5A40)                       // the barrel, nosed into the ground
            box(-0.2, 0.2, 0.0, 1.0, -wid + 0.05, -wid + 0.2, 0x3A2A1E)                                  // a wheel on its axle
            drum(0.6, wid - 0.4, 0.38, 0.0, 0.1, 0x3A2A1E)                                               // the other, lying flat
        }

        /** SCENARIOS-29: a field gun in its pit, whole: two wheels, a split trail, the shield and the barrel over it. */
        private fun Pen.fieldGun(oh: Double) {
            val iron = 0x4E4A40; val wood = 0x5A4028
            for (s in listOf(-1.0, 1.0)) wheel(0.15, 0.62, 0.6, s * 0.68, s * 0.84, 0x4A3626)
            box(0.05, 0.25, 0.52, 0.72, -0.7, 0.7, 0x3A3630)                                              // the axle
            slope(-len + 0.05, 0.15, -0.28, 0.16, 0.0, listOf(0.16, 0.85), wood); slope(-len + 0.05, 0.15, 0.28, 0.16, 0.0, listOf(0.16, 0.85), wood)     // the trail
            across(0.42, -0.62, -0.12, 0.08, 0.45, listOf(oh * 0.9, oh), iron); across(0.42, 0.12, 0.62, 0.08, 0.45, listOf(oh, oh * 0.9), iron)          // the shield
            slope(-0.55, len - 0.04, 0.0, 0.22, 0.6, listOf(1.05, 1.5), 0x5E5A4C, 0.26)                     // the barrel
            box(-0.7, -0.4, 0.75, 1.2, -0.17, 0.17, 0x3A3630)                                             // its breech
        }

        /** Three charred timbers across each other, one end of each on the ground. */
        private fun Pen.beams(oh: Double) {
            val deep = oh * 0.36
            beam(-1.9, 0.75, 1.9, 0.3, 0.3, 0.0, listOf(deep, oh * 0.6), 0x3A2A1E, deep)
            beam(1.6, 0.78, -0.7, -0.78, 0.26, 0.0, listOf(deep, oh * 0.8), 0x4A3424, deep)
            beam(-1.5, 0.8, 0.6, -0.78, 0.28, 0.0, listOf(oh, deep), 0x5A402A, deep)
        }

        /** A cart on its side: the bed standing on its edge, its shafts to the front, a wheel still on the axle over it and one lying on the ground. */
        private fun Pen.cart(oh: Double) {
            val wood = 0x6A4C2C; val dark = 0x3A2A1E
            slope(-len + 0.06, len - 0.55, 0.28, 0.2, 0.0, listOf(oh * 0.82, oh, oh * 0.9, oh * 0.96), wood)
            for ((y, drop) in listOf(0.32 to 0.12, 0.84 to 0.1)) slope(len - 0.55, len - 0.04, 0.28, 0.1, 0.0, listOf(oh * y, oh * (y - drop)), 0x80603A, oh * 0.08)
            box(-len + 0.62, -len + 0.74, 0.0, oh * 0.68, -0.02, 0.18, dark)                            // the axle, upright now
            drum(-len + 0.68, -0.08, 0.38, oh * 0.68, oh * 0.68 + 0.1, dark)
            drum(len - 0.5, -0.1, 0.36, 0.0, 0.1, dark)
        }

        /** A burnt hulk over its five cells, its flat top at full height (models stand on it, MOVE-7), and a broken wheel in the corner it leaves free. */
        private fun Pen.wreck(oh: Double) {
            val end = own.filter { it.second > 0 }.maxOf { it.first } + 0.5             // where the shorter side stops
            fun hull(inset: Double, y0: Double, y1: Double, rgb: Int) {
                box(-len + inset, len - inset, y0, y1, -wid + inset, -inset, rgb)
                box(-len + inset, end - inset, y0, y1, -inset, wid - inset, rgb)
            }
            hull(0.03, 0.0, oh * 0.45, 0x4A3A30)
            hull(0.0, oh * 0.45, oh * 0.52, 0x6A4430)            // a torn seam of plates
            hull(0.07, oh * 0.52, oh, 0x3A2E26)
            drum(end + 0.45, 0.45, 0.36, 0.0, 0.12, 0x1E1C1A)
        }

        /** SCENARIOS-6: the figure on a statue's plinth, over the middle of its cells: a robed saint with a halo, an angel with one wing broken off, or a horseman along its longer side. */
        private fun statue(board: Board, figure: StatueFigure, cells: List<Pos>, turn: Int): WholePiece {
            val stone = 0xA49E92; val dark = 0x8A8478; val y = board.groundAt(cells.first()) + TableMeshes.PLINTH
            val tall = cells.maxOf { it.y } - cells.minOf { it.y } > cells.maxOf { it.x } - cells.minOf { it.x }
            val madeTall = if (cells.maxOf { it.y } - cells.minOf { it.y } == cells.maxOf { it.x } - cells.minOf { it.x }) false else tall != (turn % 2 == 1)
            val pen = Pen(cells, (if (figure == StatueFigure.HORSEMAN && madeTall) turn + 1 else turn).mod(4), y)
            with(pen) {
                when (figure) {
                    StatueFigure.SAINT -> {
                        box(-0.42, 0.42, 0.0, 0.9, -0.32, 0.32, dark)                 // the hem of the robe
                        box(-0.32, 0.32, 0.9, 1.8, -0.24, 0.24, stone)                // the body
                        box(-0.42, 0.42, 1.45, 1.75, -0.2, 0.2, stone)                // arms folded in prayer
                        box(-0.17, 0.17, 1.8, 2.2, -0.17, 0.17, stone)                // the head
                        across(-0.2, -0.34, 0.34, 0.06, 1.85, listOf(2.3, 2.45, 2.3), 0xB8B09C)   // the halo behind it
                    }
                    StatueFigure.ANGEL -> {
                        box(-0.36, 0.36, 0.0, 1.0, -0.28, 0.28, dark)
                        box(-0.28, 0.28, 1.0, 1.8, -0.22, 0.22, stone)
                        box(-0.15, 0.15, 1.8, 2.15, -0.15, 0.15, stone)
                        // the wings behind the shoulders, rising outward; the right one snapped off short
                        across(-0.24, -0.95, -0.2, 0.08, 1.1, listOf(2.6, 2.2, 1.9), 0xB0AA9E)
                        across(-0.24, 0.2, 0.5, 0.08, 1.2, listOf(1.9, 1.75), 0xB0AA9E)
                    }
                    StatueFigure.HORSEMAN -> {
                        for (a in listOf(-0.75, 0.55)) for (c in listOf(-0.22, 0.12)) box(a, a + 0.18, 0.0, 0.8, c, c + 0.1, dark)   // legs
                        box(-0.85, 0.8, 0.8, 1.35, -0.25, 0.25, stone)          // the body
                        box(0.7, 1.0, 1.2, 1.9, -0.13, 0.13, stone)             // the neck
                        box(0.85, 1.25, 1.75, 2.05, -0.12, 0.12, stone)         // the head
                        box(-0.25, 0.15, 1.35, 2.1, -0.2, 0.2, dark)            // the rider
                        box(-0.15, 0.08, 2.1, 2.4, -0.12, 0.12, stone)          // his head
                        box(0.0, 0.85, 1.9, 1.98, 0.2, 0.26, 0xB8B09C)          // a raised sword
                    }
                }
            }
            return pen.piece(cells, Surface.STATUE, stone, onPlinth = true)
        }
    }
}
