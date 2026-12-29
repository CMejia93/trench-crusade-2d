package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import tc.engine.sim.batteryGap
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
 * negative [base] looks over none. APP-250: [over] are the cells whose obstacle hides the target looked at although the rules see it ([Sight.Showing.over]).
 */
data class EyeCamera(val eye: V3, val yaw: Double, val pitch: Double, val fovDeg: Double = FOV_DEG, val base: Double = -1.0, val feet: Double = 0.0, val over: Set<Pos> = emptySet(), /** APP-257: the lines to the aimed target's body, when there is one. */ val lines: EyeLines? = null) {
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

    /**
     * APP-222: turned by a finger dragged (`dx`, `dy`) pixels on a screen `width` wide: the view looks where the finger goes. A whole screen width turns
     * 80 degrees at the widest view, less when zoomed in ([turnScale]).
     */
    fun dragged(dx: Double, dy: Double, width: Double): EyeCamera {
        val k = Math.toRadians(DRAG_DEG) / width * turnScale
        return turned(-dx * k, -dy * k)
    }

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
     * APP-204: the cells the Eye view draws without their obstacle, so the picture shows what is seen over it ([Sight.lookedOver]), and [over]. A piece that one of
     * [others] (the other models' pictures) stands on stays, or that model would hang in the air.
     */
    fun leftOut(board: Board, others: List<Standee>): Set<Pos> {
        return (Sight.lookedOver(board, eye.x, eye.z, eye.y, base, feet) + over).filterTo(LinkedHashSet()) { p ->
            others.none { s ->
                val dx = s.foot.x - s.foot.x.coerceIn(p.x.toDouble(), p.x + 1.0); val dz = s.foot.z - s.foot.z.coerceIn(p.y.toDouble(), p.y + 1.0)
                abs(s.foot.y - board.heightAt(p)) < 1e-6 && hypot(dx, dz) < s.width / 2
            }
        }
    }

    /** APP-250: the same view from `m`'s eyes with `t` as the target ([over]); with none, every piece `m` does not look over itself is drawn. */
    fun aimedAt(g: GameState, m: ModelState, t: ModelState?): EyeCamera {
        return aimedAt(g.board, Stand.of(g, m), t?.let { Stand.of(g, it) })
    }

    /** APP-271: the same for the eyes of `m` with `t` as the target, from what the screen shows ([models]), so that it can be asked while the game goes on. */
    fun aimedAt(m: ModelView, t: ModelView?, models: List<ModelView>, board: Board): EyeCamera = aimedAt(board, Stand.of(m, models, board), t?.let { Stand.of(it, models, board) })

    /** APP-271: the same view from the eyes of `m` where it stands now. */
    fun from(m: ModelView, models: List<ModelView>, board: Board): EyeCamera = Stand.of(m, models, board).let { copy(eye = it.eye, base = it.radius, feet = it.feet) }

    private fun aimedAt(board: Board, m: Stand, t: Stand?): EyeCamera {
        val s = t?.let { showing(board, m, it) }; return copy(over = s?.over ?: emptySet(), lines = s?.let { linesTo(m, t, it) })
    }

    /** APP-257: the same view with the target of `aimed` ([aimedAt]). */
    fun withTarget(aimed: EyeCamera): EyeCamera = copy(over = aimed.over, lines = aimed.lines)


    /** What the crosshair (or a ray through a pixel) meets first. */
    fun hit(board: Board): Hit = hit(board, forward)

    /**
     * What a ray from the eye along `dir` meets first, walking the cells it crosses as [Sight] does: a wall or smoke cell, or the side of a cell
     * rising above the ray, or a solid part of terrain in its way ([tc.engine.sim.SolidParts], SIM-70), stops it ([Hit.Blocked], not a point to aim at); the ray coming down onto a cell's top (within 1mm, [Sight.POINT])
     * lands there ([Hit.Point]); a ray that leaves the table or never comes down meets nothing (null cell, [Hit.Sky]), and neither does one
     * that gets `within` inches along without meeting anything. APP-250: the obstacles on the cells of `without` are not there.
     */
    fun hit(board: Board, dir: V3, within: Double = Double.POSITIVE_INFINITY, without: Set<Pos> = emptySet()): Hit {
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
            // SIM-70: so does a solid part over the cell, where it is met before the ground or a deck's planks
            val part = if (s1 <= s0) -1.0 else board.solidParts?.meets(cz * board.width + cx, eye.x, eye.z, eye.y, eye.x + d.x * s1, eye.z + d.z * s1, eye.y + d.y * s1, s0 / s1, 1.0, ends = false)?.let { it * s1 } ?: -1.0
            // SIM-68: a landmark stops the ray where it meets its shape, and no point on its cells can be aimed at
            val landmark = board.landmark(cz * board.width + cx)
            if (!first && ((board.at(c) == Terrain.WALL && landmark == null) || (board.hasSmoke && board.isSmoke(c)))) return Hit.Blocked(c)
            if (!first && landmark != null) {
                val s = landmark.meets(eye.x, eye.z, eye.y, eye.x + d.x * s1, eye.z + d.z * s1, eye.y + d.y * s1, s0 / s1, 1.0) * s1
                if (s >= 0) return if (s > within) Hit.Sky else Hit.Blocked(c)
            }
            fun met(k: Double) = part >= 0 && part < k
            fun point(k: Double): Hit = if (minOf(k, if (met(k)) part else k) > within) Hit.Sky else if (landmark != null || met(k)) Hit.Blocked(c) else Hit.Point(c, eye.x + d.x * k, eye.z + d.z * k)
            val low = c in without || !first && Sight.looksOver(board, c, eye.x, eye.z, eye.y, base, feet)
            // SIM-69: an obstacle with a shape stops the ray where it meets it, but for one that comes down on its top: that is the point on its cell
            val shape = if (board.filled(cz * board.width + cx)) null else board.obstacleShapes.on(cz * board.width + cx)
            if (shape != null && !first && s1 > s0) {
                val over = Sight.top(board, c) + Sight.POINT; val k = if (low || board.obstacleAt(c) == 0 || d.y >= 0 || y0 < over - 1e-9 || y1 > over + 1e-9) -1.0 else ((over - eye.y) / d.y).coerceIn(s0, s1)
                val meets = shape.first(eye.x, eye.z, eye.y, eye.x + d.x * s1, eye.z + d.z * s1, eye.y + d.y * s1, s0 / s1, 1.0, { it.firm || it.at !in without && !Sight.looksOver(board, it.at, eye.x, eye.z, eye.y, base, feet) }) * s1
                if (k >= 0 && (meets < 0 || k <= meets) && (eye.x + d.x * k to eye.z + d.z * k).let { (x, z) -> hypot(x - cx - 0.5, z - cz - 0.5) < 0.02 || shape.under(x, z) }) return point(k)
                if (meets >= 0 && (part < 0 || meets <= part) && y0 >= board.groundAt(c) - 1e-9 && !(d.y < 0 && (board.groundAt(c) + Sight.POINT - eye.y) / d.y < meets)) return if (meets > within) Hit.Sky else Hit.Blocked(c)
            }
            val top = (if (low || shape != null) board.groundAt(c) else Sight.top(board, c)).toDouble()
            // MOVE-17: a deck over this cell: its planks from above, its edge or underside from anywhere else
            val deck = board.deckOver(c)
            if (deck != null) {
                val up = c.copy(up = 1); val under = deck.low
                val on = board.obstacleShapes.deck(cz * board.width + cx); val bare = up in without || Sight.looksOver(board, up, eye.x, eye.z, eye.y, base, feet)
                if (on != null && s1 > s0) {
                    val over = deck.h + deck.ob + Sight.POINT; val k = if (bare || deck.ob == 0 || d.y >= 0 || y0 < over - 1e-9 || y1 > over + 1e-9) -1.0 else ((over - eye.y) / d.y).coerceIn(s0, s1)
                    val meets = on.first(eye.x, eye.z, eye.y, eye.x + d.x * s1, eye.z + d.z * s1, eye.y + d.y * s1, s0 / s1, 1.0, { it.firm || it.at !in without && !Sight.looksOver(board, it.at, eye.x, eye.z, eye.y, base, feet) }) * s1
                    if (k >= 0 && (meets < 0 || k <= meets) && !met(k) && (eye.x + d.x * k to eye.z + d.z * k).let { (x, z) -> hypot(x - cx - 0.5, z - cz - 0.5) < 0.02 || on.under(x, z) }) return if (k > within) Hit.Sky else Hit.Point(up, eye.x + d.x * k, eye.z + d.z * k)
                    if (meets >= 0) return if (meets > within) Hit.Sky else Hit.Blocked(up)
                }
                val roof = (if (bare || on != null) deck.h else deck.h + deck.ob).toDouble()
                if (y0 >= roof - 1e-9 && y1 <= roof + Sight.POINT + 1e-9 && d.y < 0) {
                    val k = (((roof + Sight.POINT) - eye.y) / d.y).coerceIn(s0, s1)
                    return if (met(k)) (if (part > within) Hit.Sky else Hit.Blocked(c)) else if (k > within) Hit.Sky else Hit.Point(up, eye.x + d.x * k, eye.z + d.z * k)
                }
                if (!first && minOf(y0, y1) < roof - 1e-9 && maxOf(y0, y1) > under + 1e-9) return Hit.Blocked(up)
                if (first && y0 < under && y1 > under + 1e-9) return Hit.Blocked(up)
            }
            if (!first && y0 < top - 1e-9) return Hit.Blocked(c)        // the side of a cell higher than the ray
            if (minOf(y0, y1) <= top + Sight.POINT + 1e-9 && d.y < 0) {
                // comes down onto this cell's top: where it is 1mm above the top
                val s = ((top + Sight.POINT) - eye.y) / d.y
                return point(s.coerceIn(s0, s1))
            }
            if (!first && d.y >= 0 && y0 <= top + Sight.POINT + 1e-9 && y1 >= top + Sight.POINT - 1e-9) {
                // level or rising onto higher ground: it passes the 1mm point over this cell's top, which is what Line of Sight asks for
                val k = if (d.y < 1e-12) (s0 + s1) / 2 else (((top + Sight.POINT) - eye.y) / d.y).coerceIn(s0, s1)
                return point(k)
            }
            if (part >= 0) return if (part > within) Hit.Sky else Hit.Blocked(c)
            first = false
            // a tie (the ray goes through a corner) steps across the rows first, as [Sight.blocker] does
            if (tmx < tmz - 1e-9) { cx += sx; s0 = tmx; tmx += tdx } else { cz += sz; s0 = tmz; tmz += tdz }
        }
        return Hit.Sky
    }

