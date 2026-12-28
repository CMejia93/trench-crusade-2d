package tc.engine.sim

import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.Math
import tc.engine.platform.PriorityQueue

/**
 * MOVE-26: the ways a FLYING model has from one cell on a table with decks. Its path is measured "through the air" (Rulebook p.25), and no air leads through a roof, a
 * floor or the stone over a door: from under one ([Board.covered]) it flies level to the open, by steps half its base has room for (doors and windows are openings,
 * p.19; walls stop it), and from there in a straight line; to a spot under one the same the other way round. Between two spots in the open it is one
 * straight line, as on any table. The way out is looked for once, and so is the way in. [at]: where in [from] the base stands; nothing longer than [reach] hundredths is looked for.
 */
internal class Flights(private val g: GameState, private val m: ModelState, private val from: Pos, private val at: Pt, private val reach: Int) {
    /** How long a way is, in hundredths of an inch, and the cells it turns at between its ends (none: a straight line). */
    class Way(val len: Int, val corners: List<Pos>)

    private val b = g.board
    private val map = b.clearanceFor(g.baseMm(m), g.heightMm(m))
    private val order: Comparator<Pos> = g.placeOrder(m)

    private fun point(c: Pos): Pt = if (c == from) at else Pt.centreOf(c)
    private fun air(a: Pos, c: Pos): Int = Math.round(point(a).distTo(Pt.centreOf(c)) * Geometry.UNIT).toInt()

    /** One step under the roofs: half the base has room all the way, and over a sill or a crate higher than 1" also the whole body. */
    private fun step(a: Pos, c: Pos): Boolean = g.squeezes(a, c, m) && (Math.abs(g.standHeight(a, m) - g.standHeight(c, m)) <= 1 || g.risesClear(a, c, m))
    /** A straight stretch from [a] to [c], under cover all the way between them. */
    private fun run(a: Pos, c: Pos): Boolean {
        if (!map.lineClear(point(a), Pt.centreOf(c))) return false
        var prev = a
        for (q in b.lineFrom(a, c)) { if (q.up != 0 || (q != c && !b.covered(q)) || !step(prev, q)) return false; prev = q }
        return true
    }
    /** A cell in the open with room over it to go straight up: more than a slot between two floors for a wide base (p.19). */
    private fun opens(c: Pos): Boolean = c.up == 0 && !b.covered(c) && g.openAbove(c, g.standHeight(c, m), Double.MAX_VALUE, null, m)

    /** The shortest level ways from [seeds] (each with what it cost to get there), under cover, out to the first cell in the open. */
    private inner class Level(seeds: Map<Pos, Int>) {
        val cost = HashMap<Pos, Int>(); val prev = HashMap<Pos, Pos>()
        init {
            val done = HashSet<Pos>()
            val pq = PriorityQueue<Pair<Pos, Int>>(Comparator { x, y -> if (x.second != y.second) x.second.compareTo(y.second) else order.compare(x.first, y.first) })
            for ((c, v) in seeds) { cost[c] = v; pq.add(c to v) }
            while (true) {
                val n = (pq.poll() ?: break).first
                if (!done.add(n) || (!b.covered(n) && n !in seeds)) continue
                for (q in b.neighbors(n)) {
                    if (q.up != 0 || q in done || !(b.covered(n) || b.covered(q)) || !step(n, q)) continue
                    var v = cost.getValue(n) + air(n, q); var by = n
                    val p = prev[n]
                    if (p != null) { val s = cost.getValue(p) + air(p, q); if (s < v && run(p, q)) { v = s; by = p } }
                    if (v <= reach && v < (cost[q] ?: Int.MAX_VALUE)) { cost[q] = v; prev[q] = by; pq.add(q to v) }
                }
            }
        }
        /** The cells turned at on the way to [c], from the seed it comes from on, [c] left out. */
        fun turns(c: Pos): List<Pos> { val out = ArrayList<Pos>(); var x = c; while (true) { x = prev[x] ?: break; out += x }; return out.asReversed() }
    }

