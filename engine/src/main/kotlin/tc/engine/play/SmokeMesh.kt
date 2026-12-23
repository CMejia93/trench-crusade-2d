package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.floor
import kotlin.math.max

/**
 * APP-228: the smoke clouds of a table for the 3D view, in table inches as [TableMesh]: the outer sides and the top of the cells [Board.isSmoke] is true
 * for, four corners a face, nothing between two smoke cells. Smoke blocks every Line of Sight that crosses it and is too high to be seen over (Rulebook
 * V1.1 p.31), so the Eye view, where the model may stand on a platform, draws it higher than the table view does ([positions]) and close to solid
 * ([alphas]). Only what is drawn: the rule is [tc.engine.sim.Sight.blocker]'s.
 */
class SmokeMesh private constructor(val faces: List<Face>, private val ground: DoubleArray, val top: Double, val eyeTop: Double) {
    /** One face of the cloud over [cell]: its top, or its side towards ([dx], [dz]). [from] and [to]: how far its two ends move along it, so that it meets the next side at a corner. */
    class Face(val cell: Pos, val dx: Int, val dz: Int, internal val from: Double = 0.0, internal val to: Double = 0.0) { val isTop: Boolean get() = dx == 0 && dz == 0 }

    val vertexCount: Int get() = faces.size * 4

    /** Two triangles a face. */
    fun indices(): IntArray = IntArray(faces.size * 6) { i -> i / 6 * 4 + CORNERS[i % 6] }

    /** x, y, z of every corner: a side's two lower ones first. [eye]: as the Eye view shows it, up to [eyeTop] instead of [top]. */
    fun positions(eye: Boolean): FloatArray {
        val out = FloatArray(vertexCount * 3); var v = 0
        val high = if (eye) eyeTop else top
        fun at(x: Double, y: Double, z: Double) { out[v++] = x.toFloat(); out[v++] = y.toFloat(); out[v++] = z.toFloat() }
        for ((i, f) in faces.withIndex()) {
            val x = f.cell.x.toDouble(); val z = f.cell.y.toDouble()
            if (f.isTop) { at(x, high, z); at(x + 1, high, z); at(x + 1, high, z + 1); at(x, high, z + 1); continue }
            // a hair inside its cell, so it does not flicker with a wall or raised ground beside it
            val x0 = if (f.dx > 0) x + 1 - INSET else if (f.dx < 0) x + INSET else x + f.from; val x1 = if (f.dx == 0) x + 1 + f.to else x0
            val z0 = if (f.dz > 0) z + 1 - INSET else if (f.dz < 0) z + INSET else z + f.from; val z1 = if (f.dz == 0) z + 1 + f.to else z0
            at(x0, ground[i], z0); at(x1, ground[i], z1); at(x1, high, z1); at(x0, high, z0)
        }
        return out
    }

    /**
     * How solid each corner is, 0 to 1: on the table [LOW] at the ground fading to [HIGH] at the top; [EYE] all over for an eye at [eye]. The faces of the
     * smoke cell that eye is in are not shown, as [EyeCamera.hit] does not stop at them.
     */
    fun alphas(eye: V3?): FloatArray {
        val own = eye?.let { Pos(floor(it.x).toInt(), floor(it.z).toInt()) }
        return FloatArray(vertexCount) { i ->
            val f = faces[i / 4]
            if (eye != null) (if (f.cell == own) 0f else EYE) else if (f.isTop || i % 4 >= 2) HIGH else LOW
        }
    }

    companion object {
        /** How high the table view draws smoke over the table, in inches: as high as the highest platforms. */
        const val TOP = 6.0
        /** How far over the highest floor the Eye view draws it: higher than any model's eyes. */
        const val OVER_FLOOR = 4.0
        const val LOW = 0.45f
        const val HIGH = 0.15f
        const val EYE = 0.85f
        private const val INSET = 0.02
        private val CORNERS = intArrayOf(0, 1, 2, 0, 2, 3)

        /** The smoke of [board]; no faces when it has none. */
        fun of(board: Board): SmokeMesh {
            val faces = ArrayList<Face>(); val ground = ArrayList<Double>(); var over = 0; var floor = 0
            for (y in 0 until board.height) for (x in 0 until board.width) {
                val p = Pos(x, y)
                floor = max(floor, max(board.heightAt(p), board.deckOver(p)?.h ?: 0))
                if (!board.isSmoke(p)) continue
                over = max(over, board.heightAt(p))
                for ((dx, dz) in SIDES) if (!board.isSmoke(Pos(x + dx, y + dz))) {
                    // along the side: +1 the way it runs, -1 back; an outer corner draws the end in, an inner one lets it out
                    fun end(k: Int): Double {
                        val ax = if (dx == 0) k else 0; val az = if (dz == 0) k else 0
                        return k * if (!board.isSmoke(Pos(x + ax, y + az))) -INSET else if (board.isSmoke(Pos(x + ax + dx, y + az + dz))) INSET else 0.0
                    }
                    faces += Face(p, dx, dz, end(-1), end(1)); ground += board.groundAt(p).toDouble()
                }
                faces += Face(p, 0, 0); ground += board.groundAt(p).toDouble()
            }
            val top = max(TOP, over + 1.0)
            return SmokeMesh(faces, ground.toDoubleArray(), top, max(top, floor + OVER_FLOOR))
        }
        private val SIDES = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
    }
}
