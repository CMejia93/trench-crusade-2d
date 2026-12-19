package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/**
 * The Eye view's camera (APP-13 phase 3, docs/plans/2026-12-12-fps-targeting-view.md): from a model's eyes, the same point Line of Sight is
 * judged from ([GameState.seesPoint]), looking along [yaw] (0 looks down the table, +z) and [pitch] (up is positive, kept to -60..+30 degrees).
 */
data class EyeCamera(val eye: V3, val yaw: Double, val pitch: Double, val fovDeg: Double = FOV_DEG) {
    val forward: V3 get() = V3(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch))
    val right: V3 get() = (forward cross TableCamera.UP).unit()
    val up: V3 get() = right cross forward
    private val fovY: Double get() = Math.toRadians(fovDeg)

    /** Where a table point lands on a `w` x `h` pixel screen; null when it is behind the eye. */
    fun project(p: V3, w: Double, h: Double): ScreenPoint? {
        val d = p - eye
        val zc = d dot forward
        if (zc <= 1e-6) return null
        val f = 1 / tan(fovY / 2)
        return ScreenPoint(((d dot right) * f / ((w / h) * zc) + 1) / 2 * w, (1 - (d dot up) * f / zc) / 2 * h, zc)
    }

    /** The direction from the eye through the screen pixel (`sx`, `sy`); the screen centre is the crosshair, [forward]. */
    fun ray(sx: Double, sy: Double, w: Double, h: Double): V3 {
        val t = tan(fovY / 2)
        return (forward + right * ((sx / w * 2 - 1) * t * (w / h)) + up * ((1 - sy / h * 2) * t)).unit()
    }

    /** Turned by a drag: `dYaw` and `dPitch` in radians, the pitch kept in its limits. */
    fun turned(dYaw: Double, dPitch: Double): EyeCamera = copy(yaw = yaw + dYaw, pitch = (pitch + dPitch).coerceIn(MIN_PITCH, MAX_PITCH))

    /** What the crosshair (or a ray through a pixel) meets first. */
    fun hit(board: Board): Hit = hit(board, forward)

    /**
     * What a ray from the eye along `dir` meets first, walking the cells it crosses as [Sight] does: a wall or smoke cell, or the side of a cell
     * rising above the ray, stops it ([Hit.Blocked], not a point to aim at); the ray coming down onto a cell's top (within 1mm, [Sight.POINT])
     * lands there ([Hit.Point]); a ray that leaves the table or never comes down meets nothing (null cell, [Hit.Sky]).
     */
    fun hit(board: Board, dir: V3): Hit {
        val d = dir.unit()
        val flat = hypot(d.x, d.z)
        if (flat < 1e-9) return if (d.y < 0) Hit.Point(Pos(floor(eye.x).toInt(), floor(eye.z).toInt()), eye.x, eye.z) else Hit.Sky
        // walk the cells in the plane; s is the distance along the ray
        var cx = floor(eye.x).toInt(); var cz = floor(eye.z).toInt()
        val sx = if (d.x > 0) 1 else -1; val sz = if (d.z > 0) 1 else -1
        val inf = Double.POSITIVE_INFINITY
        val tdx = if (d.x == 0.0) inf else 1.0 / abs(d.x)
        val tdz = if (d.z == 0.0) inf else 1.0 / abs(d.z)
        var tmx = if (d.x > 0) (cx + 1 - eye.x) / d.x else if (d.x < 0) (eye.x - cx) / -d.x else inf
        var tmz = if (d.z > 0) (cz + 1 - eye.z) / d.z else if (d.z < 0) (eye.z - cz) / -d.z else inf
        var s0 = 0.0
        var first = true
        while (cx in 0 until board.width && cz in 0 until board.height) {
            val c = Pos(cx, cz)
            val s1 = maxOf(minOf(tmx, tmz), s0)   // never before s0: a near tie steps the later edge first
            val y0 = eye.y + d.y * s0; val y1 = eye.y + d.y * s1
            if (!first && (board.at(c) == Terrain.WALL || (board.hasSmoke && board.isSmoke(c)))) return Hit.Blocked(c)
            val top = Sight.top(board, c).toDouble()
            if (!first && y0 < top - 1e-9) return Hit.Blocked(c)        // the side of a cell higher than the ray
            if (minOf(y0, y1) <= top + Sight.POINT + 1e-9 && d.y < 0) {
                // comes down onto this cell's top: where it is 1mm above the top
                val s = ((top + Sight.POINT) - eye.y) / d.y
                val k = s.coerceIn(s0, s1)
                return Hit.Point(c, eye.x + d.x * k, eye.z + d.z * k)
            }
            if (!first && d.y >= 0 && y0 <= top + Sight.POINT + 1e-9 && y1 >= top + Sight.POINT - 1e-9) {
                // level or rising onto higher ground: it passes the 1mm point over this cell's top, which is what Line of Sight asks for
                val k = if (d.y < 1e-12) (s0 + s1) / 2 else (((top + Sight.POINT) - eye.y) / d.y).coerceIn(s0, s1)
                return Hit.Point(c, eye.x + d.x * k, eye.z + d.z * k)
            }
            first = false
            // a tie (the ray goes through a corner) steps across the rows first, as [Sight.blocker] does
            if (tmx < tmz - 1e-9) { cx += sx; s0 = tmx; tmx += tdx } else { cz += sz; s0 = tmz; tmz += tdz }
        }
        return Hit.Sky
    }

    sealed interface Hit {
        /** The ray comes down on cell [cell], at (`x`, `z`) inches. */
        data class Point(val cell: Pos, val x: Double, val z: Double) : Hit
        /** A wall, smoke or the side of higher ground is in the way: not a point to aim at. */
        data class Blocked(val cell: Pos) : Hit
        /** Over the table's edge or up into the sky. */
        data object Sky : Hit
    }

    companion object {
        const val FOV_DEG = 60.0
        val MIN_PITCH = Math.toRadians(-60.0)
        val MAX_PITCH = Math.toRadians(30.0)
        /** The near plane (inches): close enough not to clip the model's own base edge. */
        const val NEAR = 0.05

        /** The eyes of `m` where it stands: the point [GameState.seesPoint] looks from. */
        fun eyeOf(g: GameState, m: ModelState): V3 =
            V3(Geometry.toInches(m.at.x), g.standing(m.pos) + Geometry.eyeHeight(g.baseMm(m), g.heightMm(m)), Geometry.toInches(m.at.y))

        /** Looking from `m`'s eyes at the 1mm point on the centre of cell `p`. */
        fun lookingAt(g: GameState, m: ModelState, p: Pos): EyeCamera {
            val e = eyeOf(g, m)
            val tx = p.x + 0.5; val tz = p.y + 0.5; val ty = g.standing(p) + Sight.POINT
            val dx = tx - e.x; val dz = tz - e.z
            val yaw = atan2(dx, dz)
            val pitch = atan2(ty - e.y, hypot(dx, dz)).coerceIn(MIN_PITCH, MAX_PITCH)
            return EyeCamera(e, yaw, pitch)
        }

        /** Where the Eye view starts: the chosen target, else the nearest enemy, else the middle of the table. */
        fun start(g: GameState, m: ModelState, target: Pos? = null): EyeCamera {
            val p = target ?: g.models.filter { it.side != m.side && it.alive && g.board.inBounds(it.pos) }
                .minByOrNull { (it.pos.x - m.pos.x) * (it.pos.x - m.pos.x) + (it.pos.y - m.pos.y) * (it.pos.y - m.pos.y) }?.pos
                ?: Pos(g.board.width / 2, g.board.height / 2)
            return lookingAt(g, m, p)
        }
    }
}
