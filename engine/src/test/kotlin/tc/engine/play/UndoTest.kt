package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UndoTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))
    private fun session(seed: Long) = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, blessingPrompts = true).noPause()

    private fun fp(s: InteractiveSession, p: Prompt): String =
        p::class.simpleName + "|t" + s.state.turn + "|" + s.state.models.joinToString(";") { "${it.id}@${it.pos.x},${it.pos.y}:${it.status}:${it.blood}:${it.activated}" } + "|log" + s.log.size + "|vp" + s.state.vp.joinToString(",")

    /** A deterministic player. Records the state at every prompt that starts a model action, and stops answering at the `stopAt`-th of them. */
    private fun drive(s: InteractiveSession, fps: MutableList<String>, stopAt: Int?, stopped: CountDownLatch, over: CountDownLatch) {
        s.listener = { p ->
            if (p is Prompt.Deploy || p is Prompt.PickModel || p is Prompt.PickAction) {
                fps += fp(s, p)
                if (fps.size - 1 == stopAt) stopped.countDown()
            }
            if (!(stopAt != null && fps.size - 1 >= stopAt && (p is Prompt.Deploy || p is Prompt.PickModel || p is Prompt.PickAction))) when (p) {
                is Prompt.Deploy -> if (p.remaining.size > 1) s.deploy(p.remaining[0], p.zoneOf(p.remaining[0]).minWith(compareBy({ it.y }, { it.x }))) else s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null && a !is Action.End) s.act(a)
                    else if (p.moveCells.isNotEmpty() && p.active.pos.x < 15 && p.fights.isEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(if (p.markers >= p.bloodbathCost) InjurySpend(0, true) else InjurySpend(p.markers, false))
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

    @Test
    fun `undo returns to the state before the last model action and the game then plays on identically`() {
        // reference run: the state at every model-action prompt of a whole game
        val ref = session(5150)
        val all = CopyOnWriteArrayList<String>(); val over = CountDownLatch(1)
        drive(ref, all, null, CountDownLatch(1), over)
        ref.start()
        assertTrue(over.await(60, TimeUnit.SECONDS))
        assertTrue(all.size >= 20, "need a long enough game, got ${all.size}")

        // interruption points follow the length of the reference game, so a rule change that shortens or lengthens this seed's game does not break the test
        for (k in listOf(5, all.size / 2, all.size - 2).distinct()) {
            val a = session(5150)
            val fa = CopyOnWriteArrayList<String>(); val stopped = CountDownLatch(1)
            drive(a, fa, k, stopped, CountDownLatch(1))
            a.start()
            assertTrue(stopped.await(60, TimeUnit.SECONDS))
            assertEquals(all.subList(0, k + 1), fa.toList(), "the interrupted run must match the reference up to prompt $k")
            Thread.sleep(100)
            assertTrue(a.canUndo)
            val b = assertNotNull(a.undone())
            repeat(600) { if (a.running) Thread.sleep(50) }
            assertFalse(a.running)
            // the undone game stops at the prompt of the action that was taken back (k-1) ...
            val fb = CopyOnWriteArrayList<String>(); val stoppedB = CountDownLatch(1); val overB = CountDownLatch(1)
            drive(b, fb, 0, stoppedB, overB)
            b.start()
            assertTrue(stoppedB.await(60, TimeUnit.SECONDS), "undone game never reached a prompt")
            assertEquals(all[k - 1], fb[0], "undo from prompt $k must land on the state of prompt ${k - 1}")
            b.stop()
        }
    }

    @Test
    fun `a game that was undone and then played on matches the reference game`() {
        val ref = session(77)
        val all = CopyOnWriteArrayList<String>(); val over = CountDownLatch(1)
        drive(ref, all, null, CountDownLatch(1), over)
        ref.start(); assertTrue(over.await(60, TimeUnit.SECONDS))

        val k = minOf(25, all.size / 2)
        assertTrue(k >= 5, "the reference game is too short: ${all.size} prompts")
        val a = session(77)
        val fa = CopyOnWriteArrayList<String>(); val stopped = CountDownLatch(1)
        drive(a, fa, k, stopped, CountDownLatch(1))
        a.start(); assertTrue(stopped.await(60, TimeUnit.SECONDS)); Thread.sleep(100)
        val b = assertNotNull(a.undone())
        // after the undo the same player answers the same way: the rest of the game is the reference game again
        val fb = CopyOnWriteArrayList<String>(); val overB = CountDownLatch(1)
        drive(b, fb, null, CountDownLatch(1), overB)
        b.start(); assertTrue(overB.await(60, TimeUnit.SECONDS))
        assertEquals(all.drop(k - 1), fb.toList())
        assertEquals(ref.state.winner, b.state.winner)
        assertEquals(ref.log.size, b.log.size)
    }

    @Test
    fun `after undoing a move the activated model can move there again`() {
        fun start(s: InteractiveSession): LinkedBlockingQueue<Prompt> {
            val q = LinkedBlockingQueue<Prompt>()
            s.listener = { q.put(it) }
            s.start()
            return q
        }
        /** Deploys and answers the side questions until the game waits for the player to pick a model or an action. */
        fun next(s: InteractiveSession, q: LinkedBlockingQueue<Prompt>): Prompt {
            while (true) when (val p = assertNotNull(q.poll(30, TimeUnit.SECONDS), "no prompt")) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.PickModel, is Prompt.PickAction -> return p
                else -> error("unexpected prompt $p")
            }
        }
        val a = session(5150)
        val qa = start(a)
        a.chooseModel((next(a, qa) as Prompt.PickModel).candidates.first())
        val before = next(a, qa) as Prompt.PickAction
        val id = before.active.id
        val from = before.active.pos
        val to = before.moveCells.maxBy { it.x * 100 + it.y }
        a.act(Action.Move(to))
        next(a, qa)

        val b = assertNotNull(a.undone())
        val qb = start(b)
        val again = next(b, qb) as Prompt.PickAction
        assertEquals(id, again.active.id)
        assertEquals(from, again.active.pos)
        assertEquals(before.moveCells, again.moveCells)
        assertEquals(before.moveBudget, again.moveBudget)
        b.act(Action.Move(to))
        next(b, qb)
        assertEquals(to, b.state.model(id).pos)
        b.stop()
    }

    @Test
    fun `nothing to undo before the first answer and restart starts a fresh game`() {
        val s = session(3)
        assertFalse(s.canUndo)
        assertNull(s.undone())
        val seen = CopyOnWriteArrayList<Prompt>(); val got = CountDownLatch(1)
        s.listener = { p -> seen += p; if (p is Prompt.Deploy) got.countDown() }
        s.start(); assertTrue(got.await(30, TimeUnit.SECONDS))
        assertFalse(s.canUndo, "no model action has been taken yet")
        s.deploy((s.prompt as Prompt.Deploy).remaining[0], (s.prompt as Prompt.Deploy).let { it.zoneOf(it.remaining[0]) }.first())
        Thread.sleep(300)
        assertTrue(s.canUndo)
        val r = s.restarted()
        repeat(600) { if (s.running) Thread.sleep(50) }
        assertFalse(s.running)
        assertNotEquals(s.seed, r.seed)
        assertEquals(s.scenario, r.scenario)
        assertFalse(r.canUndo)
        val got2 = CountDownLatch(1)
        r.listener = { p -> if (p is Prompt.Deploy) got2.countDown() }
        r.start(); assertTrue(got2.await(30, TimeUnit.SECONDS))
        assertEquals(6, r.state.models.size)
        assertEquals(r.state.models.count { it.side == 0 }, 3)
        r.stop()
    }
}
