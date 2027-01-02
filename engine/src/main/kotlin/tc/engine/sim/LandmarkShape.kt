package tc.engine.sim

/**
 * SIM-68: the solid shape of a piece of [Terrain.WALL] cells: a landmark, the walls of a ruined tower, or lava. No model enters it (Rulebook p.30), but it hides only
 * what is behind the shape itself (p.15: "Line of Sight" is what can be seen from behind the model). Two read it: [Sight], and the drawing of the table
 * (`TableMeshes` its [foot], `WholePiece` its [parts]), so what is drawn and what blocks sight are one thing. Small trim is drawn only: chips, a halo, a sword, a hatch.
 *
 * Every cell is filled up to [foot]; on that stand the [parts], in the piece's own frame: `a` runs from its back to its front and `c` across it, both from the
 * middle of the cells, turned [quarter] quarters clockwise onto the table; heights are inches above the ground it stands on.
 */
class LandmarkShape private constructor(val cells: List<Pos>, val quarter: Int, val foot: Double, val parts: List<Part>) {
    /** Which of a piece's stones or boards a part is; the colours are the drawing's. */
    enum class Tone { PALE, DARK, OAK, BOARD, SEAT, TILE, SHELL, SHELL_TOP, WING }

    sealed interface Part { val tone: Tone; val top: Double }
    /** From [a0] to [a1] along and [c0] to [c1] across (either way round); its underside goes from [low0] at [c0] to [low1] at [c1], its top from [high0] to [high1]. */
    class Block(val a0: Double, val a1: Double, val c0: Double, val c1: Double, val low0: Double, val low1: Double, val high0: Double, val high1: Double, override val tone: Tone) : Part {
        override val top get() = maxOf(high0, high1)
        val level: Boolean get() = low0 == low1 && high0 == high1
    }
    /** An upright drum [r] in radius; its lid domes up [DOME] of its radius over [y1]. */
    class Round(val a: Double, val c: Double, val r: Double, val y0: Double, val y1: Double, override val tone: Tone) : Part {
        override val top get() = y1 + r * DOME
        companion object { const val DOME = 0.4 }
    }

    private val x0 = cells.minOf { it.x }; private val z0 = cells.minOf { it.y }
    private val wide = cells.maxOf { it.x } + 1 - x0; private val deep = cells.maxOf { it.y } + 1 - z0
    private val cx = x0 + wide / 2.0; private val cz = z0 + deep / 2.0
    /** How high the whole piece is. */
    val top: Double = maxOf(foot, parts.maxOfOrNull { it.top } ?: 0.0)

    private fun a(x: Double, z: Double) = when (quarter) { 0 -> x - cx; 1 -> z - cz; 2 -> cx - x; else -> cz - z }
    private fun c(x: Double, z: Double) = when (quarter) { 0 -> z - cz; 1 -> cx - x; 2 -> cz - z; else -> x - cx }

    /** What fills the cell [p], whose ground is at [ground]; [base] is the ground the piece stands on. */
    internal fun on(p: Pos, ground: Int, base: Int): Cell {
        val a = a(p.x + 0.5, p.y + 0.5); val c = c(p.x + 0.5, p.y + 0.5)
        fun near(at: Double, lo: Double, hi: Double) = at + 0.5 > lo && at - 0.5 < hi
        return Cell(this, ground.toDouble(), base.toDouble(), parts.filter { when (it) {
            is Block -> near(a, minOf(it.a0, it.a1), maxOf(it.a0, it.a1)) && near(c, minOf(it.c0, it.c1), maxOf(it.c0, it.c1))
            is Round -> near(a, it.a - it.r, it.a + it.r) && near(c, it.c - it.r, it.c + it.r)
        } })
    }

    /** One cell of a piece: its ground, and the parts that reach over it. */
    internal class Cell(val shape: LandmarkShape, private val ground: Double, private val base: Double, private val parts: List<Part>) {
        /** How high the piece this cell is part of rises, on the table's scale. */
        val top: Double get() = base + shape.top

