package tc.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** APP-274: a plain wheel scrolls a sideways row, and at its end what is behind it. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WheelAcrossTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theWheelScrollsTheRowAndThenWhatIsBehind() {
        val across = ScrollState(0)
        val down = ScrollState(0)
        rule.setContent {
            Column(Modifier.size(200.dp).verticalScroll(down)) {
                Row(Modifier.testTag("row").wheelAcross(across).horizontalScroll(across)) { repeat(8) { Box(Modifier.width(50.dp).height(50.dp)) } }
                Box(Modifier.size(50.dp, 600.dp))
            }
        }
        fun wheel(notches: Int) = repeat(notches) { rule.onNodeWithTag("row").performMouseInput { scroll(1f, ScrollWheel.Vertical) }; rule.waitForIdle() }
        wheel(1)
        assertTrue("the row moved: ${across.value}", across.value > 0)
        assertEquals("and only the row", 0, down.value)
        wheel(20)
        assertEquals(across.maxValue, across.value)
        assertTrue("then what is behind: ${down.value}", down.value > 0)
    }
}
