package tc.engine.sim

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import tc.engine.sim.ObstacleShapes.Maker

/**
 * APP-299 (Christian, 2027-01-02): what is left of buildings on one cell: columns of five kinds, which block sight as they are drawn, and debris, which is stood on as the whole cell and only
 * drawn here: broken walls, roof timbers and dressed stones lying on a low heap. All of it stays in its cell. The tones are in the order `TableMeshes` lists their colours.
 */
internal object RuinShapes {
    private const val STONE = 0
    private const val PALE = 1
    private const val DARK = 2
    const val BRICK = 3
    // debris
    const val HEAP = 0
    const val WALL = 1
    const val BLOCK = 2
    const val WOOD = 3
    const val IRON = 4
    private val BOTH = listOf(-1.0, 1.0)
    val COLUMNS = listOf(Dress.COLUMN_PLAIN, Dress.COLUMN_FLUTED, Dress.COLUMN_SQUARE, Dress.COLUMN_CLUSTERED, Dress.COLUMN_DRUMS)

    /** A round shaft from [h0] to [h1], snapped off [slant] lower on its far side. */
    private fun Maker.shaft(a: Double, c: Double, r0: Double, r1: Double, h0: Double, h1: Double, slant: Double, n: Int, sides: Int = 12, bare: Boolean = false) {
        fun ring(r: Double, h: Double, s: Double) = List(sides) { i -> val t = 2 * PI * i / sides; Corner(a + r * cos(t), h - s * (1 - cos(t)) / 2, c + r * sin(t)) }
        prism(ring(r1, h1, slant), ring(r0, h0, 0.0), n, bare)
    }