    /**
     * APP-102: the model whose picture is under the screen point, for choosing the target of a Shoot ACTION from the Eye view: the nearest one
     * the point is on, else the nearest within `pad` pixels (a far model is smaller than a fingertip). A picture behind a wall, smoke or higher
     * ground at that spot is not picked: those aim at nothing. What [over] leaves out of the picture hides none.
     */
    fun pick(board: Board, sx: Double, sy: Double, w: Double, h: Double, standees: List<Standee>, pad: Double = 0.0): Standee? {
        class Seen(val s: Standee, val on: Boolean, val depth: Double, val x: Double, val y: Double)
        return standees.mapNotNull { s ->
            val p = picture(s, w, h) ?: return@mapNotNull null
            if (sx !in p.x0 - pad..p.x1 + pad || sy !in p.y0 - pad..p.y1 + pad) return@mapNotNull null
            // the point of the picture that is asked for, off its very foot, where the ground itself would be met first
            Seen(s, p.has(sx, sy), p.depth, sx.coerceIn(p.x0, p.x1), sy.coerceIn(p.y0, p.y1 - FOOT * (p.y1 - p.y0)))
        }.sortedWith(compareBy({ !it.on }, { it.depth })).firstOrNull { reaches(board, it.s, it.x, it.y, w, h) }?.s
    }

