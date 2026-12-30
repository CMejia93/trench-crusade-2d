package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.Warband

/** APP-271: 👁 on a unit's small panel looks from its eyes, whoever's it is; it spends nothing and closes at a question. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LookFromUnitTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    /** The session, keeping what the screen sends; [say] puts another prompt before it. */
    private class Told(private val s: InteractiveSession, private val change: (ViewState) -> ViewState) : GameDriver by s {
        val sent = java.util.Collections.synchronizedList(ArrayList<Any>())
        private var now: Prompt = s.prompt
        override val prompt: Prompt get() = now
        override val view: ViewState get() = change(s.view)
        override fun answer(a: Any, seat: Int) { sent += a }
        override fun act(a: tc.engine.sim.Action, seat: Int) { sent += a }
        override fun chooseModel(m: tc.engine.sim.ModelState, seat: Int) { sent += m }
        fun say(p: Prompt) { now = p; s.listener!!(p) }
    }

    private lateinit var d: Told
    private lateinit var keep: ScreenKeep

    /** Your first choice of a unit, on the 2D map. */
    private fun show(change: (ViewState) -> ViewState = { it }) {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("trench-cleric", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 2L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s; s.start()
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        d = Told(s, change); keep = ScreenKeep().apply { hd = false }
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = keep) } }
        until("the panel of the unit selected") { shown("hud-stats") && keep.focus?.project != null }
    }

    private fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    private fun until(what: String, ok: () -> Boolean) = rule.until(what) { settle(); ok() }
    private fun shown(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true)[0].performClick(); settle() }
    /** The camera bar has the zoom buttons of the Eye view. */
    private fun looking() = rule.onAllNodesWithText("−", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** ⤢ of the Eye view, or the whole field on the screen. */
    private fun back() { if (shown("hud-eye-back")) tap("hud-eye-back") else { keep.whole(); settle() } }
    /** With the whole field on the screen. While dice still roll a tap only lands them. */
    private fun tapUnit(id: Int) { back(); settle(); val (x, y) = keep.focus!!.project!!(listOf(id)).first(); rule.onNodeWithTag("game.root").performTouchInput { click(Offset(x, y)) }; settle() }
    private fun foe() = d.view.models.first { !it.mine && it.alive }.id

    @Test fun theSmallPanelLooksAndComesBackToTheMapItLeft() {
        show()
        tap("stats.eye"); until("the look") { looking() }
        assertTrue("in 3D", keep.hd); assertFalse("the panel waits", shown("hud-stats")); assertFalse("and the row of units", shown("hud-deploy"))
        back(); until("the table") { !looking() }
        assertFalse("the 2D map it came from", keep.hd); until("its panel") { shown("hud-stats") }
        assertEquals("nothing is spent", emptyList<Any>(), d.sent)
    }

    @Test fun anEnemyLooksThroughTheOpponentsTurnUntilAQuestion() {
        // it has activated and is Down
        show { v -> v.copy(models = v.models.map { if (it.mine) it else it.copy(status = Status.DOWN, activated = true) }) }
        rule.runOnUiThread { d.say(Prompt.Watching) }; settle()
        until("the enemy's panel") { if (!shown("stats.eye")) tapUnit(foe()); shown("stats.eye") }
        tap("stats.eye"); until("the look") { looking() }
        rule.runOnUiThread { d.say(Prompt.Watching) }; settle(); assertTrue("the opponent goes on", looking())
        val pick = session!!.prompt as Prompt.PickModel
        rule.runOnUiThread { d.say(pick) }; settle(); assertTrue("your turn comes", looking())
        rule.runOnUiThread { d.say(Prompt.SoundRetreat(0)) }; until("a question closes it") { !looking() }
        assertEquals(emptyList<Any>(), d.sent)
    }

    /** APP-282: the bar's 👁 looks from the active unit and keeps the bar; the second press goes back to the 2D map it came from. */
    @Test fun theBarsEyeLooksFromTheActiveUnitAndBack() {
        show()
        val s = session!!
        rule.runOnUiThread { s.chooseModel((s.prompt as Prompt.PickModel).candidates.first()) }
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        rule.runOnUiThread { d.say(s.prompt) }
        until("the bar") { shown("hud-actionbar") }
        tap("hud-barbtn"); until("the look") { looking() }
        assertTrue("in 3D", keep.hd); assertTrue("the bar stays", shown("hud-actionbar"))
        tap("hud-barbtn"); until("the table") { !looking() }
        assertFalse("the 2D map it came from", keep.hd)
        assertEquals("nothing is spent", emptyList<Any>(), d.sent)
    }

    /** APP-282: Attack in that look opens the targets and keeps the Eye view, now the aiming one. */
    @Test fun attackFromTheLookAims() {
        show()
        val s = session!!
        rule.runOnUiThread { s.chooseModel((s.prompt as Prompt.PickModel).candidates.first()) }
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        val p = s.prompt as Prompt.PickAction
        val on = d.view.models.first { !it.mine }.id
        val pa = p.copy(shoots = listOf(tc.engine.play.Option(tc.engine.sim.Action.Shoot(on, "bolt-action-rifle"), "Rifle", null, on)), fights = emptyList(), charges = emptyList(), casts = emptyList())
        rule.runOnUiThread { d.say(pa) }
        until("the bar") { shown("hud-actionbar") }
        tap("hud-barbtn"); until("the look") { looking() }
        val at = barButtonsFor(pa, d.view, startCtl(pa, null), eye = true, switch = true).indexOfFirst { it.id == "attacks" }
        rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[at].performClick(); settle()
        until("the targets") { shown("hud-targets") }
        assertTrue("still from its eyes", looking())
    }

    @Test fun itStaysOnlyWhereTheSmallPanelHasAPlace() {
        assertEquals(listOf(true, false, false), listOf(lookStays(Prompt.Watching), lookStays(Prompt.Starting), lookStays(null)))
    }
}
