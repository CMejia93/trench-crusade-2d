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
 */
internal data class AuraRing(val sourceId: Int, val cx: Float, val cy: Float, val r: Float, val buff: Boolean, val glyph: String, val name: String)

/**
 * APP-169: the auras to show. With [showAll] off: those whose source is [selectedId] (the selected or active model), plus every aura that reaches it;
 * with it on, all of them. An aura whose source is not on the table is never drawn.
 */
internal fun aurasShown(view: ViewState, selectedId: Int?, showAll: Boolean): List<AuraView> =
    view.auras.filter { a ->
        view.models.any { it.id == a.sourceId && it.alive && it.pos.x >= 0 } &&
            (showAll || (selectedId != null && (a.sourceId == selectedId || selectedId in a.reached)))
    }

/** [aurasShown] as rings, placed round their sources. */
internal fun auraRings(view: ViewState, selectedId: Int?, showAll: Boolean): List<AuraRing> =
    aurasShown(view, selectedId, showAll).mapNotNull { a ->
        val s = view.models.firstOrNull { it.id == a.sourceId } ?: return@mapNotNull null
        AuraRing(a.sourceId, s.atX, s.atY, (s.baseMm / 50.8 + a.radius).toFloat(), a.buff, a.glyph, a.name)
    }

/** Green-gold for an aura that helps whoever stands in it, red for one that harms. */
internal fun auraColor(buff: Boolean): Color = if (buff) Color(0xFFB9C94A) else Color(0xFFE0584A)

/** The glyph of an aura on a small disc, drawn where the ring is nearest the camera. */
internal fun DrawScope.auraBadge(ring: AuraRing, at: Offset, size: Float) {
    val c = auraColor(ring.buff)
    drawCircle(Color(0xEE1C1A17), size, at)
    drawCircle(c, size, at, style = Stroke(1.5f.dp.toPx()))
    drawPen(TextPen(bold = false).also { it.textSize = size * 1.15f; it.color = c.toArgb() }, ring.glyph, at.x, at.y + size * 0.42f)
}

private val DASH_AURA = PathEffect.dashPathEffect(floatArrayOf(12f, 9f))

/** APP-169, the 2D board: dashed rings on the ground, each with its glyph on the side nearest the camera (the bottom of the map). */
internal fun DrawScope.drawAuraRings(rings: List<AuraRing>, base: Float) {
    for (a in rings) {
        val c = auraColor(a.buff); val centre = Offset(a.cx * base, a.cy * base)
        drawCircle(c.copy(alpha = 0.08f), a.r * base, centre)
        drawCircle(c.copy(alpha = 0.85f), a.r * base, centre, style = Stroke(2.dp.toPx(), pathEffect = DASH_AURA))
    }
    for (a in rings) auraBadge(a, Offset(a.cx * base, (a.cy + a.r) * base), 9.dp.toPx())
}
