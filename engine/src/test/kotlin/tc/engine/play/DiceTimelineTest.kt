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
 * APP-51 (docs/plans/2026-12-13-app-51-dice-animation.md): the dice of an attack roll on screen for [FxTiming.DICE_MS] while it plays; the
 * blow lands when the hit dice settle and the target falls when the injury dice do; moves keep their pace; skipping still ends at once.
 */
class DiceTimelineTest {
    private fun near(a: Float, b: Float, msg: String) = assertTrue(abs(a - b) < 1e-4f, "$msg: $a vs $b")
    private fun mv(id: Int, x: Int, y: Int, status: Status = Status.ACTIVE) = ModelView(id, 'A', "m$id", id == 1, Pos(x, y), status, 0, 6, false, 0)

    // ---- the timeline itself

    @Test fun `dice steps settle evenly and the last at the end`() {
        near(1f, FxTiming.settleAt(0, 1), "one step lands at the end")
        near(0.5f, FxTiming.settleAt(0, 2), "hit dice at 1 s of 2")
        near(1f, FxTiming.settleAt(1, 2), "injury dice at 2 s")
        near(1f / 3, FxTiming.settleAt(0, 3), "three steps")
    }

    @Test fun `an action with dice lasts at least the dice and the reveal and scales with pace`() {
        val d1 = FxTiming.diceMs(1.0, rolls = true)
        assertEquals(FxTiming.DICE_MS, d1)
        assertEquals(FxTiming.DICE_MS + FxTiming.REVEAL_MS, FxTiming.withDice(1512, d1, 1.0), "your own shot goes from about 1.5 s to 2.6 s")
        val d5 = FxTiming.diceMs(0.5, rolls = true)
        assertEquals((FxTiming.DICE_MS + FxTiming.REVEAL_MS) / 2, FxTiming.withDice(756, d5, 0.5), "pace 0.5 halves it")
        assertEquals(3300, FxTiming.withDice(3300, d1, 1.0), "the AI's longer attack already fits")
        assertEquals(1045, FxTiming.withDice(1045, FxTiming.diceMs(1.0, rolls = false), 1.0), "no rolls: unchanged")
        assertEquals(1045, FxTiming.withDice(1045, FxTiming.diceMs(1.0, rolls = true, on = false), 1.0), "dice animation off: unchanged")
        assertEquals(0, FxTiming.diceMs(0.0, rolls = true), "pace 0: nothing waits")
    }

    @Test fun `the blow lands with the hit dice and the fall with the injury dice`() {
        val (hit, fall) = FxTiming.strikeBeats(2600, 2000, 2)!!
        near(1000f / 2600, hit, "hit at 1.0 s"); near(2000f / 2600, fall, "fall at 2.0 s")
        val fx = StrikeFx(AttackFx.CLEAVE, hitAt = hit, fallAt = fall)
        near(hit, FxPose.impactAt(fx), "impact on the hit dice")
        near(fall, FxPose.resultAt(fx), "result on the injury dice")
        near(FxPose.nativeImpact(fx), FxPose.warp(fx, hit), "the weapon's own impact frame falls on the hit")
        near(0f, FxPose.warp(fx, 0f), "starts at the start"); near(1f, FxPose.warp(fx, 1f), "ends at the end")
        assertNull(FxTiming.strikeBeats(1045, 0, 2), "no dice, no beats")
        // without dice timing the weapon keeps its own timeline
        val plain = StrikeFx(AttackFx.CLEAVE)
        near(0.55f, FxPose.impactAt(plain), "cleave's own impact"); near(0.3f, FxPose.warp(plain, 0.3f), "no warp")
    }

