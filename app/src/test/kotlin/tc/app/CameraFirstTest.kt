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
import androidx.compose.ui.test.performMouseInput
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

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()); Settings.setCameraFollow(true) }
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
        /** APP-288: how long the game was asked to wait on top, each time. */
        val held = java.util.concurrent.CopyOnWriteArrayList<Int>()
        override fun holdFx(fxId: Int, extraMs: Int) { held += extraMs }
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
    private var last: Fx? = null
    private var sentAt = 0L
    /** A lead no slow machine is through before the test has looked: the screen reads the real clock on some of them. */
    private val FAR = 8_000
    /** The opponent's attack with one roll of two dice, which begin [lead] ms in. */
    private fun attack(d: Told, id: Int, prompt: Prompt, lead: Int = FAR, injury: Boolean = false) {
        val e = roll(d, id).let { if (injury) it.copy(steps = listOf(hit, hit.copy(label = "INJURY", injury = true))) else it }
        d.view = d.view.copy(rolls = listOf(e))
        val beats = FxTiming.sequence(listOf(RollSpan(id, e.steps.map { 2 }, injury = if (injury) setOf(1) else emptySet())), 1.0, lead, FxTiming.LEAD_MS); val dice = beats.last().end; val ms = dice + 3000
        val f = Fx(id, Motion.Strike(foe(d), me(d), "Rifle", true, "HIT", Status.ACTIVE, StrikeFx(AttackFx.RIFLE)), ms, true, "shoots", rollIds = listOf(id), diceMs = dice - lead,
            startAt = dice.toFloat() / ms, beats = beats, leadMs = lead)
        last = f; sentAt = android.os.SystemClock.uptimeMillis()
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

    // ---------- APP-288: no die while the game moves the camera ----------

    /** The camera seems to move for as long as [on] says. */
    private fun moving(on: () -> Boolean) = rule.runOnUiThread { keep.focus!!.running = on }
    private fun now() = android.os.SystemClock.uptimeMillis()
    /** One step of about [ms] in which the frame clock and the device's clock go on by as much: what waits here reads both. */
    private fun step(ms: Long = 32) {
        val from = now(); run(ms); val short = ms - (now() - from)
        if (short > 0) Thread.sleep(short)
        val left = ms - (now() - from)
        if (left > 0) org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(left)) else if (left < 0) rule.mainClock.advanceTimeBy(-left)
    }

    @Test fun theDiceWaitUntilTheCameraStands() {
        val d = Told(match()); show(d); var moves = true; moving { moves }
        attack(d, 1, Prompt.Watching, lead = FxTiming.LEAD_MS); val began = now()
        while (now() - began < FxTiming.LEAD_MS + 400L) { step(); assertFalse("no strip while it moves, ${now() - began} ms in", shown("hud-roll")) }
        moves = false
        until("then the dice") { step(); shown("hud-roll") }
        until("the game is told") { step(); d.held.isNotEmpty() }
        assertTrue("by how much: ${d.held}", d.held.last() in 300..FxTiming.STAND_MS)
    }

    @Test fun aCameraThatNeverStandsDoesNotHoldTheDiceForEver() {
        val d = Told(match()); show(d); moving { true }
        attack(d, 1, Prompt.Watching, lead = FxTiming.LEAD_MS); val began = now()
        until("the dice") { step(); shown("hud-roll") }
        assertTrue("after ${now() - began} ms", now() - began >= FxTiming.STAND_MS - 50)
        assertTrue("${d.held}", d.held.last() in FxTiming.STAND_MS - FxTiming.LEAD_MS - 50..FxTiming.STAND_MS)
    }

    @Test fun aDragDuringTheGlideLetsTheDiceGo() {
        val d = Told(match()); show(d); moving { true }
        attack(d, 1, Prompt.Watching, lead = FxTiming.LEAD_MS); run(64)
        rule.onNodeWithTag("game.root").performTouchInput { down(center); moveBy(Offset(0f, 120f)); moveBy(Offset(0f, 200f)); up() }
        until("the dice") { step(); shown("hud-roll") }
        assertTrue("with next to no wait: ${d.held}", (d.held.lastOrNull() ?: 0) < 500)
    }

    @Test fun aRollWithNoAnimationShowsOnceTheCameraStands() {
        val d = Told(match()); show(d); var moves = true; moving { moves }
        rule.runOnUiThread { d.prompt = Prompt.Watching; d.listener!!(d.prompt); d.lookListener!!(RollLook(foe(d), me(d))) }
        val began = now()
        while (now() - began < 700) { step(); assertEquals("while it moves", 0, d.skipped) }
        assertFalse(shown("hud-roll"))
        moves = false
        until("told to go on") { step(); d.skipped > 0 }
        run(300); assertEquals("once", 1, d.skipped)
        // the camera is there: the same look again ends at once, though the game waits up to its longest
        d.view = d.view.copy(rolls = listOf(roll(d))); rule.runOnUiThread { d.diceListener!!(d.view) }; run(100)
        val again = now()
        rule.runOnUiThread { d.lookListener!!(RollLook(foe(d), me(d))) }
        until("at once") { step(16); d.skipped == 2 }
        assertTrue("${now() - again} ms", now() - again < FxTiming.LEAD_MS)
    }

    @Test fun theCameraIsOnTheModelInjuredBeforeItsDiceRoll() {
        val d = Told(match()); show(d)
        attack(d, 1, Prompt.Watching, lead = FxTiming.LEAD_MS, injury = true)
        fun dice(label: String) = inStrip(tc.engine.sim.RollText.word(label))
        until("the hit") { step(); dice("HIT") }
        val m = d.view.model(me(d))!!
        /** In the middle, or as near as the table's edge lets the 2D map go. */
        fun away() = (Offset(m.atX, m.atY) - centre()).getDistance()
        val before = away()
        val stops = tc.engine.play.CameraDirector.stops(rule.runOnUiThread { last!! }, d.view.rolls)
        assertEquals(listOf(null, m.id, null), stops.map { it.injured })
        until("the camera on the target") { step(); rule.runOnUiThread { keep.focus!!.still(1, 1) } }
        onScreen(m.id, near = true)
        assertTrue("closer to it: $before, then ${away()}", away() < before)
        assertTrue("and still before the dice", now() - sentAt <= stops[1].until + (d.held.lastOrNull() ?: 0) + 60)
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

    /** APP-268: a spell on the caster brings the camera to it when picked, and to where Left-Hand Path puts it. */
    private fun leftHandPath(follow: Boolean) {
        Settings.setCameraFollow(follow)
        val s = InteractiveSession(Holder.data, Warband("You", listOf("hunter-left-hand-path", "hell-knight")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s
        s.start()
        until("your choice") { s.prompt is Prompt.PickModel }
        val hunter = (s.prompt as Prompt.PickModel).candidates.first { it.def.key.startsWith("hunter") }
        hunter.sin = 2
        s.chooseModel(hunter)
        until("activated") { s.prompt is Prompt.PickAction }
        val first = s.prompt as Prompt.PickAction
        s.act(tc.engine.sim.Action.Move(first.moveCells.minBy { kotlin.math.abs(it.x - hunter.pos.x) + kotlin.math.abs(it.y - hunter.pos.y) }))
        until("moved") { s.prompt is Prompt.PickAction && s.prompt !== first }
        val pa = s.prompt as Prompt.PickAction
        show(s)
        fun settle() { run(200); run(800) }
        fun tap(tag: String, i: Int = 0) { rule.onAllNodesWithTag(tag, useUnmergedTree = true)[i].performClick(); run(600) }
        fun at() = s.view.model(hunter.id)!!.let { Offset(it.atX, it.atY) }
        fun away() = (at() - centre()).getDistance()
        fun drag() { rule.onNodeWithTag("game.root").performTouchInput { down(center); moveBy(Offset(0f, 120f)); moveBy(Offset(0f, 200f)); up() }; run(800) }
        settle()
        rule.onAllNodesWithText(tc.engine.i18n.Tr.t("ui.hud.act"), useUnmergedTree = true)[0].performClick(); settle()
        val targets = tc.engine.play.Targeting(tc.engine.play.TargetKind.CASTS, tc.engine.play.Targeting.entries(tc.engine.play.TargetKind.CASTS, pa, emptyList(), s.view, s.state.board))
        drag(); val looked = centre()
        tap("target.entry", targets.entries.indexOfFirst { it.id == hunter.id }); settle()
        if (follow) { onScreen(hunter.id, near = true); assertTrue("on the caster: ${away()}", away() < 6f) } else assertEquals(looked, centre())
        val ways = targets.pick(hunter.id).ways
        if (ways.size > 1) tap("target.way", ways.indexOfFirst { it.cast?.action?.spell == "left-hand-path" })
        tap("target.ok")
        until("where to") { run(200); s.prompt is Prompt.ChooseCell }
        settle()
        val from = at()
        val card = (s.prompt as Prompt.ChooseCell).card
        val cell = card.options.maxBy { kotlin.math.abs(it.x - hunter.pos.x) }
        val before = centre()
        s.chooseCell(cell)
        until("landed") { run(200); s.prompt is Prompt.PickAction }
        settle(); run(2_000)
        assertTrue("far from where it was: $from to ${at()}", (at() - from).getDistance() > 6f)
        if (!follow) { assertEquals(before, centre()); return }
        onScreen(hunter.id, near = true)
        // a cell at an edge of the field is not in the middle: the camera stops at the edge
        assertTrue("on the new cell: ${at()} at ${centre()}", kotlin.math.abs(at().x - centre().x) < 1f)
        drag(); val free = centre(); run(1_000)
        assertEquals("the camera stays yours", free, centre())
    }

    @Test fun theCameraStaysOnTheCasterAndGoesWhereItLands() = leftHandPath(true)
    @Test fun withTheCameraOptionOffASpellOnTheCasterMovesNothing() = leftHandPath(false)

    /** APP-291: your last unit left activates by itself, with no choice before it; the camera still brings it to the middle once, at your zoom. */
    private fun lastUnit(units: List<String>, follow: Boolean) {
        Settings.setCameraFollow(follow)
        val s = InteractiveSession(Holder.data, Warband("You", units), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 18L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s
        s.start()
        until("your choice") { s.prompt !is Prompt.Starting && s.prompt !is Prompt.Watching }
        show(s)
        fun settle() { repeat(4) { run(600) }; until("the camera is still") { run(600); !rule.runOnUiThread { keep.focus!!.moving!!() } } }
        fun drag() { rule.onNodeWithTag("game.root").performTouchInput { down(center); moveBy(Offset(150f, 120f)); moveBy(Offset(150f, 200f)); up() }; settle() }
        fun cell() = rule.runOnUiThread { val at = keep.focus!!.spot!!; at(tc.engine.sim.Pos(11, 11))!!.first - at(tc.engine.sim.Pos(10, 11))!!.first }
        /** In the middle across, or as near as the 2D map goes: with the table's edge at the side of the screen. */
        fun middle(id: Int): Boolean {
            val width = rule.onNodeWithTag("game.root").fetchSemanticsNode().boundsInRoot.width
            val x = rule.runOnUiThread { keep.focus!!.project!!(listOf(id)).single().first }
            val (left, next, right) = rule.runOnUiThread { listOf(0, 1, s.state.board.width - 1).map { keep.focus!!.spot!!(tc.engine.sim.Pos(it, 0))!!.first } }
            val half = (next - left) / 2
            return kotlin.math.abs(x - width / 2) < 2f || x < width / 2 && kotlin.math.abs(left - half) < 2f || x > width / 2 && kotlin.math.abs(right + half - width) < 2f
        }
        // every unit of yours but the last one: chosen by hand, then ended with the map dragged away
        val done = mutableSetOf<Int>(); var zoom = 0f
        fun end() {
            val cur = s.prompt as Prompt.PickAction
            done += cur.active.id
            rule.onNodeWithTag("game.root").performMouseInput { moveTo(center); scroll(-2f) }; drag()
            zoom = cell()
            rule.runOnUiThread { s.endActivation() }
            until("what comes next") { run(200); s.prompt !== cur && (s.prompt is Prompt.PickModel || s.prompt is Prompt.PickAction) }
        }
        repeat(units.size - 1) {
            val pick = s.prompt as Prompt.PickModel
            rule.runOnUiThread { s.chooseModel(pick.candidates.first()) }
            until("activated") { run(200); s.prompt is Prompt.PickAction }
            settle(); end()
        }
        if (units.size == 1) { settle(); end() }
        val last = (s.prompt as Prompt.PickAction).active.id   // no choice of a unit came before it
        if (units.size > 1) assertFalse("the last one", last in done)
        val was = centre()
        settle()
        if (!follow) { assertEquals("nothing moves by itself", was, centre()); return }
        assertTrue("the last unit is in the middle: ${s.view.model(last)!!.let { Offset(it.atX, it.atY) }} at ${centre()}", middle(last))
        assertEquals("at your zoom", zoom, cell(), 0.5f)
        drag()
        val free = centre(); run(1_000)
        assertEquals("the camera stays yours", free, centre())
    }

    @Test fun theCameraGoesToTheLastUnitLeftToActivate() = lastUnit(listOf("lieutenant", "yeoman", "yeoman"), true)
    @Test fun theCameraGoesToAWarbandOfOneEveryTurn() = lastUnit(listOf("lieutenant"), true)
    @Test fun withTheCameraOptionOffTheLastUnitMovesNothing() = lastUnit(listOf("lieutenant", "yeoman", "yeoman"), false)
}
