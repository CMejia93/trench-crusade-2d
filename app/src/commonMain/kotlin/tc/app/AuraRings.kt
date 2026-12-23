package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.play.AuraView
import tc.engine.play.ModelView
import tc.engine.play.PointAction
import tc.engine.play.Prompt
import tc.engine.play.TargetKind
import tc.engine.play.Targeting
import tc.engine.play.ViewState
import tc.engine.play.WeaponRange
import tc.engine.sim.Action
import tc.engine.sim.BATTERY_MM
import tc.engine.sim.Geometry
import tc.engine.sim.Pos

/**
 * APP-169: an aura drawn as a ring on the ground round its source's base. [cx], [cy] are the base's centre in inches (map cells) and [r] the ring's radius
 * from there: the aura's reach plus the base radius, because the rules measure from the base's edge ([tc.engine.sim.GameState.within]).
 * APP-176: the auras of one model that reach equally far share one ring, with a note for each ([notes]).
 */
internal data class AuraRing(val sourceId: Int, val cx: Float, val cy: Float, val r: Float, val notes: List<AuraNote>) {
    /** The colours of its dashes: one, or both in turn when it helps some models and harms others (Amass Wealth). */
    val colors: List<Color> get() = notes.map { auraColor(it.buff) }.distinct()
}

/** One aura of a ring: its glyph badge, green-gold or red. */
internal data class AuraNote(val buff: Boolean, val glyph: String, val name: String)

/**
 * APP-169: the auras to show. With [showAll] off: those whose source is [selectedId] (the selected or active model), plus every aura that reaches it;
 * with it on, all of them. An aura whose source is not on the table is never drawn.
 */
internal fun aurasShown(view: ViewState, selectedId: Int?, showAll: Boolean): List<AuraView> =
    view.auras.filter { a ->
        view.models.any { it.id == a.sourceId && it.alive && it.pos.x >= 0 } &&
            (showAll || (selectedId != null && (a.sourceId == selectedId || selectedId in a.reached)))
    }

/** [aurasShown] as rings, placed round their sources; equal circles are one ring (APP-176). */
internal fun auraRings(view: ViewState, selectedId: Int?, showAll: Boolean): List<AuraRing> =
    aurasShown(view, selectedId, showAll).groupBy { it.sourceId to it.radius }.mapNotNull { (key, same) ->
        val (id, radius) = key
        val s = view.models.firstOrNull { it.id == id } ?: return@mapNotNull null
        AuraRing(id, s.atX, s.atY, (s.baseMm / 50.8 + radius).toFloat(), same.map { AuraNote(it.buff, it.glyph, it.name) })
    }

/** Green-gold for an aura that helps whoever stands in it, red for one that harms. */
internal fun auraColor(buff: Boolean): Color = if (buff) Color(0xFFB9C94A) else Color(0xFFE0584A)

/** The glyph of each aura of the ring on a small disc, side by side, drawn where the ring is nearest the camera. */
internal fun DrawScope.auraBadge(ring: AuraRing, at: Offset, size: Float) {
    val step = 2 * size + 2.dp.toPx()
    ring.notes.forEachIndexed { i, n ->
        val c = auraColor(n.buff); val p = Offset(at.x + (i - (ring.notes.size - 1) / 2f) * step, at.y)
        drawCircle(Color(0xEE1C1A17), size, p)
        drawCircle(c, size, p, style = Stroke(1.5f.dp.toPx()))
        drawPen(TextPen(bold = false).also { it.textSize = size * 1.15f; it.color = c.toArgb() }, n.glyph, p.x, p.y + size * 0.42f)
    }
}

private const val DASH_ON = 12f
private const val DASH_STEP = 21f
/** The dashes of colour [i] of [n] on one ring: each colour leaves room for the others' dashes. */
internal fun auraDash(i: Int, n: Int): PathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH_ON, n * DASH_STEP - DASH_ON), (n - i) % n * DASH_STEP)

