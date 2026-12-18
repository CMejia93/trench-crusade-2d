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
 * counter and the target card never meet. The ☰ / turn row sits at the top left (6 dp in, 28 dp high); the camera bar at the top right, under
 * that row's height (APP-77); the bottom right holds the force counter (APP-80) and, when an attack is armed, the target card above it
 * ([CARD_BOTTOM] up from the bottom).
 */
internal object HudLayout {
    /** APP-87: the camera row's buttons are this much larger than the map buttons. */
    const val CAMERA_SCALE = 1.15f
    /** Top of the camera row (APP-87): in the top right corner, at the top inset, in landscape. */
    val CAMERA_TOP: Dp = 6.dp
    /** Under the Menu row (6 dp padding + 28 dp buttons + 6 dp gap): where the camera row goes in portrait, where the two rows would meet. */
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
     */
    fun calcPlacement(screenW: Dp, topRight: Dp?, topBottom: Dp?, cameraBottom: Dp?): CalcPlacement {
        val side = maxOf(topRight ?: 0.dp, CAMERA_WIDTH) + CALC_GAP
        if (screenW - side * 2 >= CALC_MIN) return CalcPlacement(side, side, 4.dp)
        val below = maxOf(topBottom ?: ROW_BELOW, cameraBottom ?: (ROW_BELOW + CAMERA_HEIGHT))
        return CalcPlacement(CALC_GAP, CALC_GAP, below + 4.dp)
    }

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
    /** Share of the height under the top row that the drawer takes in portrait (`GameScreen`'s drawer `fillMaxHeight`). */
    const val DRAWER_PORTRAIT = 0.55f
    /**
     * APP-49: the bands the HUD covers, kept out of the camera's framing: the top (☰ row, camera bar, calculation bars) and the bottom
     * (action bar), in dp. The force counter only takes a corner (APP-80), so no side band.
     */
    const val INSET_TOP = 110.0
    const val INSET_BOTTOM = 70.0
    /** APP-28 H6: in portrait the action bar wraps, to two rows of 44 dp buttons as a rule: the room it takes at the bottom. */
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
     * APP-80: the force counter's distance from the bottom edge: above the prompt sheet ([prompt], its height) when it shows, and in portrait
     * above whatever spans the bottom (the wrapped action bar, [bar] its room; a move or aim waiting for ✔); 6 dp otherwise.
     */
    fun counterBottom(wide: Boolean, prompt: Dp?, bar: Dp?, confirm: Boolean): Dp = when {
        prompt != null -> prompt + 12.dp
        wide -> 6.dp
        bar != null -> bar + 6.dp
        confirm -> CONFIRM_CLEAR
        else -> 6.dp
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
     * The camera row's offset from the top right corner: in the corner in landscape (APP-87); in portrait under the Menu row's height (APP-77),
     * or under the open drawer.
     */
    fun cameraOffset(drawer: Boolean, wide: Boolean, screenHeight: Dp): Pair<Dp, Dp> =
        if (wide) 6.dp to CAMERA_TOP
        else if (!drawer) 6.dp to ROW_BELOW
        else 6.dp to (ROW_BELOW + (screenHeight - ROW_BELOW) * DRAWER_PORTRAIT + 6.dp)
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
internal data class SheetBounds(val width: Dp, val top: Dp, val bottom: Dp, val maxHeight: Dp)
