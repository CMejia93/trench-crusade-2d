package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Sight
import kotlin.math.abs
import kotlin.math.hypot

/** Whether a model stands on the table and is not Out of Action. */
internal fun ModelView.onTable(board: Board): Boolean = alive && pos.x >= 0 && board.inBounds(pos)

/** Where a model stands: the centre of its base, the height of its [feet], its base and its own height in mm. From the game, or from what the screen shows of it. */
internal class Stand(val at: Pt, val feet: Double, val mm: Int, val hm: Int) {
    val radius: Double get() = Geometry.radius(mm)
    val tall: Double get() = Geometry.bodyHeight(mm, hm)
    /** Its eyes: the point Line of Sight is judged from ([GameState.seesPoint]). */
    val eye: V3 get() = V3(Geometry.toInches(at.x), feet + Geometry.eyeHeight(mm, hm), Geometry.toInches(at.y))

    companion object {
        fun of(g: GameState, m: ModelState) = Stand(m.at, g.standing(m.pos, m), g.baseMm(m), g.heightMm(m))

        /** A model on the Dragon's back stands that much over where the Dragon does, as in [GameState.standHeight]. */
        fun of(m: ModelView, models: List<ModelView>, board: Board): Stand {
            val on = if (m.lift == 0f) m else models.firstOrNull { it.neutral && it.id != m.id && board.inBounds(it.pos) } ?: m
            return Stand(Pt.inches(m.atX.toDouble(), m.atY.toDouble()).copy(up = m.pos.up), (if (board.inBounds(on.pos)) board.standHeight(on.pos, on.baseMm, on.heightMm) else 0) + m.lift.toDouble(), m.baseMm, m.heightMm)
        }
    }
}

/** The heights of a body that Line of Sight looks at, three points across each ([Sight.BODY]). On a beast the torso and the legs are the same heights. */
enum class BodyPart(val up: Double) { HEAD(0.9), TORSO(0.55), LEGS(0.2) }

/** APP-271: what the middle of the Eye view is on, and how far it is from the base of the model looking (Rulebook p.15, p.16: distances may be measured at any time). */
sealed interface Reading {
    /** Inches from base to base, to the point fired at on the ground, or to the nearest part of a terrain piece; null for the sky. */
    val inches: Double?

    /**
     * The model [id]: how much of it is seen ([view]), whether it is in [cover], and the parts seen (p.15: any part counts, but for the base, the hands and feet
     * and what it carries). [points]: the nine points of its body, and which of them are seen;
     * [over]: the cells whose obstacle it looks over, when it is seen only that way ([Sight.Showing.over]).
     */
    data class Model(val id: Int, override val inches: Double, val view: Sight.View, val cover: Boolean, val parts: Set<BodyPart>, val points: EyeLines, val over: Set<Pos> = emptySet()) : Reading
    /** The ground of [cell], or what lies flat on it: [name] is its key ([TerrainNames]). */
    data class Ground(val cell: Pos, val name: String, override val inches: Double) : Reading
    /** A terrain piece on [cell]. */
    data class Terrain(val cell: Pos, val name: String, override val inches: Double) : Reading
    data class Smoke(val cell: Pos, override val inches: Double) : Reading
    data object Sky : Reading { override val inches: Double? get() = null }
}

/**
 * APP-271: the Eye view's rangefinder. It reads what the screen shows ([ModelView]) and the table, never the [GameState], since the view stays open while the
 * game goes on; Line of Sight, Cover and the distances are the rules' own.
 */
object Rangefinder {
    /** What the middle of the screen is on for [looker], whose eyes [eye] are: the nearest model, friend or not, that the rules see or whose picture is in plain view there; else what the ray meets. */
    fun read(eye: EyeCamera, looker: ModelView, models: List<ModelView>, board: Board): Reading {
        val me = Stand.of(looker, models, board)
        val others = models.filter { it.id != looker.id && it.onTable(board) }
        fun viewOf(t: Stand) = Sight.viewCached(board, me.at, me.feet, me.mm, t.at, t.feet, t.mm, me.hm, t.hm)
        eye.underMiddle(board, others.map { TableSprites.standee(board, it) }) { id -> viewOf(Stand.of(others.first { it.id == id }, models, board)) != Sight.View.NONE }?.let { s ->
            val m = others.first { it.id == s.id }; val t = Stand.of(m, models, board); val view = viewOf(t)
            val shows = EyeCamera.showing(board, me, t)
            val lines = EyeCamera.linesTo(me, t, shows).let { if (view == Sight.View.NONE) it.copy(seen = emptySet()) else it }
            // the Dragon and a model on its back: nothing lies between them (p.87)
            val ridden = (looker.neutral && m.lift > 0f) || (m.neutral && looker.lift > 0f)
            return Reading.Model(m.id, if (ridden) 0.0 else Geometry.edgeDistance(me.at, me.radius, me.feet, t.at, t.radius, t.feet), view,
                Sight.coverCached(board, me.at, me.feet, me.mm, t.at, t.feet, t.mm, me.hm, t.hm), BodyPart.entries.filterTo(LinkedHashSet()) { p -> lines.seen.any { Sight.BODY[it].up == p.up } }, lines, shows.over)
        }
        /** The difference in height counts only between the two levels of a deck ([GameState.toCell], [GameState.toPoint]). */
        fun far(flat: Double, c: Pos) = if (c.up == me.at.up) flat else hypot(flat, abs(me.feet - board.heightAt(c)))
        fun piece(c: Pos, side: Boolean) = Reading.Terrain(c, TerrainNames.of(board, c, side), far(Geometry.baseToCell(me.at, me.radius, c), c))
        return when (val h = eye.hit(board, eye.forward, without = eye.over)) {
            is EyeCamera.Hit.Point -> {
                val c = h.cell
                val bare = c in eye.over || Sight.looksOver(board, c, eye.eye.x, eye.eye.z, eye.eye.y, eye.base, eye.feet)
                if (!bare && (board.obstacleAt(c) > 0 || board.hasPiece(c))) piece(c, side = false)
                else Reading.Ground(c, TerrainNames.ground(board, c), far(Geometry.pointToBase(Pt.centreOf(c), me.at, me.radius), c))
            }
            is EyeCamera.Hit.Blocked -> if (h.cell.up == 0 && board.isSmoke(h.cell)) Reading.Smoke(h.cell, Geometry.baseToCell(me.at, me.radius, h.cell)) else piece(h.cell, side = true)
            EyeCamera.Hit.Sky -> Reading.Sky
        }
    }
}
