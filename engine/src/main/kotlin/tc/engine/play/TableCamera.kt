package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import tc.engine.platform.Math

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
 * The camera of the HD-2D table view: a fixed pitch looking down at the table from one of sixteen directions (`turn`s 0..15 of 22.5°, APP-97: turns 0, 4,
 * 8 and 12 look from a diagonal corner, 2, 6, 10 and 14 straight along a table axis from an edge), a zoom and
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
     * passes below. A tall piece in front hides the cells behind it, as on screen. Null when the ray misses the table. [low]: the lowest surface to
     * look for (SCENARIOS-10: the slab's bottom, below the floor of a dug trench).
     */
    fun pick(sx: Double, sy: Double, w: Double, h: Double, low: Double = TableMeshes.BASE, top: (Pos) -> Double): Pos? {
        val o = eye; val d = ray(sx, sy, w, h)
        if (d.y >= 0) return null
        val step = 0.05
        var t = 0.0
        val maxT = (o.y - low + 0.5) / -d.y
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
    fun pickPoint(sx: Double, sy: Double, w: Double, h: Double, board: Board): Pair<Double, Double>? = pickSpot(sx, sy, w, h, board, HeightCut.ground(board))?.let { it.x to it.z }

    /** MOVE-17: a point on the table under a finger, and the level it lies on. APP-246: [slice]: what is there goes on above the ceiling, and the point lies on the slice. */
    class Spot(val x: Double, val z: Double, val up: Int, val slice: Boolean = false) { val cell: Pos get() = Pos(floor(x).toInt(), floor(z).toInt(), up) }

    /** [pickPoint] with its level: a deck that shows with [cut] stops the ray, on its top; a ray that comes in under one goes on to the ground. What the cut leaves out stops nothing. */
    fun pickSpot(sx: Double, sy: Double, w: Double, h: Double, board: Board, cut: HeightCut = HeightCut.NONE): Spot? {
        val o = eye; val d = ray(sx, sy, w, h)
        if (d.y >= 0) return null
        val step = 0.05
        var t = 0.0
        val maxT = (o.y - TableMeshes.slabBottom(board) + 0.5) / -d.y
        while (t <= maxT) {
            val p = o + d * t
            val c = Pos(floor(p.x).toInt(), floor(p.z).toInt())
            if (c.x in 0 until boardW && c.y in 0 until boardH) {
                val top = cut.top(board, c)
                fun on(y: Double, up: Int): Spot { val k = (o.y - y) / -d.y; val q = o + d * k; return Spot(q.x.coerceIn(c.x.toDouble(), c.x + 0.999), q.z.coerceIn(c.y.toDouble(), c.y + 0.999), up, cut.isCut(board, c.copy(up = up))) }
                val deck = if (cut.deckShown(board, c)) board.deckOver(c) else null
                val planks = if (deck == null) 0.0 else cut.top(board, c.copy(up = 1))
                if (deck != null && p.y <= planks && p.y > deck.low - step) return on(planks, 1)
                if (p.y <= top) return on(top, 0)
            }
            t += step
        }
        return null
    }

    /**
     * APP-43 E1: whether the point [p] (inches; y up) is in plain view from the eye: no wall or tall piece stands between them. The last
     * [skip] inches before the point are not tested (the model's own cell and the ground at its feet). Marks drawn over a model use it, so
     * the icons over a model hidden behind a wall hide with it. APP-246: what [cut] leaves out hides nothing.
     */
    fun sees(p: V3, board: Board, skip: Double = 0.75, cut: HeightCut = HeightCut.NONE): Boolean {
        val o = eye; val d = p - o; val len = d.length
        if (len <= skip) return true
        val u = d * (1 / len)
        var t = 0.0
        while (t < len - skip) {
            val q = o + u * t
            val c = Pos(floor(q.x).toInt(), floor(q.z).toInt())
            if (c.x in 0 until boardW && c.y in 0 until boardH && q.y < cut.top(board, c)) return false
            t += 0.15
        }
        return true
    }

    /** Pick against a board: walls and tall pieces by their top, everything else by where a model would stand. */
    fun pick(sx: Double, sy: Double, w: Double, h: Double, board: Board): Pos? = pick(sx, sy, w, h, TableMeshes.slabBottom(board)) { TableMeshes.solidTop(board, it) }

    /** Moved by a finger drag of (`dx`, `dy`) pixels on a screen `h` pixels high: the table follows the finger. Kept over the table. */
    fun panned(dx: Double, dy: Double, h: Double): TableCamera {
        val perPx = 2 * distance * tan(fovY / 2) / h
        val sideways = V3(cos(yaw), 0.0, -sin(yaw))
        val away = V3(-sin(yaw), 0.0, -cos(yaw))
        val move = sideways * (-dx * perPx) + away * (dy * perPx / sin(pitch))
        return copy(targetX = (targetX + move.x).coerceIn(0.0, boardW.toDouble()), targetZ = (targetZ + move.z).coerceIn(0.0, boardH.toDouble()))
    }

    fun zoomedBy(k: Double): TableCamera = copy(zoom = (zoom * k).coerceIn(MIN_ZOOM, MAX_ZOOM))
    /** APP-275: [zoomedBy] round the pixel ([sx], [sy]) of a [w] x [h] screen: the ground under it stays under it. Kept over the table, as [panned] is. */
    fun zoomedAt(k: Double, sx: Double, sy: Double, w: Double, h: Double): TableCamera {
        val to = zoomedBy(k)
        // the ray keeps its direction, so where it meets the ground is as far from the target as the eye is, in proportion
        val d = ray(sx, sy, w, h); val off = (eye + d * (eye.y / -d.y) - target) * (1 - to.distance / distance)
        return to.centredOn(targetX + off.x, targetZ + off.z)
    }
    /** Turns [by] steps of 22.5°; the view starts where it was (the spin makes up the difference) and swings round as the spin goes back to 0. */
    fun turned(by: Int): TableCamera = copy(turn = Math.floorMod(turn + by, STEPS), spinDeg = spinDeg - STEP_DEG * by)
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
        return closest(at = ::at, fits = ::fits)
    }
    /** The camera [at] the highest zoom, up to [most], that [fits], found by bisection, with this view's own spin. */
    private fun closest(most: Double = MAX_ZOOM, at: (Double) -> TableCamera, fits: (Double) -> Boolean): TableCamera {
        if (fits(most)) return at(most).copy(spinDeg = spinDeg)
        if (!fits(MIN_ZOOM)) return at(MIN_ZOOM).copy(spinDeg = spinDeg)
        var lo = MIN_ZOOM; var hi = most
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
        return closest(at = ::at) { z -> seen(at(z))?.let { it.left >= free.left + mx && it.right <= free.right - mx && it.top >= free.top + my && it.bottom <= free.bottom - my } == true }
    }
    /**
     * APP-95: the deployment view on a [w] x [h] screen: from behind your Deployment Zone ([depth] inches deep along the table's left edge, or the right one
     * when not [left]), facing the opponent's. The zone lies along the bottom of the part of the screen the HUD leaves free, halfway between the whole
     * table and the closest zoom, or farther when the zone's whole length does not fit at that.
     */
    fun deployment(left: Boolean, depth: Int, w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE): TableCamera {
        val back = if (left) 0.0 else boardW.toDouble(); val front = if (left) depth.toDouble() else boardW - depth.toDouble()
        val free = insets.free(w, h); val mx = free.width * POINT_MARGIN; val my = free.height * POINT_MARGIN
        // the eye stands off the target along (sin yaw, cos yaw): towards -x behind the left zone, +x behind the right one
        val base = copy(turn = Math.round(((if (left) 270.0 else 90.0) - 45.0) / STEP_DEG).toInt(), spinDeg = 0.0).centredOn((back + front) / 2, boardH / 2.0)
        val edge = V3(back, 0.0, boardH / 2.0)
        fun at(z: Double): TableCamera {
            var c = base.copy(zoom = z)
            // a pan is exact only for what lies in the middle of the view: a few steps settle it
            repeat(6) { val s = c.project(edge, w, h) ?: return c; c = c.panned((free.left + free.right) / 2 - s.x, free.bottom - my - s.y, h) }
            return c
        }
        val corners = listOf(back, front).flatMap { x -> listOf(0.0, boardH.toDouble()).map { V3(x, 0.0, it) } }
        return closest((MIN_ZOOM + MAX_ZOOM) / 2, ::at) { z -> at(z).let { c -> corners.all { p -> c.project(p, w, h)?.let { it.x in (free.left + mx)..(free.right - mx) } == true } } }.copy(spinDeg = 0.0)
    }
    /** The steps from this view's turn to [to], the shorter way round. */
    fun stepsTo(to: Int): Int = Math.floorMod(to - turn + STEPS / 2, STEPS) - STEPS / 2
    /** APP-101: this view, its zoom and turn kept, moved so that the table point ([x], [z]) is in the middle of the part of a [w] x [h] screen the HUD leaves free. */
    fun centring(x: Double, z: Double, w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE): TableCamera {
        val free = insets.free(w, h)
        return copy(spinDeg = 0.0).centredOn(x, z).panned((free.left + free.right) / 2 - w / 2, (free.top + free.bottom) / 2 - h / 2, h).copy(spinDeg = spinDeg)
    }
    /**
     * APP-237: this view, its zoom and turn kept, moved so that the table point ([x], [z]) is drawn exactly in the middle of the part of a [w] x [h] screen the
     * HUD leaves free. Unlike [centring] the middle of the view may lie off the table, so a model in a corner stays where it is while the view turns.
     */
    fun standing(x: Double, z: Double, w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE): TableCamera {
        val free = insets.free(w, h)
        val on = copy(targetX = x, targetZ = z)
        // where the free middle meets the ground when the view looks straight at the point: the view moves by the difference
        val eye = on.eye; val d = on.ray((free.left + free.right) / 2, (free.top + free.bottom) / 2, w, h)
        val hit = eye + d * (eye.y / -d.y)
        return copy(targetX = 2 * x - hit.x, targetZ = 2 * z - hit.z)
    }
    /** APP-194: this view's zoom, or the closest one at which a unit and [CameraDirector.AROUND] inches round it still fit the part of the screen the HUD leaves free. */
    fun followZoom(w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE): Double =
        minOf(zoom, framing(Shot(boardW / 2.0, boardH / 2.0, CameraDirector.AROUND, CameraDirector.AROUND, 0), w, h, insets).zoom)
    /** APP-194: the view [k] of the way (0..1) from this one to [standing] on the table point ([x], [z]) at [toZoom]; the turn is this view's own. */
    fun following(x: Double, z: Double, toZoom: Double, k: Double, w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE): TableCamera {
        val to = copy(zoom = toZoom).standing(x, z, w, h, insets)
        if (k >= 1) return to
        return copy(targetX = targetX + (to.targetX - targetX) * k, targetZ = targetZ + (to.targetZ - targetZ) * k, zoom = zoom * (toZoom / zoom).pow(k))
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
        /** The view turns in sixteenths (APP-97; eighths before, APP-20). */
        const val STEPS = 16
        const val STEP_DEG = 360.0 / STEPS
        /** APP-97: a tap turns the view in a strip this part of the screen's width along each side, over the middle third of its height. */
        const val EDGE = 0.12
        /**
         * APP-97: the steps a tap at ([x], [y]) on a [w] x [h] screen turns the view: 1 (as ⟳) on the middle of the right edge, -1 (as ⟲) on the
         * middle of the left one, 0 anywhere else, the corners included. APP-284: the edges are those of the table left free between the panels, [left] and [right].
         */
        fun edgeTurn(x: Double, y: Double, w: Double, h: Double, left: Double = 0.0, right: Double = w): Int = when {
            w <= 0 || h <= 0 || right <= left || y < h / 3 || y > h * 2 / 3 -> 0
            x < left + (right - left) * EDGE -> -1
            x > right - (right - left) * EDGE -> 1
            else -> 0
        }
    }
}