    /** Whether nothing stands between the eye and the picture of [s] at the screen point ([sx], [sy]) on it. */
    private fun reaches(board: Board, s: Standee, sx: Double, sy: Double, w: Double, h: Double): Boolean {
        val flat = V3(sin(yaw), 0.0, cos(yaw)); val dir = ray(sx, sy, w, h); val facing = dir dot flat
        // the picture stands upright facing the eye: how far along the ray it is, less half its base
        return facing > 1e-6 && hit(board, dir, ((s.foot - eye) dot flat) / facing - s.width / 2, over) is Hit.Sky
    }

    /** APP-271: the nearest of [standees] whose picture the middle of the screen is on, of those that [seen] says the rules see or that nothing hides there. */
    internal fun underMiddle(board: Board, standees: List<Standee>, seen: (Int) -> Boolean): Standee? =
        standees.mapNotNull { s -> picture(s, 1.0, 1.0)?.takeIf { it.has(0.5, 0.5) }?.let { s to it } }.sortedBy { it.second.depth }
            .firstOrNull { (s, p) -> seen(s.id) || reaches(board, s, 0.5, minOf(0.5, p.y1 - FOOT * (p.y1 - p.y0)), 1.0, 1.0) }?.first

    /** Where a model's picture lands on the screen, and how far from the eye it is. */
    private class Picture(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val depth: Double) {
        fun has(sx: Double, sy: Double) = sx in x0..x1 && sy in y0..y1
    }

