package tc.app

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Templates

/** BUILDER-27: a warband starts from its format; Flex trades a Glory Point for 30 ducats; a list that fits no format opens as Custom. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w600dp-h960dp")
class BuilderFormatTest {
    @get:Rule val rule = createComposeRule()

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }

    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) { rule.onNode(hasText(text, substring = true, ignoreCase = true)).performClick() }
    private fun tapTag(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }

    @Test fun aNewWarbandTakesTheDucatsAndGloryOfItsFormat() {
        rule.setContent { TcTheme { BuilderScreen(null, {}, {}) } }
        tap("New warband")
        rule.onNodeWithText("800 · 6 ☼").performClick()
        tap("🌙")
        assertTrue(shows("0 / 800 ◈"))
        assertTrue(shows("0 / 6 ☼"))
    }

    /** BUILDER-34: the campaign's editor has one format and no way to change it. */
    @Test fun aFixedFormatHasNoChipsAndItsOwnDucats() {
        rule.setContent { TcTheme { WarbandEditor(null, "Sultanate", Format.F900, "Save", {}, { _, _ -> }, fixed = Format.F700) } }
        assertTrue(shows("0 / 700 ◈"))
        assertTrue(shows("0 / 0 ☼"))
        for (chip in Format.entries.map { it.label } + Tr.t("ui.builder.formatCustom")) rule.onNodeWithText(chip).assertDoesNotExist()
        rule.onNodeWithTag("ducats-more").assertDoesNotExist()
        rule.onNodeWithTag("glory-more").assertDoesNotExist()
    }

    @Test fun flexTradesGloryForDucatsToBothEnds() {
        rule.setContent { TcTheme { WarbandEditor(null, "Sultanate", Format.F900, "Save", {}, { _, _ -> }) } }
        assertTrue(shows("8 Glory, 900 ducats"))
        repeat(6) { tapTag("glory-less") }
        assertTrue(shows("3 Glory, 1050 ducats"))
        repeat(11) { tapTag("glory-more") }
        assertTrue(shows("13 Glory, 750 ducats"))
        assertTrue(shows("0 / 750 ◈"))
    }

    @Test fun aListThatFitsNoFormatOpensAsCustomAndSavesUnchanged() {
        val template = Templates.all(Holder.data).first { it.category == 700 }.roster()
        val old = template.copy(budget = 1000)
        var saved: Roster? = null
        rule.setContent { TcTheme { WarbandEditor(old, factionOf(Holder.data, old)!!, Format.F700, "Save", {}, { r, _ -> saved = r }) } }
        assertTrue(shows("Fits no match format"))
        rule.onNodeWithTag("ducats-more").assertExists()
        tap("💾")
        rule.waitForIdle()
        assertEquals(old, saved)
    }
}
