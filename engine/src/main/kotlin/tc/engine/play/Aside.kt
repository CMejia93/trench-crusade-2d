package tc.engine.play

import tc.engine.sim.Pos
import kotlin.math.abs
import kotlin.math.hypot

/**
 * APP-257: one thing of the 3D table that is drawn only: the rules see past it (posts, bags and lumps on a bank, lintels, what lies about). Its [kind] and cell
 * ([at]), and [n] where a cell has several, are the same whatever else is drawn.
 */
data class Trim(val kind: Kind, val at: Pos, val n: Int = 0) {
    enum class Kind { HEM, POST, BAGS, LUMP, SKIRT, FRINGE, LINTEL, TRENCH, LITTER, SIGN, THING, DRESS, ROOF, CHIMNEY, COPING, CHIPS, WALLTOP, LADDER }
}

/**
 * APP-257: where the triangles of [Faces] that belong to [trim] begin and end ([to] is the first after them). [above]: only what is higher than that is drawn only, as
 * the uneven top of a ruin's wall is over the height the rules give it; what is lower stays.
 */
class Named(val trim: Trim, val from: Int, val to: Int, val above: Double = Double.NEGATIVE_INFINITY)

/** APP-257: a mesh without its looks: its corners, its triangles and which of them are drawn-only things ([named], in the triangles' order). */
class Faces(val positions: FloatArray, val indices: IntArray, val named: List<Named>)

/** APP-257: the lines from [eye] to the points of an aimed target's body ([points]); [seen]: the places in it of those the rules see (Rulebook p.15). */
data class EyeLines(val eye: V3, val points: List<V3>, val seen: Set<Int>) {
    /**
     * The drawn-only things of [drawn] to leave out of the picture so that some part of the target shows: none when a part shows already, else those in the way of the
     * line, of the ones the rules see along, that crosses the fewest. A line something else stands in is not taken; none when that is all of them.
     */
    fun aside(drawn: List<Faces>): Set<Trim> {
        if (seen.isEmpty()) return emptySet()
        // what is in the way of each line; null once something is that must stay
        val way = Array<HashSet<Trim>?>(points.size) { HashSet() }
        // the lines are close together: a triangle wholly to one side of them all, seen from above, is in the way of none
        val mid = points.fold(V3(0.0, 0.0, 0.0)) { a, p -> a + p } * (1.0 / points.size) - eye
        val flat = hypot(mid.x, mid.z); val ux = if (flat < 1e-9) 1.0 else mid.x / flat; val uz = if (flat < 1e-9) 0.0 else mid.z / flat
        val wide = points.maxOf { abs((it.x - eye.x) * uz - (it.z - eye.z) * ux) } + 1e-6
        val long = points.maxOf { abs((it.x - eye.x) * ux + (it.z - eye.z) * uz) } + 1e-6
        for (f in drawn) {
            val at = f.positions; val of = f.indices; var next = 0
            for (t in 0 until of.size / 3) {
                while (next < f.named.size && f.named[next].to <= t) next++
                val a = 3 * of[3 * t]; val b = 3 * of[3 * t + 1]; val c = 3 * of[3 * t + 2]
                val ax = at[a] - eye.x; val az = at[a + 2] - eye.z; val bx = at[b] - eye.x; val bz = at[b + 2] - eye.z; val cx = at[c] - eye.x; val cz = at[c + 2] - eye.z
                val sa = ax * uz - az * ux; val sb = bx * uz - bz * ux; val sc = cx * uz - cz * ux
                if (sa > wide && sb > wide && sc > wide || sa < -wide && sb < -wide && sc < -wide) continue
                val la = ax * ux + az * uz; val lb = bx * ux + bz * uz; val lc = cx * ux + cz * uz
                if (la > long && lb > long && lc > long || la < -long && lb < -long && lc < -long) continue
                val pa = corner(at, a); val pb = corner(at, b); val pc = corner(at, c)
                val name = f.named.getOrNull(next)?.takeIf { t >= it.from }
                for (i in points.indices) { val w = way[i] ?: continue; val y = meets(points[i], pa, pb, pc); if (!y.isNaN()) { if (name == null || y < name.above - 1e-6) way[i] = null else w += name.trim } }
            }
        }
        if (way.any { it != null && it.isEmpty() }) return emptySet()
        return seen.sorted().mapNotNull { way[it] }.minByOrNull { it.size } ?: emptySet()
    }

    private fun corner(at: FloatArray, i: Int) = V3(at[i].toDouble(), at[i + 1].toDouble(), at[i + 2].toDouble())

    /** How high the line to [p] goes through the triangle [a] [b] [c]; not a number when it does not. */
    private fun meets(p: V3, a: V3, b: V3, c: V3): Double {
        val d = p - eye; val e1 = b - a; val e2 = c - a; val h = d cross e2; val k = e1 dot h
        if (abs(k) < 1e-12) return Double.NaN
        val s = eye - a; val u = (s dot h) / k; if (u < 0 || u > 1) return Double.NaN
        val q = s cross e1; val v = (d dot q) / k
        val far = (e2 dot q) / k; return if (v >= 0 && u + v <= 1 && far in 1e-9..1.0 - 1e-9) eye.y + d.y * far else Double.NaN
    }
}