        /**
         * How far along the segment from (ax, ay, az) to (bx, by, bz), as a fraction of it, it first is inside the piece between [t0] and [t1], the part of it over this
         * cell; negative when it meets nothing there.
         */
        fun meets(ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, t0: Double, t1: Double): Double {
            val dz = bz - az
            val low = minOf(az + dz * t0, az + dz * t1)
            if (low >= maxOf(top, ground + shape.foot) - EPS) return NONE
            val clip = Clip(); var first = Double.MAX_VALUE
            fun note() { if (clip.open && clip.lo < first) first = clip.lo }
            if (shape.foot > 0) { clip.set(t0, t1); clip.above(ground + shape.foot - az, -dz); note() }
            if (parts.isNotEmpty()) {
                val a = shape.a(ax, ay); val da = shape.a(bx, by) - a; val c = shape.c(ax, ay); val dc = shape.c(bx, by) - c; val y = az - base
                for (p in parts) when (p) {
                    is Block -> {
                        clip.set(t0, t1); clip.between(a, da, minOf(p.a0, p.a1), maxOf(p.a0, p.a1)); clip.between(c, dc, minOf(p.c0, p.c1), maxOf(p.c0, p.c1))
                        val w = p.c1 - p.c0; val under = (p.low1 - p.low0) / w; val over = (p.high1 - p.high0) / w
                        clip.above(y - p.low0 - under * (c - p.c0), dz - under * dc); clip.above(p.high0 + over * (c - p.c0) - y, over * dc - dz)
                        note()
                    }
                    is Round -> {
                        clip.set(t0, t1); clip.round(a - p.a, da, c - p.c, dc, p.r); clip.between(y, dz, p.y0, p.y1); note()
                        // the dome: half as wide and half as high
                        clip.set(t0, t1); clip.round(a - p.a, da, c - p.c, dc, p.r / 2); clip.between(y, dz, p.y1, p.y1 + p.r * Round.DOME / 2); note()
                    }
                }
            }
            return if (first == Double.MAX_VALUE) NONE else first
        }
    }

    companion object {
        private const val EPS = 1e-9
        internal const val NONE = -1.0
        /** How high the plinth of a statue or a chimney is, a fountain's basin, the lowest step of a cross or a shrine, a landmark with no shape of its own, and a ruined tower's walls. */
        const val PLINTH = 1.4
        const val BASIN = 0.7
        const val STEP = 0.3
        const val PLAIN = 3.0
        const val TOWER = 7.0

        /** The shape of [f], whose impassable cells are [walls]; null when it has none, or is of a kind that hides at any height (a wall in any other piece). */
        internal fun of(f: TerrainFeature, walls: List<Pos>): LandmarkShape? {
            if (walls.isEmpty()) return null
            return when (f.kind) {
                FeatureKind.LAVA -> LandmarkShape(walls, 0, 0.0, emptyList())
                FeatureKind.TOWER -> LandmarkShape(walls, 0, TOWER, emptyList())
                FeatureKind.LANDMARK -> {
                    val figure = TerrainPieces.StatueFigure.of(f.kind, f.name)
                    val w = walls.maxOf { it.x } - walls.minOf { it.x } + 1; val h = walls.maxOf { it.y } - walls.minOf { it.y } + 1
                    // a horseman rides along the longer side of his plinth
                    val on = if (figure == TerrainPieces.StatueFigure.HORSEMAN && w != h && (h > w) != (f.turn % 2 == 1)) 1 else 0
                    val q = (f.turn + on).mod(4)
                    val len = (if (q % 2 == 0) w else h) / 2.0; val wid = (if (q % 2 == 0) h else w) / 2.0
                    fun made(foot: Double, draw: Maker.() -> Unit) = LandmarkShape(walls, q, foot, Maker(len, wid).apply(draw).parts)
                    if (figure != null) made(PLINTH) { statue(figure) }
                    else when (f.dress) {
                        Dress.CHIMNEY -> made(PLINTH) { chimney() }
                        Dress.FOUNTAIN -> made(BASIN) { fountain() }
                        Dress.CROSS -> made(STEP) { cross() }
                        Dress.SHRINE -> made(STEP) { shrine() }
                        Dress.SILO -> made(STEP) { silos() }
                        Dress.BLAST_FURNACE -> made(STEP) { blastFurnace() }
                        else -> LandmarkShape(walls, q, PLAIN, emptyList())
                    }
                }
                else -> null
            }
        }
    }

    /** Builds the parts of a piece [len] by [wid] from its middle to its edges. */
    private class Maker(val len: Double, val wid: Double) {
        val parts = ArrayList<Part>()
        private fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, tone: Tone) { parts += Block(a0, a1, c0, c1, y0, y0, y1, y1, tone) }
        private fun drum(r: Double, y0: Double, y1: Double, tone: Tone) { parts += Round(0.0, 0.0, r, y0, y1, tone) }

