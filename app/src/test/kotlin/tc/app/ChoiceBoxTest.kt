package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** APP-123 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md, step 2): the drop-down field opens, picks, and will not pick a disabled option, which shows its reason. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class ChoiceBoxTest {
    @get:Rule val rule = createComposeRule()

    @Test fun opensPicksAndSkipsADisabledOption() {
        var picked = "alpha"
        rule.setContent {
            TcTheme {
                var value by remember { mutableStateOf("alpha") }
                ChoiceBox(
                    "Letter", value,
                    listOf(Choice("alpha", "Alpha", selected = value == "alpha"), Choice("beta", "Beta", note = "the second"), Choice("gamma", "Gamma", enabled = false, reason = "not today")),
                    { value = it; picked = it },
                )
            }
        }
        rule.onNodeWithText("LETTER").performClick()
        rule.onNodeWithText("the second").assertIsDisplayed()
        rule.onNodeWithText("Beta").performClick()
        rule.waitForIdle()
        assertEquals("beta", picked)
        // the field shows the new value; a disabled option shows its reason and cannot be picked
        rule.onNodeWithText("beta").performClick()
        rule.onNodeWithText("not today").assertIsDisplayed()
        rule.onNodeWithText("Gamma").performClick()
        rule.waitForIdle()
        assertEquals("beta", picked)
    }
}
