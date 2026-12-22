package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import tc.engine.platform.Math

/**
 * Where a model stands while an action plays: `x`, `z` in table inches (the centre of its base), `lift` inches above the ground under it (a
 * walking bob), `tilt` 0 upright to 1 lying down, `gone` 0 solid to 1 faded away (a model taken Out of Action). Both views read it, so the 2D map and the 3D table never drift apart (APP-30 A0,
 * docs/plans/2026-12-12-3d-animations.md).
 */
data class Pose(val x: Float, val z: Float, val lift: Float = 0f, val tilt: Float = 0f, val gone: Float = 0f)

/** The timing and shape of every move, blow and shot, as pure functions of the animation's progress `t` (0 to 1). */
object FxPose {
    internal fun seg(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)
    internal fun bump(t: Float, from: Float, to: Float): Float = sin(PI * seg(t, from, to)).toFloat()
    internal fun smooth(k: Float) = k * k * (3f - 2f * k)

    /**
     * The point `t` of the way along a path of cells (cell coordinates of the cell's top-left corner), by distance (APP-45): a long straight
     * segment takes as long as its length, so the walk keeps one pace instead of racing along long runs.
     */
    fun alongPath(path: List<Pos>, t: Float): Pair<Float, Float> {
        if (path.size < 2) return path[0].x.toFloat() to path[0].y.toFloat()
        val total = pathLength(path)
        if (total <= 0f) return path[0].x.toFloat() to path[0].y.toFloat()
        var left = t.coerceIn(0f, 1f) * total
        for (i in 0 until path.size - 1) {
            val a = path[i]; val b = path[i + 1]
            val len = segLength(a, b)
            if (left <= len || i == path.size - 2) {
                val k = if (len <= 0f) 1f else (left / len).coerceIn(0f, 1f)
                return (a.x + (b.x - a.x) * k) to (a.y + (b.y - a.y) * k)
            }
            left -= len
        }
        return path.last().x.toFloat() to path.last().y.toFloat()
    }
    private fun segLength(a: Pos, b: Pos): Float { val dx = (b.x - a.x).toFloat(); val dy = (b.y - a.y).toFloat(); return sqrt(dx * dx + dy * dy) }
    /**
     * APP-45: the height (inches) of a mover's feet `t` of the way along its path, so a standee walks up ramps, climbs at the wall face and drops
     * off ledges instead of snapping from cell to cell. A step of up to 1" is a slope across the cell boundary; a climb or a drop stays level until
     * the wall face (the middle of the step) and goes straight up or down there. FLYING: an arc at least [FLY_CLEAR] over the highest cell the line
     * crosses, rising from the start and landing at the end. [mm]: the mover's base (a 60mm base can stand above its cell, [Board.standHeight]).
     */
    fun travelHeight(board: Board, path: List<Pos>, t: Float, flying: Boolean = false, mm: Int = 25): Float {
        fun h(p: Pos) = if (board.inBounds(p)) board.standHeight(p, mm).toFloat() else 0f
        if (path.size < 2) return h(path[0])
        val tt = t.coerceIn(0f, 1f)
        val from = h(path.first()); val to = h(path.last())
        if (flying) {
            var top = max(from, to)
            for (i in 0 until path.size - 1) for (c in board.line(path[i], path[i + 1])) top = max(top, h(c))
            val peak = top + FLY_CLEAR
            val base = from + (to - from) * tt
            val lift = sin(PI * tt).toFloat()
            return base + (peak - base) * min(1f, lift * 1.6f)
        }
        val total = pathLength(path)
        if (total <= 0f) return to
        var left = tt * total
        for (i in 0 until path.size - 1) {
            val a = path[i]; val b = path[i + 1]
            val len = segLength(a, b)
            if (left <= len || i == path.size - 2) {
                val k = if (len <= 0f) 1f else (left / len).coerceIn(0f, 1f)
                val ha = h(a); val hb = h(b)
                return if (abs(hb - ha) <= 1f) ha + (hb - ha) * smooth(seg(k, 0.3f, 0.7f))
                else ha + (hb - ha) * seg(k, 0.45f, 0.55f)
            }
            left -= len
        }
        return to
    }
    const val FLY_CLEAR = 1f

