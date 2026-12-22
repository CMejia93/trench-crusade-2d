package tc.app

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
 * APP-48 (docs/plans/2026-12-13-app-48-hud-camera-controls.md): where the tactical HUD puts its pieces, so the camera controls, the force
 * counter and the target card never meet. The ☰ / turn row sits at the top left (6 dp in, 28 dp high); the camera bar at the top right corner in both
 * orientations (APP-138), the ☰ row ending before it; the force counter (APP-80) is at the top centre in portrait (APP-150) and at the bottom right in
 * landscape; the bottom right also holds, when an attack is armed, the target card above it
 * ([CARD_BOTTOM] up from the bottom).
 */
internal object HudLayout {
    /** APP-87: the camera row's buttons are this much larger than the map buttons. */
    const val CAMERA_SCALE = 1.15f
    /** Top of the camera row (APP-87): in the top right corner, at the top inset (both orientations, APP-138). */
    val CAMERA_TOP: Dp = 6.dp
    /** Under the Menu row (6 dp padding + 28 dp buttons + 6 dp gap): where the calculation bars go under both rows on a narrow screen. */
    val ROW_BELOW: Dp = 40.dp
    /** Room the camera row takes from the right edge (three 30 dp buttons × [CAMERA_SCALE], 6 dp apart, plus its 6 dp margin, with a little air). */
    val CAMERA_WIDTH: Dp = 126.dp
    /** The camera row's height: one row of 28 dp buttons × [CAMERA_SCALE]. */
    val CAMERA_HEIGHT: Dp = 33.dp
    /** Under the ☰ row: where the roll strip's top spots start. */
    val TOP_CLEAR: Dp = 46.dp
    /** APP-133: the widest the top-centre column (odds, charge and tests bars, the cover note) gets in portrait. */
    val CALC_MAX: Dp = 340.dp
    /** APP-150: the widest the column gets in landscape, and the room its bars need to lay out as one row there. */
    val CALC_MAX_WIDE: Dp = 600.dp
    val CALC_ONE_ROW_MIN: Dp = 420.dp
    /** APP-133: the narrowest the column may get beside the ☰ row and the camera bar before it moves under them. */
    val CALC_MIN: Dp = 200.dp
    /** APP-133: the column's gap from the pieces beside and above it. */
    val CALC_GAP: Dp = 6.dp

    /** APP-133: the top-centre column's room: the same [start] and [end] inset, so its centre is the screen's centre, its [top], and how its bars are [shape]d (APP-150). */
    data class CalcPlacement(val start: Dp, val end: Dp, val top: Dp, val shape: CalcShape = CalcShape())

