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
    /** Top of the camera bar: under the ☰ row (6 dp padding + 28 dp buttons + 6 dp gap). */
    val CAMERA_TOP: Dp = 40.dp
    /** Room the camera bar takes from the right edge (two rows of four 30 dp buttons, 6 dp apart, plus its 6 dp margin); in portrait the ☰ row (☰ and the 🎲 turn chip) must also end before it (APP-52). */
    val CAMERA_WIDTH: Dp = 176.dp
    /** The camera bar's height: two rows of 28 dp buttons, 6 dp apart. */
    val CAMERA_HEIGHT: Dp = 62.dp
    /** Under the ☰ row: where the roll strip's top spots start. */
    val TOP_CLEAR: Dp = 46.dp
    /** APP-76: the room the Activate button takes at the bottom in portrait: the force counter (APP-80) sits above it. */
    val ACTIVATE_CLEAR: Dp = 58.dp
    /** In portrait the calculation bars start this far from the left edge (the room the old roster rail kept, APP-48). */
    val RAIL_WIDTH: Dp = 56.dp
    /** APP-80: the force counter's widest size at the bottom right (two 26 dp badges, two counts and "vs"); the action bar ends left of it in landscape. */
    val COUNTER_WIDTH: Dp = 150.dp
    /** APP-80: the room a move or aim waiting for ✔ (its row at the bottom) takes in portrait. */
    val CONFIRM_CLEAR: Dp = 64.dp
    /** APP-53: the model sheet's width in landscape, and the share of the screen height its bottom sheet may take in portrait. */
    val SHEET_WIDTH: Dp = 300.dp
    const val SHEET_PORTRAIT = 0.55f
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
     * above whatever spans the bottom (the wrapped action bar, [bar] its room; the Activate button; a move or aim waiting for ✔); 6 dp otherwise.
     */
    fun counterBottom(wide: Boolean, prompt: Dp?, bar: Dp?, activate: Boolean, confirm: Boolean): Dp = when {
        prompt != null -> prompt + 12.dp
        wide -> 6.dp
        bar != null -> bar + 6.dp
        activate -> ACTIVATE_CLEAR
        confirm -> CONFIRM_CLEAR
        else -> 6.dp
    }

    /** The camera bar's offset from the top right corner (APP-77): under the ☰ row's height, or under the open drawer in portrait. */
    fun cameraOffset(drawer: Boolean, wide: Boolean, screenHeight: Dp): Pair<Dp, Dp> =
        if (!drawer || wide) 6.dp to CAMERA_TOP
        else 6.dp to (CAMERA_TOP + (screenHeight - CAMERA_TOP) * DRAWER_PORTRAIT + 6.dp)
}

/**
 * APP-49: the board panes tell the HUD where models stand on screen, in the pane's pixels, for the views's resting framing (where a camera
 * glide is heading, not where it is now). Read once per roll; setting it never recomposes the board (fps rule from APP-8 / APP-28).
 */
internal class FocusCtl {
    var project: ((List<Int>) -> List<Pair<Float, Float>>)? = null
}

/**
 * APP-48: the tactical HUD's camera controls in one block at the upper right: row 1 the 2D/3D switch and, in 3D, ⟲ · compass · ⟳; row 2
 * − · + · ⤢ · ? (the ground legend). In the Eye view (APP-13) only ⤢ shows, which goes back to the table camera.
 * [switch] and [compass] are the buttons `GameScreen` already draws (lock ring, turning arrow).
 */
@Composable
internal fun HudCameraBar(
    hd: Boolean, eye: Boolean, legend: Boolean, switch: @Composable () -> Unit, compass: @Composable () -> Unit,
    onCam: (String) -> Unit, onLegend: () -> Unit, onEyeBack: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (eye) {
            MapButton("⤢", onClick = onEyeBack)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            switch()
            if (hd) {
                MapButton("⟲") { onCam("left") }
                compass()
                MapButton("⟳") { onCam("right") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            MapButton("−") { onCam("out") }
            MapButton("+") { onCam("in") }
            MapButton("⤢") { onCam("fit") }
            MapButton("?", active = legend, onClick = onLegend)
        }
    }
}
