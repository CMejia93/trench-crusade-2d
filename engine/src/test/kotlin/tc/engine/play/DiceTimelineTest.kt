package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.AttackFx
import tc.engine.sim.InjurySpend
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * APP-51 (docs/plans/2026-12-13-app-51-dice-animation.md): the dice of an action roll on screen.
 * APP-93 (docs/plans/2026-12-17-app-93-rolls-before-actions.md): they roll before it plays, one roll test at a time, each result held for
 * [FxTiming.RESULT_HOLD_MS]; moves keep their pace; skipping still ends at once.
 */
class DiceTimelineTest {
    private fun near(a: Float, b: Float, msg: String) = assertTrue(abs(a - b) < 1e-4f, "$msg: $a vs $b")
    private fun mv(id: Int, x: Int, y: Int, status: Status = Status.ACTIVE) = ModelView(id, 'A', "m$id", id == 1, Pos(x, y), status, 0, 6, false, 0)

    // ---- the timeline itself

    /** Every moment of a sequence, as start-land pairs per roll, then when the action starts. */
    private fun beats(vararg r: RollSpan, pace: Double = 1.0) = FxTiming.sequence(r.toList(), pace)

    @Test fun `APP-130 a step rolls for longer with more dice, up to a limit`() {
        assertEquals(listOf(380, 460, 620, 900, 900), listOf(1, 2, 4, 8, 12).map { FxTiming.stepMs(it) })
    }

    @Test fun `APP-130 the hit dice land and show for a moment before the injury dice and the attack`() {
        val b = beats(RollSpan(7, listOf(2, 2))).single()
        assertEquals(listOf(StepBeat(0, 460), StepBeat(1060, 1520)), b.steps, "hit dice, the result for 600 ms, injury dice")
        assertEquals(2120, b.end, "and 600 ms more before the blow")
        assertEquals(RollBeat(7, listOf(StepBeat(0, 460)), 460), beats(RollSpan(7, listOf(2))).single(), "a miss: one roll, then the attack at once")
        assertEquals(RollBeat(1, listOf(StepBeat(0, 620)), 620), beats(RollSpan(1, listOf(4))).single(), "a Success Roll of 4 dice: no hold, the action starts as it lands (APP-73)")
    }

    @Test fun `APP-93 never two rolls at once, whatever an action brings`() {
        val all = beats(RollSpan(1, listOf(3)), RollSpan(2, emptyList()), RollSpan(3, listOf(2)), RollSpan(4, listOf(3, 1)))
        assertEquals(listOf(1, 3, 4), all.map { it.rollId }, "a roll without dice takes no time")
        val steps = all.flatMap { it.steps }
        for ((a, b) in steps.zipWithNext()) assertEquals(a.land + FxTiming.RESULT_HOLD_MS, b.start, "each waits for the one before and its result")
        assertEquals(steps.last().land + FxTiming.RESULT_HOLD_MS, all.last().end)
    }

    @Test fun `the pace scales the dice and the holds, and no pace means no wait`() {
        assertEquals(1060, beats(RollSpan(7, listOf(2, 2)), pace = 0.5).single().end)
        assertEquals(emptyList(), beats(RollSpan(7, listOf(2, 2)), pace = 0.0))
        assertEquals(emptyList(), beats())
    }

    @Test fun `APP-130 a tap lands every die at once and the next one ends the hold`() {
        val b = beats(RollSpan(7, listOf(2, 2)))
        assertEquals(1520, FxTiming.skipTo(b, 0)); assertEquals(1520, FxTiming.skipTo(b, 459), "the hit dice and the injury dice all land")
        assertEquals(1520, FxTiming.skipTo(b, 1200), "inside the injury dice")
        assertEquals(2120, FxTiming.skipTo(b, 1520), "the last result is held until the blow")
        assertNull(FxTiming.skipTo(b, 2120), "nothing left to skip")
        val two = beats(RollSpan(1, listOf(3)), RollSpan(2, listOf(1)))
        assertEquals(two.last().steps.last().land, FxTiming.skipTo(two, 100), "with two rolls, the last die of the last one")
        assertNull(FxTiming.skipTo(emptyList(), 0))
    }

