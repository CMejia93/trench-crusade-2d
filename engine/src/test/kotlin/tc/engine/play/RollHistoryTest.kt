package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * APP-52 (docs/plans/2026-12-13-app-52-roll-history.md): `InteractiveSession.rollHistory()` holds every roll in order, past the 30 a snapshot
 * keeps, and after Undo the undone action's rolls are gone and none is doubled.
 */
class RollHistoryTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun session(seed: Long) = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()

    /**
     * Answers every prompt like a fast player that attacks whenever it can. At each prompt that starts a model action it records the rolls made
     * so far (their ids and outcomes) and, at the [stopAt]-th such prompt, stops answering.
     */
    private fun drive(s: InteractiveSession, seen: MutableList<List<Pair<Int, String>>>, stopAt: Int?, stopped: CountDownLatch, over: CountDownLatch) {
        s.listener = { p ->
            val starts = p is Prompt.Deploy || p is Prompt.PickModel || p is Prompt.PickAction
            if (starts) {
                seen += s.rollHistory().map { it.id to it.outcome }
                if (seen.size - 1 == stopAt) stopped.countDown()
            }
            if (!(starts && stopAt != null && seen.size - 1 >= stopAt)) when (p) {
                is Prompt.Deploy -> s.deployRest()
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
    fun `the history holds every roll in order and the snapshot is its tail`() {
        val s = session(21)
        val over = CountDownLatch(1)
        drive(s, CopyOnWriteArrayList(), null, CountDownLatch(1), over)
        s.start()
        assertTrue(over.await(60, TimeUnit.SECONDS))
        val h = s.rollHistory()
        assertTrue(h.size > 5, "a whole game rolls: ${h.size}")
        assertEquals(h.map { it.id }.sorted(), h.map { it.id }, "oldest first, ids rising")
        assertEquals(h.size, h.map { it.id }.distinct().size, "no roll twice")
        assertEquals(h.takeLast(30), s.view.rolls, "the snapshot is the tail of the history")
        assertEquals(h.map { it.turn }.sorted(), h.map { it.turn }, "turns never go back")
    }

    @Test
    fun `after Undo the undone action's rolls are gone and none is doubled`() {
        val ref = session(33)
        val all = CopyOnWriteArrayList<List<Pair<Int, String>>>(); val over = CountDownLatch(1)
        drive(ref, all, null, CountDownLatch(1), over)
        ref.start()
        assertTrue(over.await(60, TimeUnit.SECONDS))
        // the last action prompt whose previous action already rolled something, so the undo has rolls to take away
        val k = (all.size - 1 downTo 2).first { all[it].size > all[it - 1].size }

        val a = session(33)
        val fa = CopyOnWriteArrayList<List<Pair<Int, String>>>(); val stopped = CountDownLatch(1)
        drive(a, fa, k, stopped, CountDownLatch(1))
        a.start()
        assertTrue(stopped.await(60, TimeUnit.SECONDS))
        Thread.sleep(100)
        assertEquals(all[k], a.rollHistory().map { it.id to it.outcome }, "the interrupted game holds the same rolls as the reference at prompt $k")
        val b = assertNotNull(a.undone())
        val fb = CopyOnWriteArrayList<List<Pair<Int, String>>>(); val stoppedB = CountDownLatch(1)
        drive(b, fb, 0, stoppedB, CountDownLatch(1))
        b.start()
        assertTrue(stoppedB.await(60, TimeUnit.SECONDS), "undone game never reached a prompt")
        Thread.sleep(100)
        val after = b.rollHistory().map { it.id to it.outcome }
        assertEquals(all[k - 1], after, "back at prompt ${k - 1} with exactly the rolls it had then")
        assertTrue(after.size < all[k].size, "the undone action's rolls are gone")
        assertEquals(after.size, after.map { it.first }.distinct().size, "none doubled")
        b.stop()
    }
}
