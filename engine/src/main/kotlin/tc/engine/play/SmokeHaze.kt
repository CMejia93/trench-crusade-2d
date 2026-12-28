package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Pos
import tc.engine.sim.SmokeQuarter

/**
 * RULES-22: the haze over the quarters a Smokescreen swathes in smoke, for the 3D view, in table inches as [TableMesh]: a faint sheet [KNEE] inches over
 * each cell's ground, and a strip as high round the edge of the quarter. It does not block sight (Rulebook V1.1 p.73), so nothing of it stands higher:
 * [SmokeMesh] draws the smoke that does. Four corners a face.
 */
class SmokeHaze private constructor(val positions: FloatArray, val alphas: FloatArray) {
    val vertexCount: Int get() = alphas.size

    /** Two triangles a face. */
    fun indices(): IntArray = IntArray(vertexCount / 4 * 6) { i -> i / 6 * 4 + CORNERS[i % 6] }

    companion object {
        const val KNEE = 0.4
        const val SHEET = 0.15f
        const val EDGE = 0.3f
        private val CORNERS = intArrayOf(0, 1, 2, 0, 2, 3)

        /** The haze of [quarters] on [board]; one that two Smokescreens share is drawn once. */
        fun of(board: Board, quarters: List<SmokeQuarter>): SmokeHaze {
            val pos = ArrayList<Float>(); val alpha = ArrayList<Float>()
            fun at(x: Double, y: Double, z: Double, a: Float) { pos += x.toFloat(); pos += y.toFloat(); pos += z.toFloat(); alpha += a }
            for (q in quarters.distinct()) {
                val l = Geometry.toInches(q.left); val r = Geometry.toInches(q.right); val t = Geometry.toInches(q.top); val b = Geometry.toInches(q.bottom)
                for (y in 0 until board.height) for (x in 0 until board.width) {
                    // the part of the cell inside the quarter, whose edge may run through the middle of a cell
                    val x0 = maxOf(l, x.toDouble()); val x1 = minOf(r, x + 1.0); val z0 = maxOf(t, y.toDouble()); val z1 = minOf(b, y + 1.0)
                    if (x0 >= x1 || z0 >= z1) continue
                    val low = board.groundAt(Pos(x, y)).toDouble(); val high = low + KNEE
                    at(x0, high, z0, SHEET); at(x1, high, z0, SHEET); at(x1, high, z1, SHEET); at(x0, high, z1, SHEET)
                    fun strip(ax: Double, az: Double, bx: Double, bz: Double) { at(ax, low, az, EDGE); at(bx, low, bz, EDGE); at(bx, high, bz, EDGE); at(ax, high, az, EDGE) }
                    if (z0 == t) strip(x0, z0, x1, z0)
                    if (z1 == b) strip(x0, z1, x1, z1)
                    if (x0 == l) strip(x0, z0, x0, z1)
                    if (x1 == r) strip(x1, z0, x1, z1)
                }
            }
            return SmokeHaze(pos.toFloatArray(), alpha.toFloatArray())
        }

        /** SCENARIOS-28: how thick the gas is at the centre of a Gas Cloud; it thins out to nothing at its 6". */
        const val GAS = 0.6f

        /** SCENARIOS-28: the gas of the Gas Clouds round [centres] (inches), knee high over each cell's ground, thinner the farther out; where two meet, the thicker one shows. */
        fun gas(board: Board, centres: List<Pair<Double, Double>>, reach: Int): SmokeHaze {
            val pos = ArrayList<Float>(); val alpha = ArrayList<Float>()
            fun thick(x: Double, z: Double): Float = centres.maxOf { (cx, cz) -> (1 - kotlin.math.hypot(x - cx, z - cz) / reach).coerceIn(0.0, 1.0) }.toFloat() * GAS
            for (y in 0 until board.height) for (x in 0 until board.width) {
                val a = listOf(thick(x.toDouble(), y.toDouble()), thick(x + 1.0, y.toDouble()), thick(x + 1.0, y + 1.0), thick(x.toDouble(), y + 1.0))
                if (a.all { it == 0f }) continue
                val high = (board.groundAt(Pos(x, y)) + KNEE).toFloat()
                for ((i, c) in listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1).withIndex()) { pos += (x + c.first).toFloat(); pos += high; pos += (y + c.second).toFloat(); alpha += a[i] }
            }
            return SmokeHaze(pos.toFloatArray(), alpha.toFloatArray())
        }
    }
}
