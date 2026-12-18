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
 * ▶ Start, the Format field and the table inside the screen, and the table at least 35% of the height under the top bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QuickMatchFitTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun check() {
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
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = check()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = check()
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = check()
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = check()
}