    /** The [Picture] of `s` on a `w` x `h` screen; null when part of it is behind the eye. */
    private fun picture(s: Standee, w: Double, h: Double): Picture? {
        val half = right * (s.width / 2)
        val bl = project(s.foot - half, w, h) ?: return null
        val br = project(s.foot + half, w, h) ?: return null
        val top = project(s.foot + TableCamera.UP * s.height, w, h) ?: return null
        val y1 = maxOf(bl.y, br.y)
        return if (y1 <= top.y) null else Picture(minOf(bl.x, br.x), top.y, maxOf(bl.x, br.x), y1, bl.depth)
    }

    /**
     * APP-203: what is under the crosshair for `m`, whose eyes these are: the nearest model `m` sees whose picture (one of `standees`) the middle of the
     * screen is on, even where the part in the middle is hidden; else the ground there ([hit]); null on a wall, smoke or the sky. The distance is the one
     * a shot is measured by: base to base, from the gun battery's base for a weapon of `guns` that is one, or from `m`'s base to the point. `guns` are the
     * weapons that count: the first that reaches is told, else the one with the longest range. The middle is the same on every screen size.
     */
    fun aim(g: GameState, m: ModelState, standees: List<Standee>, guns: List<WeaponRange> = emptyList()): Aim? {
        val under = standees.mapNotNull { s -> picture(s, 1.0, 1.0)?.takeIf { s.id != m.id && it.has(0.5, 0.5) }?.let { s.id to it.depth } }.sortedBy { it.second }
        val t = under.firstNotNullOfOrNull { (id, _) -> g.models.firstOrNull { it.id == id && it.alive && it.pos.x >= 0 && g.sees(m, it) } }
        val cell = t?.pos ?: (hit(g.board) as? Hit.Point)?.cell ?: return null
        fun gap(gun: WeaponRange?): Double = if (t == null) g.toPoint(m, cell)
            else gun?.battery?.let { c -> g.batteries.firstOrNull { it.placed && it.centre == c } }?.let { g.batteryGap(it, t) } ?: g.apart(m, t)
        val gun = guns.firstOrNull { gap(it) <= it.range + Geometry.EPS } ?: guns.maxByOrNull { it.range }
        return Aim(t?.id, cell, t != null || g.seesPoint(m, cell), gap(gun), gun?.range)
    }

    /** APP-203: what the crosshair is on ([aim]): the model [model], or the point on [cell] when it is null; whether it is in Line of Sight ([seen]), how far it is and the weapon's [range] (null: none counts). */
    data class Aim(val model: Int?, val cell: Pos, val seen: Boolean, val inches: Double, val range: Int?) {
        /** In Line of Sight, but farther than the weapon reaches. */
        val beyond: Boolean get() = seen && range != null && inches > range + Geometry.EPS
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
        /** APP-222: how far a drag across the whole screen width turns the view, at the widest. */
        private const val DRAG_DEG = 80.0
        /** APP-165: the narrowest field of view, zoomed in 5x. */
        const val MIN_FOV_DEG = 12.0
        val MIN_PITCH = Math.toRadians(-60.0)
        val MAX_PITCH = Math.toRadians(30.0)
        /** The near plane (inches): close enough not to clip the model's own base edge. */
        const val NEAR = 0.05
        /** The lowest part of a picture, as a share of its height, that [pick] does not look through to: the ground just before it is in the way. */
        private const val FOOT = 0.15

        /** The eyes of `m` where it stands: the point [GameState.seesPoint] looks from. */
        fun eyeOf(g: GameState, m: ModelState): V3 = Stand.of(g, m).eye

        /**
         * APP-271: looking from the eyes of `m`, whoever's it is, at `towards`, or with none at its nearest enemy by its own side (a model on nobody's side is one to
         * all), else at the middle of the table. From what the screen shows, never the game's own state.
         */
        fun of(m: ModelView, models: List<ModelView>, board: Board, towards: ModelView? = null): EyeCamera {
            val me = Stand.of(m, models, board)
            val to = towards ?: models.filter { it.id != m.id && (it.neutral || m.neutral || it.mine != m.mine) && it.onTable(board) }.minByOrNull { hypot((it.atX - m.atX).toDouble(), (it.atY - m.atY).toDouble()) }
            return if (to != null) lookingAt(board, me, Stand.of(to, models, board)) else lookingAt(board, me, Pos(board.width / 2, board.height / 2))
        }

