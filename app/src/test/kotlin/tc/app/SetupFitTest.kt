package tc.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Templates

/**
 * APP-123 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md): Skirmish at four screen sizes: no scrolling, Start and every field shown
 * inside the screen, and the map at least 40% of the height under the top bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SetupFitTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val kept = SetupPick.ofHolder()

    // a warband of yours and a random opponent, so the summaries are drawn too
    @Before fun pick() {
        val mine = Templates.rosters(Holder.data).first { it.budget == 700 }
        SetupPick("I", null, 700, "balanced", true, 0, mine.name, RANDOM, null).toHolder()
    }
    @After fun restore() { kept.toHolder() }

    private fun check(wide: Boolean) {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { SetupScreen(onBack = {}, onOpenBuilder = {}, onStart = {}) } }
            rule.waitForIdle()
            rule.assertNoScroll()
            rule.assertAllInside()
            rule.onNodeWithText(Tr.t("ui.setup.start").uppercase()).assertIsDisplayed()
            for (key in listOf("ui.setup.scenario", "ui.setup.format", "ui.setup.style", "ui.setup.deployment", "ui.setup.edge", "ui.setup.table"))
                rule.onNodeWithText(Tr.t(key).uppercase()).assertIsDisplayed()
            for (key in listOf("ui.setup.you", "ui.setup.ai")) rule.onNodeWithText(Tr.t(key).uppercase()).assertIsDisplayed()
            rule.onNodeWithText(Tr.t("ui.setup.randomAny")).assertIsDisplayed()
            val density = ctx.resources.displayMetrics.density
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            val map = rule.onNodeWithTag("setup.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val content = root.height - 48 * density
            assertTrue("map ${map.height} of $content", map.height >= 0.4f * content)
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = check(true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = check(true)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = check(false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = check(false)
}
