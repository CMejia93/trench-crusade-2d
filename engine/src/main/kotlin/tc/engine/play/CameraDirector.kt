package tc.engine.play

import tc.engine.sim.Motion
import tc.engine.sim.Pos

/**
 * What the camera should show (APP-32): a box on the table centred on ([cx], [cz]) inches, [halfW] x [halfH] inches either side, reached in [ms].
 * [single]: the box is one model (the 2D map shows it at its fixed close-up zoom, the 3D view fits the box).
 */
data class Shot(val cx: Double, val cz: Double, val halfW: Double, val halfH: Double, val ms: Int, val single: Boolean = false)

/**
 * APP-49: the bands of the view that the HUD covers, as fractions of its width ([left], [right]) and height ([top], [bottom]). A framing keeps
 * what it shows inside the rest (the free rectangle) and centres it there, so the models taking part are not under the HUD.
 */
data class ViewInsets(val left: Double = 0.0, val top: Double = 0.0, val right: Double = 0.0, val bottom: Double = 0.0) {
    /** The free rectangle on a [w] x [h] view, in its pixels. */
    fun free(w: Double, h: Double): ScreenRect = ScreenRect(left * w, top * h, w - right * w, h - bottom * h)
    companion object {
        val NONE = ViewInsets()
        /** From bands measured in any unit on a view [w] x [h] of the same unit; each kept under 40% so a framing always has room. */
        fun of(w: Double, h: Double, left: Double, top: Double, right: Double, bottom: Double): ViewInsets =
            if (w <= 0 || h <= 0) NONE
            else ViewInsets((left / w).coerceIn(0.0, 0.4), (top / h).coerceIn(0.0, 0.4), (right / w).coerceIn(0.0, 0.4), (bottom / h).coerceIn(0.0, 0.4))
    }
}

/**
 * One set of framing rules for both views (APP-32, `docs/plans/2026-12-12-3d-camera-direction.md`): follow an action, frame an aim, a previewed
 * unit, or the active model's reach. The numbers are the 2D map's own, lifted unchanged; the 2D map turns a [Shot] into its zoom, the 3D view
 * into a [TableCamera] with [TableCamera.framing].
 */
object CameraDirector {
    /** Inches kept round what is framed. */
    const val MARGIN = 2.5
    /** A single model is shown as a box this many inches either side (the 2D map's zoom 2.2). */
    const val SINGLE = 2.5
    /** The 2D map's zoom for a single model. */
    const val SINGLE_ZOOM_2D = 2.2f

    private fun cell(p: Pos) = (p.x + 0.5) to (p.y + 0.5)

    /** Follow an action: a move frames its start and end, centred on the end; an attack or an ACTION with a target the middle of both; anything else the model. */
    fun forFx(fx: Fx, view: ViewState): Shot? {
        val ms = minOf(450, maxOf(0, fx.ms / 2))
        fun at(id: Int) = view.models.firstOrNull { it.id == id }?.pos?.let { cell(it) }
        fun single(p: Pair<Double, Double>) = Shot(p.first, p.second, SINGLE, SINGLE, ms, single = true)
        fun mid(a: Pair<Double, Double>, b: Pair<Double, Double>) =
            Shot((a.first + b.first) / 2, (a.second + b.second) / 2, Math.abs(a.first - b.first) / 2 + MARGIN, Math.abs(a.second - b.second) / 2 + MARGIN, ms)
        return when (val m = fx.motion) {
            is Motion.Travel -> {
                val d = cell(m.path.last()); val s = cell(m.path.first())
                Shot(d.first, d.second, Math.abs(s.first - d.first) + MARGIN, Math.abs(s.second - d.second) + MARGIN, ms)
            }
            is Motion.Strike -> { val a = at(m.actor); val t = if (m.atPoint) m.landedAt?.let { cell(it) } else at(m.target); if (a != null && t != null) mid(a, t) else (a ?: t)?.let { single(it) } }
            is Motion.Special -> { val a = at(m.actor); val t = if (m.target >= 0 && m.target != m.actor) at(m.target) else null; if (a != null && t != null) mid(a, t) else a?.let { single(it) } }
            is Motion.Activate -> at(m.actor)?.let { single(it) }
        }
    }

    /** Aiming: the middle of the attacker and the target, both on screen. */
    fun forAim(attacker: ModelView, target: ModelView): Shot =
        Shot((attacker.atX + target.atX) / 2.0, (attacker.atY + target.atY) / 2.0, Math.abs(attacker.atX - target.atX) / 2.0 + MARGIN, Math.abs(attacker.atY - target.atY) / 2.0 + MARGIN, 350)

    /** Previewing a unit: it and every enemy it could target ([points], cells); null when there is nothing to frame. */
    fun forPreview(points: List<Pos>): Shot? {
        if (points.isEmpty()) return null
        val minX = points.minOf { it.x } + 0.5; val maxX = points.maxOf { it.x } + 0.5
        val minY = points.minOf { it.y } + 0.5; val maxY = points.maxOf { it.y } + 0.5
        return Shot((minX + maxX) / 2, (minY + maxY) / 2, (maxX - minX) / 2 + MARGIN, (maxY - minY) / 2 + MARGIN, 400)
    }

    /** Move or Dash pressed: the active model with its reach of [radius] inches. */
    fun forFocus(active: ModelView, radius: Float): Shot {
        val r = radius + 1.5
        return Shot(active.atX.toDouble(), active.atY.toDouble(), r, r, 350)
    }
}
