package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import tc.engine.i18n.Tr
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color

/**
 * APP-284 (docs/plans/2026-12-30-app-282-284-match-screen.md): what the match screen's panels share: which edge each one is at ([edgeOf]), what they leave free for a framing and
 * how much of the screen they cover. Their places and sizes are [HudGrid]'s.
 */
internal object HudLayout {
    /** The one table of the panels: information at the left in landscape ([wide]) and at the top in portrait, menus at the right and at the bottom (APP-294: a question too), the notes at the bottom (APP-293: in portrait over the bottom row, unless a menu is there). */
    fun edgeOf(panel: HudPanel, wide: Boolean): SlideEdge = when (panel) {
        HudPanel.ROLLS, HudPanel.ODDS, HudPanel.STATS -> if (wide) SlideEdge.LEFT else SlideEdge.TOP
        HudPanel.PROMPT, HudPanel.BAR, HudPanel.TARGETS, HudPanel.DEPLOY, HudPanel.MOVE, HudPanel.PLACE -> if (wide) SlideEdge.RIGHT else SlideEdge.BOTTOM
        HudPanel.NOTE -> SlideEdge.BOTTOM
    }

    /** The share of a [screenW] x [screenH] screen that [rects] cover, in dp; where two lie over each other it counts once. */
    fun coverage(rects: Collection<tc.engine.play.ScreenRect>, screenW: Dp, screenH: Dp): Double {
        val w = screenW.value.toDouble(); val h = screenH.value.toDouble()
        val on = rects.filter { !it.isEmpty }
        val xs = (on.flatMap { listOf(it.left, it.right) }.map { it.coerceIn(0.0, w) }).distinct().sorted()
        val ys = (on.flatMap { listOf(it.top, it.bottom) }.map { it.coerceIn(0.0, h) }).distinct().sorted()
        var area = 0.0
        for ((x0, x1) in xs.zipWithNext()) for ((y0, y1) in ys.zipWithNext())
            if (on.any { it.left <= x0 && it.right >= x1 && it.top <= y0 && it.bottom >= y1 }) area += (x1 - x0) * (y1 - y0)
        return area / (w * h)
    }

    /**
     * APP-216: where 🎯 Fire stands by [unit], the point aimed at: under it, or over it when there is no room below, on the map and off
     * [panels]. Null when the point is off the map.
     */
    fun underMark(unit: tc.engine.play.ScreenRect, screenW: Dp, screenH: Dp, panels: List<tc.engine.play.ScreenRect>): tc.engine.play.ScreenRect? {
        val w = screenW.value.toDouble(); val h = screenH.value.toDouble()
        val cx = (unit.left + unit.right) / 2; val cy = (unit.top + unit.bottom) / 2
        if (cx < 0 || cx > w || cy < 0 || cy > h) return null
        val touch = MARK_TOUCH.value.toDouble(); val wide = MARK_W.value.toDouble()
        fun box(x: Double, y: Double) = tc.engine.play.ScreenRect(x, y, x + wide, y + touch)
        /** The spot nearest ([x], [y]) on the map where the box meets no panel. */
        fun free(x: Double, y: Double): tc.engine.play.ScreenRect {
            val mx = (w - wide).coerceAtLeast(0.0); val my = (h - touch).coerceAtLeast(0.0)
            val x0 = x.coerceIn(0.0, mx); val y0 = y.coerceIn(0.0, my)
            val xs = listOf(x0, 0.0, mx) + panels.flatMap { listOf(it.right, it.left - wide) }
            val ys = listOf(y0, 0.0, my) + panels.flatMap { listOf(it.bottom, it.top - touch) }
            var best: tc.engine.play.ScreenRect? = null; var far = Double.MAX_VALUE
            for (px in xs) for (py in ys) {
                if (px < 0.0 || px > mx || py < 0.0 || py > my) continue
                val d = (px - x0) * (px - x0) + (py - y0) * (py - y0)
                if (d >= far) continue
                val r = box(px, py)
                if (panels.none { it.overlaps(r) }) { best = r; far = d }
            }
            return best ?: box(x0, y0)
        }
        val ax = (cx - wide / 2).coerceIn(0.0, (w - wide).coerceAtLeast(0.0))
        val under = maxOf(unit.bottom, cy + touch / 2); val over = minOf(unit.top, cy - touch / 2) - touch
        return listOf(box(ax, under), box(ax, over)).firstOrNull { r -> r.top >= 0.0 && r.bottom <= h && panels.none { it.overlaps(r) } } ?: free(ax, under)
    }

    /** APP-216: the size of the mark that takes a touch. */
    val MARK_TOUCH: Dp = 48.dp
    val MARK_W: Dp = 112.dp

    /** APP-149: a measured edge, or null when it is missing, negative or not finite. */
    private fun measured(v: Dp?): Dp? = v?.takeIf { it.value.isFinite() && it.value >= 0f }

