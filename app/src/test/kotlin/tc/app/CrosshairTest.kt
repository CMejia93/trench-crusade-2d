package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.play.EyeCamera
import tc.engine.play.V3
import tc.engine.sim.Board
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import kotlin.math.abs

/** APP-203: the Eye view's crosshair says what is under it: white on nothing seen, red on what the weapon reaches, an amber X and the distances on what it does not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrosshairTest {
    @get:Rule val rule = createComposeRule()
    private val board = Board(48, 24, List(48 * 24) { Terrain.OPEN }, null)
    private val eye = EyeCamera(V3(3.5, 1.2, 12.5), Math.PI / 2, -0.05)
    private fun aim(inches: Double) = EyeCamera.Aim(1, Pos(20, 12), true, inches, 24)

    @Test fun theDistanceBeyondTheRangeNeverReadsAsTheRange() {
        assertNull(outOfRange(null)); assertNull(outOfRange(aim(24.0))); assertNull(outOfRange(aim(30.0).copy(seen = false)))
        assertEquals(Tr.t("ui.target.outOfRange", "d" to Tr.num(26.3), "range" to 24), outOfRange(aim(26.3)))
        assertEquals("rounded up", Tr.t("ui.target.outOfRange", "d" to Tr.num(24.1), "range" to 24), outOfRange(aim(24.02)))
    }

    private fun checkStates() {
        var sight by mutableStateOf<EyeCamera.Aim?>(null)
        rule.setContent { TcTheme { Box(Modifier.fillMaxSize().background(Color(0xFF30261E)).testTag("eye")) { EyeOverlay(eye, board, null, null, {}, {}, sight = sight) } } }
        /** The colours on the crosshair's upper arm, its ring's diagonal (where the X runs too), and below it where the message stands. */
        fun look(aim: EyeCamera.Aim?): Triple<Color, Color, Boolean> {
            sight = aim; rule.waitForIdle()
            val px = rule.onNodeWithTag("eye").captureToImage().toPixelMap(); val d = rule.density.density
            val cx = px.width / 2; val cy = px.height / 2
            val under = (cy + (30 * d).toInt()..cy + (52 * d).toInt()).any { y -> (cx - (60 * d).toInt()..cx + (60 * d).toInt()).any { x -> near(px[x, y], P.amber) } }
            return Triple(px[cx, cy - (20 * d).toInt()], px[cx + (6 * d).toInt(), cy + (6 * d).toInt()], under)
        }
        val ground = Color(0xFF30261E)
        look(null).let { (arm, diagonal, text) -> assertTrue("white: $arm", arm.red > 0.7f && arm.blue > 0.7f); assertTrue(near(diagonal, ground)); assertTrue(!text) }
        look(aim(12.0).copy(seen = false)).let { (arm, _, text) -> assertTrue("not seen, white: $arm", arm.blue > 0.7f && !text) }
        look(aim(12.0)).let { (arm, diagonal, text) -> assertTrue("red: $arm", near(arm, Color(0xFFFF6B5E))); assertTrue(near(diagonal, ground)); assertTrue(!text) }
        look(aim(26.3)).let { (arm, diagonal, text) -> assertTrue("no cross: $arm", near(arm, ground)); assertTrue("an amber X: $diagonal", near(diagonal, P.amber)); assertTrue("with the distances", text) }
    }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.12f && abs(a.green - b.green) < 0.12f && abs(a.blue - b.blue) < 0.12f

    @Test fun statesUpright() = checkStates()
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun statesOnItsSide() = checkStates()
}
