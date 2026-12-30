package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import kotlin.math.ceil

/**
 * APP-246: how much of the terrain shows: what stands above [ceiling] (inches over the table; null: nothing is cut) is sliced off flat there,
 * and a deck above it or in [under] (its cells, on level 1) is not drawn at all. By itself it cuts only for a unit inside a building (APP-280, [Board.indoors]). For the eye only: Line of Sight, Cover and movement do not know of it.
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
         * The cut for the screen as it is. The first of these that there is decides: the action playing ([fx]); the choice made [byHand] ([ALL]: no cut); the
         * [armedTarget] or [aimedCell] together with the active model; the previewed unit; the active one. In the Eye view ([eye]) the whole terrain shows, and
         * with the option off ([on]) only a choice made by hand cuts.
         *
         * APP-280: by itself it slices only for a unit inside a building ([indoors]): the action playing when its actor, a cell of its move or the active unit is
         * there; otherwise when the active unit (with none, the previewed one) or a cell of the [route] laid is. It then counts the highest of the units and ends.
         * Anyone else sees all of the terrain, but for the deck right over them.
         */
        fun of(view: ViewState, board: Board, fx: Fx?, armedTarget: Int? = null, aimedCell: Pos? = null, previewId: Int? = null, byHand: Int? = null, on: Boolean = true, eye: Boolean = false,
               route: List<Pos> = emptyList(), indoors: Set<Pos> = board.indoors.keys): HeightCut {
            if (eye) return NONE
            /** Where a model stands: its cell and how high; the cell alone for a place no model is on. */
            class Stand(val at: Pos, val h: Int)
            fun cell(p: Pos?): Stand? = p?.takeIf { it.x >= 0 && board.inBounds(it) }?.let { Stand(it, board.heightAt(it)) }
            fun model(id: Int?): Stand? = view.models.firstOrNull { it.id == id }?.let { m -> cell(m.pos)?.let { Stand(m.pos, maxOf(it.h, board.standHeight(m.pos, m.baseMm, m.heightMm))) } }
            /** The cut for those counted: sliced over the highest when [sliced], and without the decks over them that none of them stands on. */
            fun show(sliced: Boolean, vararg s: Stand?): HeightCut? {
                val l = s.filterNotNull(); if (l.isEmpty()) return null
                val under = l.flatMapTo(HashSet()) { deckOver(board, it.at) }
                for (on1 in l) if (on1.at.up == 1) under -= joined(board, on1.at)
                return if (sliced) HeightCut(over(l.maxOf { it.h }), under) else if (under.isEmpty()) NONE else HeightCut(null, under)
            }
            fun inside(s: Stand?) = s != null && s.at in indoors
            val active = model(view.activeId)
            val motion = fx?.takeIf { on }?.motion
            val playing = motion?.let { m ->
                val sliced = inside(active) || when (m) {
                    is Motion.Travel -> m.path.any { it in indoors } || m.path.isEmpty() && inside(model(m.actor))
                    is Motion.Strike -> inside(model(m.actor))
                    is Motion.Special -> inside(model(m.actor))
                    is Motion.Activate -> inside(model(m.actor))
                }
                when (m) {
                    is Motion.Travel -> show(sliced, cell(m.path.firstOrNull()), cell(m.path.lastOrNull()), if (m.path.isEmpty()) model(m.actor) else null)
                    is Motion.Strike -> show(sliced, model(m.actor), if (m.atPoint) null else model(m.target), cell(m.landedAt))
                    is Motion.Special -> show(sliced, model(m.actor), if (m.target >= 0) model(m.target) else null)
                    is Motion.Activate -> show(sliced, model(m.actor))
                }
            }
            if (playing?.ceiling != null) return playing
            // an action in the open does not slice for the unit that waits
            val auto = playing ?: run {
                val sliced = inside(active ?: model(previewId)) || route.any { it in indoors }
                val end = cell(route.lastOrNull())
                when {
                    active != null && armedTarget != null -> show(sliced, active, model(armedTarget), end)
                    active != null && aimedCell != null -> show(sliced, active, cell(aimedCell), end)
                    previewId != null -> show(sliced, model(previewId), end)
                    else -> show(sliced, active, end)
                }
            }
            // raised by hand, the deck over the unit shows again
            if (byHand != null) return byHand(board, byHand).let { c -> if (byHand == ALL || byHand == UNDER) c else c.copy(under = auto?.takeIf { it.ceiling != null && byHand <= it.ceiling }?.under.orEmpty()) }
            return auto?.takeIf { on } ?: NONE
        }

        /**
         * APP-280: the ceiling a tap on a wall or a roof at [p] asks for, to open the building for a move: [p] is of a building, no cell the move can end on ([reach]),
         * and the move can get inside. Null otherwise.
         */
        fun opens(board: Board, p: Pos, reach: Set<Pos>): Int? {
            if (p in reach) return null
            val house = board.indoors.values.firstOrNull { p.flat in it.cells } ?: return null
            val in1 = reach.firstOrNull { board.indoors[it] === house } ?: return null
            return over(board.groundAt(in1))
        }

        /** The cells of the deck over [p] and all that joins it at its height; none where [p] is on it or in the open. */
        private fun deckOver(board: Board, p: Pos): Set<Pos> {
            if (p.up != 0 || board.deckOver(p) == null) return emptySet()
            return joined(board, p.copy(up = 1))
        }
        /** The cells of the deck [on] is one of, with all that joins it at its height. */
        private fun joined(board: Board, on: Pos): Set<Pos> {
            val h = board.decks[on]?.h ?: return emptySet()
            val all = hashSetOf(on); val next = ArrayDeque(all)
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
