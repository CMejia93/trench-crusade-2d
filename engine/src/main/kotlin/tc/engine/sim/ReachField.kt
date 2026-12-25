package tc.engine.sim

import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.copyOfSet
import tc.engine.platform.Math

/** MOVE-14: which ACTION a [ReachField] is for. A Move and a Dash keep 1" from enemies; a Retreat ends more than 1" from them (Rulebook p.17-18). */
enum class MoveMode { MOVE, DASH, RETREAT }

/**
 * MOVE-14 M1 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): the movement (hundredths of an inch) each ¼" lattice point costs a model setting
 * out from [from], for the range drawn on the map: a point is in it where the base can stop there and the route there fits [budget] (Rulebook p.17).
 * Costs are kept a little past the budget too, so [outline] can place the border between two known costs and an open table gives a circle, not a
 * staircase. Built by [GameState.reachField].
 */
class ReachField internal constructor(
    val from: Pt, val budget: Int,
    private val i0: Int, private val j0: Int, private val cols: Int, private val rows: Int,
    /** Cost per lattice point, row by row; [NONE] where the base cannot end. */
    private val v: IntArray,
    /** MOVE-17: the same for the points on the decks (`up` = 1), or null when none is near. */
    private val decks: IntArray? = null,
) {
    private fun level(up: Int): IntArray? = if (up == 0) v else decks
    /** Whether any point on a deck is within [budget]. */
    val onDecks: Boolean get() = decks != null && decks.any { it <= budget }

    /** What the point `p` costs, or null when the base cannot end there within [budget]. */
    fun costAt(p: Pt): Int? {
        if (p.x % Geometry.LATTICE != 0 || p.y % Geometry.LATTICE != 0) return null
        val i = p.x / Geometry.LATTICE - i0; val j = p.y / Geometry.LATTICE - j0
        if (i !in 0 until cols || j !in 0 until rows) return null
        return level(p.up)?.get(j * cols + i)?.takeIf { it <= budget }
    }

    /** Every lattice point the model can end on within [budget], with its cost. */
    fun points(): Map<Pt, Int> = buildMap {
        for (up in 0..1) { val v = level(up) ?: continue
            for (j in 0 until rows) for (i in 0 until cols) { val c = v[j * cols + i]; if (c <= budget) put(Pt((i + i0) * Geometry.LATTICE, (j + j0) * Geometry.LATTICE, up), c) } }
    }

    /**
     * The legal lattice point nearest `p` (ties: the cheaper, then by position), or null when none is in reach. MOVE-17: a point on the other level than `p` is
     * taken only when it is more than 1/2" nearer.
     */
    fun nearest(p: Pt): Pt? {
        var best: Pt? = null; var bd = Long.MAX_VALUE; var bc = Int.MAX_VALUE
        for (up in 0..1) { val v = level(up) ?: continue
            for (j in 0 until rows) for (i in 0 until cols) {
                val c = v[j * cols + i]; if (c > budget) continue
                val x = (i + i0) * Geometry.LATTICE; val y = (j + j0) * Geometry.LATTICE
                var d = (x - p.x).toLong() * (x - p.x) + (y - p.y).toLong() * (y - p.y)
                if (up != p.up) { val far = Math.sqrt(d.toDouble()) + OTHER_LEVEL; d = Math.ceil(far * far).toLong() }
                if (d < bd || (d == bd && c < bc)) { bd = d; bc = c; best = Pt(x, y, up) }
            }
        }
        return best
    }

    /** MOVE-17: the borders of the whole range, those on the decks after those on the ground: each point says its level ([Pt.up]). */
    fun outlines(): List<List<Pt>> = if (onDecks) outline() + outline(up = 1) else outline()

    /**
     * The border where the cost reaches `level` (the budget by default), as closed loops of points (marching squares over the lattice, the crossing
     * placed between two neighbouring costs in proportion, so an open table gives a circle). Holes (an enemy's 1" zone, an Impassable piece) are loops
     * of their own: fill with the even-odd rule. MOVE-17: `up` = 1 for the range on the decks.
     */
    fun outline(level: Int = budget, up: Int = 0): List<List<Pt>> {
        val v = level(up) ?: return emptyList()
        // one ring of NONE round the grid so every loop closes
        val w = cols + 2; val h = rows + 2
        fun at(i: Int, j: Int): Int = if (i <= 0 || j <= 0 || i > cols || j > rows) NONE else v[(j - 1) * cols + (i - 1)]
        fun inside(c: Int) = c <= level
        // where the border crosses the lattice edge from (i, j) to (i2, j2), in hundredths
        fun cross(i: Int, j: Int, i2: Int, j2: Int): Pt {
            val a = at(i, j); val b = at(i2, j2)
            val t = if (a == NONE || b == NONE) 0.5 else ((level - a).toDouble() / (b - a)).coerceIn(0.0, 1.0)
            val x = (i + i0 - 1 + (i2 - i) * t) * Geometry.LATTICE; val y = (j + j0 - 1 + (j2 - j) * t) * Geometry.LATTICE
            return Pt(Math.round(x).toInt(), Math.round(y).toInt(), up)
        }
        // edge keys: horizontal edge (i, j)-(i+1, j) is 2k, vertical edge (i, j)-(i, j+1) is 2k+1, k = j * w + i
        fun hKey(i: Int, j: Int) = 2 * (j * w + i)
        fun vKey(i: Int, j: Int) = 2 * (j * w + i) + 1
        val links = HashMap<Int, IntArray>()
        val pts = HashMap<Int, Pt>()
        fun link(a: Int, b: Int) {
            links.getOrPut(a) { intArrayOf(-1, -1) }.let { if (it[0] < 0) it[0] = b else it[1] = b }
            links.getOrPut(b) { intArrayOf(-1, -1) }.let { if (it[0] < 0) it[0] = a else it[1] = a }
        }
        for (j in 0 until h - 1) for (i in 0 until w - 1) {
            val tl = inside(at(i, j)); val tr = inside(at(i + 1, j)); val br = inside(at(i + 1, j + 1)); val bl = inside(at(i, j + 1))
            val case = (if (tl) 8 else 0) or (if (tr) 4 else 0) or (if (br) 2 else 0) or (if (bl) 1 else 0)
            if (case == 0 || case == 15) continue
            val top = hKey(i, j); val bottom = hKey(i, j + 1); val left = vKey(i, j); val right = vKey(i + 1, j)
            if (tl != tr) pts.getOrPut(top) { cross(i, j, i + 1, j) }
            if (bl != br) pts.getOrPut(bottom) { cross(i, j + 1, i + 1, j + 1) }
            if (tl != bl) pts.getOrPut(left) { cross(i, j, i, j + 1) }
            if (tr != br) pts.getOrPut(right) { cross(i + 1, j, i + 1, j + 1) }
            when (case) {
                1, 14 -> link(left, bottom)
                2, 13 -> link(bottom, right)
                3, 12 -> link(left, right)
                4, 11 -> link(top, right)
                6, 9 -> link(top, bottom)
                7, 8 -> link(left, top)
                5, 10 -> {
                    // a saddle: the centre decides which corners join (the mean of the four costs)
                    val mid = listOf(at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)).map { if (it == NONE) level * 2L + 1000 else it.toLong() }.average()
                    val centreIn = mid <= level
                    if ((case == 5) == centreIn) { link(left, top); link(bottom, right) } else { link(left, bottom); link(top, right) }
                }
            }
        }
        val out = ArrayList<List<Pt>>()
        val seen = HashSet<Int>()
        for (start in links.keys.sorted()) {
            if (start in seen) continue
            val loop = ArrayList<Pt>(); var prev = -1; var cur = start
            while (cur !in seen) {
                seen += cur; loop += pts.getValue(cur)
                val l = links.getValue(cur)
                val next = if (l[0] != prev) l[0] else l[1]
                if (next < 0) break
                prev = cur; cur = next
            }
            if (loop.size >= 3) out += loop
        }
        return out
    }

    companion object {
        /** No cost: the base cannot end on this point. */
        const val NONE = Int.MAX_VALUE
        /** MOVE-17: how much nearer (hundredths) a point on the other level must be for [nearest] to take it. */
        private const val OTHER_LEVEL = 50.0
    }
}

