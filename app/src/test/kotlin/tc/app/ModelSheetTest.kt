package tc.app

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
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
import tc.engine.play.HistoryEntry
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Tone
import tc.engine.sim.Warband

/**
 * APP-53 (docs/plans/2026-12-13-app-53-model-sheet.md): what the model sheet lists for a model: its actions by Activation and its last rolls.
 * APP-196 (docs/plans/2026-12-22-app-196-198-status-panels-and-keywords.md): the sheet is compact.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
class ModelSheetTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    private fun nodes(tag: String): List<SemanticsNode> = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun settle() { rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }

    /** A match at your first choice; a single unit is activated at once, with no choice of unit. */
    private fun match(vararg mine: String): InteractiveSession {
        val s = InteractiveSession(Holder.data, Warband("You", mine.toList()), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("an Activation: ${s.prompt.javaClass.simpleName}", s.prompt is Prompt.PickAction)
        return s
    }

    /** The Praetor's stats, weapons and equipment are whole on the opened sheet, with nothing scrolled. */
    private fun checkPraetor(columns: Int) {
        val s = match("praetor")
        rule.mainClock.autoAdvance = false   // the 2D map's ring round the active model pulses without end: its clock is moved by hand
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        val end = System.currentTimeMillis() + 30_000
        while (nodes("hud-barbtn").isEmpty() && System.currentTimeMillis() < end) settle()
        settle()
        rule.onNodeWithTag("game.root").performKeyInput { pressKey(androidx.compose.ui.input.key.Key.I) }; settle()
        val sheet = nodes("hud-sheet").single().boundsInRoot
        val root = nodes("game.root").single().boundsInRoot
        val dp = rule.density.density
        assertTrue("most of the screen: $sheet of $root", sheet.width * sheet.height >= root.width * root.height * 0.8f)
        // APP-255: in landscape the figure and the stats at the left, the kit at the right
        assertEquals("beside the stats", root.width > root.height, nodes("unit.kit.line").minOf { it.boundsInRoot.left } >= nodes("unit.stats").single().boundsInRoot.right)
        val lines = nodes("unit.kit.line")
        assertEquals("sword-axe, pistol and armour", 3, lines.size)
        assertEquals("columns", columns, lines.map { it.boundsInRoot.left }.distinct().size)
        // boundsInRoot is cut where the sheet's scrolling column ends, size is not
        for (n in nodes("unit.stats") + lines) assertEquals("${n.boundsInRoot} is whole in $sheet", n.size.height.toFloat(), n.boundsInRoot.height, 1f)
        for (n in lines) assertTrue("high enough to tap: ${n.size}", n.size.height >= 32 * dp - 1)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port") fun thePraetorsKitShowsOnASmallPhone() = checkPraetor(2)
    @Test fun thePraetorsKitShowsInPortrait() = checkPraetor(2)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun thePraetorsKitShowsOnASmallPhoneOnItsSide() = checkPraetor(2)
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun thePraetorsKitShowsInLandscape() = checkPraetor(2)

    @Test fun theKitTakesTwoColumnsWhereEachGets150() {
        assertEquals(listOf(1, 1, 2), listOf(196.dp, 307.dp, 308.dp).map { kitColumns(it) })
    }

    /** A tap on an ability opens its text, one at a time; "All" brings the earlier Activations. */
    @Test fun oneTextAndOneActivationAtATime() {
        val s = match("praetor")
        val id = s.view.models.first { it.mine }.id
        val v = s.view.copy(history = listOf(HistoryEntry(1, id, "first thing", 1), HistoryEntry(2, id, "second thing", 4)))
        rule.setContent { TcTheme { ModelSheet(id, v) } }
        rule.waitForIdle()
        fun chip(i: Int) { rule.onAllNodesWithTag("sheet.chip", useUnmergedTree = true)[i].performScrollTo().performClick(); rule.waitForIdle() }
        fun has(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        assertTrue("two chips or more", nodes("sheet.chip").size >= 2)
        assertEquals("no text yet", 0, nodes("sheet.text").size)
        chip(0); assertEquals(1, nodes("sheet.text").size)
        chip(1); assertEquals("the other one's instead", 1, nodes("sheet.text").size)
        chip(1); assertEquals("closed", 0, nodes("sheet.text").size)
        assertTrue("the latest only", has("second thing") && !has("first thing"))
        rule.onAllNodesWithTag("sheet.all", useUnmergedTree = true)[0].performScrollTo().performClick(); rule.waitForIdle()
        assertTrue("both", has("second thing") && has("first thing"))
    }

    private fun roll(id: Int, actor: Int?, target: Int?) = RollEvent(id, 1, "r$id", actor, target, emptyList(), "", Tone.NEUTRAL)

    @Test fun twoActivationsInOneTurnGiveTwoGroupsNewestFirstKeepingTheirOrder() {
        val h = listOf(HistoryEntry(1, 7, "a", 1), HistoryEntry(1, 7, "b", 1), HistoryEntry(1, 8, "other", 2), HistoryEntry(1, 7, "c", 3), HistoryEntry(2, 7, "d", 4))
        val g = actionsByActivation(h, 7)
        assertEquals(listOf(2 to 4, 1 to 3, 1 to 1), g.map { it.turn to it.activation })
        assertEquals(listOf("a", "b"), g[2].entries.map { it.text })
        assertEquals(listOf(false, false, false), g.map { it.reaction })
        assertEquals(emptyList<ActionGroup>(), actionsByActivation(h, 99))
    }

    @Test fun aReactionInAnEnemysActivationIsItsOwnGroup() {
        val h = listOf(HistoryEntry(1, 7, "a", 1), HistoryEntry(1, 8, "enemy", 2), HistoryEntry(1, 7, "evades 3", 2, reaction = true))
        val g = actionsByActivation(h, 7)
        assertEquals(listOf(true, false), g.map { it.reaction })
        assertEquals(listOf("evades 3"), g[0].entries.map { it.text })
    }

    @Test fun entriesWithoutAnActivationNumberGroupByTurn() {
        val h = listOf(HistoryEntry(1, 7, "a"), HistoryEntry(1, 7, "b"), HistoryEntry(2, 7, "c"))
        assertEquals(listOf(listOf("c"), listOf("a", "b")), actionsByActivation(h, 7).map { g -> g.entries.map { it.text } })
    }

    /** APP-142: each roll comes right after the action that claims it; one nobody claims goes into its model's Activation of that turn. */
    @Test fun timelinePutsEachRollAfterItsActionAndAnUnclaimedOneInItsActivation() {
        val h = listOf(
            HistoryEntry(1, 7, "dash", 1, rollIds = listOf(1)), HistoryEntry(1, 8, "enemy", 2, rollIds = listOf(3)),
            HistoryEntry(1, 7, "shoot", 3, rollIds = listOf(4, 5)), HistoryEntry(2, 7, "later", 4, rollIds = listOf(9)),
        )
        // roll 2: model 7 rolled at in turn 1, claimed by nobody; between its first Activation's roll (1) and the third's (4); roll 6 is another model's
        val rs = listOf(roll(1, 7, null), roll(2, 8, 7), roll(3, 8, null), roll(4, 7, 8), roll(5, 7, 8), roll(6, 8, 3), roll(9, 7, null))
        val t = timeline(h, rs, 7)
        assertEquals(listOf(2 to 4, 1 to 3, 1 to 1), t.map { it.turn to it.activation })
        assertEquals(listOf(listOf(9)), t[0].entries.map { e -> e.rolls.map { it.id } })
        assertEquals(listOf(listOf(4, 5)), t[1].entries.map { e -> e.rolls.map { it.id } })
        assertEquals(listOf(listOf(1)), t[2].entries.map { e -> e.rolls.map { it.id } })
        assertEquals(listOf(2), t[2].loose.map { it.id })
        assertEquals(emptyList<Int>(), t[1].loose.map { it.id } + t[0].loose.map { it.id })
        assertEquals(emptyList<TimelineGroup>(), timeline(h, rs, 99))
    }

    @Test fun anActionWithoutRollsListsNone() {
        val t = timeline(listOf(HistoryEntry(1, 7, "stand", 1)), listOf(roll(1, 3, 5)), 7)
        assertEquals(listOf(emptyList<Int>()), t.single().entries.map { e -> e.rolls.map { it.id } })
    }
}
