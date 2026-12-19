package tc.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.After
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
 * APP-149 (docs/plans/2026-12-18-app-149-quick-match-start-crash.md): build 0.2.534 closed with "Padding must be non-negative" at the
 * top-centre column (GameScreen) as a match started. A match is often started from portrait: the screen first lays out at 360 × 800 dp under
 * the status bar and cutout padding, then in one step the bars go (full screen) and the phone turns (landscape) in the same composition.
 * Here an 80 dp top padding stands in for the bars and the cutout; dropping it and turning the box to 800 × 360 dp must not throw, and the
 * ☰ row and camera bar must still be measured inside the HUD box. Quick match (manual deployment, blessing prompts) and Skirmish
 * (automatic deployment) both start this screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MatchStartLayoutTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    private fun startAndRotate(quick: Boolean) {
        Settings.setHudLayout(true)
        // as QuickMatchUi's start does (manual deployment, blessing prompts); Skirmish deploys for the player
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = quick, blessingPrompts = quick)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 10_000
        fun ready() = if (quick) s.prompt is Prompt.Deploy else s.prompt is Prompt.PickModel
        while (!ready() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("the game reached its first choice: ${s.prompt}", ready())
        var portrait by mutableStateOf(true)
        rule.setContent { TcTheme {
            Box(Modifier.padding(top = if (portrait) 80.dp else 0.dp).size(if (portrait) 360.dp else 800.dp, if (portrait) 800.dp else 360.dp)) {
                GameScreen(s, onExit = {})
            }
        } }
        rule.waitForIdle()
        rule.runOnIdle { portrait = false }   // the bars go and the phone turns in one step
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)     // a few more frames: the re-measured ☰ row and camera bar move the column again
        rule.waitForIdle()
        for (tag in listOf("hud-top", "hud-camera", "hud-calc")) {
            val b = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            assertTrue("$tag is laid out after the turn: $b", b != null && b.top >= 0f)
        }
    }

    @Test fun quickMatchStartsFromPortraitWithoutCrashing() = startAndRotate(quick = true)

    @Test fun skirmishStartsFromPortraitWithoutCrashing() = startAndRotate(quick = false)
}
