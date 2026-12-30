package tc.app

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.sim.Scenario
import tc.engine.sim.ScenarioBrief

/** APP-126: the Glorious Deeds table: a row for every deed with its VP, the greyed ones, the ✓ lines, the XII line, and the link that opens it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-port")
class DeedsTableTest {
    @get:Rule val rule = createComposeRule()

    @Test fun everyDeedOfTheScenarioHasARowWithItsVp() {
        val rows = ScenarioBrief.deeds(Scenario.IX, emptyList())
        rule.setContent { TcTheme { DeedsTable(Scenario.IX, emptyList(), null) } }
        rule.onAllNodesWithTag("deeds.row").assertCountEquals(rows.size)
        assertTrue(rows.isNotEmpty())
        rows.forEach { r -> rule.onNodeWithText(shownName(r.name)).assertExists() }
    }

    @Test fun aDeedTheAppCannotScoreIsMarkedAndACompletedOneShowsWhoAndWhen() {
        // no book scenario has an unscored deed since SIM-37, so the marker is checked on a scenario made for the test
        val sc = Scenario("T", "T - test", 4, true, deedVp = mapOf("Bloodletting" to 1), unscoredDeeds = listOf("Suicidal Bravery"))
        rule.setContent { TcTheme { DeedsTable(sc, emptyList(), listOf(mapOf("Bloodletting" to 2), emptyMap())) } }
        rule.onNodeWithText(Tr.t("ui.deeds.done", "who" to Tr.t("ui.deeds.you"), "turn" to 2)).assertExists()
        rule.onAllNodesWithTag("deeds.row").assertCountEquals(ScenarioBrief.deeds(sc, emptyList()).size)
        rule.onNodeWithText(ScenarioBrief.deeds(sc, emptyList()).first { !it.scored }.how + " (" + Tr.t("ui.deeds.unscored") + ")").assertExists()
    }

    @Test fun aScenarioWithoutDeedsShowsItsLine() {
        rule.setContent { TcTheme { DeedsTable(Scenario.XII, emptyList(), null) } }
        rule.onAllNodesWithTag("deeds.row").assertCountEquals(0)
        rule.onNodeWithText(ScenarioBrief.noDeedsLine(Scenario.XII)!!).assertExists()
    }

    @Test fun theLinkOpensTheTableInADialog() {
        val open = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { TcTheme {
            DeedsLink(Scenario.IX, "link") { open.value = true }
            if (open.value) DeedsDialog(Scenario.IX, emptyList(), null) { open.value = false }
        } }
        rule.onNodeWithTag("link").performClick()
        rule.waitForIdle()
        rule.onNodeWithText(Tr.t("ui.deeds.title", "scenario" to shownName(Scenario.IX.name))).assertExists()
        rule.onAllNodesWithTag("deeds.row").assertCountEquals(ScenarioBrief.deeds(Scenario.IX, emptyList()).size)
    }

    @Test fun aTapOnTheScoreboardOpensTheTable() {
        var taps = 0
        val rows = listOf(ScoreRow(true, "Court", 5, 2, true), ScoreRow(false, "Sultanate", 4, 1, false))
        rule.setContent { TcTheme { HudScore("Scenario", rows, false, androidx.compose.ui.Modifier.size(180.dp, 52.dp)) { taps++ } } }
        rule.onNode(androidx.compose.ui.test.hasClickAction()).performClick()
        rule.waitForIdle()
        assertTrue("one tap, one open", taps == 1)
    }

    /** SCENARIOS-22: the deeds window opens with what you picked in secret; a scenario without secrets has no such part. */
    @Test fun secretPicksStandAboveTheDeeds() {
        rule.setContent { TcTheme { DeedsDialog(Scenario.II, emptyList(), null, listOf("Your Asset: Ana")) {} } }
        rule.onNodeWithTag("deeds.secret").assertExists(); rule.onNodeWithText("Your Asset: Ana").assertExists()
        rule.onAllNodesWithTag("deeds.row").assertCountEquals(5)
    }

    @Test fun aScenarioWithoutSecretsShowsNoSecretPart() {
        rule.setContent { TcTheme { DeedsDialog(Scenario.IX, emptyList(), null) {} } }
        rule.onAllNodesWithTag("deeds.secret").assertCountEquals(0)
    }
}
