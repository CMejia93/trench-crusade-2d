package tc.app

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.SeatDriver
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** APP-161: two people play on one device: the curtain comes when the other seat is asked, and nothing of the first seat's table is there with it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land")
class PassAndPlayTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null
    /** The seat whose table is on the screen; null under the curtain. */
    private var shown: SeatDriver? = null
    private val seats = LinkedHashSet<Int>()
    private var curtains = 0
    /** The first look at each Force sheet (its prompt can still be there a moment after the answer): the seat that held the phone, whose sheet it was, and how many models its table showed as left out. */
    private val forces = ArrayList<Pair<Int, Pair<Int, Int>>>()

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setSkipCurtain(false); Settings.setHudLayout(true) }
    @After fun stop() { session?.stop(); Settings.setSkipCurtain(false) }

    private fun start(scenario: Scenario = Scenario.I): InteractiveSession {
        val s = InteractiveSession(Holder.data, Warband("Reds", listOf("yuzbasi", "janissary", "sultanate-sapper+explosive-charges")),
            Warband("Blues", listOf("yuzbasi", "azeb-skirmisher", "silahdar+explosive-charges")), scenario, 11L, 0, manualDeploy = false, seats = setOf(0, 1))
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        rule.setContent { TcTheme { PassAndPlayScreen(s, {}, {}) { d, keep, busy ->
            DisposableEffect(d) { shown = d; seats += d.humanSide; onDispose { if (shown === d) shown = null } }
            GameScreen(d, {}, {}, keep, busy)
        } } }
        return s
    }

    private fun there(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** Waits, passing the phone on when the curtain asks for it, until [ok]. */
    private fun play(s: InteractiveSession, what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 60_000
        while (!ok() && System.currentTimeMillis() < end) {
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            // asked in this order: looking for the curtain lets the screen take a prompt that has just come, which can take the table away
            val curtain = there("curtain"); val d = shown
            if (curtain) {
                curtains++
                assertNull("no table under the curtain", d); assertTrue("no match screen under the curtain", !there("game.root"))
                val next = s.promptSeat!!
                assertEquals(1, rule.onAllNodesWithText(Tr.t("ui.pass.title", "warband" to s.warbands[next].name)).fetchSemanticsNodes().size)
                rule.onNodeWithTag("curtain.ready").performClick()
                rule.waitForIdle()
                assertEquals("the table of who was asked", next, shown?.humanSide)
                continue
            }
            if (d == null) continue
            // what the screen draws holds this seat's hidden charges and none of the other's
            fun planted() = s.state.hiddenCharges.toList().filter { it.side == d.humanSide }.map { h -> h.cells.minWith(compareBy({ it.y }, { it.x })) }
            fun drawn() = d.view.mineMarks.filter { it.second }.map { it.first }
            // the game plants a charge on its own thread and takes the view just after: give the view time to follow
            val late = System.currentTimeMillis() + 5_000
            while (planted() != drawn() && System.currentTimeMillis() < late) Thread.sleep(5)
            if (s.prompt !== Prompt.Starting) assertEquals("hidden charges of ${d.humanSide}", planted(), drawn())
            if (d.view.mineMarks.any { !it.second }) throw AssertionError("a charge of the other side is drawn for ${d.humanSide}")
            when (val p = d.prompt) {
                is Prompt.PickModel -> d.chooseModel(p.candidates.first())
                is Prompt.PickAction -> d.endActivation()
                is Prompt.GoFirst -> d.goFirst(true)
                is Prompt.ChooseCell -> d.chooseCell(p.card.options.first())   // where to hide the Explosive Charges
                is Prompt.Choose -> d.choose(0)
                is Prompt.PickForce -> { val was = d.humanSide to (p.card.side to d.view.leftOut.size); if (forces.none { it.first == was.first }) forces += was; d.pickForce(p.card.suggested, p.card.auto.drop(1)) }
                is Prompt.Starting, is Prompt.Watching, is Prompt.GameOver -> {}
                else -> throw AssertionError("not expected here: $p")
            }
            Thread.sleep(10)
        }
        assertTrue("$what; now ${s.prompt} for ${s.promptSeat}, on the screen ${shown?.humanSide}", ok())
    }

    @Test fun aTurnIsPlayedThroughTheCurtainAndEndsForBoth() = Tr.with(Lang.EN) {
        val s = start()
        play(s, "the first Turn is played") { s.state.turn >= 2 }
        assertEquals("both seats played", setOf(0, 1), seats); assertTrue("the curtain came up at each change: $curtains", curtains >= 4)
        assertEquals("both sides planted charges", setOf(0, 1), s.state.hiddenCharges.map { it.side }.toSet())
        val before = curtains
        // APP-210: from the pause screen, by whoever holds the phone
        play(s, "a table is on the screen") { shown != null && !there("curtain") && shown?.prompt is Prompt.PickModel }
        val loser = shown!!.humanSide; val names = listOf("Reds", "Blues")
        rule.onNodeWithText("☰").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("pause.concede").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("pause.confirm").performClick()
        play(s, "the match ends") { s.prompt is Prompt.GameOver && rule.onAllNodesWithText("${names[1 - loser]} wins. ${names[loser]} conceded.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1 - loser, s.state.winner)
        assertTrue("no curtain at the end", curtains <= before + 1)
    }

    /** SCENARIOS-32 (VIII, Rulebook p.91): both players halve the Force, each on their own sheet, with the curtain between them. */
    @Test fun eachPlayerHalvesTheForceBehindTheCurtain() {
        val s = start(Scenario.VIII)
        play(s, "both have halved the Force") { forces.size == 2 && s.prompt.let { it !is Prompt.PickForce && it !is Prompt.Starting } }
        assertEquals(listOf(0 to (0 to 0), 1 to (1 to 0)), forces); assertTrue("the curtain came up between them", curtains >= 1)
    }

    @Test fun withTheOptionTheSeatsChangeWithNoCurtain() {
        Settings.setSkipCurtain(true)
        val s = start()
        play(s, "the first Turn is played") { s.state.turn >= 2 }
        assertEquals(setOf(0, 1), seats); assertEquals(0, curtains)
    }
}
