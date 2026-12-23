package tc.engine.play

import tc.engine.play.net.Bot
import tc.engine.play.net.MatchPapers
import tc.engine.play.net.MatchRecord
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-161: the two seats of one session on one screen, one at a time. */
class SeatDriverTest {
    private val data = TestShared.data
    private val mine = Warband("Reds", listOf("yuzbasi", "janissary", "sultanate-sapper+explosive-charges"))
    private val theirs = Warband("Blues", listOf("brazen-bull", "azeb-skirmisher", "silahdar+explosive-charges"))
    private fun session(seed: Long = 11) =
        InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false, blessingPrompts = true, seats = setOf(0, 1)).noPause().also { it.pace = 0.0 }

    /** Plays [s] with a bot in both seats until [stop], and leaves it waiting there. */
    private fun until(s: InteractiveSession, stop: (Prompt) -> Boolean): Prompt {
        val at = CountDownLatch(1); var found: Prompt? = null; val bot = Bot(3)
        s.listener = { p ->
            val seat = s.promptSeat
            if (found == null && (p is Prompt.GameOver || p is Prompt.Failed || stop(p))) { found = p; at.countDown() }
            else if (found == null && seat != null) bot.play(s, p, seat)
        }
        s.start(); assertTrue(at.await(90, TimeUnit.SECONDS)); return found!!
    }

    @Test fun `animations and notes are told as the seat on the screen sees them`() {
        val s = session().also { it.pace = 0.001; it.endPauseMs = 1 }
        val d = SeatDriver(s, 1); val wrong = CopyOnWriteArrayList<String>(); val seen = HashSet<Pair<String, Boolean>>()
        d.fxListener = { fx, _, v ->
            val own = s.state.model(fx.motion.actor).side == 1
            seen += "fx" to own
            if (fx.byAi == own) wrong += "whose action: ${fx.text}"
            if (v.models.any { it.mine != (s.state.model(it.id).side == 1) }) wrong += "whose models"
            d.skipFx(fx.id)
        }
        d.endListener = { n, _, _ -> val own = s.state.model(n.end.modelId).side == 1; seen += "end" to own; if (n.mine != own) wrong += "whose note: ${n.text}"; d.skipPause() }
        d.listener = { p -> if (s.promptSeat == 0 && p !== Prompt.Watching) wrong += "$p shown to the seat that is not asked" }
        val p = until(s) { s.state.turn >= 3 }
        assertNull(s.failure, "$p"); assertEquals(emptyList(), wrong.toList())
        assertEquals(setOf("fx" to true, "fx" to false, "end" to true, "end" to false), seen)
        s.stopAndWait()
    }

    @Test fun `a seat answers for itself and has its own secrets and options`() {
        val s = session()
        until(s) { it is Prompt.PickModel }
        val seat = s.promptSeat!!; val on = SeatDriver(s, seat); val off = SeatDriver(s, 1 - seat)
        assertTrue(on.prompt === s.prompt); assertTrue(off.prompt === Prompt.Watching)
        assertEquals(setOf(0, 1), s.state.hiddenCharges.map { it.side }.toSet(), "both sides planted some (Sultanate p.20)")
        for (d in listOf(on, off)) assertEquals(s.state.hiddenCharges.count { it.side == d.humanSide }, d.view.mineMarks.size, "side ${d.humanSide}")
        on.askEvade = false
        assertFalse(s.options(seat).askEvade); assertTrue(off.askEvade)
        val next = CountDownLatch(1); s.listener = { next.countDown() }
        val pick = (on.prompt as Prompt.PickModel).candidates.last()
        off.chooseModel(pick)
        assertFalse(next.await(300, TimeUnit.MILLISECONDS), "the other seat cannot answer")
        on.chooseModel(pick)
        assertTrue(next.await(20, TimeUnit.SECONDS)); assertEquals(pick.id, s.state.active?.id)
        assertFalse(on.canUndo); assertNull(on.undone())
        s.stopAndWait()
        assertEquals(seat, on.restarted().humanSide)
    }

    @Test fun `the end names the warbands, the same for both`() {
        val s = session()
        until(s) { it is Prompt.PickModel }
        val over = CountDownLatch(1); s.listener = { if (it is Prompt.GameOver) over.countDown() }
        SeatDriver(s, 0).concede()
        assertTrue(over.await(20, TimeUnit.SECONDS))
        val ends = (0..1).map { (SeatDriver(s, it).prompt as Prompt.GameOver).summary }
        assertEquals(ends[0], ends[1]); assertTrue(ends[0].startsWith("Blues wins. Reds conceded.\n"), ends[0]); assertTrue("Reds ${s.state.vp[0]}, Blues ${s.state.vp[1]}" in ends[0], ends[0])
        for (side in 0..1) assertEquals(s.summary(side), (SeatDriver(s, side, shared = false).prompt as Prompt.GameOver).summary, "each on a screen of their own")
    }

    @Test fun `the seat at the screen is the one that concedes`() {
        val s = session()
        until(s) { it is Prompt.PickModel }
        val over = CountDownLatch(1); s.listener = { if (it is Prompt.GameOver) over.countDown() }
        SeatDriver(s, 1).concede()
        assertTrue(over.await(20, TimeUnit.SECONDS)); assertEquals(0, s.state.winner)
        assertTrue("You win! Blues conceded.\n" in s.summary(0), s.summary(0)); assertTrue("Your opponent wins. You conceded.\n" in s.summary(1), s.summary(1))
        s.stopAndWait()
    }

    @Test fun `a match of two people that is resumed asks the same seat`() {
        val papers = MatchPapers("here", "secret", emptyMap(), emptyMap(), listOf("Reds", "Blues"))
        val s = session(papers.seed)
        // a choice of the side that did not set the match up
        until(s) { it is Prompt.PickAction && s.promptSeat == 1 }
        val again = assertNotNull(MatchRecord.decode(MatchRecord(s, papers).encode(), data)).session(data).noPause().also { it.pace = 0.0 }
        val p = until(again) { true }
        assertEquals(setOf(0, 1), again.seats); assertEquals(1, again.promptSeat)
        assertTrue(p is Prompt.PickAction); assertEquals((s.prompt as Prompt.PickAction).active.id, p.active.id); assertEquals(s.log, again.log)
        s.stopAndWait(); again.stopAndWait()
    }
}