/**
 * MOVE-14 M1: the [ReachField] of `m` setting out from `from` with `budget` hundredths for a Move, Dash or Retreat. The cell search (MOVE-14 M0) gives
 * each cell's route; each lattice point of a reached cell, and of the cells beside them, takes the cheapest last leg ([reachAt]: a straight run from the
 * base, from the route's last corner, or the last step re-aimed). A Move or Dash point is never within 1" of an enemy; a Retreat ends more than 1" from
 * every enemy ([retreatPointOk]). `cells`, when given, limits the end points to those cells (Call of the Flesh, a Retreat). A bound Dash (PILGRIM,
 * Rulebook p.26; Envious, Court p.28) keeps only the points nearest each enemy it sees from `from` (MOVE-10, [nearestEnds]).
 * The model is set at `from` while the field is built, then put back.
 */
fun GameState.reachField(m: ModelState, from: Pt, budget: Int, mode: MoveMode, cells: Set<Pos>? = null): ReachField {
    val home = m.at
    try {
        m.at = from
        // costs are kept up to two lattice steps' worth past the budget, so the border falls between two known costs
        val allowance = budget + ROUTE_MARGIN
        val sr = if (mode == MoveMode.RETREAT) retreatSearch(m, allowance) else moveSearch(m, allowance, dash = mode == MoveMode.DASH)
        val by = if (mode == MoveMode.DASH) engagers(m) else emptyList()   // RULES-32: a Dash leaves none of them
        val reached = copyOfSet(sr.cost.keys); reached += m.pos
        val tryCells = copyOfSet(reached)
        for (c in reached) for (n in board.neighbors(c)) tryCells += n
        if (cells != null) tryCells.retainAll(cells)
        val step = Geometry.LATTICE; val per = Geometry.UNIT / step
        val minX = (tryCells.minOfOrNull { it.x } ?: m.pos.x) * per; val maxX = ((tryCells.maxOfOrNull { it.x } ?: m.pos.x) + 1) * per - 1
        val minY = (tryCells.minOfOrNull { it.y } ?: m.pos.y) * per; val maxY = ((tryCells.maxOfOrNull { it.y } ?: m.pos.y) + 1) * per - 1
        val cols = maxX - minX + 1; val rows = maxY - minY + 1
        val v = IntArray(cols * rows) { ReachField.NONE }
        val high = if (tryCells.any { it.up != 0 }) IntArray(cols * rows) { ReachField.NONE } else null
        for (c in tryCells) {
            if (!board.inBounds(c)) continue
            val plan = if (c == m.pos || c !in sr.cost) null else planTo(m.pos, c, sr)
            for (dy in 0 until per) for (dx in 0 until per) {
                val p = Pt(c.x * Geometry.UNIT + dx * step, c.y * Geometry.UNIT + dy * step, c.up)
                val cost = when (mode) {
                    MoveMode.RETREAT -> if (!retreatPointOk(m, p)) null
                        else if (c == m.pos) Math.round(from.distTo(p) * Geometry.UNIT).toInt().takeIf { board.clearanceFor(baseMm(m), heightMm(m)).lineClear(from, p) }
                        else plan?.len
                    else -> if (staysBy(m, p, by)) reachAt(m, p, allowance, plan) else null
                } ?: continue
                (if (c.up == 0) v else high!!)[(p.y / step - minY) * cols + (p.x / step - minX)] = cost
            }
        }
        val field = ReachField(from, budget, minX, minY, cols, rows, v, high)
        val prey = if (mode == MoveMode.DASH) dashPrey(m) else emptyList()
        if (prey.isEmpty()) return field
        val keep = nearestEnds(prey, field.points().keys) { p, e -> Geometry.edgeDistance(p, rad(m), standing(p.cell, m), e.at, rad(e), standing(e.pos, e)) }
        for (j in 0 until rows) for (i in 0 until cols) {
            if (Pt((i + minX) * step, (j + minY) * step) !in keep) v[j * cols + i] = ReachField.NONE
            if (high != null && Pt((i + minX) * step, (j + minY) * step, 1) !in keep) high[j * cols + i] = ReachField.NONE
        }
        return field
    } finally { m.at = home }
}
