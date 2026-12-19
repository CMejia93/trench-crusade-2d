package tc.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr

/**
 * APP-124 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md): Quick match, already rolled, at four screen sizes: no scrolling, ↻ Reroll,
 * ▶ Start, the Format field and the table inside the screen, and the table at least 35% of the height under the top bar. APP-147: the title
 * centred, and in landscape ↻ Reroll and ▶ Start stacked under Format.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QuickMatchFitTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun check(wide: Boolean) {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { QuickMatchScreen(onBack = {}, onOpenBuilder = {}, again = true, onStart = {}) } }
            rule.waitForIdle()
            rule.assertNoScroll()
            rule.assertAllInside()
            rule.onNodeWithText(Tr.t("ui.quick.reroll").uppercase()).assertIsDisplayed()
            rule.onNodeWithText(Tr.t("ui.quick.start").uppercase()).assertIsDisplayed()
            rule.onNodeWithText(Tr.t("ui.ducatsPer").uppercase()).assertIsDisplayed()
            val density = ctx.resources.displayMetrics.density
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            val map = rule.onNodeWithTag("quick.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val content = root.height - 48 * density
            assertTrue("map ${map.height} of $content", map.height >= 0.35f * content)
            // APP-147: the title centred
            val title = rule.onNodeWithTag("screen.title").fetchSemanticsNode().boundsInRoot
            assertTrue("title centre ${title.center.x} vs ${root.center.x}", kotlin.math.abs(title.center.x - root.center.x) <= 8 * density)
            if (wide) {
                // APP-147: in landscape ↻ Reroll and ▶ Start are stacked under the Format field, beside the table
                val format = rule.onNodeWithText(Tr.t("ui.ducatsPer").uppercase()).fetchSemanticsNode().boundsInRoot
                val reroll = rule.onNodeWithText(Tr.t("ui.quick.reroll").uppercase()).fetchSemanticsNode().boundsInRoot
                val start = rule.onNodeWithText(Tr.t("ui.quick.start").uppercase()).fetchSemanticsNode().boundsInRoot
                assertTrue("Reroll $reroll under Format $format", reroll.top >= format.bottom)
                assertTrue("Start $start under Reroll $reroll", start.top >= reroll.bottom)
                assertTrue("buttons left of the table $map", start.right <= map.left && reroll.right <= map.left)
            }
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = check(true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = check(true)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = check(false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = check(false)
}
