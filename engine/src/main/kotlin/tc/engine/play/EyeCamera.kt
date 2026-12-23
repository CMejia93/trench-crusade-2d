package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan
import tc.engine.platform.Math

/**
 * The Eye view's camera (APP-13 phase 3, docs/plans/2026-12-12-fps-targeting-view.md): from a model's eyes, the same point Line of Sight is
 * judged from ([GameState.seesPoint]), looking along [yaw] (0 looks down the table, +z) and [pitch] (up is positive, kept to -60..+30 degrees).
 * SIM-50: [base] and [feet] are the looking model's base radius and the height it stands at, for the obstacles it looks over ([Sight.looksOver]); a
 * negative [base] looks over none.
 */
data class EyeCamera(val eye: V3, val yaw: Double, val pitch: Double, val fovDeg: Double = FOV_DEG, val base: Double = -1.0, val feet: Double = 0.0) {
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

    /** APP-165: zoomed by `factor` (a pinch's zoom, or x1.5 and /1.5 from the buttons): the field of view divided by it, kept to [MIN_FOV_DEG]..[FOV_DEG]. */
    fun zoomed(factor: Double): EyeCamera = if (factor <= 0.0 || factor.isNaN()) this else copy(fovDeg = (fovDeg / factor).coerceIn(MIN_FOV_DEG, FOV_DEG))

    /** APP-165: how far zoomed in, 1 at the widest view. */
    val zoom: Double get() = FOV_DEG / fovDeg

    /** APP-165: what a drag's turn is scaled by: zoomed in 4x, the same drag turns a quarter as far, so the view under the finger keeps pace. */
    val turnScale: Double get() = fovDeg / FOV_DEG

    /**
     * APP-165: turned so the ray through screen pixel (`sx`, `sy`) on a `w` x `h` screen becomes [forward], under the crosshair; the pitch kept to
     * its limits. The yaw moves by the shorter way round, so a turn in steps between the two never spins the long way.
     */
    fun centredOn(sx: Double, sy: Double, w: Double, h: Double): EyeCamera {
        val d = ray(sx, sy, w, h)
        val target = atan2(d.x, d.z)
        var dy = (target - yaw) % (2 * PI)
        if (dy > PI) dy -= 2 * PI else if (dy < -PI) dy += 2 * PI
        return copy(yaw = yaw + dy, pitch = asin(d.y.coerceIn(-1.0, 1.0)).coerceIn(MIN_PITCH, MAX_PITCH))
    }

    /**
     * APP-204: the cells the Eye view draws without their obstacle, so the picture shows what is seen over it ([Sight.lookedOver]). A piece that one of
     * [others] (the other models' pictures) stands on stays, or that model would hang in the air.
     */
    fun leftOut(board: Board, others: List<Standee>): Set<Pos> {
        val over = Sight.lookedOver(board, eye.x, eye.z, eye.y, base, feet)
        return over.filterTo(LinkedHashSet()) { p ->
            others.none { s ->
                val dx = s.foot.x - s.foot.x.coerceIn(p.x.toDouble(), p.x + 1.0); val dz = s.foot.z - s.foot.z.coerceIn(p.y.toDouble(), p.y + 1.0)
                abs(s.foot.y - board.heightAt(p)) < 1e-6 && hypot(dx, dz) < s.width / 2
            }
        }
    }

    /** What the crosshair (or a ray through a pixel) meets first. */
    fun hit(board: Board): Hit = hit(board, forward)