/** APP-169, the 2D board: dashed rings on the ground, each with its glyph on the side nearest the camera (the bottom of the map). */
internal fun DrawScope.drawAuraRings(rings: List<AuraRing>, base: Float) {
    for (a in rings) {
        val cs = a.colors; val centre = Offset(a.cx * base, a.cy * base)
        drawCircle(cs.first().copy(alpha = 0.08f), a.r * base, centre)
        cs.forEachIndexed { i, c -> drawCircle(c.copy(alpha = 0.85f), a.r * base, centre, style = Stroke(2.dp.toPx(), pathEffect = auraDash(i, cs.size))) }
    }
    for (a in rings) auraBadge(a, Offset(a.cx * base, (a.cy + a.r) * base), 9.dp.toPx())
}

/**
 * APP-189: how far the active model reaches with what it can choose while a target is picked, as a ring on the ground: [r] is [range] plus the radius of the
 * base it is measured from (the model's, or a gun battery's), [half] the thin ring where Long Range begins (Rulebook p.21), null for what has none. What
 * reaches equally far from one place shares a ring ([names]). [sourceId]: the model it is round; null for a battery, which stands on [cell].
 */
internal data class ReachRing(val names: List<String>, val range: Int, val cx: Float, val cy: Float, val r: Float, val half: Float?, val color: Color, val sourceId: Int?, val cell: Pos) {
    val label: String get() = names.joinToString(" · ") + " $range\""
}

/** Rulebook p.17: a Charge is declared at an enemy within 12". */
private const val CHARGE_REACH = 12
private val REACH_COLORS = listOf(Color(0xFF7CC4F0), Color(0xFFF0A24B), Color(0xFFC79BEA), Color(0xFF8FD694), Color(0xFFF2D65C), Color(0xFFF08FA6))

/** Every weapon, spell, ability or Charge that [t] offers and that has a range. */
private fun offeredReaches(t: Targeting, p: Prompt.PickAction, points: List<PointAction>): List<WeaponRange> = when (t.kind) {
    TargetKind.ATTACKS -> p.ranges
    TargetKind.CHARGE -> listOf(WeaponRange("charge", ActCat.Charge.title, CHARGE_REACH))
    TargetKind.CASTS -> p.casts.filter { it.notSimulated == null }.mapNotNull { c -> c.reach?.let { WeaponRange(c.action.spell, spellName(c.action.spell), it) } } +
        points.filter { it.cast }.mapNotNull { a -> a.range?.let { WeaponRange(a.id, spellName(a.id), it) } }
    TargetKind.ANSWER -> emptyList()
}.distinctBy { it.id }

/** The ids of [offeredReaches] that count at [t]'s step: the chosen way's, or those of the point being aimed; null: all of them. */
private fun chosenReach(t: Targeting): Set<String>? =
    t.choice?.let { w -> w.point?.let { setOf(it.id) } ?: when (val a = w.action) { is Action.Shoot -> setOf(a.weaponId); is Action.Cast -> setOf(a.spell); is Action.Charge -> setOf("charge"); else -> emptySet() } }
        ?: t.entry?.takeIf { it.isPoint }?.points?.mapTo(HashSet()) { it.id }

/** APP-203: the ranges the Eye view's crosshair is judged by: those of the rings that show ([reachRings]). */
internal fun eyeReaches(t: Targeting, p: Prompt.PickAction, points: List<PointAction>): List<WeaponRange> =
    chosenReach(t).let { only -> offeredReaches(t, p, points).filter { only == null || it.id in only } }

