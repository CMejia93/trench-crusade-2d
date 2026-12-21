package tc.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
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
 * APP-125 (docs/plans/2026-12-18-app-122-menus-without-scrolling.md): Warband vs warband, Quickstart rules, Library and Options at the four
 * screen sizes of APP-122: no page scroll and no sideways chip row (only the named content panes scroll inside themselves), every node
 * inside the screen, and each screen's drop-downs shown.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MenuScreensFitTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Before fun fresh() { OptionGroups.reset() }
    @After fun clean() { Settings.resetAll(ctx); OptionGroups.reset() }

    private fun versus() { Tr.with(Lang.EN) {
        rule.setContent { TcTheme { SimScreen {} } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("sim.results")
        rule.assertAllInside()
        for (tag in listOf("sim.scenario", "sim.run", "sim.faction.0", "sim.warband.0", "sim.style.0", "sim.faction.1", "sim.warband.1", "sim.style.1", "sim.results"))
            rule.onNodeWithTag(tag).assertIsDisplayed()
    } }

    private fun guide() { Tr.with(Lang.EN) {
        rule.setContent { TcTheme { GuideScreen {} } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("guide.text")
        rule.assertAllInside()
        rule.onNodeWithTag("guide.section").assertIsDisplayed()
    } }

    private fun library() { Tr.with(Lang.EN) {
        rule.setContent { TcTheme { LibraryScreen(onBack = {}, onOpen = {}) } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("library.books")
        rule.assertAllInside()
        rule.onNodeWithTag("library.group").assertIsDisplayed()
    } }

    private fun options() { Tr.with(Lang.EN) {
        rule.setContent { TcTheme { OptionsScreen {} } }
        rule.waitForIdle()
        rule.assertNoScrollExcept("options.rows")
        rule.assertAllInside()
        for (id in listOf("language", "prompts", "view", "pace", "display", "defaults", "saved", "developer", "about")) rule.onNodeWithTag("options.group.$id").assertIsDisplayed()
        // the largest group open: still no page scroll, its rows scroll in their own pane
        rule.onNodeWithTag("options.group.view").performClick()
        rule.waitForIdle()
        rule.assertNoScrollExcept("options.rows")
        rule.assertAllInside()
        rule.onNodeWithTag("options.rows").assertIsDisplayed()
    } }

    /** A warband picked by faction, then by list, on each side; ▶ Run comes on once both are picked. */
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun versusPicksByFactionThenWarband() { Tr.with(Lang.EN) {
        val st = VersusState(Holder.data, RosterStore.pool(ctx))
        val pick = Templates.rosters(Holder.data).first { it.budget == 700 && st.legal(it) }
        val faction = factionOf(Holder.data, pick)!!
        assertEquals(null, st.roster(0))
        st.pickFaction(0, faction)
        val choice = st.warbandChoices(0).first { it.value == pick.name }
        assertEquals(true, choice.enabled)
        st.names[0] = choice.value
        assertEquals(1, st.missing)
        st.pickFaction(1, faction); st.names[1] = pick.name
        assertEquals(true, st.ready)
        // another faction clears the side's warband
        st.pickFaction(1, st.factions.first { it != faction })
        assertEquals(null, st.roster(1))
        rule.setContent { TcTheme { SimScreen {} } }
        rule.onNodeWithTag("sim.faction.0").performClick()
        rule.onNodeWithText("${factionIcon(faction)} ${factionName(faction)}").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("sim.warband.0").assertIsDisplayed()
    } }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun versusLandscapePhone() { versus() }
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun versusSmallLandscape() { versus() }
    @Test @Config(qualifiers = "w411dp-h891dp") fun versusPortraitPhone() { versus() }
    @Test @Config(qualifiers = "w360dp-h640dp") fun versusSmallPortrait() { versus() }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun guideLandscapePhone() { guide() }
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun guideSmallLandscape() { guide() }
    @Test @Config(qualifiers = "w411dp-h891dp") fun guidePortraitPhone() { guide() }
    @Test @Config(qualifiers = "w360dp-h640dp") fun guideSmallPortrait() { guide() }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun libraryLandscapePhone() { library() }
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun librarySmallLandscape() { library() }
    @Test @Config(qualifiers = "w411dp-h891dp") fun libraryPortraitPhone() { library() }
    @Test @Config(qualifiers = "w360dp-h640dp") fun librarySmallPortrait() { library() }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun optionsLandscapePhone() { options() }
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun optionsSmallLandscape() { options() }
    @Test @Config(qualifiers = "w411dp-h891dp") fun optionsPortraitPhone() { options() }
    @Test @Config(qualifiers = "w360dp-h640dp") fun optionsSmallPortrait() { options() }
}
