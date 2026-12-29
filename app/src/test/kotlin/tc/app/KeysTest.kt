package tc.app

import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.performMouseInput
import org.junit.Assert.assertFalse
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** APP-119: a key gives the game the same answer as its button does. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class KeysTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    private fun await(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!ok() && System.currentTimeMillis() < end) { rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); Thread.sleep(20) }
        assertTrue(what, ok())
    }

    private fun press(key: Key) {
        rule.onNodeWithTag("game.root").performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    /** Enter on the previewed model. Space first lands any dice still rolling, as a tap does; until they are down a press only lands them. */
    private fun activate(s: InteractiveSession) = await("activated: ${s.prompt}") {
        if (s.prompt is Prompt.PickModel) { press(Key.Spacebar); press(Key.Enter) }
        s.prompt is Prompt.PickAction
    }

    private fun start(): InteractiveSession {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        return s
    }

    @Test fun tabThenEnterActivatesAModelAndEEndsItsActivation() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        press(Key.Tab)
        activate(s)
        val first = (s.prompt as Prompt.PickAction).active.id
        rule.mainClock.advanceTimeBy(2_000)
        press(Key.E)
        await("ended: ${s.prompt}") { (s.prompt as? Prompt.PickAction)?.active?.id != first }
    }

    @Test @Config(qualifiers = "w1280dp-h720dp-land") fun aWidePcWindowHasTheForcesAndTheRollHistoryAtItsSides() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        rule.onNodeWithTag("pc.roster", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("pc.history", useUnmergedTree = true).assertExists()
        press(Key.Tab)
        activate(s)
    }

    /** APP-274: Esc with nothing to cancel opens the pause screen and Esc closes it; a right click does neither. */
    @Test fun escPausesWhenThereIsNothingToCancelAndARightClickDoesNot() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        fun paused() = rule.onAllNodesWithTag("hud-pause", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        fun esc() { press(Key.Escape); rule.mainClock.advanceTimeBy(500); rule.waitForIdle() }
        fun secondary() { rule.onNodeWithTag("game.root").performMouseInput { rightClick() }; rule.mainClock.advanceTimeBy(500); rule.waitForIdle() }
        await("the selected one's panel") { rule.onAllNodesWithTag("hud-stats", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        repeat(2) { secondary() }
        assertFalse("a right click never pauses", paused())
        esc()
        assertTrue("Esc pauses", paused())
        esc()
        assertFalse("and closes it", paused())
    }

    @Test fun eachKeyHasOneCommand() {
        assertEquals(KeyCommand(Cmd.MOVE), keyCommand(Key.M))
        assertEquals(KeyCommand(Cmd.DASH), keyCommand(Key.D))
        assertEquals(KeyCommand(Cmd.RETREAT), keyCommand(Key.R))
        assertEquals(KeyCommand(Cmd.CHOICE, 3), keyCommand(Key.Three))
        assertEquals(KeyCommand(Cmd.CHOICE, 9), keyCommand(Key.NumPad9))
        assertEquals(KeyCommand(Cmd.CANCEL), keyCommand(Key.Escape))
        assertEquals(listOf(KeyCommand(Cmd.HIGHER), KeyCommand(Cmd.LOWER)), listOf(keyCommand(Key.PageUp), keyCommand(Key.PageDown)))   // APP-246
        assertNull(keyCommand(Key.Q))
    }

    @Test fun choicesAreNumberedTopToBottomThenLeftToRight() {
        val keys = ChoiceKeys()
        val picked = mutableListOf<String>()
        fun entry(name: String, x: Float, y: Float) = ChoiceKeys.Entry().also { it.at = androidx.compose.ui.geometry.Offset(x, y); it.run = { picked.add(name) }; keys.add(it) }
        val below = entry("below", 0f, 50f); val right = entry("right", 60f, 0f); entry("left", 0f, 0f)
        below.enabled = true; right.enabled = true
        keys.invoke(1); keys.invoke(2); keys.invoke(3)
        assertEquals(listOf("left", "right", "below"), picked)
        assertTrue(!keys.invoke(4))
    }

    @Test fun everyKeyOfTheSheetHasAText() {
        for ((_, text) in KEY_ROWS) assertTrue(text, Tr.t(text) != text)
        for ((key, does) in MOUSE_ROWS) assertTrue(key, Tr.t(key) != key && Tr.t(does) != does)
    }
}