/** The rings of [t]: every weapon that could be shot, every spell and ability offered that has a range, or the Charge; once one is chosen (or a point is aimed) only its own. */
internal fun reachRings(t: Targeting, p: Prompt.PickAction, points: List<PointAction>, me: ModelView): List<ReachRing> {
    val casts = p.casts.filter { it.notSimulated == null }
    val all = offeredReaches(t, p, points)
    // Long Range is for Ranged Attacks: the weapons, and the spells that make one
    val shots = if (t.kind == TargetKind.ATTACKS) all.mapTo(HashSet()) { it.id } else casts.filter { it.range != null }.mapTo(HashSet()) { it.action.spell } + points.filter { it.cast && !it.rend }.map { it.id }
    val only = chosenReach(t)
    val base = Geometry.radius(me.baseMm)
    return all.groupBy { it.range to it.battery }.entries.mapIndexedNotNull { i, (key, same) ->
        val shown = same.filter { only == null || it.id in only }.ifEmpty { return@mapIndexedNotNull null }
        val (range, gun) = key; val r0 = if (gun != null) Geometry.radius(BATTERY_MM) else base
        ReachRing(shown.map { it.name }.distinct(), range, gun?.let { it.x / 100f } ?: me.atX, gun?.let { it.y / 100f } ?: me.atY, (range + r0).toFloat(),
            if (shown.any { it.id in shots }) (range / 2.0 + r0).toFloat() else null, REACH_COLORS[i % REACH_COLORS.size], if (gun == null) me.id else null, gun?.cell ?: me.pos)
    }
}

private const val RIM = 96
/** The circle of radius [r] inches round [ring]'s centre, through [at] (table inches to screen pixels, null behind the camera); points far off the screen are left out. */
private fun DrawScope.rim(ring: ReachRing, r: Float, at: (ReachRing, Float, Float) -> Offset?): List<Offset?> = (0..RIM).map { i ->
    val q = 2 * kotlin.math.PI * i / RIM
    at(ring, ring.cx + r * kotlin.math.cos(q).toFloat(), ring.cy + r * kotlin.math.sin(q).toFloat())
        ?.takeIf { it.x > -2 * size.width && it.x < 3 * size.width && it.y > -2 * size.height && it.y < 3 * size.height }
}

private fun DrawScope.drawRim(rim: List<Offset?>, color: Color, stroke: Stroke) {
    val path = Path(); var pen = false
    for (q in rim) { if (q == null) pen = false else { if (pen) path.lineTo(q.x, q.y) else path.moveTo(q.x, q.y); pen = true } }
    drawPath(path, color, style = stroke)
}

/** APP-189, both tables: each ring, with the thin dashed one at half its range. */
internal fun DrawScope.drawReachRings(rings: List<ReachRing>, at: (ReachRing, Float, Float) -> Offset?) {
    for (g in rings) {
        drawRim(rim(g, g.r, at), g.color.copy(alpha = 0.9f), Stroke(2.dp.toPx()))
        g.half?.let { drawRim(rim(g, it, at), g.color.copy(alpha = 0.6f), Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))) }
    }
}

/** What each ring is and how far it reaches, on the part of it nearest the camera that shows inside [free] (the screen the HUD leaves). */
internal fun DrawScope.drawReachLabels(rings: List<ReachRing>, free: Rect, paint: TextPen, at: (ReachRing, Float, Float) -> Offset?) {
    val pen = TextPen(paint.bold).apply { textSize = 13.sp.toPx(); fakeBold = true }
    val spots = ringLabels(rings.map { rim(it, it.r, at).filterNotNull() }, rings.map { pen.measureText(it.label) / 2 + 8.dp.toPx() }, free, 26.dp.toPx())
    rings.forEachIndexed { i, g -> spots[i]?.let { rulerLabel(g.label, it, paint, g.color) } }
}

/** Where the labels of [rims] go: the lowest point of each inside [free] with room for the label ([halves]: half its width, [high]: its height) clear of the ones before it; null when there is none. */
internal fun ringLabels(rims: List<List<Offset>>, halves: List<Float>, free: Rect, high: Float): List<Offset?> {
    val put = ArrayList<Pair<Offset, Float>>()
    return rims.mapIndexed { i, rim ->
        val half = halves[i].coerceAtMost(free.width / 2)
        rim.filter { q -> q.x in free.left + half..free.right - half && q.y in free.top + high..free.bottom - high / 4 && put.none { (o, h) -> kotlin.math.abs(o.x - q.x) < h + half && kotlin.math.abs(o.y - q.y) < high } }
            .maxByOrNull { it.y }?.also { put += it to half }
    }
}

internal fun tc.engine.play.ScreenRect.toRect() = Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
