package tc.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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

/** APP-122 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md, step 8): the main menu at four screen sizes: no scrolling, all eight tiles shown inside the screen, the grid down to the bottom edge. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MenuFitTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun check() {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { MenuScreen(go = {}) } }
            rule.waitForIdle()
            rule.assertNoScroll()
            rule.assertAllInside()
            for (key in listOf("ui.setup.title", "ui.menu.quick", "ui.menu.builder", "ui.menu.versus", "ui.menu.calc", "ui.menu.guide", "ui.menu.library", "ui.menu.options"))
                rule.onNodeWithText(Tr.t(key).uppercase()).assertIsDisplayed()
            // the last row of tiles reaches within 16 dp of the bottom edge
            val density = ctx.resources.displayMetrics.density
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            val bottom = rule.onNode(hasClickAction() and hasText(Tr.t("ui.menu.options").uppercase())).fetchSemanticsNode().boundsInRoot.bottom
            assertTrue("grid ends at $bottom of ${root.bottom}", root.bottom - bottom <= 16 * density)
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = check()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = check()
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = check()
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = check()
}
