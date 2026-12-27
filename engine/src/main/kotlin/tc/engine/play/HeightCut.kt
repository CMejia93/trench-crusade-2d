package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import kotlin.math.ceil

/**
 * APP-246: how much of the terrain shows while a unit is selected: what stands above [ceiling] (inches over the table; null: nothing is cut) is sliced off flat there,
 * and a deck above it or in [under] (its cells, on level 1) is not drawn at all. For the eye only: Line of Sight, Cover and movement do not know of it.
 */
data class HeightCut(val ceiling: Int?, val under: Set<Pos> = emptySet()) {
    /** Whether anything can look different from the whole table. */
    val none: Boolean get() = ceiling == null && under.isEmpty()

    /** Whether the deck over [p] is drawn; false where there is none. */
    fun deckShown(board: Board, p: Pos): Boolean {
        val d = board.deckOver(p) ?: return false
        return (ceiling == null || d.h <= ceiling) && (under.isEmpty() || p.copy(up = 1) !in under)
    }

    /** Whether what a model stands on at [p], or what stands there, is not drawn up to its top. */
    fun isCut(board: Board, p: Pos): Boolean =
        if (none || !board.inBounds(p)) false else if (p.up == 1 && !deckShown(board, p)) true else ceiling != null && TableMeshes.solidTop(board, p) > ceiling

    /** The ceiling a tap on the slice at [p] asks for: [ABOVE] over where a model stands there, or the top of what nobody stands on; null where nothing is cut. */
    fun raisedTo(board: Board, p: Pos): Int? {
        val now = ceiling?.takeIf { isCut(board, p) } ?: return null
        return over(board.heightAt(p)).takeIf { it > now } ?: ceil(TableMeshes.solidTop(board, p)).toInt()
    }

    /** The ceiling one step up or down through [steps] from this cut, or from the choice [byHand] that made it; null where there is no further one. */
    fun step(steps: List<Int>, up: Boolean, byHand: Int? = null): Int? =
        (byHand ?: ceiling ?: ALL).let { now -> if (up) steps.firstOrNull { it > now } else steps.lastOrNull { it < now } }

    /** [TableMeshes.shownTop] as far as it is drawn: the slice where [p] is cut, and what lies under a deck that is not drawn. */
    fun top(board: Board, p: Pos, over: Set<Pos> = emptySet()): Double {
        val q = if (p.up == 1 && !none && !deckShown(board, p)) p.flat else p
        val top = TableMeshes.shownTop(board, q, over)
        return if (ceiling == null) top else minOf(top, ceiling.toDouble())
    }

