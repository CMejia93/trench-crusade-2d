package tc.app

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.Fx
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.DiceStep
import tc.engine.sim.RollEvent
import tc.engine.sim.RollText
import tc.engine.sim.Scenario
import tc.engine.sim.Tone
import tc.engine.sim.Warband

/** APP-209: the roll strip keeps the hit on screen for as long as a question about the injury is open, then shows the finished roll. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
class HitQuestionTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setHudLayout(true) }
    @After fun stop() { session?.stop() }

    /** A match that waits, with the moments of an attack told to the screen by hand. */
    private class Told(private val s: InteractiveSession) : GameDriver by s {
        override var view: ViewState = s.view
        override var prompt: Prompt = s.prompt
        override var listener: ((Prompt) -> Unit)? = null
        override var fxListener: ((Fx, Prompt, ViewState) -> Unit)? = null
        override var diceListener: ((ViewState) -> Unit)? = null
        override fun rollHistory(): List<RollEvent> = view.rolls
    }

    private fun inStrip(text: String) = rule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag("hud-roll")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun strip() = rule.onAllNodesWithTag("hud-roll", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theHitStaysWhileTheQuestionIsOpen() {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("hell-knight")), Warband("AI", listOf("yeoman")), Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s
        s.start()
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        val (me, foe) = s.state.models.let { ms -> ms.first { it.side == 0 } to ms.first { it.side == 1 } }
        val hit = DiceStep("HIT", listOf(4, 5), listOf(true, true), 0, 0, 9, "SUCCESS", Tone.GOOD); val injury = DiceStep("INJURY", listOf(6, 2), listOf(true, true), 0, 0, 8, "DOWN", Tone.WARN, injury = true)
        val open = RollEvent(1, 1, "Hellblade -> Yeoman", me.id, foe.id, listOf(hit), "HIT", Tone.GOOD, open = true)
        val told = Told(s); val start = s.view.copy(rolls = emptyList())
        told.view = start
        rule.setContent { TcTheme { GameScreen(told, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        rule.waitForIdle()
        assertFalse("no roll yet", strip())

        told.view = start.copy(rolls = listOf(open))
        rule.runOnUiThread { told.diceListener!!(told.view) }
        rule.waitUntil(10_000) { inStrip(RollText.word("HIT")) }
        told.prompt = Prompt.CastBloodMagic(me, foe, 1, 1, listOf(0.2, 0.1, 0.3, 0.2))
        rule.runOnUiThread { told.listener!!(told.prompt) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(8_000); rule.waitForIdle()
        assertTrue("the hit is still there", strip() && inStrip(RollText.word("SUCCESS")))
        assertFalse(inStrip(RollText.word("INJURY")))

        told.view = start.copy(rolls = listOf(open.copy(steps = listOf(hit, injury), outcome = "HIT - DOWN", tone = Tone.WARN, open = false)))
        rule.runOnUiThread { told.listener!!(told.prompt) }
        rule.waitUntil(10_000) { inStrip(RollText.word("INJURY")) }
        rule.mainClock.advanceTimeBy(6_000); rule.waitForIdle()
        rule.waitUntil(10_000) { !strip() }
    }
}
