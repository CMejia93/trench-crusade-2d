package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Pos
import tc.engine.platform.Math

/** A model standing on the HD-2D table: an upright picture `width` x `height` inches whose bottom centre is at `foot`. */
data class Standee(val id: Int, val foot: V3, val width: Double, val height: Double)

/** Where and how big the models' pictures stand, and which one a tap hits. */
object TableSprites {
    /**
     * Width and height in inches. The width follows the base (a 25mm model is a bit under an inch wide); the height is the model's body
     * ([Geometry.bodyHeight]: its own height `heightMm` when known, RULES-14, so a tall miniature on a small base stands tall).
     */
    fun size(baseMm: Int, heightMm: Int = 0): Pair<Double, Double> = 0.9 * maxOf(25, baseMm) / 25.0 to Geometry.bodyHeight(baseMm, heightMm)

    /** The picture of a model at the centre of cell `pos` with a `baseMm` base, standing on the cell's ground plus obstacle. */
    fun standee(id: Int, board: Board, pos: Pos, baseMm: Int, heightMm: Int = 0): Standee = standee(id, board, pos.x + 0.5, pos.y + 0.5, baseMm, heightMm, pos.up)

    /**
     * The picture of a model whose base is centred on (`x`, `z`) inches: where the engine stands it ([ModelView.atX], [ModelView.atY]), flush
     * against walls and in base contact, at the height it stands at there ([Board.standHeight]; MOVE-17: `up` = 1 on a deck).
     */
    fun standee(id: Int, board: Board, x: Double, z: Double, baseMm: Int, heightMm: Int = 0, up: Int = 0): Standee {
        val (w, h) = size(baseMm, heightMm)
        val cell = Pos(Math.floor(x).toInt(), Math.floor(z).toInt(), up).let { if (board.inBounds(it)) it else it.flat }
        val y = if (board.inBounds(cell)) board.standHeight(cell, baseMm, heightMm).toDouble() else 0.0
        return Standee(id, V3(x, y, z), w, h)
    }

    /** The picture of a model where it stands. */
    fun standee(board: Board, m: ModelView): Standee = standee(m.id, board, m.atX.toDouble(), m.atY.toDouble(), m.baseMm, m.heightMm, m.pos.up).let { if (m.lift == 0f) it else it.copy(foot = it.foot + TableCamera.UP * m.lift.toDouble()) }

    /** The model whose picture covers the screen point, the nearest to the camera first; null if none does. */
    fun pick(cam: TableCamera, sx: Double, sy: Double, w: Double, h: Double, standees: List<Standee>): Standee? {
        var best: Standee? = null; var bestDepth = Double.MAX_VALUE
        for (s in standees) {
            val half = cam.right * (s.width / 2)
            val bl = cam.project(s.foot - half, w, h) ?: continue
            val br = cam.project(s.foot + half, w, h) ?: continue
            val top = cam.project(s.foot + TableCamera.UP * s.height, w, h) ?: continue
            val x0 = minOf(bl.x, br.x); val x1 = maxOf(bl.x, br.x)
            val y0 = top.y; val y1 = maxOf(bl.y, br.y)
            if (sx in x0..x1 && sy in y0..y1 && bl.depth < bestDepth) { best = s; bestDepth = bl.depth }
        }
        return best
    }
}
