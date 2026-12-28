package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import tc.engine.play.Fx
import tc.engine.play.FxTiming
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.RollLook
import tc.engine.play.RollSpan
import tc.engine.play.ViewState
import tc.engine.sim.AttackFx
import tc.engine.sim.DiceStep
import tc.engine.sim.Motion
import tc.engine.sim.RollEvent
import tc.engine.sim.RollText
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Tone
import tc.engine.sim.Warband

/** APP-253: an action closes the panels lying open, the camera arrives, then the dice roll; and the camera goes to the next active model once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port")
class CameraFirstTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null
    private val keep = ScreenKeep().apply { hd = false }

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setHudLayout(true); Settings.setCameraFollow(true) }
    @After fun stop() { session?.stop() }

    /** A match that waits at your choice of a unit, with what plays told to the screen by hand. */
    private class Told(private val s: InteractiveSession) : GameDriver by s {
        override var view: ViewState = s.view.copy(rolls = emptyList())
        override var prompt: Prompt = s.prompt
        override var listener: ((Prompt) -> Unit)? = null
        override var fxListener: ((Fx, Prompt, ViewState) -> Unit)? = null
        override var diceListener: ((ViewState) -> Unit)? = null
        override var lookListener: ((RollLook) -> Unit)? = null
        var skipped = 0
        override fun skipDice() { skipped++ }
        override fun skipFx(fxId: Int) {}
        override fun rollHistory(): List<RollEvent> = view.rolls
    }

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!ok() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue("$what: ${session?.prompt?.javaClass?.simpleName}", ok())
    }
    private fun match(): InteractiveSession {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s
        s.start()
        until("your choice") { s.prompt is Prompt.PickModel }
        return s
    }
    private fun show(d: GameDriver) {
        rule.mainClock.autoAdvance = false   // the ring round the active model pulses without end
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = keep) } }
        until("the map") { run(600); keep.focus?.project != null }
        run(600)
    }
    private fun run(ms: Long) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun shown(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().any { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
    private fun inStrip(text: String) = rule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag("hud-roll")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun centre(): Offset = rule.runOnUiThread { keep.focus!!.centre!!() }

    /** Model [id] is on the screen; [near]: and the camera has come closer than the whole field. */
    private fun onScreen(id: Int, near: Boolean) {
        val at = rule.runOnUiThread { keep.focus!!.project!!(listOf(id)).single() }; val root = rule.onNodeWithTag("game.root").fetchSemanticsNode().boundsInRoot
        assertTrue("on the screen at $at of $root", at.first in 0f..root.width && at.second in 0f..root.height)
        val cell = rule.runOnUiThread { val s = keep.focus!!.spot!!; s(tc.engine.sim.Pos(11, 11))!!.first - s(tc.engine.sim.Pos(10, 11))!!.first }
        if (near) assertTrue("a cell is $cell wide", cell > 1.2f * root.width / session!!.state.board.width)
    }

    private val hit = DiceStep("HIT", listOf(4, 5), listOf(true, true), 0, 0, 9, "SUCCESS", Tone.GOOD)
    private fun roll(d: Told, id: Int = 1) = RollEvent(id, 1, "Yuzbasi -> Yeoman", foe(d), me(d), listOf(hit), "HIT", Tone.GOOD)
    private fun me(d: Told) = d.view.models.first { it.mine }.id
    private fun foe(d: Told) = d.view.models.first { !it.mine }.id
    /** A lead no slow machine is through before the test has looked: the screen reads the real clock on some of them. */
    private val FAR = 8_000
    /** The opponent's attack with one roll of two dice, which begin [lead] ms in. */
    private fun attack(d: Told, id: Int, prompt: Prompt, lead: Int = FAR) {
        d.view = d.view.copy(rolls = listOf(roll(d, id)))
        val beats = FxTiming.sequence(listOf(RollSpan(id, listOf(2))), 1.0, lead); val dice = beats.last().end; val ms = dice + 3000
        val f = Fx(id, Motion.Strike(foe(d), me(d), "Rifle", true, "HIT", Status.ACTIVE, StrikeFx(AttackFx.RIFLE)), ms, true, "shoots", rollIds = listOf(id), diceMs = dice - lead,
            startAt = dice.toFloat() / ms, beats = beats, leadMs = lead)
        rule.runOnUiThread { d.prompt = prompt; d.fxListener!!(f, prompt, d.view) }
    }

    @Test fun theSheetClosesThenTheCameraThenTheDice() {
        val d = Told(match()); show(d)
        until("a unit's panel") { run(300); shown("hud-stats") }
        rule.onNodeWithTag("stats.full", useUnmergedTree = true).performClick(); run(600)
        assertTrue(shown("hud-sheet"))
        attack(d, 1, Prompt.Watching)
        run(SLIDE_MS + 80L)
        assertFalse("the sheet has slid away", shown("hud-sheet")); assertFalse("no strip while the camera glides", shown("hud-roll"))
        run(FxTiming.LEAD_MS.toLong())
        assertFalse("the glide is over within the lead", rule.runOnUiThread { keep.focus!!.moving!!() }); assertFalse(shown("hud-roll"))
        until("then the dice") { run(500); shown("hud-roll") }
    }

    @Test fun aTapWhileTheCameraGlidesGoesToTheDice() {
        val d = Told(match()); show(d)
        attack(d, 1, Prompt.Watching); run(80)
        assertFalse(shown("hud-roll"))
        rule.onNodeWithTag("game.root").performTouchInput { click(Offset(width / 2f, height / 2f)) }
        run(400)
        assertTrue("long before the wait is over", shown("hud-roll"))
    }

    @Test fun anEarlierRollMakesWayForTheGlide() {
        val d = Told(match()); show(d)
        attack(d, 1, Prompt.Watching, lead = 0)
        until("the first roll") { run(100); shown("hud-roll") }
        attack(d, 2, Prompt.Watching); run(SLIDE_MS + 80L)
        assertFalse(shown("hud-roll"))
    }

    @Test fun aRollWithNoAnimationWaitsForTheCameraToo() {
        val d = Told(match()); show(d)
        rule.runOnUiThread { d.prompt = Prompt.Watching; d.listener!!(d.prompt); d.lookListener!!(RollLook(foe(d), null)) }
        run(100)
        rule.onNodeWithTag("game.root").performTouchInput { click(Offset(width / 2f, height / 2f)) }; run(50)
        assertEquals("a tap goes on to the dice", 1, d.skipped)
        run(500)
        onScreen(foe(d), near = false)   // the camera stays locked on the unit it was on, and goes far enough out for both (APP-237)
        d.view = d.view.copy(rolls = listOf(roll(d)))
        rule.runOnUiThread { d.diceListener!!(d.view) }
        run(400)
        assertTrue(shown("hud-roll"))
    }

    @Test fun aQuestionAndThePauseScreenStayOpen() {
        val s = match(); val d = Told(s); show(d)
        val (me, foe) = s.state.models.let { ms -> ms.first { it.side == 0 } to ms.first { it.side == 1 } }
        val ask = Prompt.CastBloodMagic(me, foe, 1, 1, listOf(0.2, 0.1, 0.3, 0.2))
        rule.runOnUiThread { d.prompt = ask; d.listener!!(ask) }
        run(600)
        assertTrue(shown("hud-prompt"))
        rule.runOnUiThread { d.lookListener!!(RollLook(me.id, foe.id)) }
        run(400)
        rule.runOnUiThread { d.listener!!(ask) }
        run(600)
        assertTrue("the question stays", shown("hud-prompt"))
        rule.onAllNodesWithText("☰", useUnmergedTree = true)[0].performClick(); run(600)
        assertTrue(shown("hud-pause"))
        attack(d, 1, Prompt.Watching); run(600)
        assertTrue("the pause screen stays", shown("hud-pause"))
    }

    @Test fun theCameraGoesToTheNextModelOnceAndIsThenFree() {
        val s = match(); show(s)
        val p = s.prompt as Prompt.PickModel
        // not the one selected for you, which the camera is on already
        val far = p.candidates.maxBy { m -> s.view.model(m.id)!!.let { (Offset(it.atX, it.atY) - centre()).getDistance() } }
        fun away() = s.view.model(far.id)!!.let { (Offset(it.atX, it.atY) - centre()).getDistance() }
        rule.runOnUiThread { s.chooseModel(far) }
        until("activated") { s.prompt is Prompt.PickAction }
        run(200); run(800)
        onScreen(far.id, near = true)
        val near = away()
        rule.onNodeWithTag("game.root").performTouchInput { down(center); moveBy(Offset(0f, 120f)); moveBy(Offset(0f, 200f)); up() }
        run(800)
        val looked = centre(); assertTrue("you look round: $near, then ${away()}", (looked.y - s.view.model(far.id)!!.atY).let { kotlin.math.abs(it) } > 0.5f)
        val before = s.prompt
        rule.runOnUiThread { s.act(tc.engine.sim.Action.Move((before as Prompt.PickAction).moveCells.minBy { kotlin.math.abs(it.x - far.pos.x) + kotlin.math.abs(it.y - far.pos.y) })) }
        until("the next choice") { s.prompt is Prompt.PickAction && s.prompt !== before }
        run(200); run(800)
        assertEquals("the camera stays yours", looked, centre())
    }
}