    /** A column [oh] high of a kind of [COLUMNS]; one no higher than 1.5" is the stump of it. */
    fun Maker.column(oh: Double, kind: Int) {
        val stump = oh < 1.5; val snap = oh.coerceAtMost(2.0) * 0.15
        when (kind) {
            // round and plain, on a spreading foot
            0 -> { val foot = minOf(0.24, oh * 0.2); shaft(0.0, 0.0, 0.38, 0.27, 0.0, foot, 0.0, STONE, bare = true); shaft(0.0, 0.0, 0.27, 0.27, foot, oh, snap, STONE) }
            // fluted, on a square plinth; the whole one has its capital and a piece of what it carried
            1 -> {
                box(-0.42, 0.42, 0.0, 0.13, -0.42, 0.42, PALE); shaft(0.0, 0.0, 0.38, 0.31, 0.12, 0.27, 0.0, STONE)
                val top = if (stump) oh else oh - 0.52
                shaft(0.0, 0.0, 0.27, if (stump) 0.265 else 0.235, 0.26, top, if (stump) snap else 0.0, STONE, bare = !stump)
                val ribs = if (stump) oh - snap - 0.02 else top
                trim { for (i in 0 until 12) { val t = 2 * PI * (i + 0.5) / 12; val r1 = if (stump) 0.263 else 0.232; val u = cos(t); val v = sin(t)
                    fun foot(r: Double, h: Double) = listOf(Corner((r - 0.03) * u - 0.022 * v, h, (r - 0.03) * v + 0.022 * u), Corner((r + 0.005) * u - 0.022 * v, h, (r + 0.005) * v + 0.022 * u), Corner((r + 0.005) * u + 0.022 * v, h, (r + 0.005) * v - 0.022 * u), Corner((r - 0.03) * u + 0.022 * v, h, (r - 0.03) * v - 0.022 * u))
                    prism(foot(0.262, 0.27), foot(r1, ribs), DARK) } }
                if (!stump) {
                    shaft(0.0, 0.0, 0.25, 0.39, top - 0.01, top + 0.2, 0.0, PALE); box(-0.42, 0.42, top + 0.19, top + 0.3, -0.42, 0.42, STONE)
                    side(-0.3, 0.32, PALE, -0.38 to top + 0.3, 0.3 to top + 0.3, 0.1 to oh - 0.07, -0.38 to oh)
                }
            }
            // a square pier of brick, its foot, bands and cap of stone, one corner of it gone
            2 -> {
                box(-0.42, 0.42, 0.0, 0.26, -0.42, 0.42, STONE)
                if (stump) side(-0.34, 0.34, BRICK, -0.34 to 0.26, 0.34 to 0.26, 0.34 to oh * 0.68, 0.05 to oh * 0.8, -0.34 to oh)
                else {
                    val m = oh * 0.5; val cap = oh - 0.5
                    box(-0.34, 0.34, 0.26, m, -0.34, 0.34, BRICK); box(-0.38, 0.38, m, m + 0.14, -0.38, 0.38, PALE)
                    box(-0.34, 0.34, m + 0.14, cap, -0.34, 0.34, BRICK); box(-0.42, 0.42, cap, cap + 0.16, -0.42, 0.42, STONE)
                    side(-0.34, 0.34, BRICK, -0.34 to cap + 0.16, 0.26 to cap + 0.16, 0.02 to cap + 0.3, -0.34 to oh)
                }
            }
            // a pier of a church: four shafts about a core, each broken where it broke, and the start of a rib
            3 -> {
                shaft(0.0, 0.0, 0.48, 0.44, 0.0, 0.16, 0.0, STONE, 8); shaft(0.0, 0.0, 0.43, 0.37, 0.15, 0.28, 0.0, PALE, 8)
                shaft(0.0, 0.0, 0.22, 0.22, 0.27, oh, snap, STONE, 8)
                for ((i, at) in listOf(0.22 to 0.0, 0.0 to 0.22, -0.22 to 0.0, 0.0 to -0.22).withIndex()) { val h = oh - oh * listOf(0.3, 0.14, 0.05, 0.2)[i]; shaft(at.first, at.second, 0.13, 0.13, 0.27, h, 0.1, if (i % 2 == 0) PALE else STONE, 8) }
                if (!stump) { shaft(0.0, 0.0, 0.4, 0.4, oh * 0.52, oh * 0.52 + 0.12, 0.0, PALE, 8); rod(-0.16, oh - 0.62, 0.0, -0.4, oh - 0.16, 0.0, 0.09, 0.08, STONE, 6) }
            }
            // drums of stone set on each other and shaken out of line, a piece of one at its foot
            else -> {
                box(-0.45, 0.3, 0.0, 0.12, -0.38, 0.38, STONE); val n = maxOf(1, ((oh - 0.1) / 0.55).toInt()); val t = (oh - 0.11) / n
                for (i in 0 until n) { val da = listOf(0.0, 0.05, -0.02, 0.07, 0.01)[i % 5] - 0.1; val dc = listOf(0.0, -0.04, 0.05, 0.0, -0.05)[i % 5]; val h = 0.11 + i * t
                    shaft(da, dc, 0.29, 0.285, h, h + t + (if (i < n - 1) 0.01 else 0.0), if (i == n - 1) minOf(0.2, t * 0.4) else 0.0, if (i % 2 == 0) STONE else PALE, 10) }
                rod(0.36, 0.13, -0.36, 0.34, 0.13, 0.04, 0.13, 0.13, PALE, 7); chunk(0.34, 0.28, 0.0, 0.2, 0.14, 0.16, 0.6, 0.3, STONE)
            }
        }
    }

    /** A squared block [la] x [lh] x [lc], tipped up by [roll] and turned by [yaw] (radians), its middle over ([a], [c]) and its lowest corner at [foot]. */
    private fun Maker.chunk(a: Double, c: Double, foot: Double, la: Double, lh: Double, lc: Double, yaw: Double, roll: Double, n: Int, taper: Double = 1.0) {
        fun turned(x: Double, h: Double, z: Double): Corner { val u = x * cos(roll) - h * sin(roll); val v = x * sin(roll) + h * cos(roll); return Corner(a + u * cos(yaw) - z * sin(yaw), v, c + u * sin(yaw) + z * cos(yaw)) }
        fun end(x: Double, k: Double) = listOf(turned(x, -lh / 2, -lc / 2 * k), turned(x, lh / 2, -lc / 2 * k), turned(x, lh / 2, lc / 2 * k), turned(x, -lh / 2, lc / 2 * k))
        val near = end(-la / 2, 1.0); val far = end(la / 2, taper); val up = foot - (near + far).minOf { it.y }
        // pushed back in where it would leave the cell
        fun back(of: List<Double>) = (-0.49 - of.min()).coerceAtLeast(0.0) + (0.49 - of.max()).coerceAtMost(0.0)
        val da = back((near + far).map { it.x }); val dc = back((near + far).map { it.z }); fun put(k: Corner) = Corner(k.x + da, k.y + up, k.z + dc)
        prism(near.map(::put), far.map(::put), n)
    }
    /** A low heap of small stuff, [h] high, its sides sloping out to the ground. */
    private fun Maker.mound(a: Double, c: Double, ra: Double, rc: Double, h: Double, turn: Double) {
        fun ring(k: Double, y: Double) = List(8) { i -> val t = turn + 2 * PI * i / 8; val w = if (i % 3 == 0) 0.86 else 1.0; Corner(a + ra * k * w * cos(t), y, c + rc * k * w * sin(t)) }
        prism(ring(1.0, 0.0), ring(0.46, h), HEAP)
    }

