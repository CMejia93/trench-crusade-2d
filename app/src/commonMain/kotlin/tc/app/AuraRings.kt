package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import tc.engine.play.AuraView
import tc.engine.play.ViewState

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