        fun chimney() {
            val y = PLINTH; val red = Tone.PALE
            box(-1.1, 1.1, y, y + 1.6, -1.1, 1.1, red); box(-0.95, 0.95, y + 1.6, y + 4.0, -0.95, 0.95, red)
            // its broken rim
            box(-0.95, 0.95, y + 4.0, y + 4.7, -0.95, -0.62, red); box(-0.95, -0.62, y + 4.0, y + 5.5, -0.95, 0.35, red); box(0.62, 0.95, y + 4.0, y + 4.35, -0.95, 0.5, red); box(-0.95, -0.3, y + 4.0, y + 4.4, 0.62, 0.95, red)
        }

        /** APP-299: a silo for each 3" of its length: a hopper on four legs, its drum and its cap. */
        fun silos() {
            for (m in if (len > 2) listOf(-1.5, 1.5) else listOf(0.0)) {
                for (s in listOf(-1.0, 1.0)) for (e in listOf(-1.0, 1.0)) box(m + e * 0.9 - 0.1, m + e * 0.9 + 0.1, STEP, 2.3, s * 0.9 - 0.1, s * 0.9 + 0.1, Tone.OAK)
                parts += Round(m, 0.0, 0.42, 0.95, 1.3, Tone.DARK); parts += Round(m, 0.0, 0.85, 1.3, 1.75, Tone.DARK); parts += Round(m, 0.0, 1.2, 1.75, 2.2, Tone.DARK)
                parts += Round(m, 0.0, 1.34, 2.2, if (m > 0) 5.4 else 6.2, Tone.PALE)
            }
        }

        /** APP-299: a blast furnace: the hearth, the stack that narrows upward, its throat, and the pipe that comes down from it. */
        fun blastFurnace() {
            drum(1.75, STEP, 1.5, Tone.DARK); drum(1.35, 1.5, 2.4, Tone.PALE); drum(1.55, 2.4, 3.2, Tone.PALE); drum(1.3, 3.2, 4.4, Tone.PALE); drum(1.05, 4.4, 5.6, Tone.PALE); drum(1.25, 5.6, 5.85, Tone.DARK); drum(0.6, 5.85, 6.9, Tone.DARK)
            parts += Block(-0.2, 0.2, 0.4, 1.8, 6.5, 2.6, 6.95, 3.05, Tone.OAK); box(-0.24, 0.24, STEP, 2.9, 1.56, 1.96, Tone.OAK)
        }

        fun fountain() {
            val y = BASIN
            for (s in listOf(-1.0, 1.0)) { box(-len, len, y, y + 0.32, s * (wid - 0.26), s * wid, Tone.PALE); box(s * (len - 0.26), s * len, y, y + 0.32, -wid, wid, Tone.PALE) }
            drum(0.3, y, y + 1.2, Tone.DARK); drum(0.8, y + 1.15, y + 1.32, Tone.PALE); drum(0.16, y + 1.3, y + 2.1, Tone.DARK)
        }

        fun cross() {
            box(-len + 0.12, len - 0.12, STEP, 0.55, -wid + 0.12, wid - 0.12, Tone.DARK); box(-len + 0.34, len - 0.34, 0.55, 0.85, -wid + 0.34, wid - 0.34, Tone.PALE)
            box(-0.23, 0.23, 0.85, 1.5, -0.26, 0.26, Tone.PALE); parts += Block(-0.11, 0.11, -0.13, 0.13, 1.5, 1.5, 3.55, 3.5, Tone.PALE)      // the shaft
            box(-0.1, 0.1, 2.69, 2.95, -0.82, 0.62, Tone.PALE)                                                                              // the arms
        }