    companion object {
        val NONE = HeightCut(null)
        /** How far above a unit's feet the terrain still shows, in inches. */
        const val ABOVE = 2
        /** The ceiling that shows everything, as a choice made by hand. */
        const val ALL = Int.MAX_VALUE
        /** The lowest ceiling, as a choice made by hand: [ABOVE] the ground with every deck left out, for the ground under decks lower than that. */
        const val UNDER = 0

        /** The ground of [board] with none of its decks. */
        fun ground(board: Board): HeightCut = if (board.decks.isEmpty()) NONE else HeightCut(null, board.decks.keys)

        /** The cut for the choice [ceiling] made by hand, with nothing selected: one of the [steps], or what [raisedTo] asks for. */
        fun byHand(board: Board, ceiling: Int): HeightCut = when (ceiling) { ALL -> NONE; UNDER -> HeightCut(ABOVE, board.decks.keys); else -> HeightCut(ceiling) }

        /** The ceiling for something [h] inches up. In a dug trench it counts from the ground, or the whole table would go. */
        fun over(h: Int): Int = maxOf(0, h) + ABOVE

        /**
         * The cut for the screen as it is. The first of these that there is decides: the action playing ([fx]: the highest of its actor, its target and both ends
         * of a move); the choice made [byHand] ([ALL]: no cut); the [armedTarget] or [aimedCell] together with the active model; the previewed unit; the active
         * one. With none of them, in the Eye view ([eye]) and, but for a choice made by hand, with the option off ([on]) the whole terrain shows.
         */
        fun of(view: ViewState, board: Board, fx: Fx?, armedTarget: Int? = null, aimedCell: Pos? = null, previewId: Int? = null, byHand: Int? = null, on: Boolean = true, eye: Boolean = false): HeightCut {
            if (eye) return NONE
            /** Where a model stands: its cell and how high; the cell alone for a place no model is on. */
            class Stand(val at: Pos, val h: Int)
            fun cell(p: Pos?): Stand? = p?.takeIf { it.x >= 0 && board.inBounds(it) }?.let { Stand(it, board.heightAt(it)) }
            fun model(id: Int?): Stand? = view.models.firstOrNull { it.id == id }?.let { m -> cell(m.pos)?.let { Stand(m.pos, maxOf(it.h, board.standHeight(m.pos, m.baseMm, m.heightMm))) } }
            fun show(vararg s: Stand?): HeightCut? {
                val l = s.filterNotNull(); if (l.isEmpty()) return null
                return HeightCut(over(l.maxOf { it.h }), l.flatMapTo(HashSet()) { deckOver(board, it.at) })
            }
            val playing = fx?.takeIf { on }?.motion?.let { m -> when (m) {
                is Motion.Travel -> show(cell(m.path.firstOrNull()), cell(m.path.lastOrNull()), if (m.path.isEmpty()) model(m.actor) else null)
                is Motion.Strike -> show(model(m.actor), if (m.atPoint) null else model(m.target), cell(m.landedAt))
                is Motion.Special -> show(model(m.actor), if (m.target >= 0) model(m.target) else null)
                is Motion.Activate -> show(model(m.actor))
            } }
            if (playing != null) return playing
            val active = model(view.activeId)
            val auto = when {
                active != null && armedTarget != null -> show(active, model(armedTarget))
                active != null && aimedCell != null -> show(active, cell(aimedCell))
                previewId != null -> show(model(previewId))
                else -> show(active)
            }
            // raised by hand, the deck over the unit shows again
            if (byHand != null) return byHand(board, byHand).let { c -> if (byHand == ALL || byHand == UNDER) c else c.copy(under = auto?.takeIf { byHand <= it.ceiling!! }?.under.orEmpty()) }
            return auto?.takeIf { on } ?: NONE
        }

        /** The cells of the deck over [p] and all that joins it at its height; none where [p] is on it or in the open. */
        private fun deckOver(board: Board, p: Pos): Set<Pos> {
            val h = (if (p.up == 0) board.deckOver(p) else null)?.h ?: return emptySet()
            val all = hashSetOf(p.copy(up = 1)); val next = ArrayDeque(all)
            while (next.isNotEmpty()) { val c = next.removeFirst(); for ((dx, dy) in SIDES) c.step(dx, dy).let { if (board.decks[it]?.h == h && all.add(it)) next += it } }
            return all
        }
        private val SIDES = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)

        /**
         * The ceilings to go through by hand, from the lowest: [ABOVE] over each height a model can stand at on [board] while anything goes on above it; last
         * [ALL]. [UNDER] comes first where one can stand under a deck that the lowest of them still shows.
         */
        fun steps(board: Board): List<Int> {
            val hs = HashSet<Int>(); var high = 0.0
            for (y in 0 until board.height) for (x in 0 until board.width) for (p in listOf(Pos(x, y), Pos(x, y, 1))) {
                if (!board.inBounds(p)) continue
                high = maxOf(high, TableMeshes.solidTop(board, p))
                if (board.passable(p) && board.standableAt(p)) hs += over(board.heightAt(p))
            }
            val low = board.decks.any { (p, d) -> d.h <= ABOVE && p.flat.let { board.passable(it) && board.standableAt(it) } }
            return listOfNotNull(UNDER.takeIf { low }) + hs.filter { it < high }.sorted() + ALL
        }
    }
}
