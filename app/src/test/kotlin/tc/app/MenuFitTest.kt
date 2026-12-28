package tc.app

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.net.MatchTitle
import tc.engine.play.net.SavedMatch

/**
 * APP-148 (docs/plans/2026-12-18-app-148-main-menu-play-row-and-rematch-tile.md; sizes from APP-122): the main menu at four screen sizes, with
 * and without a saved match (APP-211) and Play online (APP-233): no scrolling, every button inside the screen in Christian's order, the last row down to the bottom edge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MenuFitTest {
    @get:Rule val rule = createComposeRule()
    private val more = listOf("saves", "maps", "library", "guide", "options")
    private val solo = listOf("play", "quick", "sim", "calc")
    private val device = AndroidDevice(ApplicationProvider.getApplicationContext())

    @After fun restore() { device.prefs("matches").clear(); if (UpdateCheck.available != null) banner(null) }

    /** The update banner from a kept answer (as UpdateCheckTest), or none. */
    private fun banner(tag: String?) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val e = ctx.getSharedPreferences("update", Context.MODE_PRIVATE).edit().clear().putLong("last", System.currentTimeMillis())
        if (tag != null) e.putString("reply", """{"tag_name":"$tag","html_url":"https://github.com/CMejia93/trench-crusade-2d/releases/tag/$tag","assets":[]}""")
        e.commit()
        UpdateCheck.start(ctx, fetch = { error("not due, must not ask") })
    }

    private fun box(screen: String): Rect = rule.onNodeWithTag("menu.$screen").fetchSemanticsNode().boundsInRoot

    /** Lines left out, or text past its box by more than a pixel (`hasVisualOverflow` also counts rounding). */
    private fun TextLayoutResult.cutOff() = multiParagraph.didExceedMaxLines || multiParagraph.height > size.height + 1f ||
        (0 until lineCount).any { getLineRight(it) > size.width + 1f }

    private fun check(wide: Boolean, match: Boolean, lang: Lang = Lang.EN, update: Boolean = false, online: Boolean = true, campaign: Boolean = true) {
        val main = listOfNotNull(if (campaign) "campaign" else null, "solo", if (online) "online" else null, "builder")
        if (update) banner("v0.2.99999")
        assertEquals(update, UpdateCheck.available != null)
        val newest = SavedMatch("a", "1", 1L, MatchTitle("700", "Scenario I", "The Pilgrims of Antioch", "Iron Wall"), 3, 5, listOf(2, 1))
        if (match) MatchStore.save(device, newest, "")
        Tr.with(lang) {
            val went = mutableListOf<String>()
            rule.setContent { TcTheme { MenuScreen(online, campaign) { went += it } } }
            rule.waitForIdle()
            rule.assertNoScroll()
            rule.assertAllInside()
            for (s in main + more) rule.onNodeWithTag("menu.$s").assertIsDisplayed().assertHasClickAction()
            // no text is cut off: every one is laid out whole at the size it settled on (a lone icon's glyph is taller than its line, so those are left out)
            for (n in rule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()) {
                val laid = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
                for (l in laid) if (l.layoutInput.text.any { it.isLetter() }) assertFalse("'${l.layoutInput.text}' is cut off", l.cutOff())
            }
            val px = rule.density.density
            val rows = if (wide) listOf(main, more) else main.chunked(if (main.size == 4) 2 else 1) + more.chunked(2)
            var above = 0f
            for (row in rows) {
                val boxes = row.map(::box)
                for (b in boxes) { assertEquals("$row share a top edge", boxes[0].top, b.top, 1f); assertTrue("$row under the row above", b.top >= above) }
                for ((l, r) in boxes.zipWithNext()) assertTrue("$row left to right", l.right < r.left)
                above = boxes[0].bottom
            }
            for (b in main.map(::box)) { assertEquals("one width", box("solo").width, b.width, 1.5f); assertEquals("one height", box("solo").height, b.height, 1.5f) }
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            assertTrue("the last row ends at $above of ${root.bottom}", root.bottom - above <= 16 * px)
            // Load match is a small button: its one row where there is room, greyed with no save
            val note = if (match) MenuModel.loadOf(newest).match else Tr.t("ui.menu.load.none")
            if (!wide || box("saves").width >= 120 * px) {
                val n = rule.onNodeWithText(note, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
                assertTrue("'$note' inside the button", n.positionInRoot.y >= box("saves").top && n.positionInRoot.y + n.size.height <= box("saves").bottom)
            }
            rule.onNodeWithTag("menu.saves").performClick()
            assertEquals("greyed and off with no saved match", if (match) listOf("saves") else emptyList(), went)
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = check(wide = true, match = false)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhoneOffline() = check(wide = true, match = false, online = false)
    /** APP-265: with no campaign (its scenarios missing) three large buttons, or two with no Play online. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithNoCampaign() = check(wide = true, match = true, lang = Lang.ES, campaign = false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithNoCampaign() = check(wide = false, match = true, lang = Lang.ES, update = true, campaign = false)

    /** APP-265: the Single player screen: ← and its title, the four large buttons all on the screen, one row wide and two by two narrow. */
    private fun solo(wide: Boolean, lang: Lang) = Tr.with(lang) {
        val went = mutableListOf<String>()
        rule.setContent { TcTheme { SoloScreen({ went += "back" }) { went += it } } }
        rule.waitForIdle()
        rule.assertNoScroll()
        rule.assertAllInside()
        for (s in solo) rule.onNodeWithTag("menu.$s").assertIsDisplayed().assertHasClickAction()
        for (n in rule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()) {
            val laid = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
            // the bar's own title is left out: a centred one-line title reports a width past its own
            for (l in laid) if (l.layoutInput.text.text != Tr.t("ui.menu.solo") && l.layoutInput.text.any { it.isLetter() }) assertFalse("'${l.layoutInput.text}' is cut off", l.cutOff())
        }
        var above = 0f
        for (row in solo.chunked(if (wide) 4 else 2)) {
            val boxes = row.map(::box)
            for (b in boxes) { assertEquals("$row share a top edge", boxes[0].top, b.top, 1f); assertTrue("$row under the row above", b.top >= above) }
            for ((l, r) in boxes.zipWithNext()) assertTrue("$row left to right", l.right < r.left)
            above = boxes[0].bottom
        }
        for (b in solo.map(::box)) { assertEquals("one width", box("play").width, b.width, 1.5f); assertEquals("one height", box("play").height, b.height, 1.5f) }
        rule.onNodeWithContentDescription(Tr.t("ui.back.desc")).performClick()
        rule.onNodeWithTag("menu.calc").performClick()
        assertEquals(listOf("back", "calc"), went)
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun soloLandscapePhone() = solo(true, Lang.EN)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun soloSmallLandscape() = solo(true, Lang.ES)
    @Test @Config(qualifiers = "w640dp-h300dp-land") fun soloLowestLandscape() = solo(true, Lang.ES)
    @Test @Config(qualifiers = "w411dp-h891dp") fun soloPortraitPhone() = solo(false, Lang.EN)
    @Test @Config(qualifiers = "w360dp-h640dp") fun soloSmallPortrait() = solo(false, Lang.ES)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhoneWithAMatch() = check(wide = true, match = true)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhoneWithAMatchOffline() = check(wide = true, match = true, online = false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = check(wide = true, match = false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeOffline() = check(wide = true, match = false, online = false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithAMatch() = check(wide = true, match = true, lang = Lang.ES)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithAMatchOffline() = check(wide = true, match = true, lang = Lang.ES, online = false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithTheUpdateBanner() = check(wide = true, match = true, update = true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithTheUpdateBannerOffline() = check(wide = true, match = true, update = true, online = false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithTheUpdateBanner() = check(wide = false, match = true, update = true)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithTheUpdateBannerOffline() = check(wide = false, match = true, update = true, online = false)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = check(wide = false, match = false)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhoneOffline() = check(wide = false, match = false, online = false)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhoneWithAMatch() = check(wide = false, match = true)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhoneWithAMatchOffline() = check(wide = false, match = true, online = false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = check(wide = false, match = false, lang = Lang.ES)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitOffline() = check(wide = false, match = false, lang = Lang.ES, online = false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithAMatch() = check(wide = false, match = true)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithAMatchOffline() = check(wide = false, match = true, online = false)
    /** APP-264: a landscape phone with the status and navigation bars' room taken off still does not scroll. */
    @Test @Config(qualifiers = "w640dp-h336dp-land") fun lowLandscape() = check(wide = true, match = true, lang = Lang.ES, update = true)
    @Test @Config(qualifiers = "w800dp-h312dp-land") fun lowerLandscape() = check(wide = true, match = false)
    @Test @Config(qualifiers = "w640dp-h300dp-land") fun lowestLandscape() = check(wide = true, match = true, update = true)
}
