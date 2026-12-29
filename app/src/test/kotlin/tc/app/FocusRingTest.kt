package tc.app

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.foundation.layout.Column

/** APP-274: the gold outline on what has the focus shows after Tab only, until the next press. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FocusRingTest {
    @get:Rule val rule = createComposeRule()

    @After fun reset() { FocusRing.shown = false }

    private fun ringed(tag: String): Boolean {
        val px = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        return px[1, px.height / 2] == P.gold
    }

    @Test fun noneAfterAClickOneAfterTab() {
        var mode: InputModeManager? = null
        rule.setContent {
            TcTheme {
                mode = LocalInputModeManager.current
                Column(Modifier.focusRingKeys()) {
                    Chip("one", false, {}, modifier0 = Modifier.testTag("one").size(80.dp))
                    Chip("two", false, {}, modifier0 = Modifier.testTag("two").size(80.dp))
                }
            }
        }
        rule.runOnIdle { mode!!.requestInputMode(InputMode.Keyboard) }
        rule.onNodeWithTag("one").performClick()
        rule.waitForIdle()
        assertFalse(ringed("one")); assertFalse(ringed("two"))
        rule.onNodeWithTag("one").performKeyInput { pressKey(Key.Tab) }
        rule.waitForIdle()
        assertTrue(ringed("one") || ringed("two"))
        rule.onNodeWithTag("one").performTouchInput { down(center); up() }
        rule.waitForIdle()
        assertFalse(ringed("one")); assertFalse(ringed("two"))
    }
}
