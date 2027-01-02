package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Corner
import tc.engine.sim.Dress
import tc.engine.sim.LandmarkShape
import tc.engine.sim.Look
import tc.engine.sim.ObstaclePart
import tc.engine.sim.Pos
import tc.engine.sim.SolidPart
import tc.engine.sim.SolidParts
import tc.engine.sim.TerrainFeature
import tc.engine.sim.TerrainPieces.StatueFigure
import tc.engine.sim.WholeObstacle
import kotlin.math.abs

/**
 * APP-201: a terrain piece that is one thing on several cells (a wrecked vehicle or gun, a cart, a wreck, fallen beams, the figure on a statue's plinth), drawn once
 * over them and facing the way the piece was turned ([TerrainFeature.turn]). Plain data in table inches (x along the columns, y up, z along the rows), so the 3D table
 * ([TableMeshes]) and the 2D map show the same thing. SIM-69: the shape of an obstacle is the one that blocks sight ([tc.engine.sim.ObstacleShapes]); moving reads the cells.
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
    /** APP-257: what it is called when it is scatter ([Trim]); null for a terrain piece. */
    val trim: Trim? = null,
) {
    /** One solid of a piece, in its own colour. [top] is its highest point; a drum's lid domes up [Drum.DOME] of its radius over its rim. */
    /** Whether any of it lies over the cell [p]. */
    internal fun reaches(p: Pos): Boolean = parts.any { i -> when (i) {
        is Box -> i.x1 > p.x && i.x0 < p.x + 1 && i.z1 > p.y && i.z0 < p.y + 1
        is Slab -> { val t = i.thick / 2; maxOf(i.x0, i.x1) + t > p.x && minOf(i.x0, i.x1) - t < p.x + 1 && maxOf(i.z0, i.z1) + t > p.y && minOf(i.z0, i.z1) - t < p.y + 1 }
        is Prism -> i.maxX > p.x && i.minX < p.x + 1 && i.maxZ > p.y && i.minZ < p.y + 1
        is Wheel -> i.hull.let { it.maxX > p.x && it.minX < p.x + 1 && it.maxZ > p.y && it.minZ < p.y + 1 }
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
        companion object { const val DOME = LandmarkShape.Round.DOME }
    }
    /** APP-299: a solid with flat faces, as [ObstaclePart.Prism]. */
    class Prism(val near: List<Corner>, val far: List<Corner>, override val rgb: Int, val bare: Boolean = false) : Part {
        private val all = near + far
        override val top = all.maxOf { it.y }; val low = all.minOf { it.y }
        val minX = all.minOf { it.x }; val maxX = all.maxOf { it.x }; val minZ = all.minOf { it.z }; val maxZ = all.maxOf { it.z }
        /** Its outline from above: the corners round it, in order. */
        val above: List<Corner> by lazy {
            val pts = all.sortedWith(compareBy({ it.x }, { it.z }))
            fun half(from: List<Corner>): List<Corner> { val l = ArrayList<Corner>(); for (p in from) { while (l.size > 1 && (l[l.size - 1].x - l[l.size - 2].x) * (p.z - l[l.size - 2].z) - (l[l.size - 1].z - l[l.size - 2].z) * (p.x - l[l.size - 2].x) <= 1e-9) l.removeAt(l.size - 1); l += p }; return l.dropLast(1) }
            half(pts) + half(pts.reversed())
        }
    }
    /** APP-299: a wheel, as [ObstaclePart.Wheel]; [hub] is the colour of its spokes and hub. */
    class Wheel(val of: ObstaclePart.Wheel, override val rgb: Int, val hub: Int) : Part { val hull = Prism(of.near, of.far, rgb); override val top get() = hull.top }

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
        /** SIM-68: the solids of a landmark, each in the colour [rgb] gives its [LandmarkShape.Tone]; those it gives none are left out. */
        fun solids(shape: LandmarkShape?, rgb: (LandmarkShape.Tone) -> Int?) {
            for (p in shape?.parts.orEmpty()) { val tone = rgb(p.tone) ?: continue; when (p) {
                is LandmarkShape.Round -> drum(p.a, p.c, p.r, p.y0, p.y1, tone)
                is LandmarkShape.Block -> if (p.level) box(p.a0, p.a1, p.low0, p.high0, p.c0, p.c1, tone)
                    else beam((p.a0 + p.a1) / 2, p.c0, (p.a0 + p.a1) / 2, p.c1, p.a1 - p.a0, minOf(p.low0, p.low1), listOf(p.high0, p.high1), tone, if (p.low0 == p.low1) null else p.high0 - p.low0)
            } }
        }
        /** SIM-70: the [SolidParts] of the piece [f], each in the colour [rgb] gives it; those it gives none are left out. */
        fun solids(board: Board, f: TerrainFeature, rgb: (SolidPart.Kind) -> Int?) {
            for (p in board.solidParts?.of(f).orEmpty()) { val tone = rgb(p.kind) ?: continue
                parts += if (p.foot0 == p.foot1 && p.top0 == p.top1 && p.z0 == p.z1) Box(p.minX, p.maxX, p.minZ, p.maxZ, p.low, p.high, tone)
                    else Slab(p.x0, p.z0, p.x1, p.z1, p.thick, p.low, listOf(p.top0, p.top1), tone, maxOf(p.top0 - p.foot0, p.top1 - p.foot1)) }
        }
        fun drum(a: Double, c: Double, r: Double, y0: Double, y1: Double, rgb: Int) { parts += Drum(x(a, c), z(a, c), r, y + y0, y + y1, rgb) }

        /** APP-299: a wheel on edge about ([a], [y], [c]), [wide] across; [side]: the way across the piece its face looks. */
        fun wheel(a: Double, y: Double, c: Double, r: Double, wide: Double, side: Double, rgb: Int, hub: Int) {
            val w = ObstaclePart.Wheel(x(a, c), this.y + y, z(a, c), x(0.0, side) - cx, 0.0, z(0.0, side) - cz, r, wide, 0, 0, false); parts += Wheel(w, rgb, hub)
        }

        /** APP-299: a round bar from one point (along, up, across) to another, [r0] and [r1] in radius at its ends. */
        fun rod(a0: Double, y0: Double, c0: Double, a1: Double, y1: Double, c1: Double, r0: Double, r1: Double, rgb: Int, sides: Int = 12) {
            val p = Corner(x(a0, c0), y + y0, z(a0, c0)); val q = Corner(x(a1, c1), y + y1, z(a1, c1)); val l = kotlin.math.sqrt((q.x - p.x) * (q.x - p.x) + (q.y - p.y) * (q.y - p.y) + (q.z - p.z) * (q.z - p.z))
            val u = Corner((q.x - p.x) / l, (q.y - p.y) / l, (q.z - p.z) / l)
            parts += Prism(ObstaclePart.Wheel.ring(p, u, r0, sides), ObstaclePart.Wheel.ring(q, u, r1, sides), rgb)
        }
        /** APP-299: as [solids], its drums with [sides] sides and rounded caps. */
        fun rounds(shape: LandmarkShape?, sides: Int, rgb: (LandmarkShape.Tone) -> Int) {
            for (p in shape?.parts.orEmpty()) if (p is LandmarkShape.Round) { val c = rgb(p.tone); val r = p.r
                rod(p.a, p.y0, p.c, p.a, p.y1, p.c, r, r, c, sides); rod(p.a, p.y1, p.c, p.a, p.y1 + r * 0.2, p.c, r, r * 0.6, c, sides); rod(p.a, p.y1 + r * 0.2, p.c, p.a, p.y1 + r * 0.3, p.c, r * 0.6, r * 0.12, c, sides) }
        }

        private fun put(a: Double, h: Double, c: Double) = Corner(x(a, c), y + h, z(a, c))
        /** APP-299: a flat outline of (along, up) from [c0] to [c1] across; of (across, up) from [a0] to [a1] along; of (along, across) from [y0] to [y1] up. */
        fun plate(c0: Double, c1: Double, rgb: Int, of: List<Pair<Double, Double>>) { parts += Prism(of.map { (a, h) -> put(a, h, c0) }, of.map { (a, h) -> put(a, h, c1) }, rgb) }
        fun leaf(a0: Double, a1: Double, rgb: Int, of: List<Pair<Double, Double>>) { parts += Prism(of.map { (c, h) -> put(a0, h, c) }, of.map { (c, h) -> put(a1, h, c) }, rgb) }
        fun slice(y0: Double, y1: Double, rgb: Int, of: List<Pair<Double, Double>>) { parts += Prism(of.map { (a, c) -> put(a, y0, c) }, of.map { (a, c) -> put(a, y1, c) }, rgb) }
        fun ball(a: Double, h: Double, c: Double, r: Double, rgb: Int, sides: Int = 8) { rod(a, h - r, c, a, h - r * 0.45, c, r * 0.5, r * 0.95, rgb, sides); rod(a, h - r * 0.45, c, a, h + r * 0.45, c, r * 0.95, r * 0.95, rgb, sides); rod(a, h + r * 0.45, c, a, h + r, c, r * 0.95, r * 0.4, rgb, sides) }

        fun piece(cells: List<Pos>, surface: Surface, plain: Int, onPlinth: Boolean = false) = WholePiece(cells, surface, plain, q % 2 == 1, onPlinth, parts)
    }

    companion object {
        /** SIM-70: how far straps and rails that lie flat on the side of a piece stand out of it: so little that a model seen along that side is not lost behind them. */
        private const val FLAT = 0.02
        /** SIM-69: the colours of the parts of a piece ([ObstaclePart.n]), whose shape is [tc.engine.sim.ObstacleShapes]'. */
        private fun colours(look: Look, dress: Dress?): List<Int> = when (look) {
            // red boards, the dark frame, rust, the dark inside, the roof, bare boards, the faces of its wheels
            Look.WAGON -> listOf(0x6E3828, 0x2A2522, 0x54402F, 0x17120F, 0x5E5044, 0x7A4A34, 0x3E3630, 0xA07A38, 0x4A5236, 0x86683E, 0x8A7A5A, 0x66645A)
            Look.BOILER -> if (dress == Dress.FURNACE || dress == Dress.ENGINE || dress == Dress.PIPES) wreck(0x4E4A40, 0x46523E) else listOf(0x4A4A3A, 0x5C402C, 0x3A3630, 0x17120F, 0x4E4438, 0x3A2E26)
            Look.TANK -> wreck(if (dress == Dress.LANDSHIP_WRECK) 0x54543F else if (dress == Dress.LIGHT_TANK) 0x5A5840 else if (dress == Dress.HEAVY_TANK) 0x45484A else 0x4E5040, if (dress == Dress.TANK_HUNTER) 0x565A3C else 0x4A5236)
            // the scorched cab, rust, tyres, black, boards, the wheels' faces, iron
            Look.TRUCK -> if (dress == Dress.LORRY) wreck(0x4E5040, 0x4E5638) else listOf(0x46382E, 0x6A4430, 0x1E1C1A, 0x1C1815, 0x5E4A34, 0x54463A, 0x4A443A)
            Look.BEAMS -> listOf(0x3A2A1E, 0x4A3424, 0x5A402A)
            Look.CART -> listOf(0x6A4C2C, 0x3A2A1E, 0x80603A, 0x2E2620, 0x8A7A5A)
            Look.WRECK -> wreck(0x4E4A40, 0x4E5A3E)
            // iron, wood, the barrel or the rims, dark, the spokes or the barrel; the other guns as a wreck
            else -> if (dress != null && dress != Dress.GUN_PIT && dress in GUNS) wreck(0x55524A, 0x565A3C) else if (dress == Dress.GUN_PIT) listOf(0x4E4E3E, 0x5A4028, 0x3A2E24, 0x34302A, 0x5E5A4C, 0x6A4E34) else listOf(0x4E4A40, 0x5A4028, 0x6A5A40, 0x2E2620, 0x5E4630)
        }

        /** APP-299: the tones of [tc.engine.sim.WreckShapes]: [steel], rust, rubber and tracks, black, pale metal, wood, brass, canvas, the piece's own [paint], embers, brick, worn track. */
        private fun wreck(steel: Int, paint: Int) = listOf(steel, 0x6A4430, 0x2A2723, 0x1A1715, 0x6E6A5C, 0x6E5236, 0xA07A38, 0x857654, paint, 0xE0702A, 0x7A4634, 0x3E3A34)
        private val GUNS = setOf(Dress.MACHINE_GUN, Dress.MACHINE_GUN_PIT, Dress.MORTAR, Dress.MORTAR_PIT, Dress.GREAT_GUN, Dress.GREAT_GUN_PIT, Dress.GUN_DECK, Dress.STONEWORK)

        // the last table worked out: the views ask again for the same board each time they are drawn
        private var last: Pair<Board, List<WholePiece>>? = null

        /** SCENARIOS-29: a thing that is no piece ([TableScatter]): drawn over cell [at], known to no rule. */
        internal fun loose(at: Pos, surface: Surface, plain: Int, turned: Boolean, parts: List<Part>, upright: Boolean = false, no: Int = 0) = WholePiece(listOf(at), surface, plain, turned, true, parts, upright, Trim(Trim.Kind.THING, at, no))

        /** The whole pieces of [board]. A cell with such a look that is in no piece, or in one of another shape (two beams in a ruin), is not among them. */
        fun of(board: Board): List<WholePiece> {
            last?.let { (b, l) -> if (b === board) return l }
            return board.features.flatMap { f -> pieces(board, f) }.also { last = board to it }
        }

        private fun shapeOf(board: Board, f: TerrainFeature): LandmarkShape? = f.cells.firstNotNullOfOrNull { board.landmarkAt(it) }

        private fun pieces(board: Board, f: TerrainFeature): List<WholePiece> {
            StatueFigure.of(f.kind, f.name)?.let { figure ->
                return listOfNotNull(shapeOf(board, f)?.let { statue(board, figure, it) })
            }
            return dressed(board, f) + board.obstacleShapes.wholes.filter { it.feature === f }.map(::piece)
        }

        private fun piece(w: WholeObstacle): WholePiece {
            val rgb = colours(w.look, w.feature.dress)
            val parts = (w.parts + w.trim).map { k -> when (k) {
                is ObstaclePart.Slab -> if (k.box) Box(k.x0, k.x1, k.z0 - k.thick / 2, k.z0 + k.thick / 2, k.y0, k.tops[0], rgb[k.n]) else Slab(k.x0, k.z0, k.x1, k.z1, k.thick, k.y0, k.tops, rgb[k.n], k.deep)
                is ObstaclePart.Drum -> Drum(k.x, k.z, k.r, k.y0, k.y1, rgb[k.n])
                is ObstaclePart.Prism -> Prism(k.near, k.far, rgb[k.n], k.bare)
                is ObstaclePart.Wheel -> Wheel(k, rgb[k.n], rgb[k.hub])
                else -> error("no part of a piece on several cells")
            } }
            val (surface, plain) = when (w.look) { Look.BEAMS, Look.CART -> Surface.PLANKS to 0x6A4C2C; Look.WAGON -> Surface.PLANKS to 0x7A5A34; else -> Surface.METAL to 0x4A4A3A }
            return WholePiece(w.cells, surface, plain, w.quarter % 2 == 1, false, parts)
        }

        /** SCENARIOS-20: what is added to the cells of a piece with a [Dress], by what it is made of. What stands out of them blocks sight and is taken from [SolidParts] (SIM-70); the rest is looks only. A crane's arm and a mill's sails stop nobody. */
        private fun dressed(board: Board, f: TerrainFeature): List<WholePiece> {
            val cells = f.cells.filter { it.up == 0 || f.dress == Dress.BARGE || f.dress == Dress.WAGON || f.dress == Dress.WALKWAY }.map { it.flat }.ifEmpty { return emptyList() }
            val out = ArrayList<WholePiece>()
            val shape = shapeOf(board, f); val ground = board.groundAt(cells.first()).toDouble()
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
                    wood { for (s in listOf(-1.0, 1.0)) { box(-1.0, 1.0, 0.72, 2.7, s * wid, s * (wid + 0.07), 0x54291E); box(-0.04, 0.04, 0.76, 2.66, s * (wid + 0.035), s * (wid + 0.1), 0x2E2019); plate(s * (wid + 0.06), s * (wid + 0.085), 0x6A3526, listOf(-0.95 to 0.8, -0.8 to 0.8, -0.06 to 2.5, -0.06 to 2.62, -0.14 to 2.62, -0.95 to 0.95)); plate(s * (wid + 0.06), s * (wid + 0.085), 0x6A3526, listOf(0.95 to 0.8, 0.8 to 0.8, 0.06 to 2.5, 0.06 to 2.62, 0.14 to 2.62, 0.95 to 0.95)) } }
                    made(Surface.METAL, 0x4A4A3A, y) {                                                           // its buffers, and the hook between them
                        for (e in listOf(-1.0, 1.0)) { for (c in listOf(-1.1, 1.1)) { rod(e * len, 0.875, c, e * (len + 0.11), 0.875, c, 0.1, 0.06, 0x3A3430); rod(e * (len + 0.11), 0.875, c, e * (len + 0.16), 0.875, c, 0.15, 0.13, 0x66625A) }
                            rod(e * len, 0.8, 0.0, e * (len + 0.1), 0.8, 0.0, 0.05, 0.05, 0x55504A, 6) }
                    }
                    iron {
                        band(0.0, 0.62, 0.03, 0x25221F); band(2.86, 2.97, 0.05, 0x3A3430)
                        for (s in listOf(-1.0, 1.0)) {
                            for (a in listOf(-3.9, -2.6, 2.6, 3.9)) box(a - 0.05, a + 0.05, 0.62, 2.86, s * wid, s * (wid + FLAT), 0x3A3430)
                            box(-1.9, 1.9, 2.7, 2.78, s * wid, s * (wid + 0.09), 0x55504A)                    // the rail its door slides on
                            for (a in listOf(-2.9, -1.9, 1.9, 2.9)) { wheel(a, 0.42, s * (wid + 0.085), 0.4, 0.1, s, 0x3E3A36, 0x5E564A); box(a - 0.1, a + 0.1, 0.5, 0.72, s * (wid + 0.02), s * (wid + 0.15), 0x3A3430) }
                            box(-2.9, -1.9, 0.62, 0.7, s * wid, s * (wid + 0.06), 0x3A3430); box(1.9, 2.9, 0.62, 0.7, s * wid, s * (wid + 0.06), 0x3A3430)
                        }
                    }
                }
                Dress.WATER_TOWER -> iron {
                    for (y in listOf(0.7, 2.0, 3.3, 4.6)) band(y, y + 0.14, 0.04, 0x54402F)
                    solids(board, f) { 0x4A4A3A }                                                                // the spout
                }
                Dress.CRANE -> iron {
                    val steel = 0x5A4A38; val bar = 0x6A5640; val dark = 0x3A3632
                    for (a in listOf(-1.0, 1.0)) for (c in listOf(-1.0, 1.0)) { box(a * (len - 0.3), a * (len + 0.05), 0.0, 4.95, c * (wid - 0.3), c * (wid + 0.05), steel); box(a * (len - 0.38), a * (len + 0.1), 0.0, 0.16, c * (wid - 0.38), c * (wid + 0.1), dark) }
                    band(4.6, 4.92, 0.04, steel); band(2.42, 2.6, 0.02, steel)
                    // crossed bars on each side between the legs, but not over the ladder
                    for (s in listOf(-1.0, 1.0)) for (up in listOf(0.2, 2.6)) { slope(-len + 0.25, len - 0.25, s * (wid + 0.01), 0.04, 0.0, listOf(up + 0.2, up + 2.0), bar, 0.16); slope(-len + 0.25, len - 0.25, s * (wid + 0.01), 0.04, 0.0, listOf(up + 2.0, up + 0.2), bar, 0.16) }
                    for (up in listOf(0.2, 2.6)) { beam(len + 0.01, -wid + 0.25, len + 0.01, wid - 0.25, 0.04, 0.0, listOf(up + 0.2, up + 2.0), bar, 0.16); beam(len + 0.01, -wid + 0.25, len + 0.01, wid - 0.25, 0.04, 0.0, listOf(up + 2.0, up + 0.2), bar, 0.16) }
                    // the mast, of four angles and the bars between them, on a turntable
                    val m = len - 0.525
                    rod(m, 5.0, 0.0, m, 5.12, 0.0, 0.42, 0.38, dark, 16); rod(m, 7.05, 0.0, m, 7.3, 0.0, 0.3, 0.2, dark, 12)
                    box(m - 0.17, m + 0.17, 5.1, 7.06, -0.17, 0.17, dark)
                    for (a in listOf(-0.17, 0.17)) for (c in listOf(-0.17, 0.17)) box(m + a - 0.05, m + a + 0.05, 5.1, 7.1, c - 0.05, c + 0.05, steel)
                    for (k in 0..3) { val h = 5.2 + k * 0.45; val (p, q) = if (k % 2 == 0) h + 0.1 to h + 0.5 else h + 0.5 to h + 0.1
                        for (s in listOf(-0.17, 0.17)) { beam(m - 0.13, s * 1.1, m + 0.13, s * 1.1, 0.04, 0.0, listOf(p, q), bar, 0.07); beam(m + s * 1.1, -0.13, m + s * 1.1, 0.13, 0.04, 0.0, listOf(q, p), bar, 0.07) } }
                    // the arm over the quay: two bars under each other on each side, struts between them, a weight at its tail and a wheel at its tip
                    val a0 = len - 1.7; val a1 = len + 3.0; fun top(a: Double) = 6.5 + 2.5 * (a - a0) / (a1 - a0)
                    beam(a0 + 0.03, 0.0, a1 - 0.03, 0.0, 0.22, 0.0, listOf(6.496, 8.964), steel, 0.22)
                    for (s in listOf(-0.1, 0.1)) for (d in listOf(0.0, 0.2)) beam(a0, s, a1, s, 0.06, 0.0, listOf(top(a0) - d, top(a1) - d), bar, 0.07)
                    for (k in 0 until 11) { val a = a0 + 0.1 + k * 0.42; for (s in listOf(-0.1, 0.1)) beam(a, s, a + 0.2, s, 0.03, 0.0, listOf(top(a) - 0.14, top(a + 0.2) - 0.02), steel, 0.06); beam(a, -0.1, a, 0.1, 0.05, 0.0, listOf(top(a), top(a)), steel, 0.05) }
                    box(a0 - 0.02, a0 + 0.5, 6.18, 6.62, -0.15, 0.15, dark)
                    wheel(len + 2.77, 8.72, 0.0, 0.17, 0.08, 1.0, dark, bar)
                    rod(len + 2.77, 4.58, 0.0, len + 2.77, 8.6, 0.0, 0.025, 0.025, 0x2A2826, 6)                 // on its cable, the block and the hook
                    box(len + 2.66, len + 2.88, 4.36, 4.62, -0.09, 0.09, dark); rod(len + 2.77, 4.44, 0.0, len + 2.77, 4.3, 0.0, 0.04, 0.04, 0x55504A, 6); rod(len + 2.77, 4.3, 0.0, len + 2.9, 4.27, 0.0, 0.04, 0.035, 0x55504A, 6); rod(len + 2.9, 4.27, 0.0, len + 2.93, 4.4, 0.0, 0.035, 0.015, 0x55504A, 6)
                }
                Dress.BARGE -> wood {
                    solids(board, f) { 0x4A3A2A }                                                                // the hull under the deck
                    for (s in listOf(-1.0, 1.0)) { box(-len, len, -0.3, 0.1, s * (wid - 0.1), s * wid, 0x3E2F22); box(s * (len - 0.1), s * len, -0.3, 0.1, -wid, wid, 0x3E2F22) }
                }
                Dress.WINDMILL -> {
                    wood {
                        val a = len + 0.22
                        solids(board, f) { if (it == SolidPart.Kind.SAIL) 0x5E4630 else null }                   // a whole arm, and one snapped off
                        for (k in 0..4) { val c = 0.8 + k * 0.32; val y = 4.2 + c * 1.087; beam(a, c - 0.35, a, c + 0.45, 0.06, 0.0, listOf(y + 0.42, y - 0.42), 0x7A6040, 0.1) }     // the slats of one sail
                    }
                    iron { solids(board, f) { if (it == SolidPart.Kind.HUB) 0x3A3632 else null } }
                }
                // SIM-68: the solids of these four are the ones that block sight ([LandmarkShape]); only small trim is added here
                Dress.CHIMNEY -> made(Surface.BRICK, 0x8A7F70, ground) {
                    solids(shape) { 0x8A7F70 }
                    val y = TableMeshes.PLINTH
                    box(-1.03, 1.03, y + 1.55, y + 1.8, -1.03, 1.03, 0x9A8F80); box(-0.62, 0.62, y + 4.0, y + 4.02, -0.62, 0.62, 0x120F0D)      // a band, and the flue
                }
                Dress.FOUNTAIN -> {
                    made(Surface.WATER, 0x24393A, ground) { val y = LandmarkShape.BASIN; box(-len + 0.25, len - 0.25, y, y + 0.08, -wid + 0.25, wid - 0.25, 0x24393A) }
                    made(Surface.STATUE, 0xA49E92, ground) { solids(shape) { if (it == LandmarkShape.Tone.DARK) 0x8A8478 else 0xA49E92 } }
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
                    val wall = SolidParts.PILLBOX_WALL; val roof = SolidParts.PILLBOX_ROOF; val themed = TableLook.of(board) != null
                    for ((i, at) in own.withIndex()) {
                        val (a, c) = at; val ob = board.obstacleAt(cells[i]); val rgb = if ((i * 7) % 5 == 0) 0x6E6B62 else if ((i * 3) % 4 == 0) 0x7E7B71 else TableMeshes.CONCRETE
                        val low = if (ob >= 3) 0.0 else if (ob > 0 || abs(a) > len - 1 || abs(c) > wid - 1) SolidParts.pillboxHead(ob, themed) else continue
                        // SCENARIOS-29: the outer faces lean, drawn by the table; the wall behind them stands as far in as they do at the top
                        val k = if (themed) SolidParts.PILLBOX_LEAN else 0.0; val a0 = maxOf(a - 0.5, -len + k); val a1 = minOf(a + 0.5, len - k); val c0 = maxOf(c - 0.5, -wid + k); val c1 = minOf(c + 0.5, wid - k)
                        box(a0, a1, low, if (themed) wall else roof, c0, c1, rgb)
                        if (themed) box(a - 0.5, a + 0.5, wall - 0.02, roof, c - 0.5, c + 0.5, rgb)
                        if (ob in 1..2) box(a0, a1, 0.0, ob + 0.02, c0, c1, rgb)
                    }
                    if (themed) {
                        // SCENARIOS-29: the lip of its roof slab, and the cross its garrison cast on it
                        solids(board, f) { if (it == SolidPart.Kind.LIP) 0x6A675E else if (it == SolidPart.Kind.CROSS) 0x7E7B71 else null }
                    }
                }

                Dress.FELLED_TREE -> wood {
                    val bark = 0x3E3226; val wood = 0x4A3B2C; val pale = 0x8A7450; val e = -len
                    // the trunk, thinner toward its crown, and the plate of its roots, torn out of the ground
                    rod(e + 0.3, 0.36, 0.0, e + 0.75, 0.33, 0.0, 0.34, 0.27, wood); rod(e + 0.75, 0.33, 0.0, 0.3, 0.29, 0.08, 0.27, 0.22, wood); rod(0.3, 0.29, 0.08, len - 0.5, 0.22, -0.06, 0.22, 0.09, wood)
                    rod(e + 0.1, 0.42, -0.04, e + 0.3, 0.4, -0.02, 0.42, 0.36, 0x362B20, 10)
                    for ((h, c, r) in listOf(Triple(0.95, -0.42, 0.06), Triple(0.9, 0.3, 0.07), Triple(0.55, 0.62, 0.06), Triple(0.5, -0.68, 0.06), Triple(0.1, -0.6, 0.07), Triple(0.08, 0.5, 0.07))) rod(e + 0.22, 0.42 + (h - 0.42) * 0.3, c * 0.35, e + 0.07, h - 0.05, c, 0.11, r * 0.4, bark, 6)
                    for (s in listOf(-1.0, 1.0)) rod(e + 0.25, 0.3, s * 0.2, e + 0.6, 0.06, s * 0.7, 0.11, 0.04, bark, 6)
                    for (k in 0 until (2 * len).toInt() - 1) {                                                   // branches to both sides, longest in the middle of the crown
                        val a = e * 0.35 + k * (len * 1.25) / (2 * len - 1); val s = if (k % 2 == 0) 1.0 else -1.0; val far = 0.9 - 0.12 * (k % 3); val up = 0.5 + 0.12 * (k % 3)
                        val b = minOf(len - 0.06, a + 0.75); val m = (a + b) / 2; rod(a, 0.3, s * 0.1, m, up * 0.85, s * far * 0.55, 0.09, 0.06, if (k % 3 == 0) bark else wood, 6); rod(m, up * 0.85, s * far * 0.55, b, up, s * far, 0.06, 0.02, if (k % 3 == 0) bark else wood, 6)
                        rod(m, up * 0.85, s * far * 0.55, minOf(len - 0.06, m + 0.15), 0.12, s * minOf(0.94, far + 0.1), 0.045, 0.015, bark, 5); rod(m, up * 0.85, s * far * 0.55, minOf(len - 0.06, m + 0.4), up + 0.2, s * far * 0.6, 0.04, 0.012, bark, 5)
                    }
                    rod(e * 0.35, 0.44, 0.02, e * 0.35 + 0.04, 0.6, 0.06, 0.1, 0.08, pale, 7)                    // where a shell cut a bough off
                }
                Dress.LANDSHIP -> iron {
                    val steel = 0x4A4A3A; val plate = 0x565642; val rust = 0x5A3A26; val track = 0x2A2723; val link = 0x3A352E; val dark = 0x17120F; val out = 0.28
                    // APP-299: its sides are the long lozenge of the first tanks, the track running round them: inside the solids that block sight
                    val round = listOf(-len + 0.9 to 0.03, len - 1.4 to 0.03, len + 0.2 to 1.9, len + 0.2 to 3.7, len - 0.6 to 4.9, -len + 0.7 to 4.9, -len + 0.05 to 4.1, -len + 0.05 to 1.5)
                    for (s in listOf(-1.0, 1.0)) {
                        plate(s * (wid - 0.02), s * (wid + out - 0.05), track, round)
                        plate(s * wid, s * (wid + out), steel, round.map { (a, h) -> a * 0.93 + 0.01 to 2.46 + (h - 2.46) * 0.84 })
                        for (i in round.indices) { val (a, h) = round[i]; val (b, k) = round[(i + 1) % round.size]; val l = kotlin.math.hypot(b - a, k - h); val u = (b - a) / l; val v = (k - h) / l; var t = 0.14
                            while (t < l - 0.1) { val x = a + u * t; val y = h + v * t; plate(s * (wid + 0.02), s * (wid + out - 0.01), link, listOf(x - u * 0.13 - v * 0.05 to y - v * 0.13 + u * 0.05, x + u * 0.13 - v * 0.05 to y + v * 0.13 + u * 0.05, x + u * 0.13 + v * 0.03 to y + v * 0.13 - u * 0.03, x - u * 0.13 + v * 0.03 to y - v * 0.13 - u * 0.03)); t += 0.52 } }
                        wheel(len - 0.75, 2.75, s * (wid + out), 0.5, 0.1, s, track, rust); wheel(-len + 0.85, 2.75, s * (wid + out), 0.42, 0.1, s, track, rust)      // the wheels that drive it
                        for (k in 0..5) wheel(-len + 1.5 + k * (2 * len - 3.4) / 5, 0.78, s * (wid + out), 0.17, 0.08, s, link, rust)
                        plate(s * (wid - 0.7), s * (wid - 0.03), track, listOf(len - 0.02 to 2.0, len + 0.3 to 2.4, len + 0.3 to 3.9, len - 0.02 to 4.3))             // the horns of its nose
                        for (k in 0..3) box(len + 0.28, len + 0.34, 2.45 + k * 0.38, 2.63 + k * 0.38, s * (wid - 0.66), s * (wid - 0.07), link)
                    }
                    // the sponson on one side with its gun; the other was torn off
                    slice(1.5, 3.4, rust, listOf(-0.9 to -wid - out, 1.3 to -wid - out, 1.3 to -wid - 0.5, 1.0 to -wid - 0.72, -0.5 to -wid - 0.72, -0.9 to -wid - 0.45)); box(0.95, 1.33, 2.1, 2.78, -wid - 0.66, -wid - 0.34, steel)
                    rod(1.25, 2.44, -wid - 0.51, 2.55, 2.44, -wid - 0.51, 0.13, 0.095, steel); rod(2.5, 2.44, -wid - 0.51, 2.7, 2.44, -wid - 0.51, 0.13, 0.13, track)
                    box(0.4, 2.2, 1.6, 3.3, wid + out, wid + out + 0.03, dark); box(0.2, 2.4, 3.3, 3.5, wid + out, wid + out + 0.1, rust); rod(0.5, 1.56, wid + out + 0.02, 0.9, 1.5, wid + out + 0.12, 0.05, 0.02, rust, 5); rod(1.7, 1.56, wid + out + 0.02, 1.5, 1.42, wid + out + 0.14, 0.05, 0.02, rust, 5)
                    solids(board, f) { if (it == SolidPart.Kind.TAIL) track else null }                      // the broken track hanging from the tail
                    for (k in 0..5) box(-len - 0.2, -len - 0.12, 0.5 + k * 0.75, 0.62 + k * 0.75, -0.98, -0.02, 0x4A4038)
                    // its nose: the driver's plate with two slits, a lower plate, rivets; on the roof plates and an open hatch
                    box(len, len + 0.06, 3.5, 4.7, -0.95, 0.95, plate); for (c in listOf(-0.5, 0.5)) { box(len + 0.06, len + 0.08, 4.1, 4.22, c - 0.28, c + 0.28, dark); box(len + 0.06, len + 0.1, 4.28, 4.34, c - 0.32, c + 0.32, rust) }
                    box(len, len + 0.05, 1.3, 3.2, -0.8, 0.8, plate); for (c in listOf(-0.7, 0.7)) for (k in 0..3) box(len + 0.05, len + 0.08, 1.42 + k * 0.5, 1.5 + k * 0.5, c - 0.04, c + 0.04, rust)
                    box(-1.2, 0.2, 5.0, 5.05, -0.9, 0.7, rust); box(1.4, 2.4, 5.0, 5.04, -0.5, 0.5, 0x1C1814); for (c in listOf(-0.54, 0.54)) box(1.36, 2.44, 5.0, 5.07, c - 0.04, c + 0.04, plate)
                }
                Dress.SPOIL -> made(Surface.EARTH_SIDE, 0x4A3E30) {
                    solids(board, f) { if (it == SolidPart.Kind.EARTH) 0x4A3E30 else if (it == SolidPart.Kind.BANK) 0x54462F else 0x6A4C2C }     // the last a pit prop thrown out with the earth
                }
                // SCENARIOS-29: one of a broken outline, on a table with a setting, has only the posts its walls are drawn with
                Dress.STRONGPOINT -> if (TableLook.of(board) == null || cells.size == f.w * f.h) wood {
                    val post = 0x4E3B27; val top = cells.maxOf { board.groundAt(it) }.toDouble(); solids(board, f) { post }
                    for (y in listOf(top * 0.32, top * 0.68)) { box(len, len + FLAT, y, y + 0.2, -wid, wid, post); box(-len, len, y, y + 0.2, -wid - FLAT, -wid, post) }
                }
                // SCENARIOS-27: a kerb of quarry stone round the ichor, flat enough to step over, and a boulder at each corner
                Dress.ICHOR_PIT -> made(Surface.ROCK, 0x6A655C) {
                    val stone = 0x6A655C; val dark = 0x565148
                    for (s in listOf(-1.0, 1.0)) {
                        box(-1.05, 1.05, 0.0, 0.16, s * (wid - 0.08) - 0.1, s * (wid - 0.08) + 0.1, stone); box(s * (len - 0.08) - 0.1, s * (len - 0.08) + 0.1, 0.0, 0.16, -1.05, 1.05, stone)
                        for (e in listOf(-1.0, 1.0)) { box(e * (len - 0.95) - 0.28, e * (len - 0.95) + 0.28, 0.0, 0.3, s * (wid - 0.95) - 0.22, s * (wid - 0.95) + 0.22, dark); box(e * (len - 0.5) - 0.18, e * (len - 0.5) + 0.18, 0.0, 0.2, s * (wid - 0.45) - 0.16, s * (wid - 0.45) + 0.16, stone) }
                    }
                }
                Dress.CROSS -> made(Surface.LIMESTONE, 0x8E8570, ground) {
                    // a tall stone cross on a stepped base, chipped by splinters, the stones of its foot fallen about
                    val pale = 0x8E8570; val dark = 0x7E7662
                    solids(shape) { if (it == LandmarkShape.Tone.DARK) dark else pale }
                    beam(0.0, 0.62, 0.0, 0.78, 0.2, 0.0, listOf(2.95, 2.75), dark, 0.18)       // one arm broken short
                    beam(len - 0.5, wid - 0.4, len - 0.1, wid - 0.1, 0.3, 0.0, listOf(0.5, 0.34), dark); beam(-len + 0.1, -wid + 0.3, -len + 0.4, -wid + 0.1, 0.24, 0.0, listOf(0.5, 0.42), pale)
                }
                Dress.SHRINE -> {
                    // a wooden shrine under a pitched roof, a great shell standing in it
                    made(Surface.PLANKS, 0x7A5A34, ground) { solids(shape) { when (it) { LandmarkShape.Tone.OAK -> 0x5E4A32; LandmarkShape.Tone.BOARD -> 0x6E5638; LandmarkShape.Tone.SEAT -> 0x7A6040; else -> null } } }
                    made(Surface.ROOFTILES, 0x74432F, ground) { solids(shape) { if (it == LandmarkShape.Tone.TILE) 0x74432F else null } }
                    made(Surface.METAL, 0x4A4A3A, ground) {
                        rod(0.0, 0.6, 0.0, 0.0, 1.35, 0.0, 0.3, 0.3, 0x5A5E4C); rod(0.0, 1.35, 0.0, 0.0, 1.6, 0.0, 0.3, 0.2, 0x6A6E58); rod(0.0, 1.6, 0.0, 0.0, 1.72, 0.0, 0.2, 0.07, 0x6A6E58)      // a great shell, its nose up
                        rod(0.0, 0.72, 0.0, 0.0, 0.82, 0.0, 0.325, 0.325, 0xA08040); box(len + 0.05, len + 0.1, 2.2, 2.75, -0.04, 0.04, 0x8E8A7E); box(len + 0.05, len + 0.1, 2.5, 2.58, -0.16, 0.16, 0x8E8A7E)
                    }
                }
                // APP-299: two silos or one, of riveted plates; a pipe and a ladder up each
                Dress.SILO -> made(Surface.METAL, 0x4A4A3A, ground) {
                    val iron = 0x6A6658; val rust = 0x6A4430; val dark = 0x34302A
                    solids(shape) { if (it == LandmarkShape.Tone.OAK) rust else null }; rounds(shape, 16) { if (it == LandmarkShape.Tone.PALE) iron else dark }
                    for (p in shape?.parts.orEmpty()) if (p is LandmarkShape.Round && p.tone == LandmarkShape.Tone.PALE) {
                        for (k in 0..3) { val h = p.y0 + 0.02 + k * (p.y1 - p.y0 - 0.14) / 3; rod(p.a, h, 0.0, p.a, h + 0.1, 0.0, p.r + 0.035, p.r + 0.035, rust, 16) }
                        rod(p.a, p.y1 + p.r * 0.28, 0.0, p.a, p.y1 + p.r * 0.28 + 0.16, 0.0, 0.2, 0.2, dark, 10)
                        for (s in listOf(-1.0, 1.0)) box(p.a + s * 0.14 - 0.025, p.a + s * 0.14 + 0.025, 0.4, p.y1 + 0.1, p.r + 0.07, p.r + 0.12, 0x807868); var h = 0.7; while (h < p.y1) { box(p.a - 0.115, p.a + 0.115, h, h + 0.04, p.r + 0.08, p.r + 0.11, 0x807868); h += 0.4 }
                        for (s in listOf(-1.0, 1.0)) { slope(p.a - 0.8, p.a + 0.8, s * 0.9, 0.05, 0.35, listOf(0.55, 2.0), 0x4A443A, 0.12); slope(p.a - 0.8, p.a + 0.8, s * 0.9, 0.06, 0.35, listOf(2.0, 0.55), 0x4A443A, 0.12) }
                    }
                }
                Dress.BLAST_FURNACE -> {
                    made(Surface.BRICK, 0x8A7F70, ground) { rounds(shape, 16) { if (it == LandmarkShape.Tone.PALE) 0x7E5A48 else 0x4E4640 } }
                    made(Surface.METAL, 0x4A4A3A, ground) {
                        solids(shape) { if (it == LandmarkShape.Tone.OAK) 0x5A4A3A else null }
                        for ((h, r) in listOf(1.42 to 1.79, 2.34 to 1.59, 3.1 to 1.59, 3.8 to 1.335, 5.0 to 1.085)) rod(0.0, h, 0.0, 0.0, h + 0.1, 0.0, r, r, 0x6A4430, 16)
                        // the blast pipe round it and its nozzles
                        val n = 12; fun at(i: Int) = (2 * kotlin.math.PI * i / n).let { 1.72 * kotlin.math.cos(it) to 1.72 * kotlin.math.sin(it) }
                        for (i in 0 until n) { val (a, c) = at(i); val (e, d) = at(i + 1); rod(a, 1.95, c, e, 1.95, d, 0.13, 0.13, 0x4E4A40, 8); if (i % 2 == 0) rod(a, 1.9, c, a * 0.84, 1.3, c * 0.84, 0.06, 0.05, 0x807868, 6) }
                        // the tap hole and its runner, aglow
                        box(1.68, 1.78, 0.35, 1.0, -0.4, 0.4, 0x2A2622); box(1.78, 1.8, 0.42, 0.8, -0.2, 0.2, 0xE0702A); box(1.76, 1.98, 0.3, 0.38, -0.3, 0.3, 0x2A2622); box(1.8, 1.97, 0.38, 0.4, -0.14, 0.14, 0xE0702A)
                    }
                }
                // rails along the open edges of its boards, none where a ladder comes up
                Dress.WALKWAY -> f.cells.filter { it.up == 1 }.let { boards -> made(Surface.METAL, 0x4A4A3A, board.decks[boards.first()]!!.h.toDouble()) {
                    val rail = 0x6E6A5C; val on = own.toSet()
                    for ((i, at) in own.withIndex()) if (boards[i] !in board.ladders) for ((da, dc) in listOf(1.0 to 0.0, -1.0 to 0.0, 0.0 to 1.0, 0.0 to -1.0)) {
                        val (a, c) = at; if (a + da to c + dc in on) continue
                        val ea = a + da * 0.46; val ec = c + dc * 0.46; val t = 0.015; val la = if (da == 0.0) 0.5 else t; val lc = if (dc == 0.0) 0.5 else t
                        for (h in listOf(0.34, 0.72)) box(ea - la, ea + la, h, h + 0.045, ec - lc, ec + lc, rail)
                        box(ea - 0.04, ea + 0.04, 0.0, 0.8, ec - 0.04, ec + 0.04, 0x54493A)
                    }
                } }
                Dress.ROUNDS, Dress.ROUNDS_OPEN, Dress.GRENADES, Dress.GRENADES_OPEN, Dress.SHELL_BOXES, Dress.SHELL_BOXES_OPEN, Dress.CRATE, Dress.CRATE_SLATTED, Dress.CRATE_CHEST, Dress.CRATE_OPEN, Dress.CRATE_BANDED,
                Dress.COLUMN_PLAIN, Dress.COLUMN_FLUTED, Dress.COLUMN_SQUARE, Dress.COLUMN_CLUSTERED, Dress.COLUMN_DRUMS, Dress.LANDSHIP_WRECK, Dress.LIGHT_TANK, Dress.HEAVY_TANK, Dress.TANK_HUNTER, Dress.LORRY, Dress.MACHINE_GUN, Dress.MACHINE_GUN_PIT, Dress.MORTAR, Dress.MORTAR_PIT, Dress.GREAT_GUN, Dress.GREAT_GUN_PIT,
                Dress.GUN_DECK, Dress.STORES, Dress.TOOLS, Dress.FURNACE, Dress.ENGINE, Dress.PIPES -> {}          // all of it is in [tc.engine.sim.ObstacleShapes]
                Dress.STONEWORK, Dress.CANAL, Dress.GUN_PIT, Dress.CRATER, Dress.COTTAGE, Dress.FARMHOUSE, Dress.FACTORY, Dress.CHURCH, Dress.FORT, Dress.VILLA, Dress.TOWNHOUSE, Dress.STATION, Dress.GRAVES, null -> {}
            }
            return out
        }

        /** A wheel on edge, [r] in radius about ([a], [y]), its faces at [c0] and [c1] across the piece, the second the one looked at. */
        private fun Pen.wheel(a: Double, y: Double, r: Double, c0: Double, c1: Double, rgb: Int, hub: Int = rgb) { val s = if (c1 > c0) 1.0 else -1.0; wheel(a, y, (c0 + c1) / 2, r, abs(c1 - c0), s, rgb, hub) }

        /**
         * SCENARIOS-6: the figure on a statue's plinth, over the middle of its cells: a robed saint with a halo, an angel with one wing broken off, or a horseman along its
         * longer side. SIM-68: its solids are the ones that block sight ([LandmarkShape]); the halo and the sword are drawn only.
         */
        private fun statue(board: Board, figure: StatueFigure, shape: LandmarkShape): WholePiece {
            val stone = 0xA49E92; val y = TableMeshes.PLINTH
            val pen = Pen(shape.cells, shape.quarter, board.groundAt(shape.cells.first()).toDouble())
            with(pen) {
                val dark = 0x8A8478; val pale = 0xB0AA9E
                // APP-299: round limbs and folds, inside the solids that block sight ([LandmarkShape]) but for thin trim
                if (figure == StatueFigure.HORSEMAN) {
                    rod(-0.82, y + 1.08, 0.0, -0.45, y + 1.1, 0.0, 0.17, 0.27, stone); rod(-0.45, y + 1.1, 0.0, 0.35, y + 1.05, 0.0, 0.27, 0.25, stone); rod(0.35, y + 1.05, 0.0, 0.8, y + 1.2, 0.0, 0.25, 0.18, stone)      // the barrel of the horse
                    rod(0.62, y + 1.2, 0.0, 0.96, y + 1.84, 0.0, 0.18, 0.11, stone); rod(0.88, y + 1.94, 0.0, 1.25, y + 1.8, 0.0, 0.12, 0.07, stone, 8)                             // neck and head
                    for (c in listOf(-0.07, 0.07)) rod(0.9, y + 1.98, c, 0.88, y + 2.1, c, 0.035, 0.01, stone, 5)
                    plate(-0.03, 0.03, dark, listOf(0.48 to y + 1.28, 0.62 to y + 1.28, 0.86 to y + 1.92, 0.76 to y + 1.96, 0.5 to y + 1.5))                                    // its mane
                    for ((a, c) in listOf(-0.62 to -0.17, -0.7 to 0.17, 0.52 to 0.17)) { rod(a, y + 1.0, c, a + 0.06, y + 0.5, c, 0.1, 0.055, dark, 8); rod(a + 0.06, y + 0.5, c, a, y + 0.1, c, 0.055, 0.05, dark, 8); rod(a, y + 0.1, c, a + 0.02, y, c, 0.06, 0.08, dark, 8) }
                    rod(0.55, y + 1.0, -0.17, 0.85, y + 0.72, -0.17, 0.1, 0.055, dark, 8); rod(0.85, y + 0.72, -0.17, 0.72, y + 0.4, -0.17, 0.055, 0.06, dark, 8)               // one hoof raised
                    rod(-0.8, y + 1.15, 0.0, -1.0, y + 0.95, 0.0, 0.07, 0.07, dark, 6); rod(-1.0, y + 0.95, 0.0, -1.0, y + 0.45, 0.0, 0.07, 0.02, dark, 6)                      // its tail
                    for (s in listOf(-1.0, 1.0)) { rod(-0.05, y + 1.35, s * 0.14, 0.18, y + 1.05, s * 0.3, 0.1, 0.07, dark, 8); rod(0.18, y + 1.05, s * 0.3, 0.1, y + 0.72, s * 0.32, 0.07, 0.05, dark, 8) }
                    rod(-0.05, y + 1.3, 0.0, -0.05, y + 1.75, 0.0, 0.17, 0.2, dark); rod(-0.05, y + 1.75, 0.0, -0.05, y + 1.98, 0.0, 0.2, 0.08, dark); ball(-0.03, y + 2.14, 0.0, 0.13, stone); rod(-0.03, y + 2.18, 0.0, -0.03, y + 2.38, 0.0, 0.15, 0.03, dark, 8)
                    leaf(-0.32, -0.25, pale, listOf(-0.16 to y + 1.85, 0.16 to y + 1.85, 0.24 to y + 1.38, -0.24 to y + 1.38))                                                     // his cloak
                    rod(0.0, y + 1.72, 0.18, 0.28, y + 1.9, 0.25, 0.07, 0.05, dark, 8); rod(0.0, y + 1.72, -0.18, 0.4, y + 1.5, -0.1, 0.07, 0.04, dark, 8)
                    rod(0.24, y + 1.84, 0.25, 0.3, y + 1.98, 0.25, 0.03, 0.03, pale, 6); rod(0.28, y + 1.92, 0.25, 0.85, y + 2.2, 0.25, 0.035, 0.008, pale, 4)                  // a raised sword
                } else {
                    val saint = figure == StatueFigure.SAINT; val k = if (saint) 1.0 else 0.88; val waist = if (saint) 0.95 else 1.0; val neck = 1.8
                    rod(0.0, y, 0.0, 0.0, y + 0.12, 0.0, 0.41 * k, 0.41 * k, dark); rod(0.0, y + 0.12, 0.0, 0.0, y + waist, 0.0, 0.4 * k, 0.26 * k, dark)                        // the robe and its folds
                    for (i in 0..6) { val t = 2 * kotlin.math.PI * (i + 0.5) / 7; val (ca, sa) = kotlin.math.cos(t) to kotlin.math.sin(t); rod(ca * 0.355 * k, y + 0.02, sa * 0.355 * k, ca * 0.22 * k, y + waist, sa * 0.22 * k, 0.07, 0.035, stone, 5) }
                    rod(0.0, y + waist, 0.0, 0.0, y + waist + 0.07, 0.0, 0.28 * k, 0.28 * k, pale); rod(0.0, y + waist + 0.07, 0.0, 0.0, y + 1.6, 0.0, 0.25 * k, 0.3 * k, stone); rod(0.0, y + 1.6, 0.0, 0.0, y + neck, 0.0, 0.3 * k, 0.11, stone)
                    rod(0.0, y + neck - 0.02, 0.0, 0.0, y + neck + 0.08, 0.0, 0.08, 0.08, stone, 8); ball(0.02, y + neck + 0.2, 0.0, 0.145, stone, 10)
                    rod(-0.05, y + neck + 0.06, 0.0, -0.05, y + neck + 0.3, 0.0, 0.17, 0.12, dark, 10)                                                                       // hair or hood
                    for (s in listOf(-1.0, 1.0)) { rod(0.0, y + 1.62, s * 0.27 * k, 0.16, y + 1.28, s * 0.3 * k, 0.1, 0.085, stone, 8); rod(0.16, y + 1.28, s * 0.3 * k, 0.36, y + 1.5, s * 0.04, 0.085, 0.05, stone, 8) }     // arms folded in prayer
                    rod(0.35, y + 1.46, 0.0, 0.37, y + 1.68, 0.0, 0.06, 0.02, stone, 6)
                    if (saint) { rod(-0.2, y + 2.05, 0.0, -0.16, y + 2.05, 0.0, 0.34, 0.34, 0xB8B09C, 16); rod(-0.16, y + 2.05, 0.0, -0.14, y + 2.05, 0.0, 0.27, 0.27, stone, 16) }    // the halo behind the head
                    else {
                        // the wings behind the shoulders, feather over feather, rising outward; the right one snapped off short
                        fun feather(i: Int, s: Double, c: Double, h: Double) = leaf(-0.21 - 0.022 * i, -0.19 - 0.022 * i, if (i % 2 == 0) pale else stone, listOf(s * 0.1 to y + 1.62 - 0.05 * i, s * 0.1 to y + 1.38 - 0.05 * i, s * (c - 0.06) to y + h - 0.16, s * c to y + h, s * (c - 0.14) to y + h + 0.04))
                        listOf(0.9 to 2.55, 0.95 to 2.25, 0.92 to 1.95, 0.84 to 1.66, 0.7 to 1.4, 0.5 to 1.18).forEachIndexed { i, (c, h) -> feather(i, -1.0, c, h) }
                        listOf(0.5 to 1.86, 0.42 to 1.7, 0.48 to 1.5, 0.4 to 1.25).forEachIndexed { i, (c, h) -> feather(i, 1.0, c, h) }
                    }
                }
            }
            return pen.piece(shape.cells, Surface.STATUE, stone, onPlinth = true)
        }
    }
}
