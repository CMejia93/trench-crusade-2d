package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** A point or direction over the table, in inches: `x` along the columns, `y` up, `z` along the rows (cell `Pos(x, y)` spans x..x+1, z = y..y+1). */
data class V3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = V3(x * k, y * k, z * k)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length: Double get() = sqrt(this dot this)
    fun unit(): V3 = length.let { if (it == 0.0) this else V3(x / it, y / it, z / it) }
}

/** A point on the screen, in pixels from the top left. `depth` is how far in front of the camera it is (inches), for sorting. */
data class ScreenPoint(val x: Double, val y: Double, val depth: Double)

/**
 * The camera of the HD-2D table view: a fixed pitch looking down at the table from one of eight directions (eighth `turn`s 0..7, APP-20: even turns
 * look from a diagonal corner, odd turns straight along a table axis from an edge), a zoom and
 * the point of the table it centres on. Everything here is plain math in table inches, shared by the renderer (which hands the same eye, target and
 * field of view to Filament) and by the touches (a tap is turned into a ray and walked over the height grid), so what is drawn and what is tapped
 * always agree.
 */
data class TableCamera(
    val boardW: Int, val boardH: Int,
    val targetX: Double = boardW / 2.0, val targetZ: Double = boardH / 2.0,
    val turn: Int = 0,
    val zoom: Double = 1.0,
    /** Degrees added to the turn while the view swings round to a new step (animated back to 0). */
    val spinDeg: Double = 0.0,
) {
    val yaw: Double get() = Math.toRadians(45.0 + STEP_DEG * Math.floorMod(turn, STEPS) + spinDeg)
    val pitch: Double get() = Math.toRadians(PITCH_DEG)
    val fovY: Double get() = Math.toRadians(FOV_DEG)

    /** Far enough that the whole table fits at zoom 1. */
    val fitDistance: Double get() = hypot(boardW.toDouble(), boardH.toDouble()) / 2 / sin(fovY / 2) * 0.9
    val distance: Double get() = fitDistance / zoom
    val target: V3 get() = V3(targetX, 0.0, targetZ)
    val eye: V3 get() = target + V3(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch)) * distance
    val forward: V3 get() = (target - eye).unit()
    val right: V3 get() = (forward cross UP).unit()
    val up: V3 get() = right cross forward
    val near: Double get() = maxOf(0.5, distance * 0.05)
    val far: Double get() = distance * 3 + hypot(boardW.toDouble(), boardH.toDouble())

    /** Where a table point lands on a `w` x `h` pixel screen; null when it is behind the camera. */
    fun project(p: V3, w: Double, h: Double): ScreenPoint? {
        val d = p - eye
        val zc = d dot forward
        if (zc <= 1e-6) return null
        val f = 1 / tan(fovY / 2)
        val xn = (d dot right) * f / ((w / h) * zc)
        val yn = (d dot up) * f / zc
        return ScreenPoint((xn + 1) / 2 * w, (1 - yn) / 2 * h, zc)
    }

    /** The direction from the eye through the screen pixel (`sx`, `sy`). */
    fun ray(sx: Double, sy: Double, w: Double, h: Double): V3 {
        val t = tan(fovY / 2)
        val xn = sx / w * 2 - 1; val yn = 1 - sy / h * 2
        return (forward + right * (xn * t * (w / h)) + up * (yn * t)).unit()
    }

    /**
     * The cell under a tap: the first cell whose solid top (`top`, in inches, usually what a model stands on or a wall's top) the ray from the eye
     * passes below. A tall piece in front hides the cells behind it, as on screen. Null when the ray misses the table.
     */
    fun pick(sx: Double, sy: Double, w: Double, h: Double, top: (Pos) -> Double): Pos? {
        val o = eye; val d = ray(sx, sy, w, h)
        if (d.y >= 0) return null
        val step = 0.05
        var t = 0.0
        val maxT = (o.y + 2) / -d.y
        while (t <= maxT) {
            val p = o + d * t
            val c = Pos(floor(p.x).toInt(), floor(p.z).toInt())
            if (c.x in 0 until boardW && c.y in 0 until boardH && p.y <= top(c)) return c
            t += step
        }
        return null
    }

    /**
     * The table point under a finger, in inches (x across, then z down the table as [Pos.y]): where the ray from the eye first passes below the solid
     * top of a cell, settled onto that top. Used to drag a ghost base in the 3D view. Null when the ray misses the table.
     */
    fun pickPoint(sx: Double, sy: Double, w: Double, h: Double, board: Board): Pair<Double, Double>? {
        val o = eye; val d = ray(sx, sy, w, h)
        if (d.y >= 0) return null
        val step = 0.05
        var t = 0.0
        val maxT = (o.y + 2) / -d.y
        while (t <= maxT) {
            val p = o + d * t
            val c = Pos(floor(p.x).toInt(), floor(p.z).toInt())
            if (c.x in 0 until boardW && c.y in 0 until boardH) {
                val top = TableMeshes.solidTop(board, c)
                if (p.y <= top) { val k = (o.y - top) / -d.y; val q = o + d * k; return q.x.coerceIn(c.x.toDouble(), c.x + 0.999) to q.z.coerceIn(c.y.toDouble(), c.y + 0.999) }
            }
            t += step
        }
        return null
    }

    /**
     * APP-43 E1: whether the point [p] (inches; y up) is in plain view from the eye: no wall or tall piece stands between them. The last
     * [skip] inches before the point are not tested (the model's own cell and the ground at its feet). Marks drawn over a model use it, so
     * the icons over a model hidden behind a wall hide with it.
     */
    fun sees(p: V3, board: Board, skip: Double = 0.75): Boolean {
        val o = eye; val d = p - o; val len = d.length
        if (len <= skip) return true
        val u = d * (1 / len)
        var t = 0.0
        while (t < len - skip) {
            val q = o + u * t
            val c = Pos(floor(q.x).toInt(), floor(q.z).toInt())
            if (c.x in 0 until boardW && c.y in 0 until boardH && q.y < TableMeshes.solidTop(board, c)) return false
            t += 0.15
        }
        return true
    }

    /** Pick against a board: walls and tall pieces by their top, everything else by where a model would stand. */
    fun pick(sx: Double, sy: Double, w: Double, h: Double, board: Board): Pos? = pick(sx, sy, w, h) { TableMeshes.solidTop(board, it) }

    /** Moved by a finger drag of (`dx`, `dy`) pixels on a screen `h` pixels high: the table follows the finger. Kept over the table. */
    fun panned(dx: Double, dy: Double, h: Double): TableCamera {
        val perPx = 2 * distance * tan(fovY / 2) / h
        val sideways = V3(cos(yaw), 0.0, -sin(yaw))
        val away = V3(-sin(yaw), 0.0, -cos(yaw))
        val move = sideways * (-dx * perPx) + away * (dy * perPx / sin(pitch))
        return copy(targetX = (targetX + move.x).coerceIn(0.0, boardW.toDouble()), targetZ = (targetZ + move.z).coerceIn(0.0, boardH.toDouble()))
    }

    fun zoomedBy(k: Double): TableCamera = copy(zoom = (zoom * k).coerceIn(MIN_ZOOM, MAX_ZOOM))
    /** Turns [by] steps of 45°; the view starts where it was (the spin makes up the difference) and swings round as the spin goes back to 0. */
    fun turned(by: Int): TableCamera = copy(turn = Math.floorMod(turn + by, STEPS), spinDeg = spinDeg - STEP_DEG * by)
    /** APP-46: a two-finger twist turns the view freely by [deg] while the fingers are down (the spin carries it). */
    fun twisted(deg: Double): TableCamera = copy(spinDeg = spinDeg + deg)
    /** APP-46 step 2: both thumbs dragged sideways by [dx] pixels on a screen [w] pixels wide turn the view, half a turn for the whole width. */
    fun thumbed(dx: Double, w: Double): TableCamera = if (w <= 0) this else twisted(-dx / w * THUMB_TURN_DEG)
    /**
     * APP-46: when the fingers lift, the nearest 45° step: a twist under 12° goes back, anything more turns at least one step. The view stays where
     * it is (the spin makes up the difference) and swings to the step as the spin goes back to 0.
     */
    fun settled(): TableCamera {
        val s = spinDeg
        val k = if (Math.abs(s) < TWIST_MIN_DEG) 0 else Math.signum(s).toInt() * maxOf(1, Math.round(Math.abs(s) / STEP_DEG).toInt())
        return turned(k)
    }
    /** Back to the first view (turn 0) the shorter way round. */
    fun home(): TableCamera = turned(Math.floorMod(-turn + STEPS / 2, STEPS) - STEPS / 2)
    /**
     * The camera that shows [shot] on a [w] x [h] screen (APP-32): centred on it, the turn kept, zoomed in as far as the box's corners (on the
     * ground and [FRAME_HEIGHT] up, for the standees) stay inside the screen with a margin; found by bisection, as perspective has no simple closed form.
     */
    fun framing(shot: Shot, w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE): TableCamera {
        if (shot.points.isNotEmpty()) return fitting(shot, w, h, insets.free(w, h))
        val base = copy(targetX = shot.cx.coerceIn(0.0, boardW.toDouble()), targetZ = shot.cz.coerceIn(0.0, boardH.toDouble()), spinDeg = 0.0)
        val corners = listOf(-1.0, 1.0).flatMap { sx -> listOf(-1.0, 1.0).flatMap { sz -> listOf(0.0, FRAME_HEIGHT).map { y -> V3(shot.cx + sx * shot.halfW, y, shot.cz + sz * shot.halfH) } } }
        // APP-49: the box goes in the part of the view the HUD leaves free, centred there (the camera is panned by the free centre's offset)
        val free = insets.free(w, h)
        val mx = free.width * 0.06; val my = free.height * 0.06
        val dx = (free.left + free.right) / 2 - w / 2; val dy = (free.top + free.bottom) / 2 - h / 2
        fun at(z: Double): TableCamera = base.copy(zoom = z).let { if (dx == 0.0 && dy == 0.0) it else it.panned(dx, dy, h) }
        fun fits(z: Double): Boolean { val c = at(z); return corners.all { p -> c.project(p, w, h)?.let { it.x in (free.left + mx)..(free.right - mx) && it.y in (free.top + my)..(free.bottom - my) } == true } }
        return closest(::at, ::fits)
    }
    /** The camera [at] the highest zoom that [fits], found by bisection, with this view's own spin. */
    private fun closest(at: (Double) -> TableCamera, fits: (Double) -> Boolean): TableCamera {
        if (fits(MAX_ZOOM)) return at(MAX_ZOOM).copy(spinDeg = spinDeg)
        if (!fits(MIN_ZOOM)) return at(MIN_ZOOM).copy(spinDeg = spinDeg)
        var lo = MIN_ZOOM; var hi = MAX_ZOOM
        repeat(14) { val mid = (lo + hi) / 2; if (fits(mid)) lo = mid else hi = mid }
        return at(lo).copy(spinDeg = spinDeg)
    }
    /**
     * APP-141: [framing] of a shot with [Shot.points]: as close as their bases' rims, on the ground and at the models' heads, stay inside the [free]
     * part of the screen less [POINT_MARGIN], with what they cover on screen centred there. It follows the view's turn, as no box is fitted.
     */
    private fun fitting(shot: Shot, w: Double, h: Double, free: ScreenRect): TableCamera {
        val rim = shot.points.flatMap { p -> (0 until 8).flatMap { i ->
            val a = Math.PI * i / 4
            listOf(p.y, p.y + p.h).map { y -> V3(p.x + p.r * sin(a), y, p.z + p.r * cos(a)) }
        } }
        val flat = shot.flat()
        val base = copy(spinDeg = 0.0).centredOn(flat.cx, flat.cz)
        fun seen(c: TableCamera): ScreenRect? {
            val s = rim.map { c.project(it, w, h) ?: return null }
            return ScreenRect(s.minOf { it.x }, s.minOf { it.y }, s.maxOf { it.x }, s.maxOf { it.y })
        }
        val cx = (free.left + free.right) / 2; val cy = (free.top + free.bottom) / 2
        fun at(z: Double): TableCamera {
            var c = base.copy(zoom = z)
            // a pan is exact only for what lies on the target's own plane: a few steps settle it
            repeat(4) { val s = seen(c) ?: return c; c = c.panned(cx - (s.left + s.right) / 2, cy - (s.top + s.bottom) / 2, h) }
            return c
        }
        val mx = free.width * POINT_MARGIN; val my = free.height * POINT_MARGIN
        return closest(::at) { z -> seen(at(z))?.let { it.left >= free.left + mx && it.right <= free.right - mx && it.top >= free.top + my && it.bottom <= free.bottom - my } == true }
    }
    fun centredOn(x: Double, z: Double): TableCamera = copy(targetX = x.coerceIn(0.0, boardW.toDouble()), targetZ = z.coerceIn(0.0, boardH.toDouble()))

    companion object {
        val UP = V3(0.0, 1.0, 0.0)
        /** How steeply the camera looks down: low enough to see the sides of walls and models standing up, high enough to see over cover. */
        const val PITCH_DEG = 42.0
        /** A narrow lens flattens the perspective towards the isometric look. */
        const val FOV_DEG = 30.0
        const val MIN_ZOOM = 1.0
        const val MAX_ZOOM = 5.0
        /** How high above the ground a framed box reaches (a standee's head), inches. */
        const val FRAME_HEIGHT = 2.0
        /** APP-141: the part of the free screen kept clear on each side of the models a shot's points frame. */
        const val POINT_MARGIN = 0.04
        /** The view turns in eighths (APP-20). */
        const val STEPS = 8
        const val STEP_DEG = 360.0 / STEPS
        /** The smallest twist that turns the view (APP-46): less goes back, so a pinch to zoom does not turn it by accident. */
        const val TWIST_MIN_DEG = 12.0
        /** Degrees the table turns for a two-thumb drag across the whole screen. */
        const val THUMB_TURN_DEG = 180.0
        /**
         * APP-46 step 2: two touches at ([ax], [ay]) and ([bx], [by]) are two thumbs holding the phone: one in the left third and one in the right third of the
         * [w] x [h] screen, both in its lower half. Their sideways drag turns the table; two fingers anywhere else pan it.
         */
        fun thumbGrip(ax: Double, ay: Double, bx: Double, by: Double, w: Double, h: Double): Boolean =
            minOf(ax, bx) < w / 3 && maxOf(ax, bx) > w * 2 / 3 && ay > h / 2 && by > h / 2
    }
}
