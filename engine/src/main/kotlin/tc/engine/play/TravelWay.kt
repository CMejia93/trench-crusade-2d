package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * APP-261: a move as it is played, place and height from one clock: stretches over the ground, and upright ones where the figure goes up or down more than 1" beside
 * an edge, standing where its base clears the higher surface. Up, and up or down a ladder, takes as long as walking the same inches; a jump or a fall down a third of
 * that (Rulebook p.20: it is free). A step of up to 1" is a slope and takes no time of its own. A FLYING model goes level under a roof or a floor and in an arc between
 * (MOVE-26). A run of more than [MAX_GROUND] is played in the time of one that long. Made by [FxPose.way].
 */
class TravelWay private constructor(private val line: List<Pt>, private val legs: List<Leg>, private val rest: Float) {
    /** A stretch from [s0] to [s1] inches along the line over the ground (the same: upright), as long as [time] inches walked, at the height [y] of its part gone. */
    private class Leg(val s0: Float, val s1: Float, val time: Float, val y: (Float) -> Float)

    /** Where the figure is: its base's centre [x], [z], the height [y] of its feet, how far it has [walked] over the ground, and how much of its walking bob shows. */
    class At(val x: Float, val z: Float, val y: Float, val walked: Float, val stride: Float)

    /** How long the way takes, as inches walked. 0: nowhere to go. */
    val total: Float = legs.sumOf { it.time.toDouble() }.toFloat()
    private val climbs: List<Float> = legs.filter { it.s0 == it.s1 }.map { it.s0 }
    private val ground: Float = legs.lastOrNull()?.s1 ?: 0f

    /** The place [t] of the way (0 to 1), by time. */
    fun at(t: Float): At {
        var left = t.coerceIn(0f, 1f) * total; var leg: Leg? = null; var k = 1f
        for (l in legs) { leg = l; if (left <= l.time) { k = if (l.time <= 0f) 1f else left / l.time; break }; left -= l.time; k = 1f }
        val s = leg?.let { if (k >= 1f) it.s1 else it.s0 + (it.s1 - it.s0) * k } ?: 0f
        val (x, z) = place(line, s)
        val near = min(min(s, ground - s), climbs.minOfOrNull { abs(it - s) } ?: Float.MAX_VALUE)
        return At(x, z, leg?.y?.invoke(k) ?: rest, s, (near / STRIDE).coerceIn(0f, 1f))
    }

