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
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.assertIsFocused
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
    private val keep = ScreenKeep().apply { hd = false }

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

    /** Space on the previewed model, which first lands any dice still rolling, as a tap does. */
    private fun activate(s: InteractiveSession) = await("activated: ${s.prompt}") {
        if (s.prompt is Prompt.PickModel) { calm(); press(Key.Spacebar) }
        s.prompt is Prompt.PickAction
    }

    private fun start(): InteractiveSession {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = keep) } }
        return s
    }
    /** Long enough after what played for Space to accept. */
    private fun calm() { rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); android.os.SystemClock.sleep(ACCEPT_AFTER_MS + 50) }
    private fun shown(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun settle() { rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }

    @Test fun tabThenSpaceActivatesAModelAndDelEndsItsActivation() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        press(Key.Tab)
        activate(s)
        val first = (s.prompt as Prompt.PickAction).active.id
        rule.mainClock.advanceTimeBy(2_000)
        val before = s.prompt
        for (k in listOf(Key.S, Key.D, Key.A, Key.E)) press(k)
        assertTrue("the camera's keys ask for nothing", s.prompt === before)
        press(Key.Delete)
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
        assertEquals(List(4) { KeyCommand(Cmd.PAN) }, listOf(Key.W, Key.A, Key.S, Key.D).map { keyCommand(it) })
        assertEquals(List(2) { KeyCommand(Cmd.END) }, listOf(Key.Delete, Key.Backspace).map { keyCommand(it) })
        assertEquals(listOf(Cmd.TURN_LEFT, Cmd.TURN_RIGHT, Cmd.ACT, Cmd.FIGHT), listOf(Key.Q, Key.E, Key.G, Key.F).map { keyCommand(it)?.cmd })
        assertEquals(listOf(Cmd.NEXT, Cmd.PREV), listOf(false, true).map { keyCommand(Key.Tab, shift = it)?.cmd })
        assertEquals(KeyCommand(Cmd.RETREAT), keyCommand(Key.R))
        assertEquals(KeyCommand(Cmd.CHOICE, 3), keyCommand(Key.Three))
        assertEquals(KeyCommand(Cmd.CHOICE, 9), keyCommand(Key.NumPad9))
        assertEquals(KeyCommand(Cmd.CANCEL), keyCommand(Key.Escape))
        assertEquals(listOf(KeyCommand(Cmd.HIGHER), KeyCommand(Cmd.LOWER)), listOf(keyCommand(Key.PageUp), keyCommand(Key.PageDown)))   // APP-246
        assertNull(keyCommand(Key.Y))
        assertEquals("APP-282: the bar's 👁 and the full status", listOf(Cmd.LOOK, Cmd.INFO), listOf(Key.V, Key.I).map { keyCommand(it)?.cmd })
        assertEquals("V" to null, barKey("eye") to barKey("info"))
    }

    /** APP-275: + and - go by the character: on a Spanish keyboard they are not where an English one has them. */
    @Test fun zoomGoesByTheCharacterTyped() {
        assertEquals(Cmd.ZOOM_IN, keyCommand(Key.RightBracket, '+'.code)?.cmd)
        assertEquals(Cmd.ZOOM_OUT, keyCommand(Key.Slash, '-'.code)?.cmd)
        assertNull("the key at that place types another", keyCommand(Key.Minus, '\''.code))
        assertEquals(Cmd.ZOOM_IN, keyCommand(Key.NumPadAdd)?.cmd)
        assertEquals(Cmd.FIT, keyCommand(Key.Zero, '0'.code)?.cmd)
        assertEquals("Shift+0 there is =", null, keyCommand(Key.Zero, '='.code, shift = true))
    }

    /** APP-275: each panel's key opens it and, pressed again, closes it; so do the tape's and the Keys sheet's. */
    @Test fun thePanelsKeysOpenAndClose() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        await("the selected one's panel") { shown("hud-stats") }
        for ((key, tag) in listOf(Key.P to "hud-pause", Key.H to "hud-history", Key.U to "hud-forces", Key.I to "hud-sheet", Key.T to "tape.text")) {
            press(key); settle(); assertTrue("$key opens $tag", shown(tag))
            press(key); settle(); assertFalse("and closes it: $key", shown(tag))
        }
        press(Key.K); settle(); assertTrue("the Keys sheet", shown("keys.sheet"))
        rule.onNodeWithTag("keys.sheet").performKeyInput { pressKey(Key.K); pressKey(Key.K) }; settle()
        assertFalse("K closes it", shown("keys.sheet"))
        press(Key.P); settle(); assertTrue("and the match has the keys again", shown("hud-pause"))
    }

    /** APP-275: with Ctrl, Alt or Cmd a key is the browser's. */
    @Test fun nothingWithCtrl() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        await("the selected one's panel") { shown("hud-stats") }
        for (mod in listOf(Key.CtrlLeft, Key.AltLeft, Key.MetaLeft)) {
            rule.onNodeWithTag("game.root").performKeyInput { withKeyDown(mod) { pressKey(Key.P); pressKey(Key.H); pressKey(Key.K) } }; settle()
            assertFalse("$mod", shown("hud-pause") || shown("hud-history") || shown("keys.sheet"))
        }
    }

    /** APP-275: Tab goes on, Shift+Tab goes back. */
    @Test fun shiftTabGoesBack() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        // which of the row's units is picked
        fun at() = rule.onAllNodesWithTag("hud-deploy-token", useUnmergedTree = true).fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }
            .indexOfFirst { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Selected) { false } }
        fun step(back: Boolean) { rule.onNodeWithTag("game.root").performKeyInput { if (back) withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } else pressKey(Key.Tab) }; settle() }
        await("the map") { keep.focus?.centre != null }
        step(false); val first = at(); step(false); val second = at(); step(true)
        assertTrue("two units: $first $second", first != second && first >= 0 && second >= 0)
        assertEquals("back on the first, from $second", first, at())
    }

    /** APP-275: Space accepts, but the press that skips something accepts nothing, nor does one just after, nor a key held down. */
    @Test fun spaceAcceptsButNotWhatItSkips() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        press(Key.Tab)
        // a press that lands the dice accepts nothing, nor do its repeats; a new one, later, does
        fun space(down: Boolean) = rule.onNodeWithTag("game.root").performKeyInput { if (down) keyDown(Key.Spacebar) else keyUp(Key.Spacebar) }
        var tries = 0
        while (s.prompt is Prompt.PickModel && tries++ < 40) {
            if (tries > 1) space(false)
            calm(); space(true); rule.waitForIdle()
            val end = System.currentTimeMillis() + 500
            while (s.prompt is Prompt.PickModel && System.currentTimeMillis() < end) { rule.waitForIdle(); Thread.sleep(20) }
        }
        assertTrue("activated", s.prompt is Prompt.PickAction)
        val turn = s.prompt
        rule.onNodeWithTag("game.root").performKeyInput { advanceEventTime(1_500) }; settle()
        assertTrue("held, it goes on with nothing", s.prompt === turn)
        rule.onNodeWithTag("game.root").performKeyInput { keyUp(Key.Spacebar) }
    }

    /** APP-275: the keys go on after what had the focus went away. */
    @Test fun theKeysGoOnAfterAButtonThatGoesAway() {
        val s = start()
        await("picking a model") { s.prompt is Prompt.PickModel }
        press(Key.P); settle(); assertTrue(shown("hud-pause"))
        rule.onNodeWithTag("game.root").performMouseInput { rightClick() }; settle()
        press(Key.Tab); activate(s); settle()
        // ■ End goes with the Activation it ends
        val first = (s.prompt as Prompt.PickAction).active.id
        press(Key.Backspace)
        await("ended: ${s.prompt}") { (s.prompt as? Prompt.PickAction)?.active?.id != first }
        await("the match has the focus") { runCatching { rule.onNodeWithTag("game.root").assertIsFocused() }.isSuccess }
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
        for ((group, rows) in KEY_ROWS) { assertTrue(group, Tr.t(group) != group); for ((_, text) in rows) assertTrue(text, Tr.t(text) != text) }
        assertTrue(Tr.t("ui.keys.group.mouse") != "ui.keys.group.mouse")
        for ((key, does) in MOUSE_ROWS) assertTrue(key, Tr.t(key) != key && Tr.t(does) != does)
    }
}
