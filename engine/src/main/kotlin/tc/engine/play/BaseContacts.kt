package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Sight
import tc.engine.sim.Status
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * APP-292: where the ghost of a move would touch another base or a terrain piece, for the X marks on its rim. It works on what a screen has
 * ([ModelView], [Board]), so it asks the game nothing and works online. "Touching" is the engine's contact: a gap of at most [Geometry.CONTACT] (Rulebook p.15).
 */
object BaseContacts {
    private const val SAME = 0.3   // two terrain marks closer than this are one, inches

    /** The points (hundredths of an inch) on the rim of the base of [baseMm] standing at [at]; [moverId] is the model that moves, [heightMm] its height. */
    fun of(board: Board, models: List<ModelView>, moverId: Int, at: Pt, baseMm: Int, heightMm: Int): List<Pt> {
        if (!board.inBounds(at.cell)) return emptyList()
        val r = Geometry.radius(baseMm)
        val cx = Geometry.toInches(at.x); val cy = Geometry.toInches(at.y)
        val feet = board.standHeight(at.cell, baseMm, heightMm).toDouble()
        /** The point of the rim towards (x, y); null when that is the centre itself. */
        fun rim(x: Double, y: Double): Pt? {
            val d = hypot(x - cx, y - cy)
            if (d < 1e-6) return null
            return Pt(((cx + (x - cx) / d * r) * Geometry.UNIT).roundToInt(), ((cy + (y - cy) / d * r) * Geometry.UNIT).roundToInt(), at.up)
        }
        val out = ArrayList<Pt>()
        for (o in models) {
            if (o.id == moverId || o.status == Status.OUT || o.pos.x < 0 || !board.inBounds(o.pos)) continue
            val other = Pt((o.atX * Geometry.UNIT).roundToInt(), (o.atY * Geometry.UNIT).roundToInt())
            val gap = Geometry.gap(at, r, other, Geometry.radius(o.baseMm))
            if (gap < -Geometry.EPS || gap > Geometry.CONTACT + Geometry.EPS) continue
            if (abs(board.standHeight(o.pos, o.baseMm, o.heightMm) + o.lift - feet) > 1.0 + 1e-6) continue
            rim(o.atX.toDouble(), o.atY.toDouble())?.let { out += it }
        }
        // terrain: the cells round the base that rise or cannot be entered, and that the base does not stand partly on
        val reach = r + Geometry.CONTACT + Geometry.EPS
        val under = Geometry.overlapped(at, r).mapTo(HashSet()) { it.x to it.y }
        class Near(val cell: Pos, val x: Double, val y: Double, val d: Double)
        val near = LinkedHashMap<Pos, Near>()
        for (gx in floor(cx - reach).toInt()..floor(cx + reach).toInt()) for (gy in floor(cy - reach).toInt()..floor(cy + reach).toInt()) {
            for (c in board.levels(gx, gy)) {
                if (c.up != 0 && at.up == 0) continue   // a deck overhead
                if (c.up == at.up && (gx to gy) in under) continue
                if (!Sight.rises(board, c, feet) && board.passable(c)) continue
                if (Geometry.baseToCell(at, r, c) > Geometry.CONTACT + Geometry.EPS) continue
                val x = cx.coerceIn(gx.toDouble(), gx + 1.0); val y = cy.coerceIn(gy.toDouble(), gy + 1.0)
                near[c] = Near(c, x, y, hypot(cx - x, cy - y))
            }
        }
        // one mark for each side touched: a cell beside a nearer one of the same face adds nothing
        val marks = ArrayList<Pt>()
        for (n in near.values.sortedBy { it.d }) {
            val c = n.cell
            if (listOf(Pos(c.x - 1, c.y, c.up), Pos(c.x + 1, c.y, c.up), Pos(c.x, c.y - 1, c.up), Pos(c.x, c.y + 1, c.up)).any { b -> near[b].let { it != null && it.d < n.d - 1e-9 } }) continue
            val p = rim(n.x, n.y) ?: continue
            if (marks.none { it.distTo(p) < SAME }) marks += p
        }
        return out + marks
    }
}
