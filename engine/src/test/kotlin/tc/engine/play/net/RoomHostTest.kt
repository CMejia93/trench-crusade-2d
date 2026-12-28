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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-109: a match over the network whose host's own player is a client too, as on a web page: whole, resumed, and followed by a rematch. */
class RoomHostTest : NetMatches() {
    private fun <T> LinkedBlockingQueue<T>.next(what: String): T = assertNotNull(poll(60, TimeUnit.SECONDS), what)
    private fun wait(what: String, ok: () -> Boolean) { val t = System.nanoTime(); while (!ok()) { assertTrue(System.nanoTime() - t < 30_000_000_000L, what); Thread.sleep(5) } }

    private inner class Room(val side: Int) {
        val own = LoopbackTransport.pair(local = true); var far = LoopbackTransport.pair()
        val saves = LinkedBlockingQueue<String>(); val asked = LinkedBlockingQueue<String>(); val clients = LinkedBlockingQueue<RemoteSession>()
        val host = RoomHost(data, own.first, object : RoomHost.Events {
            override fun saved(record: String) { saves += record }
            override fun changed() {}
            override fun rematch(nonce: String) { asked += nonce }
        })
        private fun game(r: MatchRecord, join: ClientFrame.Join? = null) = RoomGame.decode(RoomGame(r.encode(), join, pace = 0.0, endPauseMs = 0).encode())
        private fun sit(r: MatchRecord): RemoteSession { val q = LinkedBlockingQueue<RemoteSession>(); RemoteSession.rejoin(data, own.second, RoomHost.ticket(r.papers, "Host", rosters[0]), { throw AssertionError(it) }) { q += it }; return q.next("the host's own seat") }

        /** Both meet, and the host starts. */
        fun open(): Triple<MatchRecord, RemoteSession, RemoteSession> {
            val secret = FairDice.secret(); val joins = LinkedBlockingQueue<ClientFrame.Join>()
            JoinDesk(data, far.first, FairDice.commitment(secret)) { j, _ -> joins += j }
            RemoteSession.join(data, far.second, "Guest", rosters[1], onError = { throw AssertionError(it) }) { clients += it }
            val j = joins.next("a join"); val m = MatchPapers.of("one", secret, mapOf(1 - side to j), "Host")
            val r = MatchRecord(InteractiveSession(data, Rosters.warband(data, rosters[0], "Host"), Rosters.warband(data, rosters[1], "Guest"), Scenario.I, m.seed, side, blessingPrompts = true, seats = setOf(0, 1)), m)
            host.play(game(r, j), far.first)
            val c = clients.next("the match")
            assertEquals(Prompt.Starting, host.session!!.prompt, "the game waits for the host's own player")
            return Triple(r, sit(r), c)
        }
        fun load(r: MatchRecord, ticket: SeatTicket): Pair<RemoteSession, RemoteSession> {
            host.play(game(r), null)
            val h = sit(r)
            host.attach(far.first)
            RemoteSession.rejoin(data, far.second, ticket, { throw AssertionError(it) }) { clients += it }
            return h to clients.next("the guest is back")
        }
        fun next(r: MatchRecord): RemoteSession { host.next(game(r)); return sit(r) }
    }
    /** Two bots play until [answers] have been given in all, or to the end. */
    private fun play(host: RoomHost, h: RemoteSession, c: RemoteSession, answers: Int) {
        val done = CountDownLatch(2); val bots = listOf(Bot(1), Bot(2))
        for ((i, d) in listOf(h, c).withIndex()) {
            fun go(p: Prompt) {
                if (p is Prompt.GameOver || p is Prompt.Failed || host.session!!.answered.size >= answers) done.countDown()
                else if (p !== Prompt.Watching && p !== Prompt.Starting) bots[i].play(d, p, d.humanSide)
            }
            d.listener = { go(it) }
            go(d.prompt)
        }
        assertTrue(done.await(90, TimeUnit.SECONDS), "it goes on: ${h.prompt::class.simpleName} ${c.prompt::class.simpleName}")
        assertNull(host.session!!.failure)
    }

