package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertNotNull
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

/**
 * APP-121: when a Quick match starts, the Quick match screen turned into a second match screen for a moment; going, it took the new screen's
 * listeners off the session, so the screen never saw another prompt and ⚡ Deploy rest and every later tap did nothing. A screen that goes now
 * leaves another screen's listeners in place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GameScreenListenerTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    @Test fun aMatchScreenThatGoesLeavesTheOtherScreensListeners() {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = true)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 10_000
        while (s.prompt !is Prompt.Deploy && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("deploying: ${s.prompt}", s.prompt is Prompt.Deploy)
        var old by mutableStateOf(true)
        rule.setContent { TcTheme { if (old) GameScreen(s, onExit = {}); GameScreen(s, onExit = {}) } }
        rule.waitForIdle()
        old = false
        rule.waitForIdle()
        assertNotNull("the screen left still hears the game", s.listener)
        assertNotNull(s.fxListener); assertNotNull(s.endListener); assertNotNull(s.diceListener)
    }
}
