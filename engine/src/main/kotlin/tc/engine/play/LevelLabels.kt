package tc.engine.play

import kotlin.math.abs
import tc.engine.sim.Board
import tc.engine.sim.Pos

/**
 * APP-205: a level of the table: cells joined by their sides on which a model stands at the same height [h] ([Board.heightAt]: the ground plus an obstacle
 * that can be stood on), in inches above the table (below it for a dug trench). [anchors]: where its number goes, the first the middle of the level and
 * then one for each other [LevelLabels.BLOCK]" block of the table it reaches into, so one of them is in view when zoomed in. [twin]: the place in the list
 * of the level that is this one turned half round the table (APP-231), null for none or for itself.
 */
data class Level(val h: Int, val cells: List<Pos>, val anchors: List<Pos>, val twin: Int? = null) {
    /** Where its number goes while nothing is in the way. */
    internal val middle: Spot by lazy { LevelLabels.middle(this) }
}

/** A point of the table, in inches. */
internal data class Spot(val x: Float, val y: Float) { constructor(c: Pos) : this(c.x + 0.5f, c.y + 0.5f) }

/** The number [h] with its middle on the point ([x], [y]) of the table, in inches. */
data class LevelTag(val h: Int, val x: Float, val y: Float)

/** A base on the table, in inches: what a number should not be under. */
data class BaseSpot(val x: Float, val y: Float, val r: Float)

