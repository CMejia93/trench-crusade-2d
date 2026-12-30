package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.Ask
import tc.engine.play.DragSnap
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.Query
import tc.engine.play.Reply
import tc.engine.sim.Action
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** APP-292: a tap on a Retreat lays the ghost a drag does; a second tap on the same cell Retreats. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RetreatTapTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    /** The session, with its own answers about the retreat to [to], keeping what the screen sends. */
    private class Told(private val s: InteractiveSession) : GameDriver by s {
        val sent = java.util.Collections.synchronizedList(ArrayList<Any>())
        var asked = 0
        lateinit var to: Pos
        private var now: Prompt = s.prompt
        override val prompt: Prompt get() = now
        override val view: tc.engine.play.ViewState get() = s.view.copy(rolls = emptyList())   // a tap while dice roll only lands them
        override fun act(a: Action, seat: Int) { sent += a }
        @Suppress("UNCHECKED_CAST")
        override fun <R> query(ask: Ask<R>, done: (R) -> Unit) {
            val q = ask.query
            when {
                q is Query.DragTo && q.retreat -> { asked++; done(DragSnap(to, to.x + 0.5f, to.y + 0.5f, 2f, 6f, 0.5f) as R) }
                q is Query.Route && q.retreat -> done(Reply.Route(listOf(q.to), 2, emptyList(), emptyList()) as R)
                else -> s.query(ask, done)
            }
        }
        fun say(p: Prompt) { now = p; s.listener!!(p) }
    }

    private fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }

    @Test fun aTapLaysAGhostAndASecondTapRetreats() {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("trench-cleric", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 2L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s; s.start()
        fun wait(ok: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!ok() && System.currentTimeMillis() < end) Thread.sleep(20) }
        wait { s.prompt is Prompt.PickModel }
        val d = Told(s); val keep = ScreenKeep().apply { hd = false }
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = keep) } }
        rule.until("the map") { settle(); keep.focus?.project != null }
        rule.runOnUiThread { s.chooseModel((s.prompt as Prompt.PickModel).candidates.first()) }
        wait { s.prompt is Prompt.PickAction }
        val p = s.prompt as Prompt.PickAction
        d.to = p.moveCells.first { kotlin.math.abs(it.x - p.active.pos.x) + kotlin.math.abs(it.y - p.active.pos.y) == 2 }
        val melee = p.copy(shoots = emptyList(), fights = emptyList(), charges = emptyList(), casts = emptyList(), moveCells = emptySet(), dashCells = emptySet(), retreatCells = setOf(d.to))
        rule.runOnUiThread { d.say(melee) }; settle()
        val at = barButtonsFor(melee, d.view, startCtl(melee, null), eye = true, switch = true).indexOfFirst { it.id == "retreat" }
        rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[at].performClick(); settle(); settle()
        fun tapCell() { val (x, y) = rule.runOnUiThread { keep.focus!!.spot!!(d.to)!! }; rule.onNodeWithTag("game.root").performTouchInput { click(Offset(x, y)) }; settle() }
        tapCell()
        assertEquals("the ghost was asked for", 1, d.asked); assertEquals("nothing sent", emptyList<Any>(), d.sent.toList())
        tapCell()
        assertEquals(listOf<Any>(Action.Retreat(d.to)), d.sent.toList())
    }
}