    /** Debris on one cell, about 1" high, one of four kinds: a piece of wall still up, walls fallen on each other, a roof's timbers, dressed stones. */
    fun Maker.debris(kind: Int) {
        mound(0.0, 0.0, 0.5, 0.48, 0.24, 0.2)
        when (kind) {
            0 -> {
                mound(0.14, 0.14, 0.34, 0.32, 0.42, 0.5)
                side(-0.2, -0.02, WALL, -0.42 to 0.0, 0.0 to 0.0, 0.0 to 0.78, -0.14 to 1.0, -0.42 to 0.9); side(-0.2, -0.02, WALL, 0.0 to 0.0, 0.4 to 0.0, 0.34 to 0.4, 0.0 to 0.66)
                chunk(0.16, 0.2, 0.2, 0.5, 0.15, 0.34, 0.5, 0.45, WALL, 0.7); chunk(-0.2, 0.24, 0.1, 0.72, 0.09, 0.1, 1.1, 0.35, WOOD)
            }
            1 -> {
                mound(-0.1, 0.05, 0.36, 0.34, 0.4, 0.9)
                chunk(-0.06, -0.08, 0.16, 0.86, 0.16, 0.5, 0.35, 0.86, WALL, 0.72); chunk(0.14, 0.14, 0.14, 0.56, 0.16, 0.42, -0.5, -0.42, WALL, 0.8); chunk(-0.24, 0.24, 0.1, 0.34, 0.15, 0.3, 1.2, 0.3, WALL, 0.8)
                chunk(0.1, -0.3, 0.12, 0.6, 0.035, 0.035, 0.3, 0.5, IRON); chunk(0.2, -0.26, 0.1, 0.5, 0.035, 0.035, -0.4, 0.7, IRON)
            }
            2 -> {
                mound(0.1, -0.1, 0.34, 0.34, 0.4, 0.1)
                chunk(0.0, 0.06, 0.1, 1.05, 0.11, 0.12, 0.7, 0.9, WOOD); chunk(0.04, 0.0, 0.22, 0.9, 0.1, 0.11, -0.7, 0.36, WOOD); chunk(-0.1, -0.22, 0.16, 0.7, 0.1, 0.11, 0.1, -0.3, WOOD)
                for (i in 0..2) chunk(-0.16 + 0.13 * i, 0.26 - 0.05 * i, (0.14 + 0.07 * i), 0.5, 0.035, 0.1, 1.3 + 0.2 * i, 0.25, WOOD)
                chunk(0.24, -0.16, 0.24, 0.34, 0.16, 0.26, 0.9, 0.5, WALL, 0.8)
            }
            else -> {
                mound(-0.08, -0.08, 0.36, 0.36, 0.38, 0.6)
                chunk(-0.14, -0.1, 0.1, 0.4, 0.34, 0.34, 0.3, 0.2, BLOCK); chunk(0.2, 0.0, 0.08, 0.36, 0.3, 0.32, -0.4, -0.25, BLOCK); chunk(-0.12, 0.26, 0.04, 0.36, 0.24, 0.26, 0.9, 0.15, BLOCK)
                chunk(0.0, -0.06, 0.42, 0.38, 0.28, 0.3, 0.8, 0.5, BLOCK, 0.85); chunk(0.14, 0.2, 0.26, 0.62, 0.08, 0.1, 0.4, 0.3, WOOD)
            }
        }
        // what broke off lies round the foot of it
        for (i in 0 until 6) { val t = kind * 0.7 + i * 1.05; chunk(0.4 * cos(t), 0.4 * sin(t), 0.02 + 0.03 * (i % 2), 0.13, 0.06, 0.07, t * 2, 0.35, if (i % 3 == 2) BLOCK else WALL) }
    }
}
