package tc.app

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr

/** APP-264 (docs/plans/2026-12-28-app-264-menu-fills-the-screen.md): the menus of a screen wider than high hide the system bars, and a match takes them over without showing them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FullScreenTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val device = AndroidDevice(ApplicationProvider.getApplicationContext())

    /** The bars as [BarsHold] drives them; what a match asks for goes through the same hold, as on the phone. */
    private val said = mutableListOf<String>()
    private val waiting = mutableListOf<() -> Unit>()
    private val bars = BarsHold({ said += "hide" }, { said += "show" }, { waiting += it })
    private val platform = object : AppPlatform {
        override fun fullScreen(): () -> Unit = bars.hold()
        override fun holdForMatch(landscape: Boolean, immersive: Boolean, keepAwake: Boolean): () -> Unit = if (immersive) bars.hold() else ({})
    }

    @Before fun fresh() { Settings.resetAll(ctx) }
    @After fun after() {
        Holder.session?.stop(); Holder.session = null; Holder.saver?.leave(); Holder.saver = null; Holder.title = null
        device.prefs("matches").clear(); Settings.resetAll(ctx)
    }

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalPlatform provides platform) {
                TcTheme { AppRoot(start = { m, begin -> begin(m.session(Holder.data)) }) { _, _ -> } }
            }
        }
        rule.waitForIdle()
    }

    private fun settle() { rule.waitForIdle(); waiting.toList().also { waiting.clear() }.forEach { it() } }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun theLandscapeMenuHidesTheBars() { show(); settle(); assertEquals(listOf("hide"), said) }

    @Test @Config(qualifiers = "w411dp-h891dp") fun thePortraitMenuKeepsThem() { show(); settle(); assertEquals(emptyList<String>(), said) }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun withTheOptionOffTheyStay() { Settings.setImmersive(false); show(); settle(); assertEquals(emptyList<String>(), said) }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun theyNeverShowFromTheMenuToAMatch() = Tr.with(Lang.EN) {
        show()
        rule.onNodeWithTag("menu.solo").performClick(); settle()
        rule.onNodeWithTag("menu.quick").performClick(); settle()
        rule.mainClock.autoAdvance = false   // a match never stops animating
        rule.onNodeWithText(Tr.t("ui.quick.start"), ignoreCase = true).performClick()
        repeat(60) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); waiting.toList().also { waiting.clear() }.forEach { it() } }
        assertNotNull("the match opened", Holder.session)
        rule.onNodeWithTag("menu.quick").assertDoesNotExist()
        assertEquals("$said", 0, said.count { it == "show" })
        assertEquals("the match holds the bars too", 2, said.count { it == "hide" })
    }

    @Test fun theBarsComeBackWhenTheLastHoldGoes() {
        val menu = bars.hold(); val match = bars.hold()
        menu(); settle(); assertEquals(0, said.count { it == "show" })
        match(); match(); val next = bars.hold(); settle(); assertEquals("another took over before they came back", 0, said.count { it == "show" })
        next(); settle(); assertEquals(1, said.count { it == "show" })
    }
}
