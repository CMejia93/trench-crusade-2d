package tc.engine.play.net

import tc.engine.play.Ask
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.SufferingMode
import tc.engine.play.ViewState
import tc.engine.play.answerSuggested
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-107: a match goes on after a line breaks or the host's app is closed, its dice can be checked, and nobody is kept waiting for ever. */
class MatchResumeTest : NetMatches() {
    private fun isOver(p: Prompt) = p is Prompt.GameOver || p is Prompt.Failed
    /** A view without what only says how far the screen has got. */
    private fun ViewState.told() = copy(rollsSettled = 0)

    @Test fun `a line that breaks again and again changes nothing in the match`() {
        val local = atOneTable(21, rosters[0], rosters[1])
        val done = CountDownLatch(2); val bots = listOf(Bot(21), Bot(22)); val asked = AtomicInteger(); val breaks = AtomicInteger(); val backs = AtomicInteger(); val wrong = CopyOnWriteArrayList<String>()
        val promptId = RemoteSession::class.java.getDeclaredField("promptId").also { it.isAccessible = true }; val compared = ConcurrentHashMap.newKeySet<Pair<Int, Int>>()
        lateinit var m: Match
        val ready = CountDownLatch(1); val cut = ConcurrentHashMap.newKeySet<Int>()
        m = match(21, rosters.take(2)) { c ->
            c.onBack = { backs.incrementAndGet() }
            c.listener = { p ->
                if (isOver(p)) done.countDown()
                else if (p !== Prompt.Watching && p !== Prompt.Starting) {
                    ready.await()
                    val n = m.host.promptId; val seat = c.humanSide
                    if (asked.incrementAndGet() % 25 == 0 && cut.add(n)) {
                        // before this answer, one of the two players gets a new line: the one asked, or the one who waits
                        val who = if (breaks.incrementAndGet() % 2 == 0) seat else 1 - seat
                        val (h, far) = LoopbackTransport.pair()
                        val answer = who != seat
                        thread { m.seats[who].attach(h); m.clients[who].reconnect(far) }
                        if (answer) bots[seat].play(c, p, seat)
                    } else {
                        // a line that is back while the next prompt comes up may bring it twice; on the second time the host may already have the answer and be further on
                        if (compared.add(seat to promptId.get(c) as Int) && c.view != m.host.viewFor(seat)) wrong += "the view of $seat: ${differs(c.view, m.host.viewFor(seat))}"
                        bots[seat].play(c, p, seat)
                    }
                }
            }
        }
        ready.countDown(); m.host.start()
        assertTrue(done.await(180, TimeUnit.SECONDS), "the match finishes"); assertNull(m.host.failure); assertEquals(emptyList(), wrong.distinct())
        assertTrue(breaks.get() > 3 && backs.get() >= breaks.get() - 1, "$breaks breaks, $backs times back")
        assertEquals(local.log, m.host.log)
        for (i in 0..1) { assertEquals(local.viewFor(i), m.clients[i].view); assertEquals(local.rollHistory(), m.clients[i].rollHistory()); assertEquals(local.promptFor(i), m.clients[i].prompt) }
        end(m)
    }

    /** A match at one table whose players also change their options, with the record after each answer and both views at each prompt, by the number of answers. */
    private inner class Recorded(seed: Long) {
        val records = ConcurrentHashMap<Int, String>(); val views = ConcurrentHashMap<Int, List<ViewState>>(); val game: InteractiveSession
        init {
            val s = InteractiveSession(data, tc.engine.roster.Rosters.warband(data, rosters[2], "Player 0"), tc.engine.roster.Rosters.warband(data, rosters[3], "Player 1"), tc.engine.sim.Scenario.I, papers(seed).seed, 0, blessingPrompts = true, seats = setOf(0, 1))
            s.endPauseMs = 0; s.pace = 0.0; game = s
            s.options(1).askBloodFrenzy = false
            val over = CountDownLatch(1); val bots = listOf(Bot(seed), Bot(seed + 1)); val rnd = Random(seed)
            s.onAnswered = { records[s.answered.size] = MatchRecord(s, papers(seed)).encode() }
            s.listener = { p ->
                views[s.answered.size] = (0..1).map { s.viewFor(it).told() }
                val seat = s.promptSeat
                if (isOver(p)) over.countDown() else if (seat != null) {
                    if (rnd.nextInt(4) == 0) s.options(rnd.nextInt(2)).let { o ->
                        o.askEvade = rnd.nextBoolean(); o.askBloodOnTests = rnd.nextBoolean(); o.askBlessing = rnd.nextBoolean(); o.sufferingMode = SufferingMode.entries.random(rnd); o.blessNext = rnd.nextInt(2)
                    }
                    bots[seat].play(s, p, seat)
                }
            }
            s.start(); assertTrue(over.await(90, TimeUnit.SECONDS)); assertNull(s.failure)
        }
    }

