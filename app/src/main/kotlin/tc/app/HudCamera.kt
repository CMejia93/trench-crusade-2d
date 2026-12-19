package tc.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * APP-48 (docs/plans/2026-12-13-app-48-hud-camera-controls.md): where the tactical HUD puts its pieces, so the camera controls, the force
 * counter and the target card never meet. The ☰ / turn row sits at the top left (6 dp in, 28 dp high); the camera bar at the top right corner in both
 * orientations (APP-138), the ☰ row ending before it; the bottom right holds the force counter (APP-80) and, when an attack is armed, the target card above it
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
    /** APP-133: the widest the top-centre column (odds, charge and tests bars, the cover note) gets. */
    val CALC_MAX: Dp = 340.dp
    /** APP-133: the narrowest the column may get beside the ☰ row and the camera bar before it moves under them. */
    val CALC_MIN: Dp = 200.dp
    /** APP-133: the column's gap from the pieces beside and above it. */
    val CALC_GAP: Dp = 6.dp

    /** APP-133: the top-centre column's room: the same [start] and [end] inset, so its centre is the screen's centre, and its [top]. */
    data class CalcPlacement(val start: Dp, val end: Dp, val top: Dp)

    /**
     * APP-133: the column is centred on the screen with the same inset on both sides, the larger of the ☰ row's right edge and the camera
     * bar's width, so it never runs under either. When that leaves under [CALC_MIN] (a portrait phone) it goes under the ☰ row and the camera
     * bar instead, with a small margin on both sides. The measured edges are null before the first layout.
     * APP-149: a measured edge that is negative or not finite (a frame measured mid-rotation) counts as unmeasured, and no inset is ever
     * negative: Compose throws "Padding must be non-negative".
     */
    fun calcPlacement(screenW: Dp, topRight: Dp?, topBottom: Dp?, cameraBottom: Dp?): CalcPlacement {
        val side = maxOf(measured(topRight) ?: 0.dp, CAMERA_WIDTH) + CALC_GAP
        val at = if (screenW - side * 2 >= CALC_MIN) CalcPlacement(side, side, 4.dp) else {
            val below = maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT))
            CalcPlacement(CALC_GAP, CALC_GAP, below + 4.dp)
        }
        return CalcPlacement(at.start.coerceAtLeast(0.dp), at.end.coerceAtLeast(0.dp), at.top.coerceAtLeast(0.dp))
    }

    /** APP-149: a measured edge, or null when it is missing, negative or not finite. */
    private fun measured(v: Dp?): Dp? = v?.takeIf { it.value.isFinite() && it.value >= 0f }

    /** In portrait the calculation bars start this far from the left edge (the room the old roster rail kept, APP-48). */
    val RAIL_WIDTH: Dp = 56.dp
    /** APP-80: the force counter's widest size at the bottom right (two 26 dp badges, two counts and "vs"); the action bar ends left of it in landscape. */
    val COUNTER_WIDTH: Dp = 150.dp
    /** APP-83: the room the force counter takes at the bottom right in landscape (6 dp margin, its height, a little air). */
    val COUNTER_BOTTOM_ROOM: Dp = 44.dp
    /** APP-80: the room a move or aim waiting for ✔ (its row at the bottom) takes in portrait. */
    val CONFIRM_CLEAR: Dp = 64.dp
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
    /** APP-28 H4: the share of the screen height the prompt sheet takes, and the width of its line and button beside the list in landscape. */
    const val PROMPT_WIDE = 0.42f
    const val PROMPT_PORTRAIT = 0.4f
    val PROMPT_FOOTER: Dp = 210.dp
    fun promptHeight(wide: Boolean, screenHeight: Dp): Dp = screenHeight * (if (wide) PROMPT_WIDE else PROMPT_PORTRAIT)
    /** The roll strip's width as drawn (APP-94), and the full roll card's when the strip is tapped (APP-49): never narrower than the strip. */
    val STRIP_WIDTH: Dp = 220.dp * ROLL_SCALE
    val CARD_WIDTH: Dp = maxOf(260.dp, STRIP_WIDTH)
    /** Room kept round the acting models' points on screen (a standee or token is about this wide), dp. */
    const val FOCUS_PAD = 24.0

    /**
     * APP-80: the force counter's distance from the bottom edge: above the prompt sheet ([prompt], its height) when it shows; above the action
     * bar ([bar], its room) when the bar would reach it (APP-128: always in portrait, in landscape when [BarLayout.counterAbove]); in portrait
     * above a move or aim waiting for ✔; 6 dp otherwise.
     */
    fun counterBottom(wide: Boolean, prompt: Dp?, bar: Dp?, confirm: Boolean): Dp = when {
        prompt != null -> prompt + 12.dp
        bar != null -> bar + 6.dp
        wide -> 6.dp
        confirm -> CONFIRM_CLEAR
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
     * buttons fit at the narrowest size, else two rows of `ceil(n / 2)` at the narrowest size; the counter is always above the bar.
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
        if (one >= BAR_BTN_MIN) return BarLayout(one.coerceAtMost(BAR_BTN_MAX), 1, count, counterAbove = true)
        val perRow = (count + 1) / 2
        return BarLayout(minOf(BAR_BTN_MIN, fit(full, perRow)), 2, perRow, counterAbove = true)
    }

    /**
     * APP-83: where the model sheet goes in landscape: [SHEET_SHARE] of the width at the right edge ([SHEET_GAP] in), its top [SHEET_GAP]
     * under the camera row, its bottom [SHEET_GAP] above the highest piece along the bottom ([bottomTops]: the tops of the action bar, the
     * message area, the prompt sheet and the force counter, measured from the top), and never the full height.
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
}

/**
 * APP-87: the tactical HUD's camera controls, one row in the top right corner, [HudLayout.CAMERA_SCALE] larger than the map buttons: ⟲ back
 * to the match's starting angle and framing, ⤢ the whole field, and the 2D/3D switch. Turning, zoom and the ground legend went (pinch,
 * twist and the map itself do them). In the Eye view (APP-13) only ⤢ shows, which goes back to the table camera.
 * [switch] is the button `GameScreen` already draws (lock ring).
 */
@Composable
internal fun HudCameraBar(eye: Boolean, switch: @Composable () -> Unit, onCam: (String) -> Unit, onEyeBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (eye) {
            MapButton("⤢", scale = HudLayout.CAMERA_SCALE, onClick = onEyeBack)
            return@Row
        }
        MapButton("⟲", scale = HudLayout.CAMERA_SCALE) { onCam("reset") }
        MapButton("⤢", scale = HudLayout.CAMERA_SCALE) { onCam("fit") }
        switch()
    }
}

/** APP-83: the model sheet's place in landscape: its width, its distance from the top and from the bottom, and its tallest size. */
/** APP-128: the action bar's shape: every button [buttonW] wide, in [rows] rows of at most [perRow]; [counterAbove]: the force counter sits above it. */
internal data class BarLayout(val buttonW: Dp, val rows: Int, val perRow: Int, val counterAbove: Boolean) {
    /** The bar's size with its frame: as wide as its widest row, as high as its rows. */
    val width: Dp get() = buttonW * perRow + HudLayout.BAR_GAP * (perRow - 1) + HudLayout.BAR_PAD * 2
    val height: Dp get() = HudLayout.BAR_BTN_H * rows + HudLayout.BAR_GAP * (rows - 1) + HudLayout.BAR_PAD * 2
}
internal data class SheetBounds(val width: Dp, val top: Dp, val bottom: Dp, val maxHeight: Dp)
