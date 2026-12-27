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

    /** The border as level strips `width` wide, nine numbers each: the four corners (x, z) in order, then y. `dashed`: 0.35" drawn, 0.2" left out; so is the part on the cells of `cut` (APP-246). */
    fun border(loops: List<List<Pt>>, width: Double, dashed: Boolean, cut: (Pos) -> Boolean = { false }, top: (Pos) -> Double): DoubleArray {
        val out = Doubles()
        for (l in loops) {
            var s = 0.0
            for (i in l.indices) {
                val a = l[i]; val b = l[(i + 1) % l.size]
                val len = a.distTo(b)
                if (len <= 0) continue
                val at = s % (DASH_ON + DASH_OFF); s += len
                if (dashed && at >= DASH_ON) continue
                val on = Pos(floor((a.x + b.x) / 200.0).toInt(), floor((a.y + b.y) / 200.0).toInt(), a.up)
                if (at >= DASH_ON && cut(on)) continue
                val ax = a.x / 100.0; val az = a.y / 100.0; val bx = b.x / 100.0; val bz = b.y / 100.0
                val nx = -(bz - az) / len * width / 2; val nz = (bx - ax) / len * width / 2
                val y = top(on)
                out.add(ax + nx, az + nz, bx + nx, bz + nz, bx - nx, bz - nz, ax - nx, az - nz, y)
            }
        }
        return out.get()
    }
    /**
     * APP-242: a ring on the ground round `area` (an objective's cells, whatever their level), in the strips of [border]: for each cell side with no
     * neighbour in the area, a strip just outside it at the `top` of the cell outside, so the ring does not climb the walls of the piece. `top` is null off
     * the table: the strip there takes the height of the cell inside. Strips meet at the corners and never overlap (they are drawn see-through).
     */
    fun around(area: Set<Pos>, width: Double, dashed: Boolean, top: (Pos) -> Double?): DoubleArray {
        val out = Doubles()
        val flat = area.mapTo(LinkedHashSet()) { it.flat }
        fun rect(x0: Double, z0: Double, x1: Double, z1: Double, y: Double) = out.add(x0, z0, x1, z0, x1, z1, x0, z1, y)
        for (c in flat) for ((dx, dy) in SIDES) {
            val o = Pos(c.x + dx, c.y + dy)
            if (o in flat) continue
            val y = top(o) ?: top(c) ?: 0.0
            val across = dy != 0                                        // the side runs along x
            val near = if (across) (if (dy < 0) c.y - width else c.y + 1.0) else (if (dx < 0) c.x - width else c.x + 1.0)
            fun strip(a: Double, b: Double, h: Double) = if (across) rect(a, near, b, near + width, h) else rect(near, a, near + width, b, h)
            val at = if (across) c.x else c.y
            var from = at.toDouble(); var to = at + 1.0
            // an inner corner: the strip across it stops short of the other one, which has the corner
            if (across && Pos(o.x - 1, o.y) in flat) from += width
            if (across && Pos(o.x + 1, o.y) in flat) to -= width
            if (!dashed) strip(from, to, y) else {
                var k = floor(from / (DASH_ON + DASH_OFF)).toInt()
                while (k * (DASH_ON + DASH_OFF) < to) {
                    val a = maxOf(from, k * (DASH_ON + DASH_OFF)); val b = minOf(to, k * (DASH_ON + DASH_OFF) + DASH_ON)
                    if (b - a > 1e-6) strip(a, b, y)
                    k++
                }
            }
            // an outer corner: a square of its own, drawn in a dashed ring too, on the ground of the cell it lies on; left out where that is level with neither strip
            if (across) for (s in intArrayOf(-1, 1)) {
                val d = Pos(o.x + s, o.y); val beside = Pos(c.x + s, c.y)
                if (d in flat || beside in flat) continue
                val h = top(d) ?: y
                if (h == y || h == (top(beside) ?: top(c) ?: 0.0)) strip(if (s < 0) at - width else at + 1.0, if (s < 0) at.toDouble() else at + 1.0 + width, h)
            }
        }
        return out.get()
    }
    private val SIDES = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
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
