package tc.engine.play.net

import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.roster.Rosters
import tc.engine.sim.Scenario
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

/** APP-108: one player hosts on this device and one joins: what the joiner is told before the start, and another match between the same two after the end. */
class RematchTest : NetMatches() {
    private fun <T> LinkedBlockingQueue<T>.next(what: String): T = assertNotNull(poll(60, TimeUnit.SECONDS), what)

    /** A host with a screen of its own (side 0) and a client (side 1), the match not started. */
    private inner class Two {
        val lines = LoopbackTransport.pair()
        val secret = FairDice.secret()
        val lobbies = LinkedBlockingQueue<HostFrame.Lobby>(); val errors = LinkedBlockingQueue<String>(); val joins = LinkedBlockingQueue<ClientFrame.Join>(); val clients = LinkedBlockingQueue<RemoteSession>()
        val desk = JoinDesk(data, lines.first, FairDice.commitment(secret), HostFrame.Lobby("Host", rosters[0], "I", "Shattered Abbey", "700"), check = { if (it.name == rosters[2].name) "too large" else null }) { j, _ -> joins += j }
        fun join(i: Int) = RemoteSession.join(data, lines.second, "Guest", rosters[i], onError = { errors += it }, onLobby = { lobbies += it }) { clients += it }
        fun session(papers: MatchPapers) = InteractiveSession(data, Rosters.warband(data, rosters[0], "Host"), Rosters.warband(data, rosters[1], "Guest"), Scenario.I, papers.seed, 0, blessingPrompts = true, seats = setOf(0, 1)).also { it.endPauseMs = 0; it.pace = 0.0 }
    }
    private fun over(s: InteractiveSession, c: RemoteSession) {
        val done = CountDownLatch(2); val bots = listOf(Bot(1), Bot(2))
        c.listener = { if (it is Prompt.GameOver) done.countDown() else if (it !== Prompt.Watching && it !== Prompt.Starting) bots[1].play(c, it, 1) }
        s.listener = { if (it is Prompt.GameOver) done.countDown() else if (s.promptSeat == 0) { if (s.answered.size > 30) s.concede() else bots[0].play(s, it, 0) } }
        s.start(); assertTrue(done.await(60, TimeUnit.SECONDS), "the match ends"); assertNull(s.failure)
    }

    @Test fun `the joiner's list is checked for this match, and the joiner sees whom it will play`() {
        val t = Two()
        t.join(2)
        assertTrue("too large" in t.errors.next("a refusal")); assertTrue(t.joins.isEmpty() && t.lobbies.isEmpty())
        t.join(1)   // the same player with another list, on the same line
        assertEquals("Guest", t.joins.next("a join").name)
        t.lobbies.next("the lobby").let { assertEquals("Host", it.name); assertEquals(rosters[0], it.roster); assertEquals("I", it.scenario) }
        assertTrue(t.clients.isEmpty(), "nothing starts before the host does")
    }

    /** Plays a match to its end; both agree to another, the one who offers it first being the host or not; the new one plays and its dice are checked. */
    private fun again(hostFirst: Boolean, breakLine: Boolean) {
        val t = Two(); t.join(1)
        val papers = MatchPapers.of("one", t.secret, mapOf(1 to t.joins.next("a join")), "Host"); val s = t.session(papers)
        val seat = HostSeat(s, 1, t.lines.first, papers, ClientFrame.Join(PROTOCOL, data.rulesVersion, "Guest", rosters[1], nonce = papers.nonces.getValue(1)))
        val c = t.clients.next("the match")
        val asked = LinkedBlockingQueue<String>(); val offers = LinkedBlockingQueue<Unit>(); val nexts = LinkedBlockingQueue<RemoteSession>()
        seat.onRematch = { asked += it }; c.onRematch = { offers += Unit }; c.onNext = { nexts += it }
        c.rematch(); seat.offerRematch("x")   // not before the end
        over(s, c); assertTrue(asked.isEmpty() && offers.isEmpty())
        c.askEvade = false

        val secret = FairDice.secret(); val seal = FairDice.commitment(secret)
        if (hostFirst) { seat.offerRematch(seal); offers.next("the host's offer"); assertTrue(asked.isEmpty()); c.rematch() }
        else { c.rematch(); assertEquals("", asked.next("the client's offer")); seat.offerRematch(seal) }
        val nonce = asked.next("the client's half"); assertEquals(64, nonce.length)
        val next = papers.next(secret, mapOf(1 to nonce))
        assertNotEquals(papers.seed, next.seed); assertNotEquals(papers.keys, next.keys)
        val s2 = t.session(next)
        if (breakLine) {
            // the line breaks before the client has heard of the new match: it comes back with the old one's key
            t.lines.first.close(); val t0 = System.nanoTime(); while (!seat.away && System.nanoTime() - t0 < 10_000_000_000L) Thread.sleep(5)
            val seat2 = seat.rematch(s2, next); assertTrue(seat2.away)
            val (h, far) = LoopbackTransport.pair(); seat2.attach(h); c.reconnect(far)
        } else seat.rematch(s2, next)
        val c2 = nexts.next("the new match"); assertFalse(c.running); assertEquals(next.matchId, c2.matchId); assertFalse(c2.askEvade)
        over(s2, c2)
        assertEquals(s2.viewFor(1), c2.view); assertTrue(c2.checkDice()!!.ok)
        s.stopAndWait(); s2.stopAndWait(); c2.stop()
    }
    @Test fun `the host offers another match`() = again(hostFirst = true, breakLine = false)
    @Test fun `the joiner offers another match`() = again(hostFirst = false, breakLine = false)
    @Test fun `the line breaks just as the new match begins`() = again(hostFirst = true, breakLine = true)

    @Test fun `a joiner who missed the start joins again with the same half of the seed`() {
        val t = Two(); val half = FairDice.secret()
        fun knock(to: Transport, h: String) = RemoteSession.join(data, to, "Guest", rosters[1], onError = { t.errors += it }, half = { h }) { t.clients += it }
        knock(t.lines.second, half)
        val join = t.joins.next("a join"); t.lines.second.close()
        val papers = MatchPapers.of("one", t.secret, mapOf(1 to join), "Host"); val s = t.session(papers); val seat = HostSeat(s, 1, t.lines.first, papers, join)
        val (h, far) = LoopbackTransport.pair(); seat.attach(h)
        knock(far, "another half"); assertTrue("not open to you" in t.errors.next("a stranger is refused")); assertTrue(t.clients.isEmpty())
        knock(far, half); over(s, t.clients.next("the match"))
        s.stopAndWait()
    }
}
