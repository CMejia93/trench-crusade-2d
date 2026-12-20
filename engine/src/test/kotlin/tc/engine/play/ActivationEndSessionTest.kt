package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.EndReason
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The session's side of an Activation ending: the sentence for each side, the wait after it, a tap that skips it, and Undo during it. */
class ActivationEndSessionTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))
    private fun session(seed: Long) = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false)

    /** A player that ends every Activation of its own at once (`hold` stops answering PickAction prompts once it is true). */
    private fun ender(s: InteractiveSession, over: CountDownLatch, picks: MutableList<Prompt.PickAction> = CopyOnWriteArrayList()) {
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> { picks += p; s.endActivation() }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.CastBlackHeart -> s.castBlackHeart(false)
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
                is Prompt.MortalSuffering -> s.mortalSuffering(true)
                is Prompt.Perversion -> s.perversion(true)
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver -> over.countDown()
                else -> {}
            }
        }
    }

    @Test fun `each Activation end is told once, from the player's side, and logged`() {
        val s = session(7); s.endPauseMs = 0
        val notes = CopyOnWriteArrayList<EndNote>()
        s.endListener = { n, _, _ -> notes += n }
        val over = CountDownLatch(1); ender(s, over); s.start()
        assertTrue(over.await(60, TimeUnit.SECONDS), "the game finishes")
        assertTrue(notes.isNotEmpty())
        val myChosen = notes.filter { it.mine && it.end.reason == EndReason.CHOSEN }
        assertTrue(myChosen.isNotEmpty(), "the player ended Activations with ACTIONS left")
        assertTrue(myChosen.all { it.text == "You end ${it.name}'s Activation." }, myChosen.toString())
        assertTrue(notes.filter { !it.mine && it.end.reason == EndReason.CHOSEN }.all { it.text.startsWith("The opponent ends") })
        assertTrue(notes.none { it.mine != (it.end.side == 0) })
        assertEquals(notes.size, s.log.count { it.startsWith("Activation ends: ") }, "every end has its line in the log")
        assertTrue(notes.all { it.pauseMs == 0 })
    }

    @Test fun `every history entry carries its Activation number`() {
        val s = session(7); s.endPauseMs = 0
        val over = CountDownLatch(1); ender(s, over); s.start()
        assertTrue(over.await(60, TimeUnit.SECONDS), "the game finishes")
        val h = s.view.history
        assertTrue(h.isNotEmpty())
        assertTrue(h.all { it.activation > 0 })
        assertEquals(h.map { it.activation }.sorted(), h.map { it.activation }, "numbered in order")
        assertTrue(h.filter { !it.reaction }.groupBy { it.activation }.values.all { es -> es.map { it.turn }.distinct().size == 1 })
        assertTrue(s.view.activationNo >= h.last().activation, "the view counts the same Activations")
    }

    @Test fun `the wait holds the next Activation and changes nothing in the game`() {
        fun run(pause: Int): Pair<List<String>, List<Long>> {
            val s = session(21); s.endPauseMs = pause
            val gaps = CopyOnWriteArrayList<Long>()
            var at = 0L
            s.endListener = { _, _, _ -> at = System.nanoTime() }
            val over = CountDownLatch(1)
            ender(s, over)
            val inner = s.listener!!
            s.listener = { p -> if (at != 0L) { gaps += (System.nanoTime() - at) / 1_000_000; at = 0L }; inner(p) }
            s.start()
            assertTrue(over.await(120, TimeUnit.SECONDS), "the game finishes")
            return s.log.filter { !it.startsWith("Activation ends: ") } to gaps
        }
        val (fast, _) = run(0)
        val (slow, gaps) = run(120)
        assertEquals(fast, slow, "the same game, roll for roll, with or without the wait")
        assertTrue(gaps.isNotEmpty() && gaps.all { it >= 100 }, "the next prompt waits for the pause: $gaps")
    }

    @Test fun `a tap skips the wait`() {
        val s = session(7); s.endPauseMs = 60_000
        val over = CountDownLatch(1)
        s.endListener = { n, _, _ -> assertTrue(s.pausing); assertEquals(60_000, n.pauseMs); s.skipPause() }
        ender(s, over); s.start()
        assertTrue(over.await(60, TimeUnit.SECONDS), "every wait was skipped, so the game finishes at once")
        assertFalse(s.pausing)
    }

    @Test fun `Undo during the wait goes back to the player's choice to end`() {
        val s = session(9); s.endPauseMs = 60_000
        val picks = CopyOnWriteArrayList<Prompt.PickAction>()
        val waiting = CountDownLatch(1)
        var first: EndNote? = null
        s.endListener = { n, p, _ -> if (n.mine && first == null) { first = n; assertEquals(Prompt.Watching, p); waiting.countDown() } else s.skipPause() }
        ender(s, CountDownLatch(1), picks)
        s.start()
        assertTrue(waiting.await(30, TimeUnit.SECONDS), "the player ended an Activation")
        assertTrue(s.pausing && s.canUndo)
        val ended = first!!
        val back = assertNotNull(s.undone())
        val again = CountDownLatch(1)
        val seen = CopyOnWriteArrayList<Prompt>()
        back.listener = { p -> seen += p; if (p is Prompt.PickAction) again.countDown() }
        back.start()
        assertTrue(again.await(30, TimeUnit.SECONDS), "the rolled-back game waits for the player again")
        val p = seen.last() as Prompt.PickAction
        assertEquals(ended.end.modelId, p.active.id, "at the Activation whose end was undone")
        assertFalse(back.pausing)
        back.stop()
        Thread.sleep(200)
        assertFalse(s.running, "the old game thread left its wait")
    }

    /** APP-140 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): while the pause screen is open the opponent takes no action and the end-of-Activation wait does not run. */
    @Test fun `the opponent waits while the game is paused and carries on after`() {
        val s = session(7); s.endPauseMs = 40
        val events = java.util.concurrent.atomic.AtomicInteger()
        val pausedOnce = java.util.concurrent.atomic.AtomicBoolean()
        s.fxListener = { f, _, _ -> events.incrementAndGet(); if (f.byAi && pausedOnce.compareAndSet(false, true)) s.paused = true; s.skipFx(f.id) }
        s.endListener = { _, _, _ -> events.incrementAndGet() }
        val over = CountDownLatch(1); ender(s, over); s.start()
        val end = System.currentTimeMillis() + 30_000
        while (!s.paused && System.currentTimeMillis() < end) Thread.sleep(10)
        assertTrue(s.paused, "the opponent acted, which paused the game")
        Thread.sleep(400)
        val frozen = events.get()
        Thread.sleep(600)
        assertEquals(frozen, events.get(), "nothing new starts while paused")
        assertFalse(over.await(100, TimeUnit.MILLISECONDS))
        s.fxListener = { f, _, _ -> s.skipFx(f.id) }
        s.paused = false
        assertTrue(over.await(60, TimeUnit.SECONDS), "the game carries on and finishes after Resume")
    }
}