    @Test fun `the target shows its old state and stands until the dice are done and the blow lands`() {
        val a = mv(1, 0, 0); val b = mv(2, 1, 0, Status.DOWN)
        val view = ViewState.EMPTY.copy(models = listOf(a, b))
        val s = Motion.Strike(1, 2, "Maul", false, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.SMASH))
        val startAt = 4000f / 5300
        for (t in listOf(0.1f, 0.5f, startAt)) {
            assertEquals(Status.ACTIVE, FxPose.shownStatus(b, s, FxTiming.actionT(t, startAt)), "not yet Down")
            assertEquals(0f, FxPose.pose(b, view, s, FxTiming.actionT(t, startAt)).tilt, "standing")
            assertEquals(0f, FxPose.swing(s.fx, FxTiming.actionT(t, startAt)).first, "the striker has not swung")
        }
        assertEquals(Status.DOWN, FxPose.shownStatus(b, s, FxTiming.actionT(0.99f, startAt)))
        assertTrue(FxPose.pose(b, view, s, FxTiming.actionT(0.99f, startAt)).tilt > 0.5f, "fallen by the end")
    }

    // ---- the session

    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private class Seen(val fx: List<Fx>, val rolls: Map<Int, RollEvent>)

    /** One game in which the human attacks when it can, at [pace]; every animation is skipped at once so the test runs fast. */
    private fun play(pace: Double, dice: Boolean, seed: Long = 6L): Seen {   // seed 6: both sides attack (re-chosen for the jump costs of MOVE-19; seed 5 before)
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.pace = pace; s.endPauseMs = 0; s.askBlessing = false; s.diceAnimation = dice
        val fx = CopyOnWriteArrayList<Fx>(); val rolls = java.util.concurrent.ConcurrentHashMap<Int, RollEvent>(); val done = CountDownLatch(1)
        s.fxListener = { f, _, v -> fx += f; v.rolls.forEach { rolls[it.id] = it }; s.skipFx(f.id) }
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.shoots.firstOrNull() ?: p.charges.firstOrNull())?.action
                    if (a != null) s.act(a)
                    else if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(120, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        s.stop()
        return Seen(fx.toList(), rolls.toMap())
    }

    @Test fun `attacks carry their dice and last until they have settled`() {
        val seen = play(1.0, dice = true)
        val strikes = seen.fx.filter { it.motion is Motion.Strike }
        assertTrue(strikes.any { !it.byAi }, "the human attacked"); assertTrue(strikes.any { it.byAi }, "the AI attacked")
        for (f in strikes) {
            val m = f.motion as Motion.Strike
            assertTrue(f.rollIds.isNotEmpty(), "an attack carries its roll: ${f.text}")
            val attack = f.rollIds.mapNotNull { seen.rolls[it] }.lastOrNull { it.actorId == m.actor && it.targetId == m.target }
            assertTrue(attack != null, "its own roll is among them: ${f.text}")
            assertNull(m.fx.hitAt); assertNull(m.fx.fallAt)
            if (m.fx.kind.ranged) assertTrue(m.fx.launchAt!! < FxPose.impactAt(m.fx), "APP-42: the shot is launched before it lands: ${f.text}") else assertNull(m.fx.launchAt)
            val own = ((if (f.byAi) 2400 else if (m.ranged) 1100 else 950) * 1.1 * 1.25).toInt()
            assertEquals(own, f.actMs, "the attack itself keeps its length: ${f.text}")
            val mine = f.beats.single { it.rollId == attack!!.id }
            assertEquals(attack!!.steps.size, mine.steps.size, "every dice step of the attack rolls")
        }
        assertTrue(strikes.any { f -> f.beats.any { it.steps.size == 2 } }, "a hit and an injury roll")
        // APP-93: whatever plays, its dice come first, one test at a time, each result held before the next
        for (f in seen.fx.filter { it.beats.isNotEmpty() }) {
            val steps = f.beats.flatMap { it.steps }
            for ((a, b) in steps.zipWithNext()) assertEquals(a.land + FxTiming.RESULT_HOLD_MS, b.start, f.text)
            assertEquals(steps.last().land + (if (steps.size > 1) FxTiming.RESULT_HOLD_MS else 0), f.waitMs, "the action starts after the last result: ${f.text}")
            near(f.waitMs.toFloat() / f.ms, f.startAt, f.text)
        }
        // every roll goes with one animation at most
        val ids = seen.fx.flatMap { it.rollIds }
        assertEquals(ids.size, ids.toSet().size, "no roll is shown twice")
        // a move keeps its walking pace; one with a Success Roll (a Dash, a climb) walks after its dice have landed (APP-73)
        for (f in seen.fx.filter { it.motion is Motion.Travel }) {
            val own = (travelBase(f.motion as Motion.Travel, f.byAi) * 1.1 * 1.25).toInt()
            val tested = f.rollIds.any { seen.rolls[it]?.success == true }
            if (f.rollIds.isEmpty()) assertEquals(0, f.diceMs)
            if (tested) assertTrue(f.diceMs > 0, f.text)
            assertEquals(own + f.diceMs, f.ms, "a move is not slowed: ${f.text}")
        }
        assertTrue(strikes.all { it.startAt > 0f }, "an attack plays after its dice")
    }

    @Test fun `with the dice animation off nothing changes but the dice timing`() {
        val on = play(1.0, dice = true); val off = play(1.0, dice = false)
        assertEquals(on.fx.map { it.text }, off.fx.map { it.text }, "the same game")
        for (f in off.fx) {
            assertEquals(0, f.diceMs); assertEquals(0f, f.startAt); assertEquals(emptyList(), f.beats)
            val m = f.motion
            if (m is Motion.Strike) { assertNull(m.fx.hitAt); assertNull(m.fx.fallAt) }
        }
        assertTrue(off.fx.filter { it.motion is Motion.Strike && !it.byAi }.all { it.ms < 2000 }, "own attacks keep their old length")
    }

    // ---- APP-73 and APP-75: a Success Roll first, then its action

    @Test fun `the mover stands still until its Success Roll lands`() {
        near(0f, FxTiming.actionT(0.5f, 0.75f), "waiting"); near(0f, FxTiming.actionT(0.75f, 0.75f), "landed")
        near(0.5f, FxTiming.actionT(0.875f, 0.75f), "half way"); near(1f, FxTiming.actionT(1f, 0.75f), "done"); near(0.3f, FxTiming.actionT(0.3f, 0f), "no roll")
        val m = mv(1, 6, 0); val view = ViewState.EMPTY.copy(models = listOf(m))
        val dash = Motion.Travel(1, listOf(Pos(0, 0), Pos(6, 0)), "dash")
        assertEquals(0.5f to 0.5f, FxPose.centre(m, view, dash, FxTiming.actionT(0.74f, 0.75f)), "at its start while the dice roll")
        assertTrue(FxPose.centre(m, view, dash, FxTiming.actionT(0.9f, 0.75f)).first > 1f, "on its way once they land")
    }

    /** One game in which the human only Dashes; every wait is skipped. Returns what the screen was told, in order: Fx, loose dice (ViewState), EndNote. */
    private fun dashes(seed: Long): List<Any> {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.pace = 1.0; s.endPauseMs = 0; s.askBlessing = false
        val seen = CopyOnWriteArrayList<Any>(); val done = CountDownLatch(1)
        s.fxListener = { f, _, v -> seen += f to v; s.skipFx(f.id) }
        s.diceListener = { v -> seen += v; s.skipDice() }
        s.endListener = { n, _, _ -> seen += n }
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (p.dashCells.isNotEmpty() && s.view.active?.dashed != true) s.act(Action.Dash(p.dashCells.maxBy { it.x })) else s.endActivation()
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(120, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        s.stop()
        return seen.toList()
    }

    @Test fun `a Dash carries its roll and a failed one lands its dice before the end note`() {
        val seen = (1L..4L).flatMap { dashes(it) }
        val own = seen.mapNotNull { (it as? Pair<*, *>)?.let { p -> (p.first as Fx) to (p.second as ViewState) } }.filter { (f, _) -> !f.byAi && (f.motion as? Motion.Travel)?.kind == "dash" }
        assertTrue(own.isNotEmpty(), "the human dashed")
        for ((f, v) in own) {
            assertTrue(v.rolls.any { it.id in f.rollIds && it.success && it.title.startsWith("RISKY DASH") }, "its roll goes with it: ${f.text}")
            assertTrue(f.diceMs > 0); assertEquals(f.beats.last().end, f.diceMs); assertEquals(f.diceMs, f.waitMs); assertTrue(f.startAt > 0f)
        }
        val failed = seen.withIndex().filter { (_, e) -> e is EndNote && e.mine && e.end.reason == tc.engine.sim.EndReason.RISKY_FAILED && e.end.detail == "RISKY DASH" }
        assertTrue(failed.isNotEmpty(), "a Dash failed")
        for ((i, _) in failed) {
            val v = seen[i - 1] as? ViewState
            assertTrue(v != null && v.rolls.last { it.success }.title.startsWith("RISKY DASH"), "its dice land first: ${seen[i - 1]}")
        }
    }
}