        fun shrine() {
            val a = len - 0.14; val c = wid - 0.14
            for (s in listOf(-1.0, 1.0)) for (e in listOf(-1.0, 1.0)) box(e * a - 0.09, e * a + 0.09, STEP, 2.2, s * c - 0.09, s * c + 0.09, Tone.OAK)
            box(-a - 0.05, -a + 0.05, STEP, 2.2, -c + 0.09, c - 0.09, Tone.BOARD)
            for (s in listOf(-1.0, 1.0)) { box(-a + 0.09, a - 0.09, STEP, 0.75, s * c - 0.05, s * c + 0.05, Tone.BOARD); box(-a + 0.09, a - 0.09, 1.95, 2.2, s * c - 0.07, s * c + 0.07, Tone.OAK) }
            box(-0.5, 0.5, STEP, 0.6, -0.5, 0.5, Tone.SEAT)
            for (s in listOf(-1.0, 1.0)) parts += Block(-len - 0.1, len + 0.1, 0.0, s * (wid + 0.12), 2.95, 2.02, 3.05, 2.12, Tone.TILE)         // the two slopes of its roof
            drum(0.3, 0.6, 1.35, Tone.SHELL); drum(0.2, 1.35, 1.65, Tone.SHELL_TOP)
        }

        fun statue(figure: TerrainPieces.StatueFigure) {
            val y = PLINTH; val stone = Tone.PALE; val dark = Tone.DARK
            /** A wing across the shoulders, its feathers rising from [c0] to [c1]. */
            fun wing(c0: Double, c1: Double, low0: Double, low1: Double, high0: Double, high1: Double, back: Double = -0.28) { parts += Block(back, -0.2, c0, c1, y + low0, y + low1, y + high0, y + high1, Tone.WING) }
            when (figure) {
                TerrainPieces.StatueFigure.SAINT, TerrainPieces.StatueFigure.ANGEL -> {
                    val saint = figure == TerrainPieces.StatueFigure.SAINT; val k = if (saint) 1.0 else 0.88; val waist = if (saint) 0.95 else 1.0
                    drum(0.385 * k, y, y + 0.25, dark); drum(0.335 * k, y + 0.24, y + 0.6, dark); drum(0.275 * k, y + 0.59, y + waist, dark)      // the robe; each reaches a little into the one under it, or a level line would pass between them
                    drum(0.27 * k, y + waist - 0.01, y + 1.35, stone); drum(0.28 * k, y + 1.34, y + 1.62, stone); drum(0.18, y + 1.61, y + 1.78, stone); drum(0.14, y + 1.77, y + 2.13, stone)     // body, shoulders, head
                    box(0.1, 0.36, y + 1.3, y + 1.5, -0.16, 0.16, stone); for (s in listOf(-1.0, 1.0)) box(0.06, 0.2, y + 1.22, y + 1.48, s * 0.22, s * 0.35 * k, stone)           // arms folded in prayer
                    if (saint) { box(-0.2, -0.165, y + 1.74, y + 2.36, -0.14, 0.14, stone); box(-0.2, -0.165, y + 1.84, y + 2.26, -0.26, 0.26, stone); box(-0.2, -0.165, y + 1.93, y + 2.17, -0.31, 0.31, stone) }                              // the halo behind the head
                    // the wings behind the shoulders, rising outward; the right one snapped off short
                    else { wing(-0.9, -0.76, 1.95, 1.7, 2.5, 2.57, -0.23); wing(-0.76, -0.1, 1.5, 1.18, 2.57, 1.62); wing(0.1, 0.46, 1.2, 1.22, 1.62, 1.82, -0.26) }
                }
                TerrainPieces.StatueFigure.HORSEMAN -> {
                    for ((a, c) in listOf(-0.6 to -0.17, -0.68 to 0.17, 0.54 to 0.17)) box(a - 0.03, a + 0.06, y, y + 0.9, c - 0.045, c + 0.045, dark)      // three legs down, one raised
                    box(0.6, 0.78, y + 0.72, y + 0.95, -0.22, -0.12, dark)
                    box(-0.7, 0.62, y + 0.9, y + 1.28, -0.17, 0.17, stone)                 // the body
                    box(0.64, 0.84, y + 1.25, y + 1.52, -0.11, 0.11, stone); box(0.78, 0.96, y + 1.52, y + 1.86, -0.09, 0.09, stone)      // the neck
                    box(0.88, 1.2, y + 1.79, y + 1.98, -0.07, 0.07, stone)                // the head
                    box(-0.17, 0.07, y + 1.28, y + 1.82, -0.13, 0.13, dark); box(-0.32, -0.25, y + 1.38, y + 1.84, -0.17, 0.17, dark)        // the rider and his cloak
                    box(-0.13, 0.07, y + 1.9, y + 2.26, -0.1, 0.1, stone)                 // his head
                }
            }
        }
    }
}
