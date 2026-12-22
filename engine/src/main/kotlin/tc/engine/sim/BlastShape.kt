package tc.engine.sim

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/**
 * APP-168: where the ball of a BLAST is (Rulebook p.24), in inches, `y` up and `z` the table's second axis, as in the 3D scene: the centre its radius is
 * measured from and how far above it terrain is looked for ([BlastShape]). Small, so a preview can carry it; the table that draws it works out the shape.
 */
@Serializable
data class BlastAt(val x: Double, val y: Double, val z: Double, val radius: Double, val rise: Double = Sight.POINT)

/**
 * APP-168: the ball of a BLAST (Rulebook p.24) as terrain cuts it: from its centre, how far the blast reaches in each direction before terrain stops it.
 * Only a picture: who is hit is [GameState.blastHits]' answer, which uses the same two points, so the two agree:
 * - the radius is measured from ([x], [y], [z]): the centre of the target's base, or the aimed point, at the height it stands on ([GameState.blastReach]);
 * - terrain is looked for from [rise] above it: [Sight.POINT] for a point on the battlefield ([GameState.pointSees]), the middle of the body for a model
 *   ([GameState.sees] looks at points up its body, [Sight.view]).
 *
 * The directions are a grid: [rings] steps from straight down to straight up, [around] steps round each. Ends are listed straight down first, then ring by
 * ring, straight up last. y is up and z the table's second axis, in inches, as in the 3D scene.
 */
class BlastShape(
    val x: Double, val y: Double, val z: Double, val radius: Double, val rise: Double, val around: Int, val rings: Int,
    /** How far each ray reaches, in inches. */
    val reach: List<Double>,
    /** Whether terrain stopped it before the radius did. */
    val cut: List<Boolean>,
) {
    val size: Int get() = reach.size

    /** The end of ray `i`, `back` inches short of what stopped it. */
    fun end(i: Int, back: Double = 0.0): Triple<Double, Double, Double> {
        val (dx, dy, dz) = direction(i, around, rings); val r = (reach[i] - back).coerceAtLeast(0.0)
        return Triple(x + dx * r, y + rise + dy * r, z + dz * r)
    }

    /** Whether terrain stopped ray `i` but not one of its neighbours, or the other way round for `i` open: the line where the ball is cut. */
    fun onRim(i: Int): Boolean = cut[i] && neighbours(i).any { !cut[it] }

    private fun ring(r: Int, a: Int): Int = when (r) { 0 -> 0; rings -> size - 1; else -> 1 + (r - 1) * around + (a + around) % around }

    private fun neighbours(i: Int): List<Int> {
        if (i == 0) return (0 until around).map { ring(1, it) }
        if (i == size - 1) return (0 until around).map { ring(rings - 1, it) }
        val r = (i - 1) / around + 1; val a = (i - 1) % around
        return listOf(ring(r - 1, a), ring(r + 1, a), ring(r, a - 1), ring(r, a + 1))
    }

    /** The surface: triangles between neighbouring ray ends, three ray numbers each. */
    fun triangles(): IntArray {
        val out = IntArray(6 * around * (rings - 1)); var n = 0
        fun add(a: Int, b: Int, c: Int) { out[n++] = a; out[n++] = b; out[n++] = c }
        for (r in 0 until rings) for (a in 0 until around) {
            if (r > 0) add(ring(r, a), ring(r, a + 1), ring(r + 1, a))
            if (r < rings - 1) add(ring(r + 1, a), ring(r, a + 1), ring(r + 1, a + 1))
        }
        return out
    }

    companion object {
        const val AROUND = 48
        const val RINGS = 24

        private fun direction(i: Int, around: Int, rings: Int): Triple<Double, Double, Double> {
            if (i == 0) return Triple(0.0, -1.0, 0.0)
            if (i == around * (rings - 1) + 1) return Triple(0.0, 1.0, 0.0)
            val up = PI * ((i - 1) / around + 1) / rings; val turn = 2 * PI * ((i - 1) % around) / around
            return Triple(sin(up) * cos(turn), -cos(up), sin(up) * sin(turn))
        }

        /**
         * The shape of the blast `at` on the table `b`. Its rays start inside the ball whatever [BlastAt.rise] says: a tall
         * target of a small blast has its middle outside it.
         */
        fun of(b: Board, at: BlastAt, around: Int = AROUND, rings: Int = RINGS): BlastShape {
            val (x, y, z, radius, rise) = at
            val up = minOf(rise, radius / 2); val from = y + up
            // off the table's edge there is no ground to stop a ray, so the ball ends at the table's level there
            val floor = minOf(0.0, y)
            val n = around * (rings - 1) + 2
            val reach = ArrayList<Double>(n); val cut = ArrayList<Boolean>(n)
            for (i in 0 until n) {
                val (dx, dy, dz) = direction(i, around, rings)
                var far = -up * dy + sqrt(up * up * dy * dy - up * up + radius * radius)
                val ground = if (dy < 0) (floor - from) / dy else Double.MAX_VALUE
                val low = ground < far
                if (low) far = ground
                val t = Sight.stop(b, x, z, from, x + dx * far, z + dz * far, from + dy * far)
                reach += if (t == null) far else far * t
                cut += t != null || low
            }
            return BlastShape(x, y, z, radius, up, around, rings, reach, cut)
        }

        /** Inches from the centre `c` (height `h`) to the middle of cell `p` where one stands on it, height included: what a blast tints on the ground. */
        internal fun toCell(b: Board, c: Pt, h: Double, p: Pos): Double =
            hypot(c.distTo(Pt.centreOf(p)), b.heightAt(p) - h)
    }
}