    // ---------- MOVE-14 M5: a move along the line its base walked ([Motion.Travel.pts]) ----------

    private fun lineLength(pts: List<Pt>): Float = (0 until pts.size - 1).sumOf { pts[it].distTo(pts[it + 1]) }.toFloat()

    /** The length of a move in inches: of the line its base walked when it is known, else of its path of cells. */
    fun travelInches(m: Motion.Travel): Float = if (m.pts.size > 1) lineLength(m.pts) else pathLength(m.path)

    /** Where the mover's base centre is (table inches) `t` of the way along its move, by distance. */
    fun along(m: Motion.Travel, t: Float): Pair<Float, Float> {
        if (m.pts.size < 2) return alongPath(m.path, t).let { (x, y) -> (x + 0.5f) to (y + 0.5f) }
        var left = t.coerceIn(0f, 1f) * lineLength(m.pts)
        for (i in 0 until m.pts.size - 1) {
            val a = m.pts[i]; val b = m.pts[i + 1]; val len = a.distTo(b).toFloat()
            if (left <= len || i == m.pts.size - 2) {
                val k = if (len <= 0f) 1f else (left / len).coerceIn(0f, 1f)
                return ((a.x + (b.x - a.x) * k) / 100f) to ((a.y + (b.y - a.y) * k) / 100f)
            }
            left -= len
        }
        return m.pts.last().let { it.x / 100f to it.y / 100f }
    }

