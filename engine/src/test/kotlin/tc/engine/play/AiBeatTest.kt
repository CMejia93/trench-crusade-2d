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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** APP-212: the game waits a beat before each of the AI's actions; only the timing changes. */
class AiBeatTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun session(replay: List<Step> = emptyList()) =
        InteractiveSession(data, mine, theirs, Scenario.I, 11L, 0, manualDeploy = false, replay = replay).noPause().apply { pace = 0.01 }

    /** The human moves each model as far right as it can; every animation is skipped at once. */
    private fun play(s: InteractiveSession) {
        val done = CountDownLatch(1)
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
    }

    @Test fun `one wait before each AI action, none before yours, and a tap skips it`() {
        val s = session()
        s.aiBeatMs = 60_000   // the game only ends in time if every wait is skipped
        val seen = CopyOnWriteArrayList<Any>()
        s.onAiBeat = { actor -> seen += actor; assertTrue(s.pausing); s.skipPause() }
        s.fxListener = { f, _, _ -> seen += f; s.skipFx(f.id) }
        play(s)
        s.stop()
        var beats = 0; var waited = 0; var part = false
        for (x in seen) {
            if (x !is Fx) { beats++; continue }
            val wanted = x.byAi && !x.reaction && x.motion !is Motion.Activate && !part
            assertEquals(if (wanted) 1 else 0, beats, "waits before: ${x.text}")
            if (wanted) waited++
            part = (x.motion as? Motion.Travel)?.part == true
            beats = 0
        }
        assertTrue(waited > 0, "the AI acted")
        assertTrue(seen.filterIsInstance<Fx>().any { !it.byAi }, "you acted")

        // the same game replayed shows nothing, so it waits for nothing
        val again = session(s.answered)
        again.aiBeatMs = 60_000
        val replayed = CopyOnWriteArrayList<Int>()
        again.onAiBeat = { replayed += it; again.skipPause() }
        again.fxListener = { f, _, _ -> again.skipFx(f.id) }
        play(again)
        again.stop()
        assertEquals(emptyList<Int>(), replayed.toList())
    }

    @Test fun `the pause screen holds the wait and what follows it`() {
        val s = session()
        s.aiBeatMs = 50
        val beat = CountDownLatch(1); val shown = CountDownLatch(1)
        var held = false
        s.onAiBeat = { if (!held) { held = true; s.paused = true; s.skipPause(); beat.countDown() } }
        s.fxListener = { f, _, _ -> if (held && f.byAi && f.motion !is Motion.Activate) shown.countDown(); s.skipFx(f.id) }
        val game = Thread { runCatching { play(s) } }.apply { start() }
        assertTrue(beat.await(60, TimeUnit.SECONDS), "the AI never acted")
        assertFalse(shown.await(400, TimeUnit.MILLISECONDS), "nothing is shown under the pause screen, even after a tap")
        s.paused = false
        assertTrue(shown.await(30, TimeUnit.SECONDS), "it goes on when the screen closes")
        s.stop()
        game.interrupt()
    }
}