    @Test fun `a match with the host's player as a client ends the same for both, then a rematch`() {
        val room = Room(1)   // the host's side need not be the first
        val (r, h, c) = room.open()
        assertEquals(1, h.humanSide); assertEquals(0, c.humanSide)
        h.setPace(0.0, 0, false); wait("the host sets the pace") { !room.host.session!!.diceAnimation }
        c.setPace(1.0, 900, true)
        play(room.host, h, c, 40)
        assertEquals(0, room.host.session!!.endPauseMs, "the guest does not")
        c.concede()
        wait("both are told") { h.prompt is Prompt.GameOver && c.prompt is Prompt.GameOver }
        assertTrue(c.checkDice()!!.ok)
        val s = room.host.session!!
        assertEquals(s.viewFor(1), h.view); assertEquals(s.viewFor(0), c.view)

        val nexts = LinkedBlockingQueue<RemoteSession>(); c.onNext = { nexts += it }
        val secret = FairDice.secret()
        c.rematch(); assertEquals("", room.asked.next("the guest's offer")); room.host.offerRematch(FairDice.commitment(secret))
        val again = r.again(r.papers.next(secret, mapOf(0 to room.asked.next("the guest's half"))))
        val h2 = room.next(again); val c2 = nexts.next("the next match")
        play(room.host, h2, c2, 20)
        room.host.leave()
        wait("the guest is told that the host has left") { c2.prompt is Prompt.GameOver }
        assertTrue(c2.checkDice()!!.ok)
        room.host.session!!.stopAndWait(); s.stopAndWait()
    }

    @Test fun `APP-253 the host's wait for the camera holds for both`() {
        val room = Room(0); val (_, h, c) = room.open()
        c.setPace(1.0, 0, true, 700); h.setPace(1.0, 0, true, 450); wait("the host sets it") { room.host.session!!.leadMs == 450 }
        val leads = List(2) { java.util.concurrent.CopyOnWriteArrayList<Int>() }; val looks = java.util.concurrent.atomic.AtomicInteger()
        for ((i, d) in listOf(h, c).withIndex()) {
            d.fxListener = { f, _, _ -> if (f.motion !is tc.engine.sim.Motion.Activate) leads[i] += f.leadMs; d.skipFx(f.id) }
            d.lookListener = { looks.incrementAndGet(); d.skipDice() }
        }
        // the dice of a room are its own each time: on until both have seen the camera go first, and a roll with no animation was announced
        var n = 0
        while (n < 3000 && h.prompt !is Prompt.GameOver && (leads.any { 450 !in it } || looks.get() == 0)) { n += 100; play(room.host, h, c, n) }
        assertEquals(450, room.host.session!!.leadMs)
        for (l in leads) assertTrue(450 in l && l.all { it == 0 || it == 450 }, "$l")
        assertTrue(looks.get() > 0, "a roll with no animation was announced")
        room.host.leave(); wait("the end") { h.prompt is Prompt.GameOver }
        room.host.session!!.stopAndWait()
    }

    @Test fun `a saved match goes on, also when the guest's line comes first`() {
        val a = Room(0); val (_, h, c) = a.open()
        play(a.host, h, c, 25)
        wait("a save") { a.saves.isNotEmpty() }
        val saved = assertNotNull(MatchRecord.decode(a.saves.last(), data)); val before = saved.played.steps.size
        a.host.session!!.stopAndWait()
        val b = Room(0); val (h2, c2) = b.load(saved, c.ticket)
        assertTrue(b.host.session!!.answered.size >= before)
        play(b.host, h2, c2, before + 10)
        wait("the guest is back") { !b.host.away }
        b.host.leave(); wait("the end") { h2.prompt is Prompt.GameOver && c2.prompt is Prompt.GameOver }
        assertTrue(c2.checkDice()!!.ok)
        b.host.session!!.stopAndWait()
    }
}
