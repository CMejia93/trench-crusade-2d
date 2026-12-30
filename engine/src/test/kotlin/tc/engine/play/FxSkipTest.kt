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

    /** APP-39: the game thinks on behind your own animation; the game is the same, and nothing new is shown before the animation is skipped or over. */
    @Test
    fun goingOnBehindAnAnimationShowsNothingEarlyAndChangesNothingButTiming() {
        val beat = 40L
        val timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
        val playing = java.util.concurrent.atomic.AtomicInteger(-1)
        val early = CopyOnWriteArrayList<String>()
        try {
            val s = InteractiveSession(data, mine, theirs, Scenario.I, 11L, 0, manualDeploy = false).noPause()
            s.pace = 30.0; s.endPauseMs = 0
            val done = CountDownLatch(1); val held = java.util.concurrent.atomic.AtomicInteger()
            s.fxListener = { f, _, _ ->
                if (playing.get() >= 0) early += "animation ${f.id}"
                if (f.byAi) s.skipFx(f.id) else {
                    playing.set(f.id); held.incrementAndGet()
                    s.goOn(f.id)
                    timer.schedule({ playing.set(-1); s.skipFx(f.id) }, beat, TimeUnit.MILLISECONDS)
                }
            }
            s.diceListener = { if (playing.get() >= 0) early += "dice"; s.skipDice() }
            s.endListener = { n, _, _ -> if (playing.get() >= 0) early += "end ${n.id}" }
            s.listener = { p ->
                if (playing.get() >= 0) early += "prompt ${p::class.simpleName}"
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
            assertTrue(held.get() > 0, "the human's own animations were played")
            assertEquals(emptyList(), early.toList(), "shown while your model was still starting to move")
            assertEquals(play(0.0, null).first, s.log.toList(), "the same seed gives the same game")
        } finally { timer.shutdownNow() }
    }

    /** How much longer than the first animation's own time the game showed nothing new, when the screen answers that animation with [on] (ms). */
    private fun waited(on: (InteractiveSession, Fx) -> Unit): Long {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, 11L, 0, manualDeploy = false).noPause()
        s.pace = 0.05; s.endPauseMs = 0
        val done = CountDownLatch(1); val first = java.util.concurrent.atomic.AtomicReference<Fx?>(); val t0 = java.util.concurrent.atomic.AtomicLong(); val t1 = java.util.concurrent.atomic.AtomicLong()
        fun news() { if (first.get() != null && t1.compareAndSet(0, System.nanoTime())) done.countDown() }
        s.fxListener = { f, _, _ -> news(); if (first.compareAndSet(null, f)) { t0.set(System.nanoTime()); on(s, f) } }
        s.diceListener = { news(); s.skipDice() }; s.endListener = { _, _, _ -> news() }
        s.listener = { p ->
            news()
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                else -> {}
            }
        }
        s.start()
        try { assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}") } finally { s.stop() }
        return (t1.get() - t0.get()) / 1_000_000 - first.get()!!.ms
    }

    /** APP-285: a screen that plays an animation slower is waited for; a skip still ends the wait at once. */
    @Test
    fun aHeldAnimationIsWaitedForUntilItIsSkipped() {
        val held = waited { s, f -> s.holdFx(f.id, 1200) }
        assertTrue(held >= 1190, "only $held ms more")
        val behind = waited { s, f -> s.holdFx(f.id, 1200); s.goOn(f.id) }
        assertTrue(behind >= 1190, "gone on behind it: only $behind ms more")
        val other = waited { s, f -> s.holdFx(f.id + 1, 60_000) }
        assertTrue(other < 1000, "another animation's: $other ms more")
        val timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
        try {
            val cut = waited { s, f -> s.holdFx(f.id, 60_000); timer.schedule({ s.skipFx(f.id) }, f.ms + 200L, TimeUnit.MILLISECONDS) }
            assertTrue(cut in 150..10_000, "skipped in the extra: $cut ms more")
        } finally { timer.shutdownNow() }
    }

    /** APP-39: with no skip, the end of the animation's own time lets the game show what is next. */
    @Test
    fun goingOnEndsWithTheAnimationsOwnTimeWhenNobodySkipsIt() {
        val (log, fx) = play(0.05) { s, f -> s.goOn(f.id) }
        assertTrue(fx.isNotEmpty())
        assertEquals(play(0.0, null).first, log)
    }
}
