package tc.engine.play

import tc.engine.sim.Board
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
    /** A figure standing on [cells], which are drawn as they are. */
    val onPlinth: Boolean,
    val parts: List<Part>,
) {
    /** One solid of a piece, in its own colour. [top] is its highest point; a drum's lid domes up [Drum.DOME] of its radius over its rim. */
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
        private val VEHICLES = setOf(Look.TANK, Look.TRUCK, Look.GUN)
        private val LOOKS = VEHICLES + setOf(Look.BEAMS, Look.CART, Look.WRECK)

        // the last table worked out: the views ask again for the same board each time they are drawn
        private var last: Pair<Board, List<WholePiece>>? = null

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
            return f.cells.filter { it.up == 0 && board.obstacleAt(it) > 0 && board.lookAt(it) in LOOKS }.groupBy { board.lookAt(it) }.mapNotNull { (look, cells) -> piece(board, look, cells, f.turn) }
        }

        private fun piece(board: Board, look: Look, cells: List<Pos>, turn: Int): WholePiece? {
            val g = board.groundAt(cells.first()).toDouble(); val oh = cells.maxOf { board.obstacleAt(it) }.toDouble()
            // the way it was turned; a piece whose cells lie another way (one of a table saved before pieces had a turn) is turned on until it lies along them
            val pen = (0..3).map { Pen(cells, (turn + it).mod(4), g) }.firstOrNull { it.fits(look) } ?: return null
            when (look) {
                Look.BEAMS -> { pen.beams(oh); return pen.piece(cells, Surface.PLANKS, 0x6A4C2C) }
                Look.CART -> { pen.cart(oh); return pen.piece(cells, Surface.PLANKS, 0x6A4C2C) }
                Look.WRECK -> pen.wreck(oh)
                Look.TANK -> pen.tank(oh)
                Look.TRUCK -> pen.transport(oh)
                else -> pen.gun(oh)
            }
            return pen.piece(cells, Surface.METAL, 0x4A4A3A)
        }

        /** Whether the cells lie as the drawing of [look] does. */
        private fun Pen.fits(look: Look): Boolean = when (look) {
            in VEHICLES -> len >= wid
            Look.CART -> wid == 0.5 && len >= 1 && own.size == (2 * len).toInt()
            // four cells in a row and two beside its middle
            Look.BEAMS -> len == 2.0 && wid == 1.0 && own.size == 6 && own.count { it.second > 0 } == 4 && own.all { (a, c) -> c > 0 || abs(a) < 1 }
            // a whole row, and one beside it that stops short of the front
            else -> wid == 1.0 && len > wid && own.count { it.second < 0 } == (2 * len).toInt() &&
                own.filter { it.second > 0 }.map { it.first }.let { r -> r.isNotEmpty() && r.min() == 0.5 - len && r.size < 2 * len && r.max() - r.min() == r.size - 1.0 }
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
