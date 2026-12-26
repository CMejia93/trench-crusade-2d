package tc.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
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
 * BUILD-7: each main screen composes with sample data without crashing, on the JVM (Robolectric), so a layout or state break shows up in CI
 * before a phone check. Run with `./gradlew :app:testAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SmokeTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    @Test fun menuComposes() {
        rule.setContent { TcTheme { MenuScreen {} } }
        assertTrue(rule.onAllNodesWithText("Rules v1.1", substring = true, ignoreCase = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun builderComposes() {
        rule.setContent { TcTheme { BuilderScreen(null, {}, {}) } }
        rule.waitForIdle()
    }

    @Test fun gameScreenComposes() {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.I, 7L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        rule.waitForIdle()
    }

    /** SCENARIOS-24: the Force sheet of IV (Rulebook p.82) in the match: a model too many holds Play back, and the Force picked is the one that plays. */
    @Test fun forceSheetHalvesTheDefender() {
        val s = InteractiveSession(Holder.data, Warband("You", List(4) { "yeoman" }), Warband("AI", List(6) { "azeb-skirmisher" }), Scenario.IV, 7L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        rule.setContent { TcTheme { GameScreen(s, onExit = {}) } }
        rule.waitUntil(30_000) { rule.waitForIdle(); rule.onAllNodesWithTag("force.play").fetchSemanticsNodes().isNotEmpty() }
        val card = (s.prompt as Prompt.PickForce).card
        val out = card.rows.map { it.id }.first { it !in card.halves[card.suggested].suggested }
        assertTrue(card.problems(card.suggested, card.halves[card.suggested].suggested + out).isNotEmpty())
        rule.onNodeWithTag("force.play").performScrollTo().performClick()
        rule.waitUntil(30_000) { rule.waitForIdle(); s.prompt !is Prompt.PickForce }
        assertEquals(card.halves[card.suggested].suggested.toSet(), s.state.models.filter { it.side == 0 && it.alive }.map { it.id }.toSet())
    }
}