    @Test fun `a record cut at any answer plays to the same table, whatever options were changed on the way`() {
        val whole = Recorded(31); val n = whole.records.size; assertTrue(n > 50, "$n answers")
        println("APP-107 size: the record of $n answers ${whole.records.getValue(n).length / 1024} KB")
        for (k in (1..4).map { Random(it).nextInt(1, n) } + n) {
            val r = assertNotNull(MatchRecord.decode(whole.records.getValue(k), data)); val s = r.session(data); val at = CountDownLatch(1)
            s.listener = { at.countDown() }; s.start(); assertTrue(at.await(60, TimeUnit.SECONDS))
            assertEquals(k, s.answered.size); val was = whole.views.getValue(k)
            for (i in 0..1) assertEquals(emptyList(), differs(was[i], s.viewFor(i).told()), "side $i after $k answers")
            assertEquals(whole.game.answered.take(k), s.answered); s.stopAndWait()
        }
        assertNull(MatchRecord.decode("{}", data)); assertNull(MatchRecord.decode(whole.records.getValue(1).replace("\"protocol\":$PROTOCOL", "\"protocol\":1"), data))
    }

    @Test fun `a match against the AI is kept the same way`() {
        val papers = MatchPapers("solo", "secret", emptyMap(), emptyMap(), listOf("me", "AI"))
        fun stopAt(s: InteractiveSession, answers: Int): InteractiveSession {
            val at = CountDownLatch(1); val bot = Bot(3); s.endPauseMs = 0; s.pace = 0.0
            s.listener = { p -> if (isOver(p) || s.answered.size >= answers) at.countDown() else if (s.promptSeat != null) bot.play(s, p, 0) }
            s.start(); assertTrue(at.await(60, TimeUnit.SECONDS)); return s
        }
        val w = { i: Int -> tc.engine.roster.Rosters.warband(data, rosters[i], "w$i") }
        val s = stopAt(InteractiveSession(data, w(0), w(1), tc.engine.sim.Scenario.I, papers.seed, 0, tc.engine.sim.Personality.AGGRESSIVE, blessingPrompts = true), 30)
        val again = stopAt(assertNotNull(MatchRecord.decode(MatchRecord(s, papers).encode(), data)).session(data), 30)
        assertEquals(tc.engine.sim.Personality.AGGRESSIVE, again.aiStyle); assertEquals(s.log, again.log); assertEquals(s.view.told(), again.view.told())
        s.stopAndWait(); again.stopAndWait()
    }