    companion object {
        const val MAX_GROUND = 10f
        /** What an inch down takes, against an inch walked. */
        const val DROP = 1f / 3f
        /** Within this many inches of a climb, the start and the end the walking bob dies down. */
        private const val STRIDE = 0.25f

        private fun place(line: List<Pt>, s: Float): Pair<Float, Float> {
            var left = s.toDouble()
            for (i in 0 until line.size - 1) {
                val a = line[i]; val b = line[i + 1]; val len = a.distTo(b)
                if (left < len) { val k = max(0.0, left / len); return ((a.x + (b.x - a.x) * k) / 100).toFloat() to ((a.y + (b.y - a.y) * k) / 100).toFloat() }
                left -= len
            }
            return line.last().let { it.x / 100f to it.y / 100f }
        }

        /** A part of the way at one height: from [s0] to [s1] along the line, its [first] and [last] cell. */
        private class Flat(val y: Float, val s0: Float, var s1: Float, val first: Pos, var last: Pos)

        internal fun of(board: Board?, m: Motion.Travel, mm: Int, heightMm: Int, flying: Boolean): TravelWay {
            val line = if (m.pts.size > 1) m.pts else m.path.map { Pt.centreOf(it) }
            val length = (0 until line.size - 1).sumOf { line[it].distTo(line[it + 1]) }.toFloat()
            fun h(p: Pos): Float? = if (board != null && board.inBounds(p)) board.standHeight(p, mm, heightMm).toFloat() else null
            val from = h(m.path.first()) ?: 0f; val to = h(m.path.last()) ?: 0f
            val pace = if (length > MAX_GROUND) MAX_GROUND / length else 1f
            val legs = ArrayList<Leg>()
            if (board == null) { if (length > 0f) legs += Leg(0f, length, length * pace) { 0f } }
            else if (flying) fly(board, line, length, pace, from, to, Geometry.radius(mm).toFloat(), legs) { h(it) }
            else walk(board, m, line, length, pace, from, to, Geometry.radius(mm).toFloat(), legs) { h(it) }
            return TravelWay(line, legs, to)
        }

        private fun over(s0: Float, s1: Float, pace: Float, y: (Float) -> Float) = Leg(s0, s1, (s1 - s0) * pace, y)

        /** The heights along [cells] (each with its length), the first [from] and the last [to]. */
        private fun flats(cells: List<Pair<Pos, Float>>, start: Float, from: Pair<Pos, Float>, to: Pair<Pos, Float>, y: (Pos, Float) -> Float): ArrayList<Flat> {
            val out = arrayListOf(Flat(from.second, start, start, from.first, from.first)); var s = start
            fun add(c: Pos, v: Float, len: Float) {
                val l = out.last()
                if (l.y == v) { l.s1 = s + len; l.last = c } else out += Flat(v, s, s + len, c, c)
                s += len
            }
            for ((c, len) in cells) add(c, y(c, out.last().y), len)
            add(to.first, to.second, 0f)
            return out
        }

        private fun walk(board: Board, m: Motion.Travel, line: List<Pt>, length: Float, pace: Float, from: Float, to: Float, r: Float, legs: MutableList<Leg>, h: (Pos) -> Float?) {
            val walked = m.path.toSet()
            // a cell that is not on the route: a gap jumped over or a corner clipped keeps the height, a wall climbed over does not
            val f = flats(FxPose.stretches(line), 0f, m.path.first() to from, m.path.last() to to) { c, was -> h(c)?.takeIf { c in walked || it > was + 1f } ?: was }
            f.last().s1 = max(f.last().s0, length)
            fun slope(i: Int) = abs(f[i + 1].y - f[i].y) <= 1f
            // half the length of the slope at the end of each part
            val w = FloatArray(f.size) { i -> if (i == f.size - 1 || !slope(i)) 0f else min(0.2f, min(f[i].s1 - f[i].s0, f[i + 1].s1 - f[i + 1].s0) / 2) }
            val spot = FloatArray(f.size) { i ->
                val e = f[i].s1
                if (i == f.size - 1 || slope(i)) e
                else if (f[i + 1].y > f[i].y) clear(board, line, f[i + 1].first, f[i + 1].y, e, max(if (i > 0) f[i].s0 + w[i - 1] else 0f, e - 2 * r), r, h)
                else clear(board, line, f[i].last, f[i].y, e, min(f[i + 1].s1 - w[i + 1], e + 2 * r), r, h)
            }
            // a ditch too narrow to stand clear of both its sides: in the middle
            for (i in 0 until f.size - 2) if (spot[i] > spot[i + 1]) { val mid = (spot[i] + spot[i + 1]) / 2; spot[i] = mid; spot[i + 1] = mid }
            var s = 0f
            for (i in f.indices) {
                val y = f[i].y; val end = max(s, spot[i] - w[i])
                if (end > s) { legs += over(s, end, pace) { y }; s = end }
                if (i == f.size - 1) break
                val next = f[i + 1].y; val rise = next - y
                if (slope(i)) { val top = max(s, spot[i] + w[i]); if (top > s) legs += over(s, top, pace) { k -> y + rise * FxPose.smooth(k) }; s = top }
                else legs += Leg(s, s, abs(rise) * (if (rise > 0 || board.ladderBetween(f[i].last, f[i + 1].first)) 1f else DROP)) { k -> y + rise * k }
            }
        }

        /**
         * The spot nearest to [e] on the way to [limit] (inches along the line) where a base of radius [r] stands clear of the surface that begins at the cell [high], [top]
         * inches up; where there is no such spot, the one farthest from it.
         */
        private fun clear(board: Board, line: List<Pt>, high: Pos, top: Float, e: Float, limit: Float, r: Float, h: (Pos) -> Float?): Float {
            val cells = (-1..1).flatMap { dy -> (-1..1).flatMap { dx -> board.levels(high.x + dx, high.y + dy) } }.filter { h(it) == top }
            fun gap(s: Float): Float { val (x, z) = place(line, s); return cells.minOfOrNull { c -> val dx = max(0f, max(c.x - x, x - c.x - 1)); val dz = max(0f, max(c.y - z, z - c.y - 1)); sqrt(dx * dx + dz * dz) } ?: r }
            var best = e; var far = gap(e); val steps = (abs(limit - e) / 0.05f).toInt() + 1
            for (i in 1..steps) {
                if (far >= r - 0.005f) break
                val s = e + (limit - e) * i / steps; val g = gap(s)
                if (g > far + 0.001f) { far = g; best = s }
            }
            return best
        }

        private fun fly(board: Board, line: List<Pt>, length: Float, pace: Float, from: Float, to: Float, r: Float, legs: MutableList<Leg>, h: (Pos) -> Float?) {
            class Run(val roofed: Boolean, val s0: Float, val cells: ArrayList<Pair<Pos, Float>>, var end: Pt)
            val runs = ArrayList<Run>(); var s = 0f
            for ((a, b) in line.zipWithNext()) {
                val cells = FxPose.stretches(listOf(a, b)); if (cells.isEmpty()) continue
                val roofed = cells.any { board.covered(it.first) }
                if (runs.lastOrNull()?.roofed == roofed) runs.last().let { it.cells += cells; it.end = b } else runs += Run(roofed, s, ArrayList(cells), b)
                s += a.distTo(b).toFloat()
            }
            var y0 = from; var at = line.first().cell
            for ((n, run) in runs.withIndex()) {
                val s1 = if (n == runs.size - 1) length else runs[n + 1].s0; val end = run.end.cell
                val y1 = if (n == runs.size - 1) to else h(end) ?: y0; val a = y0
                if (run.roofed) {
                    // level under the roof, over what lies on the ground there
                    val f = flats(run.cells, run.s0, at to y0, end to y1) { c, was -> h(c) ?: was }
                    f.last().s1 = max(f.last().s0, s1); var p = run.s0
                    for (i in f.indices) {
                        val y = f[i].y; val w = if (i == f.size - 1) 0f else min(0.2f, min(f[i].s1 - f[i].s0, f[i + 1].s1 - f[i + 1].s0) / 2)
                        if (f[i].s1 - w > p) { legs += over(p, f[i].s1 - w, pace) { y }; p = f[i].s1 - w }
                        if (i < f.size - 1 && f[i].s1 + w > p) { val rise = f[i + 1].y - y; legs += over(p, f[i].s1 + w, pace) { k -> y + rise * FxPose.smooth(k) }; p = f[i].s1 + w }
                    }
                } else {
                    // an arc over everything on the way, roofs too, as steep at its ends as what stands there asks
                    val tops = run.cells.map { (c, _) -> board.levels(c.x, c.y).maxOfOrNull { h(it) ?: 0f } ?: 0f }
                    val peak = max(max(a, y1), tops.max()) + FxPose.FLY_CLEAR; val len = s1 - run.s0
                    fun arc(k: Float, steep: Float): Float { val base = a + (y1 - a) * k; return base + (peak - base) * min(1f, sin(PI * k).toFloat() * steep) }
                    fun hits(steep: Float): Boolean {
                        var p = 0f
                        for ((i, c) in run.cells.withIndex()) {
                            val q = p + c.second; val lo = p - min(r, p / 2); val hi = min(len, q + min(r, (len - q) / 2))
                            if (arc(lo / len, steep) < tops[i] - 0.01f || arc(hi / len, steep) < tops[i] - 0.01f) return true
                            p = q
                        }
                        return false
                    }
                    var steep = 1.6f; while (steep < 12f && hits(steep)) steep *= 1.25f
                    val g = steep; legs += over(run.s0, s1, pace) { k -> if (k <= 0f) a else if (k >= 1f) y1 else arc(k, g) }
                }
                y0 = y1; at = end
            }
        }
    }
}
