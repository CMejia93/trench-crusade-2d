package tc.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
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
 * APP-123 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md), APP-147: Skirmish at four screen sizes. Landscape: no scrolling, three
 * columns, every field inside the screen and the map at least 40% of the height under the top bar. Portrait: Start at the top and one column
 * that scrolls to every field. The drop-downs open inside the window.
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

    private val density get() = ctx.resources.displayMetrics.density
    private fun box(tag: String) = rule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    private fun label(key: String) = rule.onNodeWithText(Tr.t(key).uppercase()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    /** Landscape (APP-147): no scrolling, the title centred, and three columns: warbands, the match with ▶ Start under the map, the options. */
    private fun landscape() {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { SetupScreen(onBack = {}, onOpenBuilder = {}, onStart = {}) } }
            rule.waitForIdle()
            rule.assertNoScroll()
            rule.assertAllInside()
            for (key in listOf("ui.setup.you", "ui.setup.ai")) label(key)
            rule.onNodeWithText(Tr.t("ui.setup.randomAny")).assertIsDisplayed()
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            val map = box("setup.map")
            val scenario = box("setup.scenario")
            for (tag in listOf("setup.builder", "setup.warband.0", "setup.warband.1")) assertTrue("$tag left of Scenario", box(tag).right <= scenario.left)
            for (b in listOf(box("setup.format"), label("ui.setup.deployment"), label("ui.setup.edge"), label("ui.setup.opponent"), label("ui.setup.style"))) assertTrue("option $b right of the map $map", b.left >= map.right)
            label("ui.setup.table")
            // the centre column ends at the ⓘ beside Scenario (40 dp and a 4 dp gap); the map may be narrower, centred in it
            val start = box("setup.start")
            assertTrue("Start $start under the map $map, in the centre column", start.top >= map.bottom && start.left >= scenario.left && start.right <= scenario.right + 48 * density)
            val title = box("screen.title")
            assertTrue("title centre ${title.center.x} vs ${root.center.x}", kotlin.math.abs(title.center.x - root.center.x) <= 8 * density)
            val content = root.height - 48 * density
            assertTrue("map ${map.height} of $content", map.height >= 0.4f * content)
        }
    }

    /** Portrait (APP-147, Christian's portrait check): ▶ Start pinned at the top, then one column that scrolls to every field. */
    private fun portrait() {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { SetupScreen(onBack = {}, onOpenBuilder = {}, onStart = {}) } }
            rule.waitForIdle()
            rule.assertAllInside()
            val start = box("setup.start")
            val page = box("setup.page")
            assertTrue("Start $start above the page $page", start.bottom <= page.top + 1)
            for (tag in listOf("setup.warband.0", "setup.warband.1", "setup.builder", "setup.scenario", "setup.map", "setup.format"))
                rule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            for (key in listOf("ui.setup.table", "ui.setup.style", "ui.setup.deployment", "ui.setup.edge", "ui.setup.opponent"))
                rule.onNodeWithText(Tr.t(key).uppercase()).performScrollTo().assertIsDisplayed()
            // Start stays where it was: only the column scrolled
            assertEquals(start, box("setup.start"))
        }
    }

    /** APP-147: the Setup drop-downs open inside the window (Material's 48 dp margins above and below the list included). */
    private fun assertMenuFits() {
        rule.waitForIdle()
        val root = rule.onAllNodes(isRoot()).fetchSemanticsNodes().maxBy { it.boundsInRoot.height }.boundsInRoot
        val menu = rule.onNode(isPopup()).fetchSemanticsNode().boundsInRoot
        assertTrue("menu ${menu.height} in window ${root.height}", menu.height > 0f && menu.height <= root.height - 2 * 48 * density)
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = landscape()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = landscape()
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = portrait()
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = portrait()

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun yourFactionListFits() {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { SetupScreen(onBack = {}, onOpenBuilder = {}, onStart = {}) } }
            rule.waitForIdle()
            rule.onAllNodesWithText(Tr.t("ui.setup.faction").uppercase())[0].performClick()
            assertMenuFits()
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun theAiWarbandListFits() {
        Tr.with(Lang.EN) {
            rule.setContent { TcTheme { SetupScreen(onBack = {}, onOpenBuilder = {}, onStart = {}) } }
            rule.waitForIdle()
            rule.onNodeWithTag("setup.warband.1").performClick()
            assertMenuFits()
        }
    }
}