    @Test fun `the host's app is closed and resumes, and a player whose app was closed comes back with the ticket`() {
        val local = atOneTable(23, rosters[0], rosters[1]); val bots = listOf(Bot(23), Bot(24))
        var saved = ""; val stopAt = 40; val stopped = CountDownLatch(1)
        val m = match(23, rosters.take(2)) { c ->
            c.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) { if (hosts!!.answered.size >= stopAt) stopped.countDown() else bots[c.humanSide].play(c, p, c.humanSide) } }
        }
        hosts = m.host; m.host.onAnswered = { saved = MatchRecord(m.host, m.papers).encode() }
        m.host.start(); assertTrue(stopped.await(60, TimeUnit.SECONDS))
        m.host.stopAndWait(); m.lines.forEach { it.close() }

        val record = assertNotNull(MatchRecord.decode(saved, data)); val again = record.session(data).also { it.endPauseMs = 0; it.pace = 0.0 }
        val lines = (0..1).map { LoopbackTransport.pair() }
        val seats = (0..1).map { HostSeat(again, it, lines[it].first, record.papers) }
        assertTrue(seats.all { it.away })
        val done = CountDownLatch(2)
        fun play(c: RemoteSession) { c.listener = { p -> if (isOver(p)) done.countDown() else if (p !== Prompt.Watching && p !== Prompt.Starting) bots[c.humanSide].play(c, p, c.humanSide) } }
        play(m.clients[0]); m.clients[0].reconnect(lines[0].second)
        val back = CountDownLatch(1); var second: RemoteSession? = null
        val ticket = Wire { null }.json.let { j -> j.decodeFromString(SeatTicket.serializer(), j.encodeToString(SeatTicket.serializer(), m.clients[1].ticket)) }
        RemoteSession.rejoin(data, lines[1].second, ticket, onError = { throw AssertionError(it) }) { c -> second = c; play(c); back.countDown() }
        again.start()   // the players may be back before the host has played the match again
        assertTrue(back.await(20, TimeUnit.SECONDS)); assertTrue(done.await(120, TimeUnit.SECONDS), "the match finishes"); assertNull(again.failure)
        assertEquals(local.log, again.log)
        listOf(m.clients[0], second!!).forEachIndexed { i, c -> assertEquals(again.viewFor(i), c.view); assertEquals(again.rollHistory(), c.rollHistory()); assertEquals(local.viewFor(i).told(), c.view.told()) }
        again.stopAndWait(); m.clients[0].stop(); second!!.stop()
    }
    @Volatile private var hosts: InteractiveSession? = null

    @Test fun `only the seat's own key opens it`() {
        val m = match(11, rosters.take(2)) {}; until(m, Prompt.PickAction::class.java)
        val (h, c) = LoopbackTransport.pair(); val said = java.util.concurrent.LinkedBlockingQueue<String>()
        m.seats[1].attach(h)
        RemoteSession.rejoin(data, c, m.clients[1].ticket.copy(key = m.clients[0].ticket.key), onError = { said += it }) { said += "in" }
        assertTrue("not open to you" in said.poll(20, TimeUnit.SECONDS)!!); assertTrue(m.seats[1].away)
        c.send(Wire { null }.encode(ClientFrame.Leave)); c.send(Wire { null }.encode(ClientFrame.Ping))   // a stranger cannot give the match up either
        RemoteSession.rejoin(data, c, m.clients[1].ticket, onError = { said += it }) { said += "in" }
        assertEquals("in", said.poll(20, TimeUnit.SECONDS)); assertFalse(m.seats[1].away); assertNull(m.host.conceded)
        end(m)
    }

    @Test fun `the dice of an honest match are verified, and any change to the proof is found`() {
        val bots = listOf(Bot(5), Bot(6)); val over = CountDownLatch(2)
        val m = match(5, rosters.take(2), real = true) { c ->
            c.listener = { p ->
                if (isOver(p)) over.countDown()
                else if (p !== Prompt.Watching && p !== Prompt.Starting) { if (c.rollHistory().size > 8) hosts!!.concede(c.humanSide) else bots[c.humanSide].play(c, p, c.humanSide) }
            }
        }
        hosts = m.host
        assertNull(m.clients[0].checkDice(), "nothing to check yet")
        m.host.start(); assertTrue(over.await(90, TimeUnit.SECONDS))
        assertNull(m.host.failure); assertNotNull(m.host.conceded)
        val c = m.clients[1]; assertTrue(c.rollHistory().size > 8, "${c.rollHistory().size} rolls, the host ${m.host.rollHistory().size}, ${c.prompt}")
        for (x in m.clients) assertTrue(x.checkDice()!!.ok, "seat ${x.humanSide}")
        val field = RemoteSession::class.java.getDeclaredField("proof").also { it.isAccessible = true }; val p = field.get(c) as HostFrame.Proof
        fun fails(what: String, q: HostFrame.Proof) { field.set(c, q); val d = c.checkDice()!!; assertFalse(d.ok, what); assertEquals("This match's dice could not be verified.", d.text) }
        fails("APP-281: dice a developer set", p.copy(played = p.played.copy(options = p.played.options.map { it.copy(pickDice = true) })))
        fails("another secret", p.copy(secret = FairDice.secret()))
        fails("another seed, by the other player's half", p.copy(nonces = p.nonces + (0 to "x")))
        fails("this player's half changed", p.copy(nonces = p.nonces + (1 to "x")))
        val steps = p.played.steps; val placed = steps.indexOfFirst { it.answer is AnswerDto.Place }; val a = steps[placed].answer as AnswerDto.Place
        val other = steps.mapNotNull { (it.answer as? AnswerDto.Place)?.at }.first { it != a.at }
        fails("an answer changed", p.copy(played = p.played.copy(steps = steps.toMutableList().also { it[placed] = it[placed].copy(answer = a.copy(at = other.copy(y = other.y + 1), pt = null)) })))
        fails("an answer left out", p.copy(played = p.played.copy(steps = steps.take(steps.size / 2) + steps.drop(steps.size / 2 + 3))))
        fails("not given up", p.copy(played = p.played.copy(conceded = null)))
        end(m)
    }

    @Test fun `the seed comes from every player's half, and the seal fits only its secret`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", FairDice.commitment("abc"))   // FIPS 180-2, example B.1
        val s = FairDice.seed("s", mapOf(0 to "a", 1 to "b"))
        assertEquals(s, FairDice.seed("s", mapOf(1 to "b", 0 to "a")))
        for (x in listOf(FairDice.seed("t", mapOf(0 to "a", 1 to "b")), FairDice.seed("s", mapOf(0 to "b", 1 to "a")), FairDice.seed("s", mapOf(1 to "b")))) assertNotEquals(s, x)
        assertEquals(64, FairDice.secret().length); assertNotEquals(FairDice.secret(), FairDice.secret())
    }

    @Test fun `a silent player is away, may come back, and after two minutes the other may claim the win`() {
        val now = AtomicLong(1_000); clock = { now.get() }
        val m = match(11, rosters.take(2)) {}; val (c, _) = until(m, Prompt.PickAction::class.java); val seat = m.seats[c.humanSide]
        fun settle() { val l = CountDownLatch(1); c.query(Ask.pointWeapons()) { l.countDown() }; assertTrue(l.await(20, TimeUnit.SECONDS)) }
        settle()
        now.addAndGet(PING_MS); m.seats.forEach { it.tick() }; m.clients.forEach { it.tick() }; settle()
        now.addAndGet(SILENT_MS - 1); seat.tick(); assertFalse(seat.away, "its ping was heard")
        now.addAndGet(1); seat.tick(); assertTrue(seat.away); assertFalse(seat.claimable); seat.claim(); assertNull(m.host.conceded)
        val back = CountDownLatch(1); seat.onBack = { back.countDown() }
        c.askEvade = false; assertTrue(back.await(20, TimeUnit.SECONDS), "it was only silent"); settle()
        assertEquals(m.host.viewFor(c.humanSide), c.view)

        val lost = CountDownLatch(2); seat.onAway = { lost.countDown() }; c.onLost = { lost.countDown() }
        m.lines[c.humanSide].close(); assertTrue(lost.await(20, TimeUnit.SECONDS)); assertTrue(seat.away); assertFalse(c.connected)
        now.addAndGet(CLAIM_MS - 1); assertFalse(seat.claimable || c.claimable); now.addAndGet(1); assertTrue(seat.claimable && c.claimable)
        c.claim(); assertTrue("You win! (a player was away too long)" in (c.prompt as Prompt.GameOver).summary)   // the player left alone with a host that is gone
        val over = CountDownLatch(1); m.host.listener = { if (isOver(it)) over.countDown() }
        seat.claim(); assertTrue(over.await(20, TimeUnit.SECONDS)); assertEquals(1 - c.humanSide, m.host.state.winner); assertTrue(m.host.conceded!!.gone)
        end(m)
    }

    @Test fun `one question at a time, and the latest of a kind`() {
        val m = match(11, rosters.take(2)) {}; val (c, p) = until(m, Prompt.PickAction::class.java); p as Prompt.PickAction
        val cells = p.moveCells.take(4); val got = CopyOnWriteArrayList<Int>(); val last = CountDownLatch(1)
        fun ask(i: Int, then: () -> Unit = {}) = c.query(Ask.route(cells[i])) { got += i; then() }
        ask(0) { ask(1); ask(2); ask(3) { last.countDown() } }   // on the thread that reads the replies: none comes in between
        assertTrue(last.await(20, TimeUnit.SECONDS)); assertEquals(listOf(0, 1, 3), got)
        end(m)
    }

    @Test fun `a screen that has fallen behind goes straight to the latest table`() {
        clock = { 0L }   // no time passes: every animation is still to be played
        val played = AtomicInteger(); val owed = AtomicInteger(); val most = AtomicInteger(); val jumps = AtomicInteger()
        val m = match(11, rosters.take(2), host = { it.pace = 1.0 }) { c ->
            if (c.humanSide == 0) c.fxListener = { fx, _, _ -> played.incrementAndGet(); most.set(maxOf(most.get(), owed.getAndAdd(fx.ms))); hosts!!.skipFx(fx.id) }
            c.listener = { p -> if (c.humanSide == 0 && owed.get() > RemoteSession.BEHIND_MS) jumps.incrementAndGet(); if (p is Prompt.Deploy) c.deployRest() else if (p is Prompt.PickModel) c.chooseModel(p.candidates.first()) else if (p is Prompt.PickAction) c.endActivation() else if (p !== Prompt.Watching && p !== Prompt.Starting && !isOver(p)) c.answerSuggested(p) }
        }
        hosts = m.host; m.host.diceAnimation = false; m.host.start()
        val t = System.nanoTime(); while (jumps.get() < 5 && System.nanoTime() - t < 30_000_000_000L) Thread.sleep(10)
        assertTrue(jumps.get() >= 5 && played.get() > 0, "$jumps jumps after $played animations"); assertTrue(most.get() <= RemoteSession.BEHIND_MS, "$most ms still to play when the last was shown")
        end(m)
    }
}
