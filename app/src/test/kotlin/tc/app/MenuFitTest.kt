package tc.app

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import tc.engine.roster.Templates

/**
 * APP-148 (docs/plans/2026-12-18-app-148-main-menu-play-row-and-rematch-tile.md; sizes from APP-122): the main menu at four screen sizes, with
 * and without a remembered match: no scrolling, every button inside the screen in Christian's order, the last row down to the bottom edge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MenuFitTest {
    @get:Rule val rule = createComposeRule()
    private val main = listOf("play", "rematch", "quick")
    private val more = listOf("builder", "sim", "library", "guide", "calc", "options")
    /** APP-108: the wide button between them, when the app was built with a relay. */
    private val online = listOfNotNull(if (AndroidDevice(ApplicationProvider.getApplicationContext()).relay != null) "online" else null)
    private val before = Holder.setupMine to Holder.setupTheirs

    @After fun restore() { Holder.setupMine = before.first; Holder.setupTheirs = before.second; if (UpdateCheck.available != null) banner(null) }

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

    private fun check(wide: Boolean, match: Boolean, lang: Lang = Lang.EN, update: Boolean = false) {
        if (update) banner("v0.2.99999")
        assertEquals(update, UpdateCheck.available != null)
        Holder.setupMine = if (match) "The Pilgrims of Antioch" else null
        Holder.setupTheirs = if (match) Templates.PREFIX + "Iron Wall" else null
        Tr.with(lang) {
            val went = mutableListOf<String>()
            rule.setContent { TcTheme { MenuScreen(go = { went += it }) } }
            rule.waitForIdle()
            rule.assertNoScroll()
            rule.assertAllInside()
            for (s in main + online + more) rule.onNodeWithTag("menu.$s").assertIsDisplayed().assertHasClickAction()
            // no text is cut off: every one is laid out whole at the size it settled on (a lone icon's glyph is taller than its line, so those are left out)
            for (n in rule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()) {
                val laid = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
                for (l in laid) if (l.layoutInput.text.any { it.isLetter() }) assertFalse("'${l.layoutInput.text}' is cut off", l.cutOff())
            }
            val px = rule.density.density
            val rows = (if (wide) listOf(main) else main.map { listOf(it) }) + online.map { listOf(it) } + if (wide) listOf(more) else more.chunked(2)
            var above = 0f
            for (row in rows) {
                val boxes = row.map(::box)
                for (b in boxes) { assertEquals("$row share a top edge", boxes[0].top, b.top, 1f); assertTrue("$row under the row above", b.top >= above) }
                for ((l, r) in boxes.zipWithNext()) assertTrue("$row left to right", l.right < r.left)
                above = boxes[0].bottom
            }
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            assertTrue("the last row ends at $above of ${root.bottom}", root.bottom - above <= 16 * px)
            // the texts are laid out in full inside the Rematch button, not pushed past its edge
            val r = MenuModel.of(0, MenuModel.holderPick()).rematch
            val lines = if (r == null) listOf(Tr.t("ui.menu.rematch.none")) else listOf(r.match, r.mine, r.theirs)
            var y = box("rematch").top
            for (line in lines) {
                val n = rule.onNodeWithText(line, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
                assertTrue("'$line' is ${n.size.height} px tall", n.size.height >= 10 * px)
                assertTrue("'$line' under the line above", n.positionInRoot.y >= y - 1f)
                y = n.positionInRoot.y + n.size.height
                assertTrue("'$line' ends at $y of ${box("rematch").bottom}", y <= box("rematch").bottom)
            }
            if (r != null) assertEquals(0, rule.onAllNodesWithText(Tr.t("ui.menu.rematch.none"), useUnmergedTree = true).fetchSemanticsNodes().size)
            else {
                rule.onNodeWithTag("menu.rematch").performClick()
                assertEquals("a greyed Rematch opens Skirmish", listOf("play"), went)
            }
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = check(wide = true, match = false)
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhoneWithAMatch() = check(wide = true, match = true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscape() = check(wide = true, match = false)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithAMatch() = check(wide = true, match = true, lang = Lang.ES)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeWithTheUpdateBanner() = check(wide = true, match = true, update = true)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithTheUpdateBanner() = check(wide = false, match = true, update = true)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = check(wide = false, match = false)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhoneWithAMatch() = check(wide = false, match = true)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortrait() = check(wide = false, match = false, lang = Lang.ES)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitWithAMatch() = check(wide = false, match = true)
}
