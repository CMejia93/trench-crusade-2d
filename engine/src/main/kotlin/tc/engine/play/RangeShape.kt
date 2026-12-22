package tc.engine.play

import tc.engine.sim.Pos
import tc.engine.sim.Pt
import kotlin.math.floor

/**
 * MOVE-14 M4: a range (closed loops in hundredths of an inch, filled even-odd: [tc.engine.sim.ReachField.outline]) cut into flat pieces that lie on the
 * table, for the 3D scene. Coordinates are table inches; `top` gives the height of the ground of a cell.
 */
object RangeShape {
    /** The height of the rows the fill is cut into, in inches: their ends step by less than the border is wide. */
    const val ROW = 0.125

    /** MOVE-17: the loops of `loops` that lie on level `up`: a range on a table with decks has shapes of its own on each level ([Pt.up]). */
    fun on(loops: List<List<Pt>>, up: Int): List<List<Pt>> = loops.filter { l -> (l.firstOrNull()?.up ?: 0) == up }

    /** Whether the point (x, y), inches, lies inside the loops. */
    fun contains(loops: List<List<Pt>>, x: Double, y: Double): Boolean = crossings(loops, y).count { it > x } % 2 == 1

    private fun crossings(loops: List<List<Pt>>, y: Double): List<Double> {
        val out = ArrayList<Double>(); val v = y * 100
        for (l in loops) for (i in l.indices) {
            val a = l[i]; val b = l[(i + 1) % l.size]
            if ((a.y <= v) != (b.y <= v)) out += (a.x + (b.x - a.x) * (v - a.y) / (b.y - a.y)) / 100
        }
        out.sort()
        return out
    }

    /** The inside as level rectangles, five numbers each: x0, z0, x1, z1, y. */
    fun fill(loops: List<List<Pt>>, top: (Pos) -> Double): DoubleArray {
        if (loops.any { it.firstOrNull()?.up == 1 }) return fillOn(on(loops, 0), 0, top) + fillOn(on(loops, 1), 1, top)
        return fillOn(loops, 0, top)
    }
    private fun fillOn(loops: List<List<Pt>>, up: Int, top: (Pos) -> Double): DoubleArray {
        val ys = loops.flatten().map { it.y }
        val out = Doubles()
        if (ys.isEmpty()) return out.get()
        var r = floor(ys.min() / 100.0 / ROW).toInt(); val last = floor(ys.max() / 100.0 / ROW).toInt()
        while (r <= last) {
            val z0 = r * ROW; val mid = z0 + ROW / 2; val cz = floor(mid).toInt()
            val cs = crossings(loops, mid)
            for (k in 0 until cs.size - 1 step 2) {
                var x = cs[k]; val end = cs[k + 1]
                while (x < end - 1e-9) {
                    val h = top(Pos(floor(x + 1e-9).toInt(), cz, up)); var to = floor(x + 1e-9) + 1
                    while (to < end && top(Pos(to.toInt(), cz, up)) == h) to += 1.0
                    val x1 = minOf(to, end)
                    out.add(x, z0, x1, z0 + ROW, h); x = x1
                }
            }
            r++
        }
        return out.get()
    }

    /** The border as level strips `width` wide, nine numbers each: the four corners (x, z) in order, then y. `dashed`: 0.35" drawn, 0.2" left out. */
    fun border(loops: List<List<Pt>>, width: Double, dashed: Boolean, top: (Pos) -> Double): DoubleArray {
        val out = Doubles()
        for (l in loops) {
            var s = 0.0
            for (i in l.indices) {
                val a = l[i]; val b = l[(i + 1) % l.size]
                val len = a.distTo(b)
                if (len <= 0) continue
                val at = s % (DASH_ON + DASH_OFF); s += len
                if (dashed && at >= DASH_ON) continue
                val ax = a.x / 100.0; val az = a.y / 100.0; val bx = b.x / 100.0; val bz = b.y / 100.0
                val nx = -(bz - az) / len * width / 2; val nz = (bx - ax) / len * width / 2
                val y = top(Pos(floor((ax + bx) / 2).toInt(), floor((az + bz) / 2).toInt(), a.up))
                out.add(ax + nx, az + nz, bx + nx, bz + nz, bx - nx, bz - nz, ax - nx, az - nz, y)
            }
        }
        return out.get()
    }
    private const val DASH_ON = 0.35
    private const val DASH_OFF = 0.2

    /**
     * MOVE-13's refused climbs on the edge of the range: for each blocked cell, the middle of the side it shares with a cell in reach (`from`, the model's
     * own cell included), in hundredths; a cell that touches the range only at a corner or not at all is marked at its centre.
     */
    fun climbMarks(blocked: Set<Pos>, from: Set<Pos>): List<Pt> = blocked.map { p ->
        val n = listOf(Pos(p.x - 1, p.y), Pos(p.x + 1, p.y), Pos(p.x, p.y - 1), Pos(p.x, p.y + 1)).firstOrNull { it in from || it.copy(up = 1) in from }
        val c = Pt.centreOf(p)
        if (n == null) c else Pt(c.x + (n.x - p.x) * 50, c.y + (n.y - p.y) * 50, p.up)
    }

    private class Doubles {
        private var a = DoubleArray(1024); private var n = 0
        fun add(vararg v: Double) { if (n + v.size > a.size) a = a.copyOf(a.size * 2); v.copyInto(a, n); n += v.size }
        fun get(): DoubleArray = a.copyOf(n)
    }
}