    /**
     * APP-133: the column is centred on the screen with the same inset on both sides, the larger of the ☰ row's right edge and the camera
     * bar's width, so it never runs under either. When that leaves under [CALC_MIN] (a portrait phone) it goes under the ☰ row and the camera
     * bar instead, with a small margin on both sides. The measured edges are null before the first layout.
     * APP-149: a measured edge that is negative or not finite (a frame measured mid-rotation) counts as unmeasured, and no inset is ever
     * negative: Compose throws "Padding must be non-negative".
     * APP-150: in landscape ([wide]) the bars take the whole room between the insets, up to [CALC_MAX_WIDE], as one row from
     * [CALC_ONE_ROW_MIN] up. [counterBottom] is the force counter's bottom when it sits under the ☰ row (portrait): the column starts under it.
     */
    fun calcPlacement(screenW: Dp, topRight: Dp?, topBottom: Dp?, cameraBottom: Dp?, wide: Boolean = false, counterBottom: Dp? = null): CalcPlacement {
        val side = maxOf(measured(topRight) ?: 0.dp, CAMERA_WIDTH) + CALC_GAP
        val at = if (screenW - side * 2 >= CALC_MIN) CalcPlacement(side, side, 4.dp) else {
            val below = maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT))
            CalcPlacement(CALC_GAP, CALC_GAP, below + 4.dp)
        }
        val room = (screenW - at.start - at.end).coerceIn(0.dp, CALC_MAX_WIDE)
        val top = maxOf(at.top, measured(counterBottom)?.let { it + 4.dp } ?: 0.dp)
        return CalcPlacement(at.start.coerceAtLeast(0.dp), at.end.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp),
            if (wide) CalcShape(room, fill = true, oneRow = room >= CALC_ONE_ROW_MIN) else CalcShape())
    }

    /** APP-150: the force counter's [top] in portrait; [inRow]: beside the ☰ row and the camera bar, else under them. */
    data class CounterTop(val top: Dp, val inRow: Boolean)
    /** The counter's height as drawn (a 26 dp badge and its padding), until it has been measured. */
    val COUNTER_HEIGHT: Dp = 34.dp

    /**
     * APP-150 (docs/plans/2026-12-19-app-150-portrait-counter-and-landscape-odds-bar.md): where the force counter goes in portrait, always
     * centred on the screen: level with the ☰ row when it fits between that row and the camera bar, else under both. Null in landscape (it
     * stays at the bottom right). A measured edge or size that is missing, negative or not finite counts as unmeasured (APP-149).
     */
    fun counterTop(screenW: Dp, wide: Boolean, topRight: Dp?, topBottom: Dp?, counterW: Dp?, counterH: Dp?): CounterTop? {
        if (wide) return null
        val half = (measured(counterW) ?: COUNTER_WIDTH) / 2
        val left = (measured(topRight) ?: menuRowMaxWidth(screenW)) + CALC_GAP
        val right = screenW - CAMERA_WIDTH - CALC_GAP
        if (screenW / 2 - half >= left && screenW / 2 + half <= right)
            return CounterTop((CAMERA_TOP + (CAMERA_HEIGHT - (measured(counterH) ?: COUNTER_HEIGHT)) / 2).coerceAtLeast(4.dp), true)
        return CounterTop(maxOf(measured(topBottom) ?: ROW_BELOW, CAMERA_TOP + CAMERA_HEIGHT) + 4.dp, false)
    }

    /** APP-150: the full-size counter (about 120 dp) does not fit beside the camera bar, centred, on a phone this narrow: it is drawn smaller. */
    fun counterCompact(screenW: Dp, wide: Boolean): Boolean = !wide && (screenW / 2 - CAMERA_WIDTH - CALC_GAP) * 2 < 130.dp

    /** APP-149: a measured edge, or null when it is missing, negative or not finite. */
    private fun measured(v: Dp?): Dp? = v?.takeIf { it.value.isFinite() && it.value >= 0f }

    /** In portrait the calculation bars start this far from the left edge (the room the old roster rail kept, APP-48). */
    val RAIL_WIDTH: Dp = 56.dp
    /** APP-80: the force counter's widest size (two 26 dp badges, two counts and "vs"); the action bar ends left of it in landscape. */
    val COUNTER_WIDTH: Dp = 160.dp
    /** APP-83: the room the force counter takes at the bottom right in landscape (6 dp margin, its height, a little air). */
    val COUNTER_BOTTOM_ROOM: Dp = 76.dp
    /** APP-134: the room the Turn panel takes at the bottom left in landscape (6 dp margin, its height, a little air); the point-ACTION aim buttons sit above it. */
    val TURN_ROOM: Dp = 44.dp
    /** APP-53: the share of the screen height the model sheet's bottom sheet may take in portrait. */
    const val SHEET_PORTRAIT = 0.55f
    /** APP-83: the model sheet's share of the screen width in landscape, its narrowest size, and the gap it keeps from the edges and the HUD pieces. */
    const val SHEET_SHARE = 0.30f
    val SHEET_MIN: Dp = 220.dp
    val SHEET_GAP: Dp = 8.dp
    /** The target card's distance from the bottom of the screen (it clears the − + row the Classic layout kept there). */
    val CARD_BOTTOM: Dp = 52.dp
    /** The card's height before it has been measured (a target name, weapon line, chances and buttons). */
    val CARD_GUESS: Dp = 130.dp
    /** Screens narrower than this (portrait phones) push the calculation bars right of the camera bar. */
    val NARROW: Dp = 600.dp
    /**
     * APP-49: the bands the HUD covers, kept out of the camera's framing: the top (☰ row, camera bar, calculation bars) and the bottom
     * (action bar), in dp. The force counter only takes a corner (APP-80), so no side band.
     */
    const val INSET_TOP = 110.0
    /** APP-128: one row of [BAR_BTN_H] buttons in their frame (58 dp) and its 6 dp margin, with a little air. */
    const val INSET_BOTTOM = 70.0
    /** APP-28 H6, APP-128: in portrait the action bar may take two rows of [BAR_BTN_H] buttons (111 dp) and its 6 dp margin: the room it takes. */
    const val INSET_BOTTOM_PORTRAIT = 122.0
    /** APP-141: the roll strip's height until it has been measured. */
    val STRIP_GUESS: Dp = 76.dp
    /** APP-141: the room the caption of the opponent's action takes at the bottom. */
    val CAPTION_ROOM: Dp = 56.dp
    /** The most of the screen's height one of [momentInsets]' bands takes. */
    private const val MOMENT_MAX = 0.55

    /**
     * APP-141: the bands left by the HUD pieces that show at the moment, for the framing of an action or an aim (the resting bands above stay for
     * previews): [tops] are the bottom edges of the pieces along the top, [bottoms] the top edges of those along the bottom, both from the
     * screen's top; null or unmeasured ones do not count.
     */
    fun momentInsets(screenW: Dp, screenH: Dp, tops: List<Dp?>, bottoms: List<Dp?>, left: Dp = 0.dp): tc.engine.play.ViewInsets {
        val top = tops.mapNotNull { measured(it) }.maxOrNull() ?: 0.dp
        val bottom = bottoms.mapNotNull { measured(it) }.minOrNull()?.let { screenH - it } ?: 0.dp
        return tc.engine.play.ViewInsets.of(screenW.value.toDouble(), screenH.value.toDouble(), left.value.toDouble(), top.value.toDouble(), 0.0, bottom.value.toDouble(),
            if (top + bottom > screenH * 0.8f) 0.4 else MOMENT_MAX)
    }
    /** APP-141: whether a corner piece from [left] to [right] reaches into the middle third of the screen (else it stands clear of what is framed). */
    fun inMiddle(screenW: Dp, left: Dp, right: Dp): Boolean = right > screenW / 3 && left < screenW * 2 / 3
    /** APP-28 H4: the share of the screen height the prompt sheet takes, and the width of its line and button beside the list in landscape. */
    const val PROMPT_WIDE = 0.42f
    const val PROMPT_PORTRAIT = 0.4f
    val PROMPT_FOOTER: Dp = 210.dp
    fun promptHeight(wide: Boolean, screenHeight: Dp): Dp = screenHeight * (if (wide) PROMPT_WIDE else PROMPT_PORTRAIT)
    /**
     * APP-180: in landscape the prompt sheet slides in from the left, under the ☰ row, to be in reach of the thumb. Its width: 40% of the screen,
     * but ending about where the centred roll strip begins, and never under [PROMPT_SIDE_MIN].
     */
    val PROMPT_SIDE_MIN: Dp = 260.dp
    fun promptSideWidth(screenW: Dp): Dp = minOf(screenW * 0.4f, (screenW - STRIP_WIDTH) / 2 - 6.dp).coerceAtLeast(PROMPT_SIDE_MIN).coerceAtMost(screenW - 12.dp)
    /**
     * APP-96: the deployment row along the bottom (it replaces the prompt sheet while you deploy in the HUD): its height (the note line, a
     * token's picture, name, base size and ⓘ, and the frame), a token's width and picture, and the width of "Deploy the rest" at its end.
     * It spans the width like the prompt sheet, so in landscape the force counter goes above it ([counterBottom]).
     */
    val DEPLOY_ROW_H: Dp = 136.dp
    val DEPLOY_TOKEN_W: Dp = 72.dp
    val DEPLOY_FIGURE: Dp = 44.dp
    val DEPLOY_REST_W: Dp = 120.dp
    /** APP-96: the band the row and its 6 dp margin take at the bottom, kept out of the camera's framing. */
    fun deployRoom(): Dp = DEPLOY_ROW_H + 6.dp
    /** The roll strip's width as drawn (APP-94), and the full roll card's when the strip is tapped (APP-49): never narrower than the strip. */
    val STRIP_WIDTH: Dp = 220.dp * ROLL_SCALE
    val CARD_WIDTH: Dp = maxOf(260.dp, STRIP_WIDTH)
    /**
     * APP-131: the roll strip's top, always centred on the screen: 4 dp from the top when the room between the ☰ row's right edge ([topRight]) and the
     * camera bar's left edge ([cameraLeft]) holds a strip [width] wide with [CALC_GAP] on each side, else under both ([topBottom], [cameraBottom]).
     * A missing or unmeasured edge counts as the ☰ row and camera bar's own sizes.
     * APP-164: in [portrait] it is never beside them: always under the ☰ row, the camera bar and the force counter ([counterBottom], when measured).
     */
    fun rollTop(screenW: Dp, width: Dp, topRight: Dp?, topBottom: Dp?, cameraLeft: Dp?, cameraBottom: Dp?, portrait: Boolean = false, counterBottom: Dp? = null): Dp {
        if (portrait) return maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT), measured(counterBottom) ?: 0.dp) + 4.dp
        val left = (measured(topRight) ?: menuRowMaxWidth(screenW)) + CALC_GAP
        val right = (measured(cameraLeft) ?: (screenW - CAMERA_WIDTH)) - CALC_GAP
        if ((screenW - width) / 2 >= left && (screenW + width) / 2 <= right) return 4.dp
        return maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT)) + 4.dp
    }

    /** APP-164: the roll strip's (or pinned card's) width: the screen's width less 6 dp each side in portrait, else as drawn. */
    fun rollWidth(screenW: Dp, portrait: Boolean, pinned: Boolean): Dp =
        if (portrait) screenW - 12.dp else (if (pinned) CARD_WIDTH else STRIP_WIDTH).coerceAtMost(screenW - 12.dp)

    /**
     * APP-80: the force counter's distance from the bottom edge in landscape (in portrait it is at the top, [counterTop]): above the prompt sheet ([prompt], its height) when it shows; above the action
     * bar ([bar], its room) when the bar would reach it (APP-128: [BarLayout.counterAbove]); 6 dp otherwise.
     */
    fun counterBottom(prompt: Dp?, bar: Dp?): Dp = when {
        prompt != null -> prompt + 12.dp
        bar != null -> bar + 6.dp
        else -> 6.dp
    }

    /** APP-128: the action bar's buttons: all one size, from [BAR_BTN_MAX] wide down to [BAR_BTN_MIN] as more show, [BAR_BTN_H] high. */
    val BAR_BTN_MAX: Dp = 88.dp
    val BAR_BTN_MIN: Dp = 56.dp
    val BAR_BTN_H: Dp = 48.dp
    /** APP-128: the gap between two buttons, and the bar frame's padding round them. */
    val BAR_GAP: Dp = 5.dp
    val BAR_PAD: Dp = 5.dp

    /**
     * APP-128 (docs/plans/2026-12-18-app-127-base-fill-and-centred-bar.md): the action bar centred on a [screenW] wide screen with [n] buttons
     * of one width. The width is the room shared out by the buttons, at most [BAR_BTN_MAX]; it only shrinks as [n] grows. Landscape ([wide]):
     * one row in the room the force counter leaves on both sides, so the bar never meets it; when that room would make the buttons narrower than
     * [BAR_BTN_MIN], the buttons stay at the narrowest size on the whole width and the counter goes above the bar. Portrait: one row while [n]
     * buttons fit at the narrowest size, else two rows of `ceil(n / 2)` at the narrowest size; the counter is at the top of the screen (APP-150), so nothing sits above the bar.
     */
    fun barLayout(screenW: Dp, n: Int, wide: Boolean): BarLayout {
        val count = n.coerceAtLeast(1)
        fun fit(room: Dp, k: Int): Dp = (room - BAR_PAD * 2 - BAR_GAP * (k - 1)) / k
        val full = screenW - 12.dp
        if (wide) {
            val clear = fit(screenW - (COUNTER_WIDTH + 12.dp) * 2, count)
            return if (clear >= BAR_BTN_MIN) BarLayout(clear.coerceAtMost(BAR_BTN_MAX), 1, count, counterAbove = false)
            else BarLayout(minOf(BAR_BTN_MIN, fit(full, count)), 1, count, counterAbove = true)
        }
        val one = fit(full, count)
        if (one >= BAR_BTN_MIN) return BarLayout(one.coerceAtMost(BAR_BTN_MAX), 1, count, counterAbove = false)
        val perRow = (count + 1) / 2
        return BarLayout(minOf(BAR_BTN_MIN, fit(full, perRow)), 2, perRow, counterAbove = false)
    }

    /**
     * APP-83: where the model sheet goes in landscape: [SHEET_SHARE] of the width at the right edge ([SHEET_GAP] in), its top [SHEET_GAP]
     * under the camera row, its bottom [SHEET_GAP] above the highest piece along the bottom ([bottomTops]: the tops of the action bar, the
     * message area, the bottom sheets and the force counter, measured from the top), and never the full height.
     */
    fun sheetBounds(screenW: Dp, screenH: Dp, bottomTops: List<Dp>): SheetBounds {
        val top = CAMERA_TOP + CAMERA_HEIGHT + SHEET_GAP
        val lowest = (bottomTops + (screenH - INSET_BOTTOM.dp)).minOrNull()!!
        val bottom = (screenH - lowest + SHEET_GAP).coerceAtLeast(SHEET_GAP)
        val width = (screenW * SHEET_SHARE).coerceAtLeast(SHEET_MIN).coerceAtMost(screenW - SHEET_GAP * 2)
        return SheetBounds(width, top, bottom, (screenH - top - bottom).coerceAtLeast(80.dp))
    }

    /**
     * The camera row's offset from the top right corner: always in the corner, [CAMERA_TOP] down and 6 dp in, in both orientations
     * (APP-87, APP-138). The Menu row ends before it ([menuRowMaxWidth]), so the two never meet.
     */
    fun cameraOffset(): Pair<Dp, Dp> = 6.dp to CAMERA_TOP

    /** APP-138: the widest the ☰ row (its 6 dp padding aside) may be on a [screenW] wide screen: it ends [CAMERA_WIDTH] + 12 dp before the right edge. */
    fun menuRowMaxWidth(screenW: Dp): Dp = (screenW - CAMERA_WIDTH - 12.dp - 6.dp).coerceAtLeast(0.dp)

    /** APP-138: under this room the ☰ row's text chips (the 🎲 turn chip, "Your choice") show their icon only. */
    val MENU_ROW_COMPACT: Dp = 300.dp
    fun menuRowCompact(screenW: Dp): Boolean = menuRowMaxWidth(screenW) < MENU_ROW_COMPACT
}