    /** The cells the line [pts] crosses, in order, each with the length of the stretch inside it (inches), split exactly at the cell sides. */
    /** (MOVE-17: each cell on the level of the end of its leg it belongs to.) */
    fun stretches(pts: List<Pt>): List<Pair<Pos, Float>> {
        val out = ArrayList<Pair<Pos, Float>>()
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]; val len = a.distTo(b).toFloat()
            if (len <= 0f) continue
            val cuts = mutableSetOf(0.0, 1.0)
            fun sides(p: Int, q: Int) {
                if (p == q) return
                for (k in Math.floorDiv(min(p, q), 100) + 1..Math.floorDiv(max(p, q), 100)) cuts += ((k * 100 - p).toDouble() / (q - p)).coerceIn(0.0, 1.0)
            }
            sides(a.x, b.x); sides(a.y, b.y)
            cuts.sorted().zipWithNext { u, v ->
                val mid = (u + v) / 2
                val x = Math.floor((a.x + (b.x - a.x) * mid) / 100).toInt(); val y = Math.floor((a.y + (b.y - a.y) * mid) / 100).toInt()
                val up = if (a.up == b.up) a.up else b.cell.let { if (it.x == x && it.y == y) b.up else a.up }
                out += Pos(x, y, up) to ((v - u) * len).toFloat()
            }
        }
        return out
    }

    /**
     * [travelHeight] along the line the base walked: level inside a cell, a slope over the side for a step of up to 1", straight up or down at the wall
     * face for a climb or a drop. Cells the line crosses that are not on the move's path (a gap jumped over, a corner clipped) keep the height before them.
     */
    fun travelHeight(board: Board, m: Motion.Travel, t: Float, flying: Boolean = false, mm: Int = 25): Float {
        if (m.pts.size < 2) return travelHeight(board, m.path, t, flying, mm)
        fun h(p: Pos) = if (board.inBounds(p)) board.standHeight(p, mm).toFloat() else 0f
        val from = h(m.path.first()); val to = h(m.path.last()); val tt = t.coerceIn(0f, 1f)
        val line = stretches(m.pts)
        if (line.isEmpty()) return to
        if (flying) {
            val peak = max(max(from, to), line.maxOf { h(it.first) }) + FLY_CLEAR
            val base = from + (to - from) * tt
            return base + (peak - base) * min(1f, sin(PI * tt).toFloat() * 1.6f)
        }
        val walked = m.path.toSet()
        // stretches of one height: (height, length)
        val hs = ArrayList<Float>(); val ls = ArrayList<Float>()
        for ((c, len) in line) {
            val y = if (c in walked) h(c) else hs.lastOrNull() ?: from
            if (hs.isNotEmpty() && hs.last() == y) ls[ls.size - 1] += len else { hs += y; ls += len }
        }
        val s = tt * ls.sum(); var end = 0f
        for (i in 0 until hs.size - 1) {
            end += ls[i]
            val rise = hs[i + 1] - hs[i]; val step = abs(rise) <= 1f
            val w = min(if (step) 0.2f else 0.05f, min(ls[i], ls[i + 1]) / 2)
            if (s < end - w) return hs[i]
            if (s <= end + w) { val k = if (w <= 0f) 1f else seg(s, end - w, end + w); return hs[i] + rise * (if (step) smooth(k) else k) }
        }
        return hs.last()
    }

    /** The length of a path of cells, in inches (one cell is 1"). */
    fun pathLength(path: List<Pos>): Float = (0 until path.size - 1).sumOf { segLength(path[it], path[it + 1]).toDouble() }.toFloat()

    /** How a kind of travel eases: a Dash bursts away, a Charge builds up speed, a Retreat is wary, a Move is steady, a forced move (APP-78) is thrown. */
    fun travelEase(kind: String, t: Float): Float = when (kind) {
        "dash" -> 1f - (1f - t) * (1f - t) * (1f - t)
        "charge" -> t * t * (1.6f - 0.6f * t)
        "retreat" -> smooth(t)
        "forced", "forced-down" -> 1f - (1f - t) * (1f - t) * (1f - t)   // APP-78: thrown, so it leaves fast and slows
        else -> smooth(t) * 0.35f + t * 0.65f
    }

    /**
     * APP-51: the time `t` of the animation on the weapon's own timeline: when the dice set the moment of the hit ([StrikeFx.hitAt]), the
     * wind-up is spread over the hit dice and the follow-through over the rest, so the weapon's own impact ([nativeImpact]) falls on the hit.
     * APP-42: a ranged attack's own launch ([nativeLaunch]: the kick, the muzzle flash, the shot leaving) falls on [StrikeFx.launchAt] when it is known.
     */
    fun warp(fx: StrikeFx, t: Float): Float {
        val launch = if (fx.kind.ranged) fx.launchAt else null
        if (fx.hitAt == null && launch == null) return t
        val h = impactAt(fx)
        val n = nativeImpact(fx)
        val tt = t.coerceIn(0f, 1f)
        if (launch != null && launch < h && tt <= h) {
            val n0 = nativeLaunch(fx)
            return if (tt < launch) tt / launch * n0 else n0 + (tt - launch) / (h - launch) * (n - n0)
        }
        return if (tt <= h) (if (h <= 0f) n else tt / h * n) else n + (tt - h) / (1f - h).coerceAtLeast(0.001f) * (1f - n)
    }

    /** How far the striker has swung forward (cells, along the line to its target) and sideways, at time t. */
    fun swing(fx: StrikeFx, t: Float): Pair<Float, Float> = swingNative(fx, warp(fx, t))

    private fun swingNative(fx: StrikeFx, t: Float): Pair<Float, Float> = when (fx.kind) {
        AttackFx.STAB -> bump(t, 0.05f, 0.25f) * 0.5f + bump(t, 0.25f, 0.45f) * 0.5f to 0f
        AttackFx.SLASH -> bump(t, 0.05f, 0.5f) * 0.5f to (bump(t, 0.1f, 0.5f) * 0.18f)
        AttackFx.CLEAVE, AttackFx.SMASH -> (-0.35f * bump(t, 0f, 0.5f) * (if (t < 0.4f) 1f else 0f) + bump(t, 0.38f, 0.8f) * 0.65f) to 0f
        AttackFx.BLUDGEON -> (-0.2f * bump(t, 0f, 0.42f) * (if (t < 0.35f) 1f else 0f) + bump(t, 0.3f, 0.7f) * 0.55f) to 0f
        AttackFx.THRUST -> (-0.18f * bump(t, 0f, 0.3f) * (if (t < 0.2f) 1f else 0f) + bump(t, 0.2f, 0.65f) * 0.8f) to 0f
        AttackFx.CLAWS -> max(bump(t, 0.05f, 0.2f), max(bump(t, 0.21f, 0.36f), bump(t, 0.37f, 0.52f))) * 0.32f to 0f
        AttackFx.WHIP, AttackFx.LASH -> bump(t, 0.05f, 0.5f) * 0.15f to 0f
        // a ranged attacker kicks back as it fires
        AttackFx.PISTOL -> -bump(t, 0.05f, 0.2f) * 0.08f to 0f
        AttackFx.RIFLE, AttackFx.ARROW -> -bump(t, 0.05f, 0.3f) * (if (fx.heavy) 0.18f else 0.12f) to 0f
        AttackFx.SNIPER -> -bump(t, 0.38f, 0.6f) * 0.2f to 0f
        AttackFx.SHOTGUN -> -bump(t, 0.05f, 0.3f) * 0.2f to 0f
        AttackFx.SHELL -> -bump(t, 0.05f, 0.4f) * 0.25f to 0f
        AttackFx.BURST -> -(sin(t * 90f) * 0.04f).coerceAtLeast(0f) * (if (t < 0.55f) 1f else 0f) to 0f
        AttackFx.GRENADE -> (-0.12f * bump(t, 0f, 0.15f) + 0.1f * bump(t, 0.15f, 0.3f)) to 0f
        AttackFx.FLAME, AttackFx.SPELL -> 0f to 0f
    }

    /** When the blow or shot lands, as a part of the animation: when its hit dice settle (APP-51), else at the weapon's own moment. */
    fun impactAt(fx: StrikeFx): Float = fx.hitAt ?: nativeImpact(fx)

    /**
     * APP-51: when the target shows the result (falls Down, is taken Out, shows its injury), as a part of the animation: when the last dice
     * settle, else just after the blow lands.
     */
    fun resultAt(fx: StrikeFx): Float = fx.fallAt ?: (impactAt(fx) + 0.05f)

    /** When a ranged weapon fires on its own timeline: the start of its kick and of its shot's flight in the 2D drawing (FxDraw.kt). */
    fun nativeLaunch(fx: StrikeFx): Float = when (fx.kind) {
        AttackFx.SNIPER -> 0.38f; AttackFx.SHELL -> 0.08f; AttackFx.BURST, AttackFx.LASH -> 0.04f; AttackFx.FLAME -> 0f
        else -> 0.05f
    }

    /** When the blow or shot lands on the weapon's own timeline, before any dice timing. */
    fun nativeImpact(fx: StrikeFx): Float = when (fx.kind) {
        AttackFx.PISTOL -> 0.35f; AttackFx.RIFLE -> 0.4f; AttackFx.SNIPER -> 0.55f; AttackFx.BURST -> 0.55f; AttackFx.SHOTGUN -> 0.35f
        AttackFx.FLAME -> 0.55f; AttackFx.GRENADE -> 0.55f; AttackFx.SHELL -> 0.65f; AttackFx.ARROW -> 0.5f; AttackFx.SPELL -> 0.6f; AttackFx.LASH -> 0.3f
        AttackFx.STAB -> 0.32f; AttackFx.SLASH -> 0.3f; AttackFx.CLEAVE, AttackFx.SMASH -> 0.55f; AttackFx.THRUST -> 0.42f; AttackFx.BLUDGEON -> 0.5f
        AttackFx.CLAWS -> 0.3f; AttackFx.WHIP -> 0.3f
    }

    /** The status a model shows at `t`: a target that was just hit still shows its old state until the blow lands. */
    fun shownStatus(m: ModelView, anim: Motion?, t: Float): Status =
        if (anim is Motion.Strike && m.id == anim.target && t < (anim.fx.fallAt ?: (impactAt(anim.fx) + 0.08f))) anim.before else m.status

    /**
     * Where model `m` is (inches, the centre of its base) while `anim` plays: a mover is part-way along its path, a striker swings or recoils
     * in the manner of its weapon, and a target that is hit is shoved back.
     */
    fun centre(m: ModelView, view: ViewState, anim: Motion?, t: Float): Pair<Float, Float> {
        val home = m.atX to m.atY
        return when (anim) {
            is Motion.Travel -> if (m.id == anim.actor) along(anim, travelEase(anim.kind, t)) else home
            is Motion.Strike -> {
                if (m.id == anim.actor && (anim.fx.stillShooter || anim.origin != null)) return home   // APP-62: its shot has already been fired; SIM-25: the gun kicks, not its crew
                val to = if (m.id == anim.actor && anim.atPoint) anim.landedAt?.let { (it.x + 0.5f) to (it.y + 0.5f) }
                    else anim.origin?.let { (it.x / 100f) to (it.y / 100f) }
                    ?: view.models.firstOrNull { it.id == (if (m.id == anim.actor) anim.target else anim.actor) }?.let { it.atX to it.atY }
                val (ox, oy) = to ?: return home
                val (ux, uy) = unit(m.atX, m.atY, ox, oy)
                val px = -uy; val py = ux   // perpendicular
                if (m.id == anim.actor) {
                    val (fwd, side) = swing(anim.fx, t)
                    (m.atX + ux * fwd + px * side) to (m.atY + uy * fwd + py * side)
                } else if (m.id == anim.target) {
                    val ti = impactAt(anim.fx)
                    when {
                        anim.missed -> if (anim.fx.kind.ranged) home else {
                            val k = 0.25f * bump(t, ti - 0.12f, ti + 0.25f)
                            (m.atX + px * k) to (m.atY + py * k)
                        }
                        else -> {
                            // the big shove of a Down or Out of Action waits for the injury dice when they roll on screen (APP-51)
                            val big = if (anim.fx.fallAt == null && (anim.result == "DOWN" || anim.result == "OUT OF ACTION")) 1.6f else 1f
                            val push = bump(t, ti, ti + 0.25f) * (if (anim.fx.heavy) 0.34f else 0.16f) * big
                            val shake = if (t in ti..(ti + 0.3f)) sin(t * 140f) * 0.05f * (if (anim.fx.heavy) 2f else 1f) else 0f
                            // u points from the target to the striker: the shove goes the other way
                            (m.atX - ux * push + px * shake) to (m.atY - uy * push + py * shake)
                        }
                    }
                } else home
            }
            else -> home
        }
    }

    /**
     * The whole pose: [centre], a small bob while walking, and how far the model has fallen: a model that is Down lies down, and a target
     * knocked Down falls just after the blow lands.
     */
    fun pose(m: ModelView, view: ViewState, anim: Motion?, t: Float): Pose {
        val (x, z) = centre(m, view, anim, t)
        val lift = if (anim is Motion.Travel && m.id == anim.actor && anim.kind != "dash" && !anim.kind.startsWith("forced") && t < 1f && anim.path.size > 1) {
            val steps = (anim.path.size - 1) * travelEase(anim.kind, t)
            abs(sin(PI * steps).toFloat()) * BOB
        } else 0f
        val tilt = when {
            anim is Motion.Strike && m.id == anim.target && anim.before != Status.DOWN && m.status == Status.DOWN -> {
                val from = resultAt(anim.fx)
                smooth(seg(t, from, maxOf(from + 0.01f, minOf(from + 0.3f, 0.99f))))
            }
            shownStatus(m, anim, t) == Status.DOWN -> 1f
            else -> 0f
        }
        // APP-30: a target taken Out of Action fades, a beat after its result shows (its fall reads first), to just before the action ends
        val gone = if (anim is Motion.Strike && m.id == anim.target && m.status == Status.OUT) {
            val shown = min(resultAt(anim.fx), 0.99f)
            val from = shown + (1f - shown) * 0.3f
            smooth(seg(t, from, if (from < 0.95f) 0.98f else 1f))
        } else 0f
        return Pose(x, z, lift, tilt, gone)
    }

    /** How high a walker bobs (inches). */
    const val BOB = 0.12f

    private fun unit(ax: Float, ay: Float, bx: Float, by: Float): Pair<Float, Float> {
        val dx = bx - ax; val dy = by - ay
        val d = max(0.001f, sqrt(dx * dx + dy * dy))
        return (dx / d) to (dy / d)
    }
}