    /** From under a roof: the level ways from [from]; null when it starts in the open. */
    private val inside: Level? = if (b.covered(from)) Level(mapOf(from to 0)) else null
    /** The cells the straight part can begin at, nearest first, each with the way to it. */
    private val exits: List<Pair<Pos, Int>> = inside?.cost?.entries?.filter { opens(it.key) }?.map { it.key to it.value }?.sortedWith(Comparator { x, y -> if (x.second != y.second) x.second.compareTo(y.second) else order.compare(x.first, y.first) }) ?: listOf(from to 0)
    /** The best exit for the open cell [c], with the length of the whole. */
    private fun outTo(c: Pos): Pair<Pos, Int>? {
        var best: Pair<Pos, Int>? = null
        for ((e, v) in exits) { if (best != null && v >= best.second) break; val d = v + air(e, c); if (best == null || d < best.second) best = e to d }
        return best
    }

    private val airFrom = HashMap<Pos, Pos>()
    /** The level ways in, from every cell in the open beside a covered one. */
    private val entered: Level by lazy {
        val k = reach / Geometry.UNIT + 1; val seeds = HashMap<Pos, Int>()
        for (y in maxOf(0, from.y - k)..minOf(b.height - 1, from.y + k)) for (x in maxOf(0, from.x - k)..minOf(b.width - 1, from.x + k)) {
            val c = Pos(x, y)
            if (b.covered(c) || !b.passable(c) || !(-1..1).any { dx -> (-1..1).any { dy -> b.covered(Pos(x + dx, y + dy)) } } || (c != from && !(map.passesIn(c) && opens(c)))) continue
            val (e, d) = outTo(c) ?: continue
            if (d <= reach) { seeds[c] = d; airFrom[c] = e }
        }
        Level(seeds)
    }

    /** The shortest way to the cell [c], or null when there is none. */
    fun to(c: Pos): Way? {
        if (!b.covered(c)) {
            if (inside == null) return Way(air(from, c), emptyList())
            val (e, d) = outTo(c) ?: return null
            return Way(d, corners(inside.turns(e) + e, c))
        }
        val direct = inside?.cost?.get(c); val round = entered.cost[c]
        if (direct != null && (round == null || direct <= round)) return Way(direct, corners(inside.turns(c), c))
        if (round == null) return null
        val tail = entered.turns(c); val e = airFrom.getValue(tail.first())
        return Way(round, corners(inside?.turns(e).orEmpty() + e + tail, c))
    }
    private fun corners(l: List<Pos>, end: Pos): List<Pos> { val out = ArrayList<Pos>(); for (c in l) if (c != from && c != end && out.lastOrNull() != c) out += c; return out }
}

/** The [Flights] of [m] from [from], where its base stands at [at]; null on a table without decks, where every flight is one straight line. */
internal fun GameState.flights(m: ModelState, reach: Int, from: Pos = m.pos, at: Pt = m.at): Flights? = if (board.decks.isEmpty() || !board.inBounds(from)) null else Flights(this, m, from, at, reach)

/** The cells a flight from [from] to [to] by [corners] passes over, [from] left out. */
internal fun GameState.flownOver(from: Pos, corners: List<Pos>, to: Pos): List<Pos> = (listOf(from) + corners + to).zipWithNext().flatMap { (a, b) -> board.lineFrom(a, b) }

/** The route of a flight from the point [o] of [start] by [corners] to the middle of [goal]. */
internal fun GameState.flightPlan(start: Pos, o: Pt, corners: List<Pos>, goal: Pos): GameState.Plan {
    val stops = listOf(start) + corners + goal
    val pts = listOf(o) + (corners + goal).map { Pt.centreOf(it) }
    val cells = ArrayList<Pos>(); val cum = ArrayList<Int>(); val ptsCum = arrayListOf(0); var base = 0
    for (i in 1 until stops.size) {
        val line = board.lineFrom(stops[i - 1], stops[i])
        for (c in line) { cells += c; cum += base + Math.round(pts[i - 1].distTo(Pt.centreOf(c)) * Geometry.UNIT).toInt() }
        base += Math.round(pts[i - 1].distTo(pts[i]) * Geometry.UNIT).toInt(); ptsCum += base
    }
    return GameState.Plan(cells, cum, pts = pts, ptsCum = ptsCum)
}

/** Whether the last stretch of a flight, from its corner [a], goes straight to the point [p]: always through the air, and under a roof where half the base has room. */
internal fun GameState.flightEndsStraight(m: ModelState, a: Pt, p: Pt): Boolean = !board.covered(p.cell) || board.clearanceFor(baseMm(m), heightMm(m)).lineClear(a, p)