/**
 * APP-49: the board panes tell the HUD where models stand on screen, in the pane's pixels, for the views's resting framing (where a camera
 * glide is heading, not where it is now). Read once per roll; setting it never recomposes the board (fps rule from APP-8 / APP-28).
 */
internal class FocusCtl {
    var project: ((List<Int>) -> List<Pair<Float, Float>>)? = null
    /** APP-98: the table point the camera looks at, in inches. */
    var centre: (() -> androidx.compose.ui.geometry.Offset)? = null
    /** APP-96: the table point in inches under a point in the window (null off the table), for a model dragged in from the deployment row. */
    var toTable: ((androidx.compose.ui.geometry.Offset) -> androidx.compose.ui.geometry.Offset?)? = null
}

/**
 * APP-87: the tactical HUD's camera controls, one row in the top right corner, [HudLayout.CAMERA_SCALE] larger than the map buttons: ⟲ back
 * to the match's starting angle and framing, ⤢ the whole field, and the 2D/3D switch. Turning, zoom and the ground legend went (pinch,
 * a tap on a side edge (APP-97) and the map itself do them). In the Eye view (APP-13) ⤢ goes back to the table camera, and (APP-165) − and +
 * zoom out and in, with a "×2.5" label while zoomed ([eyeZoom]).
 * [switch] is the button `GameScreen` already draws (lock ring).
 */
