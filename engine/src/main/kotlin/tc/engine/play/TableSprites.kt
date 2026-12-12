package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos

/** A model standing on the HD-2D table: an upright picture `width` x `height` inches whose bottom centre is at `foot`. */
data class Standee(val id: Int, val foot: V3, val width: Double, val height: Double)

/** Where and how big the models' pictures stand, and which one a tap hits. */
object TableSprites {
    /** A 25mm model is a bit under an inch wide and about 1.6" tall; bigger bases make bigger figures. */
    fun size(baseMm: Int): Pair<Double, Double> {
        val w = 0.9 * maxOf(25, baseMm) / 25.0
        return w to w * if (baseMm >= 50) 1.25 else 1.6
    }

    /** The picture of a model at the centre of cell `pos` with a `baseMm` base, standing on the cell's ground plus obstacle. */
    fun standee(id: Int, board: Board, pos: Pos, baseMm: Int): Standee = standee(id, board, pos.x + 0.5, pos.y + 0.5, baseMm)

    /**
     * The picture of a model whose base is centred on (`x`, `z`) inches: where the engine stands it ([ModelView.atX], [ModelView.atY]), flush
     * against walls and in base contact, at the height of the cell under that point.
     */
    fun standee(id: Int, board: Board, x: Double, z: Double, baseMm: Int): Standee {
        val (w, h) = size(baseMm)
        val cell = Pos(Math.floor(x).toInt(), Math.floor(z).toInt())
        val y = if (board.inBounds(cell)) board.heightAt(cell).toDouble() else 0.0
        return Standee(id, V3(x, y, z), w, h)
    }

    /** The picture of a model where it stands. */
    fun standee(board: Board, m: ModelView): Standee = standee(m.id, board, m.atX.toDouble(), m.atY.toDouble(), m.baseMm)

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
