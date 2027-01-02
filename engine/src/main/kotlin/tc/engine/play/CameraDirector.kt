package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.platform.Math

/** APP-141: something to keep on screen: a base of radius [r] centred on ([x], [z]) inches, standing at [y], with a body [h] inches high. */
data class FramePoint(val x: Double, val z: Double, val r: Double, val h: Double, val y: Double = 0.0)

/**
 * What the camera should show (APP-32): a box on the table centred on ([cx], [cz]) inches, [halfW] x [halfH] inches either side, reached in [ms].
 * [single]: the box is one model (the 2D map shows it at its fixed close-up zoom, the 3D view fits the box).
 * APP-141: with [points] (the models taking part, a landing point, a move's path) the camera fits those instead of the box, as close as it can.
 */
data class Shot(val cx: Double, val cz: Double, val halfW: Double, val halfH: Double, val ms: Int, val single: Boolean = false,
                val points: List<FramePoint> = emptyList()) {
    /** The [points] at the height of the ground they stand on (a model on a roof is framed on the roof). */
    fun on(board: Board): Shot = if (points.isEmpty()) this else copy(points = points.map { p ->
        val c = Pos(Math.floor(p.x).toInt(), Math.floor(p.z).toInt())
        if (board.inBounds(c)) p.copy(y = board.heightAt(c).toDouble()) else p
    })
    /** Seen from straight above (the 2D map): the box round the bases of the [points]; the shot itself when it has none. */
    fun flat(): Shot {
        if (points.isEmpty()) return this
        val x0 = points.minOf { it.x - it.r }; val x1 = points.maxOf { it.x + it.r }
        val z0 = points.minOf { it.z - it.r }; val z1 = points.maxOf { it.z + it.r }
        return copy(cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, halfW = (x1 - x0) / 2, halfH = (z1 - z0) / 2)
    }
    /** APP-237: all it shows, in a box centred on ([x], [z]): how far a camera locked there has to zoom out for it. */
    fun around(x: Double, z: Double): Shot = flat().let { it.copy(cx = x, cz = z, halfW = it.halfW + Math.abs(it.cx - x), halfH = it.halfH + Math.abs(it.cz - z), points = emptyList()) }
}

/**
 * APP-49: the bands of the view that the HUD covers, as fractions of its width ([left], [right]) and height ([top], [bottom]). A framing keeps
 * what it shows inside the rest (the free rectangle) and centres it there, so the models taking part are not under the HUD.
 */
data class ViewInsets(val left: Double = 0.0, val top: Double = 0.0, val right: Double = 0.0, val bottom: Double = 0.0) {
    /** The free rectangle on a [w] x [h] view, in its pixels. */
    fun free(w: Double, h: Double): ScreenRect = ScreenRect(left * w, top * h, w - right * w, h - bottom * h)
    companion object {
        val NONE = ViewInsets()
        /** From bands measured in any unit on a view [w] x [h] of the same unit; each kept under [max] (40%) so a framing always has room. */
        fun of(w: Double, h: Double, left: Double, top: Double, right: Double, bottom: Double, max: Double = 0.4): ViewInsets =
            if (w <= 0 || h <= 0) NONE
            else ViewInsets((left / w).coerceIn(0.0, max), (top / h).coerceIn(0.0, max), (right / w).coerceIn(0.0, max), (bottom / h).coerceIn(0.0, max))
    }
}

