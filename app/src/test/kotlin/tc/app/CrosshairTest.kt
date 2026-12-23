package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.play.EyeCamera
import tc.engine.sim.Pos
import kotlin.math.abs

/** APP-203: the Eye view's crosshair says what is under it: white on nothing seen, red on what the weapon reaches, an amber X and the distances on what it does not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CrosshairTest {
    private val ground = Color(0xFF30261E)
    private val d = 2f
    private fun aim(inches: Double) = EyeCamera.Aim(1, Pos(20, 12), true, inches, 24)

    private fun image(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(w, h).also { bmp ->
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) { drawRect(ground); draw() }
    }

    @Test fun theDistanceBeyondTheRangeNeverReadsAsTheRange() {
        assertNull(outOfRange(null)); assertNull(outOfRange(aim(24.0))); assertNull(outOfRange(aim(30.0).copy(seen = false)))
        assertEquals(Tr.t("ui.target.outOfRange", "d" to Tr.num(26.3), "range" to 24), outOfRange(aim(26.3)))
        assertEquals("rounded up", Tr.t("ui.target.outOfRange", "d" to Tr.num(24.1), "range" to 24), outOfRange(aim(24.02)))
    }

    @Test fun theCrosshairTellsSightAndRange() {
        for ((w, h) in listOf(411 to 891, 891 to 411)) {
            /** The colour of the upper arm, of the ring's diagonal inside it (where the X runs), and whether a message stands below. */
            fun look(under: EyeCamera.Aim?, line: AimLine? = null): Triple<Color, Color, Boolean> {
                val px = image((w * d).toInt(), (h * d).toInt()) { drawAimAt(under, line, center) }.toPixelMap()
                val cx = px.width / 2; val cy = px.height / 2
                return Triple(px[cx, cy - (20 * d).toInt()], px[cx + (6 * d).toInt(), cy + (6 * d).toInt()], written(px, cx, cy))
            }
            look(null).let { (arm, diagonal, text) -> assertTrue("white: $arm", arm.red > 0.7f && arm.blue > 0.7f); assertTrue(near(diagonal, ground) && !text) }
            look(aim(12.0).copy(seen = false)).let { (arm, _, text) -> assertTrue("not seen, white: $arm", arm.blue > 0.7f && !text) }
            look(aim(12.0)).let { (arm, diagonal, text) -> assertTrue("red: $arm", near(arm, Color(0xFFFF6B5E))); assertTrue(near(diagonal, ground) && !text) }
            look(aim(26.3)).let { (arm, diagonal, text) -> assertTrue("no cross: $arm", near(arm, ground)); assertTrue("an amber X: $diagonal", near(diagonal, P.amber)); assertTrue("with the distances", text) }
            assertTrue("in range, the distance tag stays", look(aim(12.0), AimLine(0.0, 0.0, 1.0, 1.0, null, "12\" / 24\"", false, 24)).third)
        }
    }

    /** Something other than the ground stands where the message goes. */
    private fun written(px: PixelMap, cx: Int, cy: Int): Boolean =
        ((36 * d).toInt()..(48 * d).toInt()).any { y -> (-20 * d.toInt()..20 * d.toInt()).any { x -> !near(px[cx + x, cy + y], ground) } }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.12f && abs(a.green - b.green) < 0.12f && abs(a.blue - b.blue) < 0.12f

    @Test fun aTargetHasADrawnGoldIconAndASeenOneNone() {
        fun gold(open: Boolean): Int = image(60, 60) { sightBadge(open, center, 11 * d) }.toPixelMap().let { px -> (0 until 60).sumOf { x -> (0 until 60).count { y -> near(px[x, y], P.gold) } } }
        assertTrue("ring, dot and ticks", gold(true) > 60); assertTrue("grey ring", gold(false) < gold(true) / 4)
        assertTrue("its middle", near(image(60, 60) { sightBadge(true, Offset(30f, 30f), 11 * d) }.toPixelMap()[30, 30], P.gold))
    }
}
