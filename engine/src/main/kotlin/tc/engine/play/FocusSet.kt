package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.platform.Math

/**
 * APP-50: a point the 3D view keeps clear of terrain: the foot of model [id] (or of an aimed cell or a BLAST's centre, [id] -1) at ([x], [y], [z])
 * table inches ([y] is the height it stands at), and the radius [r] in inches of the see-through capsule from the camera to it.
 */
data class FocusPoint(val id: Int, val x: Double, val y: Double, val z: Double, val r: Double) {
    val foot: V3 get() = V3(x, y, z)
    /** The point the capsule aims at: a little above the foot, so the whole picture is inside it (the shader uses the same lift). */
    val aim: V3 get() = V3(x, y + FocusSet.LIFT * r, z)
}

/**
 * APP-50: what the screen is about right now ([why]) and the [points] to keep in view. [ids] are the models among them, for the 2D map (its cover
 * badges of other models are hidden while an action plays or you aim).
 */
data class Focus(val why: Why, val points: List<FocusPoint>) {
    enum class Why { NONE, ACTION, AIM, PREVIEW }
    val ids: Set<Int> get() = points.mapNotNull { it.id.takeIf { id -> id >= 0 } }.toSet()
    /** An action plays or you aim: the moments the 2D map fades its terrain props. */
    val busy: Boolean get() = why == Why.ACTION || why == Why.AIM
    companion object { val NONE = Focus(Why.NONE, emptyList()) }
}

/**
 * APP-50 (`docs/plans/2026-12-13-app-50-see-through-terrain.md`): which models the 3D view cuts the terrain around, and which of them terrain
 * actually hides from the camera. Pure, so it is tested without a screen (`FocusSetTest`); the app's terrain material does the cutting.
 * - while an action plays: its actor and its target (a BLAST: the area's centre, as wide as the blast; a move: the mover, where the path ends);
 * - while you aim (an armed attack or charge, a point ACTION): the active model and the target or the aimed cell;
 * - with a unit previewed: that unit;
 * - otherwise, and in the Eye view, nothing.
 */
object FocusSet {
    /** The most points the terrain material takes (its `focus` array). */
    const val MAX = 4
    /** APP-100: how much wider the capsules are than the models need (APP-50's sizes were 1.2" and 0.5"), so the model shows clearly in the opening. */
    const val GROW = 1.6
    /** The narrowest capsule, in inches: round a 25mm base and its picture, [GROW] times. */
    const val MIN_R = 1.2 * GROW
    /** Inches added round a base. */
    const val MARGIN = 0.5 * GROW
    /** The widest capsule (a big BLAST), in inches: wider would cut most of the table. */
    const val MAX_R = 3.0
    /** The capsule aims this many radii above the foot (the material's shader has the same number). */
    const val LIFT = 0.6

    /**
     * The focus for the screen as it is: [fx] the action playing (null when none), [armedTarget] the model an armed attack, charge or spell
     * aims at, [aimedCell] the cell a point ACTION aims at, [previewId] the previewed unit, [eye] the Eye view is on.
     */
    fun of(view: ViewState, board: Board, fx: Fx?, armedTarget: Int? = null, aimedCell: Pos? = null, previewId: Int? = null, eye: Boolean = false): Focus {
        if (eye) return Focus.NONE
        fun model(id: Int, r: Double? = null): FocusPoint? {
            val m = view.models.firstOrNull { it.id == id && it.pos.x >= 0 && board.inBounds(it.pos) } ?: return null
            val f = TableSprites.standee(board, m).foot
            return FocusPoint(id, f.x, f.y, f.z, r ?: radius(m.baseMm))
        }
        fun cell(p: Pos, r: Double = MIN_R): FocusPoint? =
            if (!board.inBounds(p)) null else FocusPoint(-1, p.x + 0.5, board.heightAt(p).toDouble(), p.y + 0.5, r)
        fun done(why: Focus.Why, pts: List<FocusPoint?>): Focus {
            val list = pts.filterNotNull().distinctBy { if (it.id >= 0) "m${it.id}" else "c${it.x},${it.z}" }.take(MAX)
            return if (list.isEmpty()) Focus.NONE else Focus(why, list)
        }
        if (fx != null) {
            val pts = when (val m = fx.motion) {
                is Motion.Travel -> listOf(model(m.actor) ?: m.path.lastOrNull()?.let { cell(it) })
                is Motion.Strike -> {
                    val blast = m.fx.blast
                    if (m.atPoint) listOf(if (m.fx.burstOnly) null else model(m.actor), m.landedAt?.let { cell(it, blast.toDouble().coerceIn(MIN_R, MAX_R)) })
                    else if (blast > 0) {
                        // the area's centre is the target's spot, as wide as the blast
                        val r = blast.toDouble().coerceIn(MIN_R, MAX_R)
                        val t = model(m.target, r)
                        listOf(model(m.actor), t)
                    } else listOf(model(m.actor), model(m.target))
                }
                is Motion.Special -> listOf(model(m.actor), if (m.target >= 0 && m.target != m.actor) model(m.target) else null)
                is Motion.Activate -> listOf(model(m.actor))
            }
            return done(Focus.Why.ACTION, pts)
        }
        val active = view.activeId
        if (armedTarget != null && active != null) return done(Focus.Why.AIM, listOf(model(active), model(armedTarget)))
        if (aimedCell != null && active != null) return done(Focus.Why.AIM, listOf(model(active), cell(aimedCell)))
        if (previewId != null) return done(Focus.Why.PREVIEW, listOf(model(previewId)))
        return Focus.NONE
    }

