package tc.app

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import tc.engine.play.EffectPops
import tc.engine.play.ModelView
import tc.engine.play.StatusEffect
import tc.engine.play.StatusEffects

// APP-43 (docs/plans/2026-12-13-3d-projectiles-and-status-effects.md, E1-E2): the row of status effect icons over a model and the pops played
// once when an effect comes or goes. The 2D map (Board.kt) and the 3D table (HdBoard.kt) both draw them through these, at the point above the
// model's head they work out themselves.

/** The colour of an effect by kind: buffs gold-green, debuffs red, markers grey. */
internal fun effectColor(k: StatusEffect.Kind): Color = when (k) {
    StatusEffect.Kind.BUFF -> Color(0xFFC9D86A)
    StatusEffect.Kind.DEBUFF -> Color(0xFFFF5A4D)
    StatusEffect.Kind.MARKER -> Color(0xFFB9B1A6)
}

/** Whether a model's icon row is drawn (Options > Effect icons: all, mine, off). */
internal fun effectIconsFor(m: ModelView): Boolean = when (Settings.effectIcons) { 0 -> true; 1 -> m.mine; else -> false }

private val iconPaint = Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

/**
 * The icon row centred on [bottom] (its lower edge): at most 4 chips, buffs first, "+n" for the rest. Each chip is a dark rounded box edged in
 * the kind's colour with the effect's symbol and, for markers, the count. [s] is a chip's height in pixels.
 */
internal fun DrawScope.drawEffectRow(effects: List<StatusEffect>, bottom: Offset, s: Float) {
    if (effects.isEmpty()) return
    val (row, more) = StatusEffects.shown(effects)
    val labels = row.map { it to (it.icon + if (it.count > 0) "${it.count}" else "") } + (if (more > 0) listOf(null to "+$more") else emptyList())
    iconPaint.textSize = s * 0.72f
    val widths = labels.map { (_, t) -> maxOf(s, iconPaint.measureText(t) + s * 0.35f) }
    val gap = s * 0.12f
    var x = bottom.x - (widths.sum() + gap * (widths.size - 1)) / 2
    val top = bottom.y - s
    for ((i, l) in labels.withIndex()) {
        val (e, t) = l; val w = widths[i]
        val c = e?.let { effectColor(it.kind) } ?: Color(0xFFB9B1A6)
        drawRoundRect(Color(0xD9120E0A), Offset(x, top), Size(w, s), CornerRadius(s * 0.3f))
        drawRoundRect(c, Offset(x, top), Size(w, s), CornerRadius(s * 0.3f), style = Stroke(maxOf(1f, s * 0.08f)))
        text(iconPaint, t, x + w / 2, top + s * 0.76f, s * 0.72f, c)
        x += w + gap
    }
}

/** One pop: its text rises about two chips from [at] and fades; a gain is in the kind's colour, a loss grey. [k] is how far it has played (0..1). */
internal fun DrawScope.drawPop(pop: EffectPops.Pop, k: Float, at: Offset, s: Float) {
    val rise = s * 2.2f * k
    val alpha = if (k < 0.15f) k / 0.15f else (1f - (k - 0.15f) / 0.85f).coerceIn(0f, 1f)
    val c = (if (pop.gained) effectColor(pop.kind) else Color(0xFFB9B1A6)).copy(alpha = alpha)
    val size = s * (if (pop.gained) 1.0f + 0.25f * kotlin.math.sin(Math.PI * minOf(1f, k * 3f)).toFloat() else 0.9f)
    iconPaint.textSize = size
    text(iconPaint, pop.text, at.x + 1.5f, at.y - rise + 1.5f, size, Color.Black.copy(alpha = alpha * 0.7f))
    text(iconPaint, pop.text, at.x, at.y - rise, size, c)
}

/** A frame clock that runs only while [pops] has a pop to play (restarted when one is added), so a still map is not redrawn. */
@Composable
internal fun rememberPopClock(pops: EffectPops?): Long {
    var now by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    LaunchedEffect(pops, pops?.version) {
        val p = pops ?: return@LaunchedEffect
        while (true) {
            withFrameMillis { }
            now = android.os.SystemClock.uptimeMillis()
            if (!p.busy(now)) break
        }
    }
    return now
}
