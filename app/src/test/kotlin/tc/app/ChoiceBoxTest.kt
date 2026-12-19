package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /** APP-147: a 40-option list near the bottom of a landscape phone is capped so Material can place it on the screen, scrolls, and its last option can be picked. */
    private fun longList(selected: Int, onPick: (Int) -> Unit) = rule.setContent {
        TcTheme {
            Box(Modifier.fillMaxSize()) {
                ChoiceBox(
                    "Long", "Option $selected", (1..40).map { Choice(it, "Option $it", selected = it == selected) }, onPick,
                    Modifier.align(Alignment.BottomStart).padding(8.dp).width(240.dp),
                )
            }
        }
    }

    private fun inMenu(text: String) = hasText(text) and hasAnyAncestor(isPopup())

    private fun assertMenuFits() {
        val density = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        val root = rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().maxBy { it.boundsInRoot.height }.boundsInRoot
        val menu = rule.onNode(isPopup()).fetchSemanticsNode().boundsInRoot
        // Material keeps a 48 dp margin above and below a menu: a list no taller than the window less those margins always fits on one side
        assertTrue("menu ${menu.height} in window ${root.height}", menu.height > 0f && menu.height <= root.height - 2 * 48 * density)
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun aLongListStaysOnTheScreenAndScrolls() {
        var picked = 0
        longList(1) { picked = it }
        rule.onNodeWithText("LONG").performClick()
        rule.waitForIdle()
        assertMenuFits()
        rule.onNode(inMenu("Option 40")).assertIsNotDisplayed().performScrollTo().assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals(40, picked)
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun aLongListOpensAtTheCurrentPick() {
        longList(40) {}
        rule.onNodeWithText("LONG").performClick()
        rule.waitForIdle()
        assertMenuFits()
        rule.onNode(inMenu("Option 40")).assertIsDisplayed()
        rule.onNode(inMenu("Option 1")).assertIsNotDisplayed()
    }
}