    /**
     * What a ray from the eye along `dir` meets first, walking the cells it crosses as [Sight] does: a wall or smoke cell, or the side of a cell
     * rising above the ray, stops it ([Hit.Blocked], not a point to aim at); the ray coming down onto a cell's top (within 1mm, [Sight.POINT])
     * lands there ([Hit.Point]); a ray that leaves the table or never comes down meets nothing (null cell, [Hit.Sky]), and neither does one
     * that gets `within` inches along without meeting anything.
     */
    fun hit(board: Board, dir: V3, within: Double = Double.POSITIVE_INFINITY): Hit {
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
            if (s0 >= within) return Hit.Sky
            val c = Pos(cx, cz)
            val s1 = maxOf(minOf(tmx, tmz), s0)   // never before s0: a near tie steps the later edge first
            val y0 = eye.y + d.y * s0; val y1 = eye.y + d.y * s1
            if (!first && (board.at(c) == Terrain.WALL || (board.hasSmoke && board.isSmoke(c)))) return Hit.Blocked(c)
            val over = !first && Sight.looksOver(board, c, eye.x, eye.z, eye.y, base, feet)
            val top = (if (over) board.groundAt(c) else Sight.top(board, c)).toDouble()
            // MOVE-17: a deck over this cell: its planks from above, its edge or underside from anywhere else
            val deck = board.deckOver(c)
            if (deck != null) {
                val up = c.copy(up = 1); val under = deck.h - tc.engine.sim.Deck.THICKNESS
                val roof = (if (Sight.looksOver(board, up, eye.x, eye.z, eye.y, base, feet)) deck.h else deck.h + deck.ob).toDouble()
                if (y0 >= roof - 1e-9 && y1 <= roof + Sight.POINT + 1e-9 && d.y < 0) {
                    val k = (((roof + Sight.POINT) - eye.y) / d.y).coerceIn(s0, s1)
                    return if (k > within) Hit.Sky else Hit.Point(up, eye.x + d.x * k, eye.z + d.z * k)
                }
                if (!first && minOf(y0, y1) < roof - 1e-9 && maxOf(y0, y1) > under + 1e-9) return Hit.Blocked(up)
                if (first && y0 < under && y1 > under + 1e-9) return Hit.Blocked(up)
            }
            if (!first && y0 < top - 1e-9) return Hit.Blocked(c)        // the side of a cell higher than the ray
            if (minOf(y0, y1) <= top + Sight.POINT + 1e-9 && d.y < 0) {
                // comes down onto this cell's top: where it is 1mm above the top
                val s = ((top + Sight.POINT) - eye.y) / d.y
                val k = s.coerceIn(s0, s1)
                if (k > within) return Hit.Sky
                return Hit.Point(c, eye.x + d.x * k, eye.z + d.z * k)
            }
            if (!first && d.y >= 0 && y0 <= top + Sight.POINT + 1e-9 && y1 >= top + Sight.POINT - 1e-9) {
                // level or rising onto higher ground: it passes the 1mm point over this cell's top, which is what Line of Sight asks for
                val k = if (d.y < 1e-12) (s0 + s1) / 2 else (((top + Sight.POINT) - eye.y) / d.y).coerceIn(s0, s1)
                if (k > within) return Hit.Sky
                return Hit.Point(c, eye.x + d.x * k, eye.z + d.z * k)
            }
            first = false
            // a tie (the ray goes through a corner) steps across the rows first, as [Sight.blocker] does
            if (tmx < tmz - 1e-9) { cx += sx; s0 = tmx; tmx += tdx } else { cz += sz; s0 = tmz; tmz += tdz }
        }
        return Hit.Sky
    }

    /**
     * APP-102: the model whose picture is under the screen point, for choosing the target of a Shoot ACTION from the Eye view: the nearest one
     * the point is on, else the nearest within `pad` pixels (a far model is smaller than a fingertip). A picture behind a wall, smoke or higher
     * ground at that spot is not picked: those aim at nothing.
     */
    fun pick(board: Board, sx: Double, sy: Double, w: Double, h: Double, standees: List<Standee>, pad: Double = 0.0): Standee? {
        val flat = V3(sin(yaw), 0.0, cos(yaw))
        class Seen(val s: Standee, val on: Boolean, val depth: Double, val x: Double, val y: Double)
        return standees.mapNotNull { s ->
            val half = right * (s.width / 2)
            val bl = project(s.foot - half, w, h) ?: return@mapNotNull null
            val br = project(s.foot + half, w, h) ?: return@mapNotNull null
            val top = project(s.foot + TableCamera.UP * s.height, w, h) ?: return@mapNotNull null
            val x0 = minOf(bl.x, br.x); val x1 = maxOf(bl.x, br.x); val y0 = top.y; val y1 = maxOf(bl.y, br.y)
            if (y1 <= y0 || sx !in x0 - pad..x1 + pad || sy !in y0 - pad..y1 + pad) return@mapNotNull null
            // the point of the picture that is asked for, off its very foot, where the ground itself would be met first
            Seen(s, sx in x0..x1 && sy in y0..y1, bl.depth, sx.coerceIn(x0, x1), sy.coerceIn(y0, y1 - FOOT * (y1 - y0)))
        }.sortedWith(compareBy({ !it.on }, { it.depth })).firstOrNull { c ->
            val dir = ray(c.x, c.y, w, h); val facing = dir dot flat
            // the picture stands upright facing the eye: how far along the ray it is, less half its base
            facing > 1e-6 && hit(board, dir, ((c.s.foot - eye) dot flat) / facing - c.s.width / 2) is Hit.Sky
        }?.s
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
        /** APP-165: the narrowest field of view, zoomed in 5x. */
        const val MIN_FOV_DEG = 12.0
        val MIN_PITCH = Math.toRadians(-60.0)
        val MAX_PITCH = Math.toRadians(30.0)
        /** The near plane (inches): close enough not to clip the model's own base edge. */
        const val NEAR = 0.05
        /** The lowest part of a picture, as a share of its height, that [pick] does not look through to: the ground just before it is in the way. */
        private const val FOOT = 0.15

        /** The eyes of `m` where it stands: the point [GameState.seesPoint] looks from. */
        fun eyeOf(g: GameState, m: ModelState): V3 =
            V3(Geometry.toInches(m.at.x), g.standing(m.pos, m) + Geometry.eyeHeight(g.baseMm(m), g.heightMm(m)), Geometry.toInches(m.at.y))

        /** Looking from `m`'s eyes at the 1mm point on the centre of cell `p`. */
        fun lookingAt(g: GameState, m: ModelState, p: Pos): EyeCamera {
            val e = eyeOf(g, m)
            val tx = p.x + 0.5; val tz = p.y + 0.5; val ty = g.standing(p) + Sight.POINT
            val dx = tx - e.x; val dz = tz - e.z
            val yaw = atan2(dx, dz)
            val pitch = atan2(ty - e.y, hypot(dx, dz)).coerceIn(MIN_PITCH, MAX_PITCH)
            return EyeCamera(e, yaw, pitch, base = g.rad(m), feet = g.standing(m.pos, m))
        }

        /** APP-102: looking from `m`'s eyes at the middle of `t`'s body, where the Eye view starts when `t` is the target of a Shoot ACTION. */
        fun lookingAt(g: GameState, m: ModelState, t: ModelState): EyeCamera {
            val e = eyeOf(g, m)
            val dx = Geometry.toInches(t.at.x) - e.x; val dz = Geometry.toInches(t.at.y) - e.z
            val ty = g.standing(t.pos, t) + Geometry.bodyHeight(g.baseMm(t), g.heightMm(t)) / 2
            return EyeCamera(e, atan2(dx, dz), atan2(ty - e.y, hypot(dx, dz)).coerceIn(MIN_PITCH, MAX_PITCH), base = g.rad(m), feet = g.standing(m.pos, m))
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