    /** The edge the panels over the whole match leave round them. */
    val FULL_EDGE: Dp = 6.dp
    /** APP-141: the roll strip's height in portrait until it has been measured. */
    val STRIP_GUESS: Dp = 76.dp
    /** The most of the screen's height one of [momentInsets]' bands takes. */
    private const val MOMENT_MAX = 0.55

    /**
     * APP-141: the bands left by the HUD pieces that show at the moment, for the framing of an action or an aim (the resting bands above stay for
     * previews): [tops] are the bottom edges of the pieces along the top, [bottoms] the top edges of those along the bottom, both from the
     * screen's top; null or unmeasured ones do not count. [left] and [right]: what the side panels take of the width in landscape (APP-284).
     */
    fun momentInsets(screenW: Dp, screenH: Dp, tops: List<Dp?>, bottoms: List<Dp?>, left: Dp = 0.dp, right: Dp = 0.dp): tc.engine.play.ViewInsets {
        val top = tops.mapNotNull { measured(it) }.maxOrNull() ?: 0.dp
        val bottom = bottoms.mapNotNull { measured(it) }.minOrNull()?.let { screenH - it } ?: 0.dp
        return tc.engine.play.ViewInsets.of(screenW.value.toDouble(), screenH.value.toDouble(), left.value.toDouble(), top.value.toDouble(), right.value.toDouble(), bottom.value.toDouble(),
            if (top + bottom > screenH * 0.8f) 0.4 else MOMENT_MAX)
    }
}

/**
 * APP-49: the board panes tell the HUD where models stand on screen, in the pane's pixels, for the views's resting framing (where a camera
 * glide is heading, not where it is now). Read once per roll; setting it never recomposes the board (fps rule from APP-8 / APP-28).
 */
internal class FocusCtl {
    var project: ((List<Int>) -> List<Pair<Float, Float>>)? = null
    /** APP-216: where the middle of a cell stands on screen, as [project] tells a model's place; null when it is behind the camera. */
    var spot: ((tc.engine.sim.Pos) -> Pair<Float, Float>?)? = null
    /** APP-214: whether the camera is on its way somewhere. */
    var moving: (() -> Boolean)? = null
    /** APP-288: whether a glide, a swing or a ride moves the camera now. Not [moving], which leaves the swing out. */
    var running: (() -> Boolean)? = null
    /** APP-288: what the table that shows last sent its camera to: an action ([tc.engine.play.Fx.id]) or a look, and the number of its stop ([tc.engine.play.CameraStop]). */
    private var sent: Pair<Any, Int>? = null
    /** APP-288: the player has taken the camera since: it goes nowhere for the rest of that, and the dice do not wait for it. */
    var taken = false
        private set
    /** The camera is on its way to [stop] of [what], or had no way to go. */
    fun sent(what: Any, stop: Int = 0) { if (sent?.first != what) taken = false; sent = what to stop }
    fun hand() { taken = true }
    fun told(what: Any, stop: Int = 0): Boolean = sent?.let { it.first == what && it.second >= stop } == true
    /** APP-288: the camera has got to [stop] of [what] and stands still. */
    fun still(what: Any, stop: Int = 0): Boolean = told(what, stop) && (taken || running?.invoke() != true)
    /** APP-214: counts the board's layouts, so what follows [project] looks again after one. */
    var laid by mutableStateOf(0)
    /** APP-98: the table point the camera looks at, in inches. */
    var centre: (() -> androidx.compose.ui.geometry.Offset)? = null
    /** APP-96: the table point in inches under a point in the window (null off the table), for a model dragged in from the deployment row. */
    var toTable: ((androidx.compose.ui.geometry.Offset) -> androidx.compose.ui.geometry.Offset?)? = null
}

/** APP-184, APP-284: the tactical HUD's panels, for [HudLayout.edgeOf]: [ROLLS] the dice, [PROMPT] a question, [ODDS] an attack's chances, [STATS] a unit's summary; [BAR] the action bar, [TARGETS] a target being chosen (APP-182), [DEPLOY] the units to deploy or activate, [MOVE] and [PLACE] what waits for ✔ (APP-188); [NOTE] the notification. */
internal enum class HudPanel { ROLLS, PROMPT, ODDS, STATS, BAR, TARGETS, DEPLOY, MOVE, PLACE, NOTE }

/** APP-165: one press of the Eye view's + or − zooms by this much. */
internal const val EYE_ZOOM_STEP = 1.5

/** APP-165: how far the Eye view is zoomed, as "×2.5" (one decimal, none for a whole number). */
internal fun eyeZoomLabel(zoom: Double): String {
    val tenths = kotlin.math.floor(zoom * 10 + 0.5).toInt()
    return "×" + if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}