    @Test fun `the target shows its old state and stands until the injury dice settle`() {
        val (hit, fall) = FxTiming.strikeBeats(2600, 2000, 2)!!
        val a = mv(1, 0, 0); val b = mv(2, 1, 0, Status.DOWN)
        val view = ViewState.EMPTY.copy(models = listOf(a, b))
        val s = Motion.Strike(1, 2, "Maul", false, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.SMASH, hitAt = hit, fallAt = fall))
        assertEquals(Status.ACTIVE, FxPose.shownStatus(b, s, (hit + fall) / 2), "between the dice: not yet Down")
        assertEquals(0f, FxPose.pose(b, view, s, (hit + fall) / 2).tilt, "not falling before the injury dice")
        assertEquals(Status.DOWN, FxPose.shownStatus(b, s, fall + 0.01f), "Down once they land")
        assertTrue(FxPose.pose(b, view, s, 0.99f).tilt > 0.5f, "fallen by the end")
        // the striker's swing reaches its own impact pose on the hit
        val fwdAtHit = FxPose.swing(s.fx, hit).first
        val fwdNative = FxPose.swing(StrikeFx(AttackFx.SMASH), FxPose.nativeImpact(s.fx)).first
        near(fwdNative, fwdAtHit, "the smash lands on the hit dice")
    }

    // ---- the session

    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private class Seen(val fx: List<Fx>, val rolls: Map<Int, RollEvent>)

    /** One game in which the human attacks when it can, at [pace]; every animation is skipped at once so the test runs fast. */
    private fun play(pace: Double, dice: Boolean, seed: Long = 5L): Seen {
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
            assertEquals(FxTiming.DICE_MS, f.diceMs)
            assertTrue(f.ms >= FxTiming.DICE_MS + FxTiming.REVEAL_MS, "${f.text} lasts ${f.ms} ms")
            val hit = m.fx.hitAt!!; val fall = m.fx.fallAt!!
            assertTrue(hit <= fall, "the blow lands before the fall")
            if (m.fx.kind.ranged) assertTrue(m.fx.launchAt!! < hit, "APP-42: the shot is launched before it lands: ${f.text}") else assertNull(m.fx.launchAt)
            val n = attack!!.steps.size
            near(FxTiming.settleAt(0, n) * f.diceMs / f.ms, hit, "impact not before the hit step settles")
            near(FxTiming.settleAt(n - 1, n) * f.diceMs / f.ms, fall, "Down/Out on the last step")
        }
        // own Strikes: about 2.6 s at pace 1 (they were 1.3 to 1.5 s)
        assertTrue(strikes.filter { !it.byAi }.all { it.ms == FxTiming.DICE_MS + FxTiming.REVEAL_MS }, strikes.filter { !it.byAi }.map { it.ms }.toString())
        // every roll goes with one animation at most
        val ids = seen.fx.flatMap { it.rollIds }
        assertEquals(ids.size, ids.toSet().size, "no roll is shown twice")
        // a move keeps its walking pace; one with a Success Roll (a Dash, a climb) walks after its dice have landed (APP-73)
        for (f in seen.fx.filter { it.motion is Motion.Travel }) {
            val own = (travelBase(f.motion as Motion.Travel, f.byAi) * 1.1 * 1.25).toInt()
            val tested = f.rollIds.any { seen.rolls[it]?.success == true }
            assertEquals(if (tested) FxTiming.SUCCESS_DICE_MS else 0, f.diceMs); assertEquals(tested, f.rollIds.isNotEmpty())
            assertEquals(own + f.diceMs, f.ms, "a move is not slowed: ${f.text}")
            near(if (tested) f.diceMs.toFloat() / f.ms else 0f, f.startAt, "it starts when its dice land")
        }
        assertTrue(strikes.all { it.startAt == 0f }, "an attack plays with its dice")
    }

    @Test fun `with the dice animation off nothing changes but the dice timing`() {
        val on = play(1.0, dice = true); val off = play(1.0, dice = false)
        assertEquals(on.fx.map { it.text }, off.fx.map { it.text }, "the same game")
        for (f in off.fx) {
            assertEquals(0, f.diceMs); assertEquals(0f, f.startAt)
            val m = f.motion
            if (m is Motion.Strike) { assertNull(m.fx.hitAt); assertNull(m.fx.fallAt) }
        }
        assertTrue(off.fx.filter { it.motion is Motion.Strike && !it.byAi }.all { it.ms < FxTiming.DICE_MS }, "own attacks keep their old length")
    }

    // ---- APP-73 and APP-75: a Success Roll first, then its action

    @Test fun `the mover stands still until its Success Roll lands`() {
        assertEquals(FxTiming.DICE_MS + 1000, FxTiming.successDiceMs(1.0)); assertEquals(0, FxTiming.successDiceMs(1.0, on = false))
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
            assertEquals(FxTiming.SUCCESS_DICE_MS, f.diceMs); assertEquals(f.diceMs, f.waitMs); assertTrue(f.startAt > 0f)
        }
        val failed = seen.withIndex().filter { (_, e) -> e is EndNote && e.mine && e.end.reason == tc.engine.sim.EndReason.RISKY_FAILED && e.end.detail == "RISKY DASH" }
        assertTrue(failed.isNotEmpty(), "a Dash failed")
        for ((i, _) in failed) {
            val v = seen[i - 1] as? ViewState
            assertTrue(v != null && v.rolls.last { it.success }.title.startsWith("RISKY DASH"), "its dice land first: ${seen[i - 1]}")
        }
    }
}
