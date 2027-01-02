package tc.app

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** APP-262: on Android a cover lies over the 3D table until its first picture is there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HdCoverTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null
    private val gpus = ArrayList<FakeGpu>()
    private val real = makeGpu

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); makeGpu = { FakeGpu().also { g -> g.done = false; gpus += g } } }
    @After fun stop() { makeGpu = real; session?.stop() }

    private fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    private fun until(what: String, ok: () -> Boolean) = rule.until(what) { settle(); ok() }
    private fun shown(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun frames(g: FakeGpu, n: Int = 5) { rule.runOnUiThread { g.refresh(n) }; settle() }

    private fun match(solid: Boolean) {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("trench-cleric", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 2L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s; s.start()
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = ScreenKeep().apply { hd = solid }) } }
        until("the match") { shown("hud-camera") }
    }

    @Test fun theCoverStaysUntilTheFirstPicture() {
        match(solid = true)
        val g = gpus.single()
        assertTrue(shown("hd-cover")); assertTrue("the panels stay", shown("hud-score"))
        rule.runOnUiThread { g.open() }; frames(g, 20)
        assertTrue("drawn under the cover", g.asked > 0); assertTrue("handed over, not done", shown("hd-cover"))
        g.done = true; frames(g); until("no cover") { !shown("hd-cover") }
        // a new surface
        g.done = false; rule.runOnUiThread { g.open() }; until("the cover again") { shown("hd-cover") }
        g.done = true; frames(g); until("the table again") { !shown("hd-cover") }
    }

    @Test fun aMatchOnTheMapHasNoCover() {
        match(solid = false)
        assertFalse(shown("hd-cover")); assertEquals(0, gpus.size)
    }

    @Test fun aTableThatCannotOpenHasNoCover() {
        makeGpu = { error("no 3D here") }
        match(solid = true); until("no cover") { !shown("hd-cover") }
    }

    @Test fun theCoverTakesTheTouches() {
        var got = 0
        rule.setContent { Box(Modifier.size(300.dp)) { Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { got++ } }); HdCover() } }
        rule.onNodeWithTag("hd-cover").performTouchInput { click(); swipe(center, center + Offset(80f, 0f)) }
        rule.waitForIdle(); assertEquals(0, got)
    }
}