        /** Looking from `m`'s eyes at the 1mm point on the centre of cell `p`. */
        fun lookingAt(g: GameState, m: ModelState, p: Pos): EyeCamera = lookingAt(g.board, Stand.of(g, m), p)

        private fun lookingAt(board: Board, m: Stand, p: Pos): EyeCamera {
            val e = m.eye
            val tx = p.x + 0.5; val tz = p.y + 0.5; val ty = (if (board.inBounds(p)) board.heightAt(p) else 0) + Sight.POINT
            val dx = tx - e.x; val dz = tz - e.z
            val yaw = atan2(dx, dz)
            val pitch = atan2(ty - e.y, hypot(dx, dz)).coerceIn(MIN_PITCH, MAX_PITCH)
            return EyeCamera(e, yaw, pitch, base = m.radius, feet = m.feet)
        }

        /**
         * APP-102: looking from `m`'s eyes at the middle of `t`'s body, where the Eye view starts when `t` is the target of a Shoot ACTION. APP-250: when the
         * middle is hidden, at the part nearest to it that is seen.
         */
        fun lookingAt(g: GameState, m: ModelState, t: ModelState): EyeCamera = lookingAt(g.board, Stand.of(g, m), Stand.of(g, t))

        private fun lookingAt(board: Board, m: Stand, t: Stand): EyeCamera {
            val e = m.eye
            val feet = m.feet; val foot = t.feet; val tall = t.tall; val r = t.radius
            val x = Geometry.toInches(t.at.x); val z = Geometry.toInches(t.at.y); val len = hypot(x - e.x, z - e.z)
            val s = showing(board, m, t)
            val open = Sight.blocker(board, e.x, e.z, e.y, x, z, foot + tall / 2, base = m.radius, feet = feet, without = s.over) < 0
            val at = if (open) null else s.points.minByOrNull { hypot((it.up - 0.5) * tall, it.across * r) }
            val side = if (at == null || len < 1e-9) 0.0 else at.across * r / len
            val dx = x - e.x - (z - e.z) * side; val dz = z - e.z + (x - e.x) * side; val ty = foot + tall * (at?.up ?: 0.5)
            return EyeCamera(e, atan2(dx, dz), atan2(ty - e.y, hypot(dx, dz)).coerceIn(MIN_PITCH, MAX_PITCH), base = m.radius, feet = feet, over = s.over, lines = linesTo(m, t, s))
        }

        /** The points of `t`'s body that Line of Sight asks for ([Sight.BODY]), and those that `s` says are seen. */
        internal fun linesTo(m: Stand, t: Stand, s: Sight.Showing): EyeLines {
            val e = m.eye; val x = Geometry.toInches(t.at.x); val z = Geometry.toInches(t.at.y); val dx = x - e.x; val dz = z - e.z; val len = hypot(dx, dz)
            val nx = if (len < 1e-9) 1.0 else -dz / len; val nz = if (len < 1e-9) 0.0 else dx / len
            val r = t.radius; val foot = t.feet; val tall = t.tall
            return EyeLines(e, Sight.BODY.map { V3(x + nx * it.across * r, foot + tall * it.up, z + nz * it.across * r) }, Sight.BODY.indices.filterTo(LinkedHashSet()) { Sight.BODY[it] in s.points })
        }

        internal fun showing(board: Board, m: Stand, t: Stand): Sight.Showing = Sight.showing(board, m.at, m.feet, m.mm, t.at, t.feet, t.mm, m.hm, t.hm)

        /** Where the Eye view starts: the chosen target, else the nearest enemy, else the middle of the table. */
        fun start(g: GameState, m: ModelState, target: Pos? = null): EyeCamera {
            val p = target ?: g.models.filter { it.side != m.side && it.alive && g.board.inBounds(it.pos) }
                .minByOrNull { (it.pos.x - m.pos.x) * (it.pos.x - m.pos.x) + (it.pos.y - m.pos.y) * (it.pos.y - m.pos.y) }?.pos
                ?: Pos(g.board.width / 2, g.board.height / 2)
            return lookingAt(g, m, p)
        }
    }
}