/** APP-288: a place the camera goes during an action: it sets off [from] ms in and should stand still [until] then, on the model [injured], or on all who take part (null). */
data class CameraStop(val from: Int, val until: Int, val injured: Int? = null)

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

    /** APP-141: the view turns for an aim only when that shows the two models at least this much larger. */
    const val TURN_GAIN = 1.15
    /** APP-98: the inches round a model that a question is about. */
    const val AROUND = 5.0
    /** APP-141: a landing point is framed as a spot this many inches round. */
    private const val SPOT = 0.5

    private fun cell(p: Pos) = (p.x + 0.5) to (p.y + 0.5)
    private fun point(m: ModelView) = FramePoint(m.atX.toDouble(), m.atY.toDouble(), Geometry.radius(m.baseMm), Geometry.bodyHeight(m.baseMm, m.heightMm))

    /** Follow an action: a move frames its start and end, centred on the end (APP-288: a Charge its target too); an attack or an ACTION with a target the middle of both; anything else the model. */
    fun forFx(fx: Fx, view: ViewState): Shot? {
        // APP-253: the camera is there before the dice roll
        val ms = if (fx.leadMs > 0) minOf(FxTiming.GLIDE_MS, fx.leadMs) else minOf(450, maxOf(0, fx.ms / 2))
        fun model(id: Int) = view.models.firstOrNull { it.id == id }
        fun at(id: Int) = model(id)?.pos?.let { cell(it) }
        fun points(a: Int, b: Int) = listOfNotNull(model(a), model(b)).map { point(it) }
        fun single(p: Pair<Double, Double>) = Shot(p.first, p.second, SINGLE, SINGLE, ms, single = true)
        fun mid(a: Pair<Double, Double>, b: Pair<Double, Double>) =
            Shot((a.first + b.first) / 2, (a.second + b.second) / 2, Math.abs(a.first - b.first) / 2 + MARGIN, Math.abs(a.second - b.second) / 2 + MARGIN, ms)
        return when (val m = fx.motion) {
            is Motion.Travel -> {
                val d = cell(m.path.last()); val s = cell(m.path.first())
                val body = model(m.actor)?.let { point(it) } ?: FramePoint(0.0, 0.0, SPOT, TableCamera.FRAME_HEIGHT)
                Shot(d.first, d.second, Math.abs(s.first - d.first) + MARGIN, Math.abs(s.second - d.second) + MARGIN, ms,
                    points = m.path.map { p -> cell(p).let { body.copy(x = it.first, z = it.second) } } + listOfNotNull(model(m.target)?.takeIf { it.pos.x >= 0 }?.let { point(it) }))
            }
            is Motion.Strike -> { val a = if (m.fx.burstOnly) null else at(m.actor); val t = if (m.atPoint) m.landedAt?.let { cell(it) } else at(m.target)
                if (a != null && t != null) mid(a, t).copy(points = if (m.atPoint) points(m.actor, -1) + FramePoint(t.first, t.second, SPOT, 0.0) else points(m.actor, m.target))
                else (a ?: t)?.let { single(it) } }
            is Motion.Special -> { val a = at(m.actor); val t = if (!m.failed && m.target >= 0 && m.target != m.actor) at(m.target) else null; if (a != null && t != null) mid(a, t).copy(points = points(m.actor, m.target)) else a?.let { single(it) } }
            is Motion.Activate -> at(m.actor)?.let { single(it) }
        }
    }

    /** APP-253: a roll no animation shows ([RollLook]): the model that rolls, with the ground round it, or it and its target. */
    fun forRoll(look: RollLook, view: ViewState): Shot? {
        val on = listOfNotNull(look.actor, look.target).distinct().mapNotNull { id -> view.models.firstOrNull { it.id == id && it.pos.x >= 0 } }
        return when (on.size) { 0 -> null; 1 -> forPrompt(on[0]); else -> forAim(on[0], on[1]) }
    }

    /** APP-288: whether the view may turn for this action's framing ([aimTurn]): it has a target of its own, like an aim. */
    fun turns(fx: Fx): Boolean = when (val m = fx.motion) {
        is Motion.Travel -> m.target >= 0
        is Motion.Strike -> !m.fx.burstOnly && m.target != m.actor
        is Motion.Special -> !m.failed && m.target >= 0 && m.target != m.actor
        is Motion.Activate -> false
    }

    /**
     * APP-288: where the camera goes while the dice of [fx] roll, in order: to both models (or as [forFx] says) before the first ones; for each Injury Roll to
     * the model that takes it, and back to both for what follows. [rolls]: the rolls of [Fx.beats]. The camera goes along with a unit that [follows], and to no other.
     */
    fun stops(fx: Fx, rolls: List<tc.engine.sim.RollEvent>): List<CameraStop> {
        val steps = fx.beats.flatMap { b ->
            val e = rolls.firstOrNull { it.id == b.rollId }
            b.steps.mapIndexedNotNull { i, s -> if (s.land <= s.start) null else s to e?.takeIf { it.steps.getOrNull(i)?.injury == true }?.let { it.targetId ?: it.actorId } }
        }
        if (steps.isEmpty()) return listOf(CameraStop(0, fx.waitMs))
        if (follows(fx)) return listOf(CameraStop(0, steps[0].first.start))
        val out = arrayListOf(CameraStop(0, steps[0].first.start, steps[0].second))
        for ((a, b) in steps.zipWithNext()) if (a.second != b.second) out += CameraStop(a.first.land, b.first.start, b.second)
        steps.last().let { (s, on) -> if (on != null && fx.actMs > 0) out += CameraStop(s.land, fx.waitMs) }
        return out
    }

    /** APP-288: the moments of [fx] (ms) that wait until the camera stands still: the start of each dice step and of the action they hold back. */
    fun gates(fx: Fx): List<Int> =
        (fx.beats.flatMap { b -> b.steps.filter { it.land > it.start }.map { it.start } } + listOfNotNull(fx.waitMs.takeIf { it > 0 && fx.actMs > 0 })).distinct().sorted()

    /** APP-288: what [stop] of [fx] shows. */
    fun forStop(stop: CameraStop, fx: Fx, view: ViewState): Shot? =
        stop.injured?.let { id -> view.models.firstOrNull { it.id == id && it.pos.x >= 0 } }?.let { forPrompt(it).copy(ms = FxTiming.GLIDE_MS) } ?: forFx(fx, view)?.let { if (stop.from > 0) it.copy(ms = FxTiming.GLIDE_MS) else it }

    /**
     * APP-194: whether the camera goes along with the unit of this action instead of framing it once: a move, Dash, Retreat or Evade of its own.
     * A Charge, a forced move, an attack and an ACTION keep [forFx]'s framing: others take part, or the unit stays where it is.
     */
    fun follows(fx: Fx): Boolean = (fx.motion as? Motion.Travel)?.kind in FOLLOWED
    internal val FOLLOWED = setOf("move", "dash", "retreat", "evade")

    /** APP-194: where the unit [follows] is about is drawn (table inches) when its action is [t] of the way ([FxTiming.actionT]); null when it is not on the table. */
    fun followed(fx: Fx, view: ViewState, t: Float, board: tc.engine.sim.Board? = null): Pair<Float, Float>? =
        view.models.firstOrNull { it.id == fx.motion.actor && it.pos.x >= 0 }?.let { FxPose.centre(it, view, fx.motion, t, board) }

    /** APP-194: how far the camera has eased [ms] into following, from where it was (0) to standing on the unit (1). */
    fun followEase(ms: Long): Double = (ms.toDouble() / FOLLOW_MS).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
    const val FOLLOW_MS = 250

    /** APP-237: how long the camera takes to reach the unit it locks on, and the zoom under which it also comes closer (the whole field), as [forPrompt] frames it. */
    const val LOCK_MS = 300
    const val LOCK_ZOOM = 1.5

    /** APP-194: [now] is the next part of the same move as [before] (APP-183), so a player who took the camera during that part keeps it. */
    fun goesOn(before: Fx, now: Fx): Boolean {
        val a = before.motion as? Motion.Travel ?: return false
        return a.part && now.motion is Motion.Travel && now.motion.actor == a.actor
    }

    /** Aiming: the middle of the attacker and the target, both on screen. */
    fun forAim(attacker: ModelView, target: ModelView): Shot =
        Shot((attacker.atX + target.atX) / 2.0, (attacker.atY + target.atY) / 2.0, Math.abs(attacker.atX - target.atX) / 2.0 + MARGIN, Math.abs(attacker.atY - target.atY) / 2.0 + MARGIN, 350,
            points = listOf(point(attacker), point(target)))

    /** APP-182: choosing a target: the attacker and every model it could take on screen, centred on the middle of their box. */
    fun forTargets(attacker: ModelView, targets: List<ModelView>): Shot {
        val all = (targets.filter { it.id != attacker.id } + attacker).map { point(it) }
        val x0 = all.minOf { it.x }; val x1 = all.maxOf { it.x }; val z0 = all.minOf { it.z }; val z1 = all.maxOf { it.z }
        val shot = Shot((x0 + x1) / 2, (z0 + z1) / 2, (x1 - x0) / 2 + MARGIN, (z1 - z0) / 2 + MARGIN, 350)
        return if (all.size == 1) shot.copy(single = true) else shot.copy(points = all)
    }

    /**
     * APP-141: how many steps of 22.5° ([TableCamera.turned], -7..8) to turn [cam] so that the aim [shot] (the attacker and the target, or every target) shows as large as it
     * can, which lays the two side by side across the screen. 0 unless a turn shows them at least [TURN_GAIN] times larger than the view as it is; of
     * turns that do about equally well, the smallest. APP-182: with a [board], only the turns from which the most of the shot's points are in plain
     * view ([TableCamera.sees]) are looked at, so the view also turns to see past a wall.
     */
    fun aimTurn(shot: Shot, cam: TableCamera, w: Double, h: Double, insets: ViewInsets = ViewInsets.NONE, board: Board? = null, cut: HeightCut = HeightCut.NONE): Int {
        val views = (1 - TableCamera.STEPS / 2..TableCamera.STEPS / 2).associateWith { cam.turned(it).framing(shot, w, h, insets) }
        val seen = views.mapValues { (_, c) -> if (board == null) 0 else inView(shot, c, board, cut) }
        val zooms = views.filterKeys { seen.getValue(it) == seen.values.max() }.mapValues { it.value.zoom }
        val now = zooms[0]   // null: another turn shows more of them
        val least = maxOf(if (now == null) 0.0 else now * TURN_GAIN, zooms.values.max() * 0.98)
        return zooms.filterValues { it >= least }.keys.minByOrNull { Math.abs(it) } ?: 0
    }

    /** APP-182: how many of the [shot]'s points [cam] has in plain view once it stands still: the middle of the body, no wall or tall piece before it. */
    fun inView(shot: Shot, cam: TableCamera, board: Board, cut: HeightCut = HeightCut.NONE): Int = cam.copy(spinDeg = 0.0).let { c -> shot.points.count { p -> c.sees(V3(p.x, p.y + p.h / 2, p.z), board, cut = cut) } }

    /** Previewing a unit: it and every enemy it could target ([points], cells); null when there is nothing to frame. */
    fun forPreview(points: List<Pos>): Shot? {
        if (points.isEmpty()) return null
        val minX = points.minOf { it.x } + 0.5; val maxX = points.maxOf { it.x } + 0.5
        val minY = points.minOf { it.y } + 0.5; val maxY = points.maxOf { it.y } + 0.5
        return Shot((minX + maxX) / 2, (minY + maxY) / 2, (maxX - minX) / 2 + MARGIN, (maxY - minY) / 2 + MARGIN, 400)
    }

    /** APP-98: a question about one model ([CameraFocus]): it and the ground round it, a medium zoom. */
    fun forPrompt(m: ModelView): Shot = Shot(m.atX.toDouble(), m.atY.toDouble(), AROUND, AROUND, 400)

    /** Move or Dash pressed: the active model with its reach of [radius] inches. */
    fun forFocus(active: ModelView, radius: Float): Shot {
        val r = radius + 1.5
        return Shot(active.atX.toDouble(), active.atY.toDouble(), r, r, 350)
    }
}