@Composable
internal fun HudCameraBar(eye: Boolean, switch: @Composable () -> Unit, onCam: (String) -> Unit, onEyeBack: () -> Unit, modifier: Modifier = Modifier,
    eyeZoom: Double = 1.0, onEyeZoom: (Double) -> Unit = {},
    /** MOVE-17: the Ground / Upper switch, under the row; null on a table without decks. */
    level: (@Composable () -> Unit)? = null) = Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
    Row( horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (eye) {
            // APP-165: zoom in and out by EYE_ZOOM_STEP, with how far it is zoomed while it is
            if (eyeZoom > 1.005) Text(eyeZoomLabel(eyeZoom), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            MapButton("−", enabled = eyeZoom > 1.005, scale = HudLayout.CAMERA_SCALE) { onEyeZoom(1 / EYE_ZOOM_STEP) }
            MapButton("+", enabled = eyeZoom < tc.engine.play.EyeCamera.FOV_DEG / tc.engine.play.EyeCamera.MIN_FOV_DEG - 0.005, scale = HudLayout.CAMERA_SCALE) { onEyeZoom(EYE_ZOOM_STEP) }
            MapButton("⤢", scale = HudLayout.CAMERA_SCALE, onClick = onEyeBack)
            return@Row
        }
        MapButton("⟲", scale = HudLayout.CAMERA_SCALE) { onCam("reset") }
        MapButton("⤢", scale = HudLayout.CAMERA_SCALE) { onCam("fit") }
        switch()
    }
    if (!eye) level?.invoke()
}

