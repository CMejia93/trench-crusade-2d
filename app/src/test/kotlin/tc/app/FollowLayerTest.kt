package tc.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** APP-285: the hand on the camera that follows a shot: a drag goes round it and a pinch comes closer, neither skips it; a tap and the keys' hand do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FollowLayerTest {
    @get:Rule val rule = createComposeRule()
    private val cam = CameraCtl()
    private var turned = Offset.Zero
    private var zoomed = 1f
    private var skips = 0

    private fun start() {
        rule.setContent { Box(Modifier.size(300.dp)) { FollowLayer(cam, { x, y -> turned += Offset(x.toFloat(), y.toFloat()) }, { zoomed *= it }, { skips++ }) } }
        rule.waitForIdle()
    }
    private fun touch(f: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) { rule.onNodeWithTag("follow-layer").performTouchInput(f); rule.waitForIdle() }

    @Test fun aDragTurnsAndNeverSkips() {
        start()
        touch { swipe(center, center + Offset(width / 4f, 0f)) }
        assertTrue("to the right: $turned", turned.x > 0.5f && kotlin.math.abs(turned.y) < 0.01f)
        assertEquals(0, skips); assertEquals(1f, zoomed)
    }

    @Test fun aPinchComesCloserAndNeverSkips() {
        start()
        touch { pinch(center - Offset(20f, 0f), center - Offset(100f, 0f), center + Offset(20f, 0f), center + Offset(100f, 0f)) }
        assertTrue("$zoomed", zoomed > 2f); assertEquals(0, skips)
    }

    @Test fun aTapSkipsAndSoDoTheKeys() {
        start()
        touch { click() }
        assertEquals(1, skips); assertEquals(Offset.Zero, turned)
        rule.runOnUiThread { cam.follow!!.skip() }
        assertEquals(2, skips)
    }
}