/** A rectangle in the pixels of the map that no number may meet: a label over it (APP-231). */
data class Covered(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** APP-205: which levels the 2D map numbers, and where. */
object LevelLabels {
    const val BLOCK = 6
    /** A level at most this many cells wide has its number in the middle of them, on the side two cells share if need be. */
    private const val NARROW = 4

    /**
     * The levels showing: the decks that [cut] shows, and the ground beside them and under the others. Battlefield cells a model can stand on, at any height
     * but 0, cut or not. Walls, barrels, sandbags and the rim belong to none.
     */
    fun levels(board: Board, cut: HeightCut = HeightCut.NONE): List<Level> {
        val w = board.width; val n = w * board.height
        val at = Array(n) { i -> Pos(i % w, i / w).let { p -> if (cut.deckShown(board, p)) p.copy(up = 1) else p } }
        val h = IntArray(n) { i -> at[i].let { p -> if (board.onBattlefield(p) && board.passable(p) && board.standableAt(p)) board.heightAt(p) else 0 } }
        val group = IntArray(n) { -1 }
        val depth = IntArray(n)
        val groups = ArrayList<List<Int>>()
        for (start in 0 until n) {
            if (h[start] == 0 || group[start] >= 0) continue
            val id = groups.size
            val cells = arrayListOf(start); group[start] = id
            var next = 0
            while (next < cells.size) {
                val i = cells[next++]; val x = i % w
                for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, i - w, i + w))
                    if (j in 0 until n && group[j] < 0 && h[j] == h[start]) { group[j] = id; cells += j }
            }
            cells.sort()
            measure(cells, group, id, w, n, depth)
            groups += cells
        }
        // cell i turned half round the table is n - 1 - i
        val twins = groups.mapIndexed { id, cells ->
            group[n - 1 - cells[0]].takeIf { t -> t >= 0 && t != id && groups[t].size == cells.size && cells.all { group[n - 1 - it] == t && h[n - 1 - it] == h[it] } }
        }
        val firsts = IntArray(groups.size)
        return groups.mapIndexed { id, cells ->
            val twin = twins[id]
            val first = if (twin != null && twin < id) n - 1 - firsts[twin] else deepest(cells, depth, w)
            firsts[id] = first
            fun block(i: Int) = (i / w / BLOCK) * w + i % w / BLOCK
            val others = cells.groupBy(::block).filterKeys { it != block(first) }.entries.sortedBy { it.key }.map { deepest(it.value, depth, w) }
            Level(h[cells[0]], cells.map { at[it] }, (listOf(first) + others).map { at[it] }, twin)
        }
    }

    /** Sets [depth] of each of [cells] to its distance from the border of its level: 1 beside the border (corners count), 2 behind those, and so on. */
    private fun measure(cells: List<Int>, group: IntArray, id: Int, w: Int, n: Int, depth: IntArray) {
        fun round(i: Int): List<Int> = buildList {
            for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) { val x = i % w + dx; val j = i + dy * w + dx; add(if (x in 0 until w && j in 0 until n) j else -1) }
        }
        var edge = cells.filter { i -> round(i).any { it < 0 || group[it] != id } }
        var d = 1
        for (i in edge) depth[i] = d
        while (edge.isNotEmpty()) {
            d++
            val inner = ArrayList<Int>()
            for (i in edge) for (j in round(i)) if (j >= 0 && group[j] == id && depth[j] == 0) { depth[j] = d; inner += j }
            edge = inner
        }
    }

    /** The cell of [cells] deepest inside its level; of several, the one nearest the middle of [cells]. */
    private fun deepest(cells: List<Int>, depth: IntArray, w: Int): Int {
        val cx = cells.sumOf { it % w }.toDouble() / cells.size; val cy = cells.sumOf { it / w }.toDouble() / cells.size
        return cells.minWithOrNull(compareBy({ -depth[it] }, { (it % w - cx) * (it % w - cx) + (it / w - cy) * (it / w - cy) }, { it }))!!
    }

    /** The middle of the cells of [l] in line with its first anchor, across and down, where the level is narrow; the middle of the anchor cell otherwise (inches). */
    internal fun middle(l: Level): Spot {
        val a = l.anchors.first(); val on = l.cells.mapTo(HashSet()) { it.x to it.y }
        fun mid(v: Int, inside: (Int) -> Boolean): Float {
            var lo = v; var hi = v
            while (inside(lo - 1)) lo--
            while (inside(hi + 1)) hi++
            return if (hi - lo < NARROW) (lo + hi + 1) / 2f else v + 0.5f
        }
        val p = Spot(mid(a.x) { (it to a.y) in on }, mid(a.y) { (a.x to it) in on })
        /** The cells a coordinate touches: two on the side they share. */
        fun touched(v: Float) = v.toInt().let { if (v == it.toFloat()) it - 1..it else it..it }
        return if (touched(p.x).all { x -> touched(p.y).all { y -> (x to y) in on } }) p else Spot(a)
    }

    /**
     * The numbers to draw where a cell is [cellPx] pixels and the number of a height is [tagW] by [tagH] pixels: one for each level, the larger levels first,
     * then the repeats. The one of a level goes to its middle, or else to its nearest cell clear of the numbers already placed; with none it is left out. Two
     * levels that are each other's [Level.twin] are placed together, on turned places where they can be, and are both left out when one has no room (APP-231).
     * Then a number under one of the bases ([taken]) or meeting one of [covered] moves to the nearest cell of its level clear of all, or is left out: no other
     * number changes. A repeat only moves away from those too, and is left out where it meets another number or is within [near] pixels of one of its own level.
     */
    fun place(levels: List<Level>, cellPx: Float, tagW: (Int) -> Float, tagH: Float, near: Float, taken: List<BaseSpot>, covered: List<Covered> = emptyList()): List<LevelTag> {
        class Put(val level: Level, val at: Spot) { val x = at.x * cellPx; val y = at.y * cellPx }
        var put = ArrayList<Put>()
        val order = levels.indices.sortedByDescending { levels[it].cells.size }
        val widths = levels.map { it.h }.distinct().associateWith(tagW)
        fun Level.w() = widths.getValue(h)
        fun hidden(l: Level, p: Spot): Boolean {
            val x = p.x * cellPx; val y = p.y * cellPx; val w = l.w() / 2; val h = tagH / 2
            return taken.any { b ->
                val dx = (abs(b.x * cellPx - x) - w).coerceAtLeast(0f); val dy = (abs(b.y * cellPx - y) - h).coerceAtLeast(0f)
                dx * dx + dy * dy < b.r * cellPx * b.r * cellPx
            } || covered.any { x - w < it.right && x + w > it.left && y - h < it.bottom && y + h > it.top }
        }
        fun meet(l: Level, p: Spot, m: Level, q: Spot) = abs(p.x - q.x) * cellPx < (l.w() + m.w()) / 2 && abs(p.y - q.y) * cellPx < tagH
        fun meets(l: Level, p: Spot): Boolean = put.any { meet(l, p, it.level, it.at) }
        fun nearest(l: Level, a: Spot, free: (Spot) -> Boolean): Spot? = if (free(a)) a else
            l.cells.map(::Spot).sortedBy { (it.x - a.x) * (it.x - a.x) + (it.y - a.y) * (it.y - a.y) }.firstOrNull(free)

        val done = BooleanArray(levels.size)
        for (i in order) {
            if (done[i]) continue
            val l = levels[i]; val twin = l.twin?.let(levels::getOrNull)
            if (twin == null) { nearest(l, l.middle) { !meets(l, it) }?.let { put += Put(l, it) }; continue }
            done[l.twin] = true
            // the cells are in reading order, so the first of one is the last of the other turned
            val sx = l.cells.first().x + twin.cells.last().x + 1; val sy = l.cells.first().y + twin.cells.last().y + 1
            fun turned(p: Spot) = Spot(sx - p.x, sy - p.y)
            val both = nearest(l, l.middle) { !meets(l, it) && !meets(twin, turned(it)) && !meet(l, it, twin, turned(it)) }
            if (both != null) { put += Put(l, both); put += Put(twin, turned(both)); continue }
            val one = nearest(l, l.middle) { !meets(l, it) } ?: continue
            val other = nearest(twin, twin.middle) { !meets(twin, it) && !meet(l, one, twin, it) } ?: continue
            put += Put(l, one); put += Put(twin, other)
        }
        val (under, clear) = put.partition { hidden(it.level, it.at) }
        put = ArrayList(clear)
        for (u in under) nearest(u.level, u.at) { !hidden(u.level, it) && !meets(u.level, it) }?.let { put += Put(u.level, it) }

        val first = put.toList()
        for (l in order.map(levels::get)) if (l.anchors.size > 1 && first.any { it.level === l }) for (a in l.anchors.drop(1)) {
            val p = nearest(l, Spot(a)) { !hidden(l, it) } ?: continue
            if (meets(l, p) || put.any { it.level === l && (it.x - p.x * cellPx).let { d -> d * d } + (it.y - p.y * cellPx).let { d -> d * d } < near * near }) continue
            put += Put(l, p)
        }
        return put.map { LevelTag(it.level.h, it.at.x, it.at.y) }
    }
}