/**
 * APP-150: how the top-centre bars are drawn: at most [max] wide, [fill]ing that width (landscape) or only as wide as their text (portrait),
 * as one row ([oneRow]) or two lines.
 */
internal data class CalcShape(val max: Dp = HudLayout.CALC_MAX, val fill: Boolean = false, val oneRow: Boolean = false)
internal val LocalCalcShape = androidx.compose.runtime.compositionLocalOf { CalcShape() }

/** APP-83: the model sheet's place in landscape: its width, its distance from the top and from the bottom, and its tallest size. */
/** APP-128: the action bar's shape: every button [buttonW] wide, in [rows] rows of at most [perRow]; [counterAbove]: the force counter sits above it (landscape only, APP-150). */
internal data class BarLayout(val buttonW: Dp, val rows: Int, val perRow: Int, val counterAbove: Boolean) {
    /** The bar's size with its frame: as wide as its widest row, as high as its rows. */
    val width: Dp get() = buttonW * perRow + HudLayout.BAR_GAP * (perRow - 1) + HudLayout.BAR_PAD * 2
    val height: Dp get() = HudLayout.BAR_BTN_H * rows + HudLayout.BAR_GAP * (rows - 1) + HudLayout.BAR_PAD * 2
}
internal data class SheetBounds(val width: Dp, val top: Dp, val bottom: Dp, val maxHeight: Dp)

/** APP-165: one press of the Eye view's + or − zooms by this much. */
internal const val EYE_ZOOM_STEP = 1.5

/** APP-165: how far the Eye view is zoomed, as "×2.5" (one decimal, none for a whole number). */
internal fun eyeZoomLabel(zoom: Double): String {
    val tenths = kotlin.math.floor(zoom * 10 + 0.5).toInt()
    return "×" + if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}
