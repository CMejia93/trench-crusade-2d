package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Motion
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-25: the 3D view cuts short the wait for the human's own moves with `skipFx`; only the timing changes. */
class FxSkipTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    /** Plays a game where the human moves each model as far right as it can; [skip] answers each animation. Returns the log and the fx seen. */
    private fun play(pace: Double, skip: ((InteractiveSession, Fx) -> Unit)?): Pair<List<String>, List<Fx>> {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, 11L, 0, manualDeploy = false).noPause()
        s.pace = pace; s.endPauseMs = 0
        val fx = CopyOnWriteArrayList<Fx>(); val done = CountDownLatch(1)
        if (skip != null) s.fxListener = { f, _, _ -> fx += f; skip(s, f) }
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction ->
                    if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(120, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        return s.log.toList() to fx.toList()
    }

    @Test
    fun skippingEveryAnimationEndsItsWaitAndChangesNothingButTiming() {
        // pace 30: each move would hold the game for many seconds; skipped, the whole game still ends well inside the limit
        val t0 = System.nanoTime()
        val (skipped, fx) = play(30.0) { s, f -> s.skipFx(f.id) }
        val secs = (System.nanoTime() - t0) / 1e9
        assertTrue(fx.any { !it.byAi && it.motion is Motion.Travel }, "the human's moves are animated")
        assertTrue(secs < 60, "skipped waits took $secs s")
        val (plain, _) = play(0.0, null)
        assertEquals(plain, skipped, "the same seed gives the same game with or without skips")
    }

    @Test
    fun aSkipForAnotherAnimationIsIgnored() {
        // every skip names the previous animation: none applies, so each wait runs its full (short) length and the game still ends
        var last = -1
        val (_, fx) = play(0.05) { s, f -> s.skipFx(last); last = f.id }
        assertTrue(fx.isNotEmpty())
    }
}
