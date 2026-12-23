package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos

/**
 * APP-205: a level of the table: cells joined by their sides on which a model stands at the same height [h] ([Board.heightAt]: the ground plus an obstacle
 * that can be stood on), in inches above the table (below it for a dug trench). [anchors]: where its number goes, the first the middle of the level and
 * then one for each other [LevelLabels.BLOCK]" block of the table it reaches into, so one of them is in view when zoomed in.
 */
data class Level(val h: Int, val cells: List<Pos>, val anchors: List<Pos>)

/** The number [h] drawn on the middle of [cell]. */
data class LevelTag(val h: Int, val cell: Pos)

/** A base on the table, in inches: what a number should not be under. */
data class BaseSpot(val x: Float, val y: Float, val r: Float)

/** APP-205: which levels the 2D map numbers, and where. */
object LevelLabels {
    const val BLOCK = 6

    /**
     * The levels showing with the decks ([level] 1) or the ground under them (0): battlefield cells a model can stand on, at any height but 0. Walls, barrels,
     * sandbags and the rim belong to none.
     */
    fun levels(board: Board, level: Int): List<Level> {
        val w = board.width; val n = w * board.height
        val at = Array(n) { i -> Pos(i % w, i / w).let { p -> if (level == 1 && board.deckOver(p) != null) p.copy(up = 1) else p } }
        val h = IntArray(n) { i -> at[i].let { p -> if (board.onBattlefield(p) && board.passable(p) && board.standableAt(p)) board.heightAt(p) else 0 } }
        val group = IntArray(n) { -1 }
        val depth = IntArray(n)
        val out = ArrayList<Level>()
        for (start in 0 until n) {
            if (h[start] == 0 || group[start] >= 0) continue
            val id = out.size
            val cells = arrayListOf(start); group[start] = id
            var next = 0
            while (next < cells.size) {
                val i = cells[next++]; val x = i % w
                for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, i - w, i + w))
                    if (j in 0 until n && group[j] < 0 && h[j] == h[start]) { group[j] = id; cells += j }
            }
            cells.sort()
            measure(cells, group, id, w, n, depth)
            val first = deepest(cells, depth, w)
            fun block(i: Int) = (i / w / BLOCK) * w + i % w / BLOCK
            val others = cells.groupBy(::block).filterKeys { it != block(first) }.entries.sortedBy { it.key }.map { deepest(it.value, depth, w) }
            out += Level(h[start], cells.map { at[it] }, (listOf(first) + others).map { at[it] })
        }
        return out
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

    /**
     * The numbers to draw where a cell is [cellPx] pixels and the number of a height is [tagW] by [tagH] pixels: one for each level, the larger levels first,
     * then the repeats. The one of a level goes to its nearest cell clear of the bases ([taken]) and of the numbers already placed; with none it is left out.
     * A repeat only moves away from a base, and is left out where it meets another number or is within [near] pixels of one of its own level.
     */
    fun place(levels: List<Level>, cellPx: Float, tagW: (Int) -> Float, tagH: Float, near: Float, taken: List<BaseSpot>): List<LevelTag> {
        class Put(val level: Level, val cell: Pos, val x: Float, val y: Float, val w: Float)
        val put = ArrayList<Put>()
        val order = levels.sortedByDescending { it.cells.size }
        val widths = levels.map { it.h }.distinct().associateWith(tagW)
        fun mid(v: Int) = (v + 0.5f) * cellPx
        fun underBase(c: Pos, w: Float): Boolean = taken.any { b ->
            val dx = (kotlin.math.abs(b.x * cellPx - mid(c.x)) - w / 2).coerceAtLeast(0f); val dy = (kotlin.math.abs(b.y * cellPx - mid(c.y)) - tagH / 2).coerceAtLeast(0f)
            dx * dx + dy * dy < b.r * cellPx * b.r * cellPx
        }
        fun meets(c: Pos, w: Float): Boolean = put.any { kotlin.math.abs(it.x - mid(c.x)) < (it.w + w) / 2 && kotlin.math.abs(it.y - mid(c.y)) < tagH }
        fun nearest(l: Level, a: Pos, free: (Pos) -> Boolean): Pos? = if (free(a)) a else
            l.cells.sortedBy { (it.x - a.x) * (it.x - a.x) + (it.y - a.y) * (it.y - a.y) }.firstOrNull(free)
        fun add(l: Level, c: Pos, w: Float) { put += Put(l, c, mid(c.x), mid(c.y), w) }
        for (l in order) { val w = widths.getValue(l.h); nearest(l, l.anchors.first()) { !underBase(it, w) && !meets(it, w) }?.let { add(l, it, w) } }
        for (l in order) for (a in l.anchors.drop(1)) {
            val w = widths.getValue(l.h)
            val c = nearest(l, a) { !underBase(it, w) } ?: continue
            if (meets(c, w) || put.any { it.level === l && (it.x - mid(c.x)) * (it.x - mid(c.x)) + (it.y - mid(c.y)) * (it.y - mid(c.y)) < near * near }) continue
            add(l, c, w)
        }
        return put.map { LevelTag(it.level.h, it.cell) }
    }
}
