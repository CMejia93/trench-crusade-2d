package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Pos
import tc.engine.sim.Pt

/**
 * APP-190: one end of the measuring tape (Rulebook p.16: distances may be measured at any time): a model's base ([modelId], [radius] in inches) or a point
 * on the table. [height]: inches of the ground it stands on.
 */
data class TapeEnd(val at: Pt, val radius: Double = 0.0, val height: Double = 0.0, val modelId: Int? = null) {
    val x: Double get() = Geometry.toInches(at.x)
    val y: Double get() = Geometry.toInches(at.y)

    companion object {
        /** The base of [m] where it stands on [board]. */
        fun of(m: ModelView, board: Board): TapeEnd = TapeEnd(Pt.inches(m.atX.toDouble(), m.atY.toDouble()).copy(up = m.pos.up), Geometry.radius(m.baseMm),
            if (board.inBounds(m.pos)) board.standHeight(m.pos, m.baseMm, m.heightMm).toDouble() + m.lift else 0.0, m.id)

        /** The point ([x], [y]) in inches, on the ground of [cell]. */
        fun of(x: Double, y: Double, cell: Pos, board: Board): TapeEnd =
            TapeEnd(Pt.inches(x, y).copy(up = cell.up), height = if (board.inBounds(cell)) board.heightAt(cell).toDouble() else 0.0)
    }
}

/** What the tape reads: [inches] between the nearest parts of its ends, and [up], how much higher the second end stands. */
data class TapeReading(val inches: Double, val up: Double)

/**
 * APP-190: the distance from [a] to [b] as the rules measure it: from the edge of a base (Rulebook p.15), between two bases with their difference in height
 * ([tc.engine.sim.GameState.gapIn]); to a point flat, but for one on another level of a deck ([tc.engine.sim.GameState.toPoint]).
 */
fun measure(a: TapeEnd, b: TapeEnd): TapeReading {
    val heights = (a.modelId != null && b.modelId != null) || a.at.up != b.at.up
    return TapeReading(if (heights) Geometry.edgeDistance(a.at, a.radius, a.height, b.at, b.radius, b.height) else Geometry.edgeDistance(a.at, a.radius, b.at, b.radius), b.height - a.height)
}