    /** APP-100: the projectile the camera follows, at [at] (inches): terrain between the camera and it is cut as round a model. */
    fun flying(at: V3): FocusPoint = FocusPoint(-1, at.x, at.y, at.z, MIN_R)

    /** The capsule radius for a model on a [baseMm] base: its base's radius plus [MARGIN], at least [MIN_R]. */
    fun radius(baseMm: Int): Double = maxOf(MIN_R, baseMm / 25.4 / 2 + MARGIN).coerceAtMost(MAX_R)

    /**
     * Keeps only the points that terrain hides, at least in part, from a camera at [eye] (table inches): a wall that hides nothing is not cut.
     * A point counts as hidden when the line from the eye to its foot (just above it), its middle or near its top passes below the top of a cell
     * on the way (the drawn table: walls at their drawn height, props by the height a model stands at, [TableMeshes.solidTop]).
     */
    fun hidden(focus: Focus, board: Board, eye: V3, cut: HeightCut = HeightCut.NONE): Focus {
        if (focus.points.isEmpty()) return focus
        val kept = focus.points.filter { p -> isHidden(p, board, eye, cut) }
        return if (kept.isEmpty()) Focus.NONE else focus.copy(points = kept)
    }

    /** Whether terrain stands between [eye] and point [p] (see [hidden]); APP-246: what [cut] leaves out does not. */
    fun isHidden(p: FocusPoint, board: Board, eye: V3, cut: HeightCut = HeightCut.NONE): Boolean {
        val body = p.r / GROW      // the model itself, not the wider opening round it
        val tall = 2 * LIFT * body
        return listOf(0.15, 0.5, 0.9).any { k -> blocked(board, eye, V3(p.x, p.y + tall * k, p.z), body * 0.5, cut) }
    }

    /**
     * Whether the segment from [from] to [to] passes below the top of a table cell, ignoring the last [skip] inches (measured flat) round [to]
     * (the model's own spot and base). Walks the cells the segment crosses on the table, as [EyeCamera.hit] does, so it costs one lookup per
     * cell crossed (the renderer runs it on every frame the camera moves).
     */
    internal fun blocked(board: Board, from: V3, to: V3, skip: Double, cut: HeightCut = HeightCut.NONE): Boolean {
        val dx = to.x - from.x; val dy = to.y - from.y; val dz = to.z - from.z
        val flat = Math.hypot(dx, dz)
        if (flat <= skip) return false
        val end = 1.0 - skip / flat
        val inf = Double.POSITIVE_INFINITY
        var cx = Math.floor(from.x).toInt(); var cz = Math.floor(from.z).toInt()
        val sx = if (dx > 0) 1 else -1; val sz = if (dz > 0) 1 else -1
        val tdx = if (dx == 0.0) inf else 1.0 / Math.abs(dx)
        val tdz = if (dz == 0.0) inf else 1.0 / Math.abs(dz)
        var tmx = if (dx > 0) (cx + 1 - from.x) / dx else if (dx < 0) (from.x - cx) / -dx else inf
        var tmz = if (dz > 0) (cz + 1 - from.z) / dz else if (dz < 0) (from.z - cz) / -dz else inf
        var t0 = 0.0
        while (t0 < end) {
            val t1 = minOf(tmx, tmz, end)
            val c = Pos(cx, cz)
            if (board.inBounds(c)) {
                // the lowest the segment is over this cell
                val low = from.y + dy * (if (dy < 0) t1 else t0)
                if (low < cut.top(board, c) - 0.05) return true
                // MOVE-17: a deck's planks hide what is under them
                val d = if (cut.deckShown(board, c)) board.deckOver(c) else null
                if (d != null && low < d.h - 0.05 && from.y + dy * (if (dy < 0) t0 else t1) > d.low) return true
            }
            if (tmx < tmz) { cx += sx; t0 = tmx; tmx += tdx } else { cz += sz; t0 = tmz; tmz += tdz }
        }
        return false
    }
}
