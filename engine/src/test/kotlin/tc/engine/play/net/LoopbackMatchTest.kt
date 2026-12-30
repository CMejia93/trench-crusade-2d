package tc.engine.play.net

import org.junit.jupiter.api.Tag
import tc.engine.dice.SeededRng
import tc.engine.i18n.Lang
import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.play.answerSuggested
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Templates
import tc.engine.sim.Action
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-106: a whole match between two players on other devices, each behind a [RemoteSession], over an in-memory line. */
class LoopbackMatchTest : NetMatches() {
    @Volatile private var hostOf: InteractiveSession? = null
    /** APP-209: the questions that came with the dice of an attack still being made. */
    private val midAttack = java.util.concurrent.atomic.AtomicInteger()
    /** Plays one match with nobody remote and one over the line, with the same players and seed, and compares them. Returns the line's host ends. */
    private fun same(seed: Long, a: Roster, b: Roster, scenario: Scenario = Scenario.I): List<LoopbackTransport> {
        val local = atOneTable(seed, a, b, scenario)
        val done = CountDownLatch(2); val far = listOf(Bot(seed), Bot(seed + 1)); val wrong = CopyOnWriteArrayList<String>()
        val m = match(seed, listOf(a, b), scenario = scenario) { c ->
            c.listener = { p ->
                if (p is Prompt.GameOver || p is Prompt.Failed) done.countDown()
                else if (p !== Prompt.Watching && p !== Prompt.Starting) {
                    // the host waits for this seat now, so both ends can be compared
                    val h = hostOf!!
                    if (c.view.rolls.lastOrNull()?.open == true) midAttack.incrementAndGet()
                    if (c.view != h.viewFor(c.humanSide)) wrong += "the view of ${c.humanSide} at ${p::class.simpleName}: ${differs(c.view, h.viewFor(c.humanSide))}"
                    if (c.rollHistory() != h.rollHistory()) wrong += "the rolls"
                    for (x in h.state.models) c.state.models[x.id].let { y -> if (x.at != y.at || x.status != y.status || x.blood != y.blood || x.sin != y.sin || x.inside != y.inside) wrong += "the copy of model ${x.id}" }
                    if (BoardDto.of(h.state.board) != BoardDto.of(c.state.board)) wrong += "the table"
                    far[c.humanSide].play(c, p, c.humanSide)
                }
            }
        }
        hostOf = m.host
        // APP-255: both players read what each warband is
        for (c in m.clients) { assertEquals(m.host.warbands, c.warbands); assertEquals(listOf(a.variant, b.variant), c.warbands.map { it.variant }); assertTrue(c.warbands.all { it.faction != null }) }
        m.host.start()
        assertTrue(done.await(180, TimeUnit.SECONDS), "the match finishes"); assertNull(m.host.failure); assertEquals(emptyList(), wrong.distinct())
        assertEquals(local.log, m.host.log, "the same game"); assertEquals(local.state.vp.toList(), m.host.state.vp.toList()); assertEquals(local.state.winner, m.host.state.winner)
        for (i in 0..1) { assertEquals(local.promptFor(i), m.clients[i].prompt); assertEquals(local.viewFor(i), m.clients[i].view) }
        end(m)
        return m.lines
    }
    @Test fun `two players on other devices play the same match as at one table`() {
        val lines = same(7, rosters[0], rosters[1])
        for ((i, l) in lines.withIndex()) println("APP-106 size, seat $i: ${l.sent} messages, ${l.bytes.get() / 1024} KB in all, the longest ${l.longest / 1024} KB")
    }

    @Tag("slow")
    @Test fun `the scenarios with rules of their own play the same over the line, secret picks, reinforcements, mines and two halved Forces included`() {
        for (sc in listOf(Scenario.II, Scenario.III, Scenario.IV, Scenario.VI, Scenario.VII, Scenario.VIII, Scenario.X, Scenario.XI)) same(21, rosters[0], rosters[1], sc)
    }

    @Tag("slow")
    @Test fun `many matches over the line are the same as at one table`() {
        val longest = (0 until 12).maxOf { i -> same(100L + i, rosters[(2 * i) % rosters.size], rosters[(2 * i + 5) % rosters.size]).maxOf { it.longest } }
        assertTrue(midAttack.get() > 0, "some question showed the hit before it")
        println("APP-106 size: the longest message of 12 matches ${longest / 1024} KB")
        assertTrue(longest < 256 * 1024, "the relay takes messages up to 256 KB (BUILD-21): $longest")
    }

    @Test fun `forged, late and foreign answers are ignored and the match goes on`() {
        val m = match(11, rosters.take(2)) {}
        val (c, p) = until(m, Prompt.PickAction::class.java); val other = m.clients[1 - c.humanSide]
        val id = m.host.promptId; p as Prompt.PickAction
        val next = CountDownLatch(1); m.host.listener = { next.countDown() }
        val line = Wire { x -> c.state.models[x] }
        fun raw(seat: Int, f: ClientFrame) = (transport(m.clients[seat])).send(line.encode(f))
        other.act(Action.End)                                                                      // not its turn
        c.act(Action.Move(tc.engine.sim.Pos(-50, 900)))                                            // an illegal move
        c.act(Action.Move(tc.engine.sim.Pos(1, 1), tc.engine.sim.Pt(-99999, 5)))                    // a point off the table
        c.act(Action.Shoot(999, "no-such-weapon"))
        c.chooseModel(other.state.models.first { it.side == other.humanSide })                      // an answer to another kind of prompt, with the other side's model
        raw(c.humanSide, ClientFrame.Answer(id - 1, AnswerDto.Act(Action.End)))                     // a prompt that has closed
        raw(c.humanSide, ClientFrame.Answer(id, AnswerDto.Model(4242)))                             // no such model
        transport(c).send("not a message".encodeToByteArray())
        assertFalse(next.await(400, TimeUnit.MILLISECONDS)); assertTrue(m.host.promptId == id && m.host.failure == null)
        c.endActivation()
        assertTrue(next.await(20, TimeUnit.SECONDS), "the honest answer is taken"); assertNull(m.host.failure)
        end(m)
    }

    @Test fun `what a player aims at is answered by the host, for the one whose turn it is`() {
        val m = match(11, rosters.take(2)) {}
        val (c, p) = until(m, Prompt.PickAction::class.java); p as Prompt.PickAction
        val got = CopyOnWriteArrayList<Any?>(); val all = CountDownLatch(4)
        fun <R> ask(d: RemoteSession, a: Ask<R>) = d.query(a) { got += it; all.countDown() }
        val to = p.moveCells.first(); val mid = tc.engine.sim.Pt.centreOf(to)
        ask(m.clients[1 - c.humanSide], Ask.pointWeapons())   // not its turn: never answered
        ask(c, Ask.route(to)); ask(c, Ask.dragTo(mid.x / 100f, mid.y / 100f)); ask(c, Ask.path(listOf(mid))); ask(c, Ask.preview(p.active))
        assertTrue(all.await(20, TimeUnit.SECONDS))
        val h = m.host
        assertEquals(h.routeFor(to), (got[0] as tc.engine.play.Reply.Route).let { it.cells!! to it.cost }); assertEquals(h.dragTo(mid.x / 100f, mid.y / 100f, p.moveCells), got[1])
        assertEquals(h.pathPreview(listOf(mid)), (got[2] as tc.engine.play.Reply.Path).path); assertEquals(h.preview(h.state.models[p.active.id]), got[3])
        assertEquals(4, got.size)
        end(m)
    }

    @Test fun `a player's options reach the host, and what the host uses up comes back`() {
        val m = match(11, rosters.take(2)) {}
        val (c, _) = until(m, Prompt.PickAction::class.java); val o = m.host.options(c.humanSide)
        c.askEvade = false; c.blessNext = 2
        val sure = CountDownLatch(1); c.query(Ask.pointWeapons()) { sure.countDown() }; assertTrue(sure.await(20, TimeUnit.SECONDS))   // an answer comes after what was sent before it
        assertFalse(o.askEvade); assertEquals(2, o.blessNext); assertTrue(m.host.options(1 - c.humanSide).askEvade)
        end(m)
    }

    @Test fun `APP-281 developer dice are not taken from a player on another device`() {
        val m = match(11, rosters.take(2)) {}
        val (c, _) = until(m, Prompt.PickAction::class.java); val o = m.host.options(c.humanSide)
        c.autoSuccess = true; c.pickDice = true; c.askEvade = false
        val sure = CountDownLatch(1); c.query(Ask.pointWeapons()) { sure.countDown() }; assertTrue(sure.await(20, TimeUnit.SECONDS))
        assertFalse(o.askEvade); assertFalse(o.autoSuccess); assertFalse(o.pickDice)
        end(m)
    }

    @Test fun `each player reads the match in their own language and sees animations from their own side`() {
        val heard = CopyOnWriteArrayList<Triple<Int, Int, Boolean>>(); val notes = CopyOnWriteArrayList<Triple<Int, Int, Boolean>>()
        val m = match(11, rosters.take(2), langs = listOf(Lang.EN, Lang.ES), host = { it.pace = 0.01; it.endPauseMs = 1 }) { c ->
            c.fxListener = { fx, _, _ -> heard += Triple(c.humanSide, c.state.models[fx.motion.actor].side, fx.byAi); c.skipFx(fx.id) }
            c.endListener = { n, _, _ -> notes += Triple(c.humanSide, n.end.side, n.mine); c.skipPause() }
        }
        until(m, Prompt.GameOver::class.java)
        assertTrue(heard.isNotEmpty() && heard.all { (seat, side, byOther) -> byOther == (seat != side) }, "whose animation")
        assertEquals(setOf(0, 1), notes.map { it.first }.toSet()); assertTrue(notes.all { (seat, side, mine) -> mine == (seat == side) }, "whose Activation")
        assertEquals(Lang.EN, tc.engine.i18n.Tr.lang)
        val ends = (0..1).map { (m.host.promptFor(it) as Prompt.GameOver).summary }
        assertTrue("Victory points" in ends[0] && "Puntos de victoria" in ends[1], "$ends")
        end(m)
    }

    /** APP-285: a seat whose camera follows a shot slowed is waited for, but no longer than [HOLD_MAX_MS]. */
    @Test fun `a seat that plays an animation longer is waited for, up to a limit`() {
        val first = java.util.concurrent.atomic.AtomicReference<Pair<tc.engine.play.Fx, Long>?>(); val next = java.util.concurrent.atomic.AtomicLong(); val seen = CountDownLatch(1)
        val m = match(11, rosters.take(2), host = { it.pace = 0.05; it.endPauseMs = 1 }) { c ->
            fun news() { if (c.humanSide == 0 && first.get() != null && next.compareAndSet(0, System.nanoTime())) seen.countDown() }
            c.fxListener = { fx, _, _ ->
                news()
                if (c.humanSide == 0 && first.compareAndSet(null, fx to System.nanoTime())) repeat(10) { c.holdFx(fx.id, 60_000) } else c.skipFx(fx.id)   // APP-288: told again, it is not added up, or the seat would drop what comes next as too far behind
            }
            c.endListener = { _, _, _ -> news(); c.skipPause() }
        }
        until(m, Prompt.GameOver::class.java)
        assertTrue(seen.await(60, TimeUnit.SECONDS))
        val (fx, at) = first.get()!!; val more = (next.get() - at) / 1_000_000 - fx.ms
        assertTrue(more in HOLD_MAX_MS - 300L..HOLD_MAX_MS + 5_000L, "$more ms more")
        end(m)
    }

    @Test fun `APP-288 the target of a Charge crosses the line, and one from before has none`() {
        val json = kotlinx.serialization.json.Json; val way = listOf(tc.engine.sim.Pos(1, 1), tc.engine.sim.Pos(2, 1)); val kind = tc.engine.sim.Motion.serializer()
        val charge = tc.engine.sim.Motion.Travel(0, way, "charge", target = 3)
        assertEquals<tc.engine.sim.Motion>(charge, json.decodeFromString(kind, json.encodeToString(kind, charge)))
        assertEquals(-1, (json.decodeFromString(kind, json.encodeToString(kind, charge).replace(",\"target\":3", "")) as tc.engine.sim.Motion.Travel).target)
    }

    @Test fun `a list with an error or another version of the app is refused in words`() {
        fun tryJoin(roster: Roster, change: (ByteArray) -> ByteArray = { it }): String {
            val (h, c) = LoopbackTransport.pair(); val said = java.util.concurrent.LinkedBlockingQueue<String>()
            JoinDesk(data, h, "") { _, _ -> said += "joined" }
            val through = object : Transport by c { override fun send(bytes: ByteArray) = c.send(change(bytes)) }
            RemoteSession.join(data, through, "x", roster, onError = { said += it }) {}
            return assertNotNull(said.poll(20, TimeUnit.SECONDS)).also { c.close() }
        }
        assertEquals("joined", tryJoin(rosters[0]))
        assertTrue("cannot play" in tryJoin(rosters[0].copy(budget = 1)) || "cannot play" in tryJoin(Roster("none", emptyMap())))
        assertTrue("cannot play" in tryJoin(Roster("bad", mapOf("no-such-model" to 1), variant = rosters[0].variant)))
        assertTrue("versions" in tryJoin(rosters[0]) { it.decodeToString().replace("\"version\":$PROTOCOL", "\"version\":99").encodeToByteArray() })
    }

    @Test fun `a player who concedes loses the match, and both are told so over the line`() {
        val m = match(11, rosters.take(2)) {}
        until(m, Prompt.PickAction::class.java)
        val over = CountDownLatch(2); m.clients.forEach { c -> c.listener = { if (it is Prompt.GameOver) over.countDown() } }
        m.clients[0].concede()
        assertTrue(over.await(20, TimeUnit.SECONDS)); assertEquals(1, m.host.state.winner)
        val (lost, won) = m.clients.map { (it.prompt as Prompt.GameOver).summary }
        assertTrue(lost.startsWith("Your opponent wins. You conceded."), lost); assertTrue(won.startsWith("You win! ") && " conceded." in won, won)
        end(m)
    }

    @Test fun `a player who leaves loses the match, and one whose line drops does not`() {
        val m = match(11, rosters.take(2)) {}
        val told = java.util.concurrent.LinkedBlockingQueue<String>(); m.seats.forEach { s -> s.onLeft = { told += "left ${s.seat}" }; s.onAway = { told += "away ${s.seat}" } }
        val lost = CountDownLatch(1); m.clients[1].onLost = { lost.countDown() }
        until(m, Prompt.PickAction::class.java)
        m.lines[1].close(); assertEquals("away 1", told.poll(20, TimeUnit.SECONDS)); assertTrue(lost.await(20, TimeUnit.SECONDS))
        assertTrue(m.host.running && m.clients[1].running && !m.clients[1].connected, "the match waits")
        val over = CountDownLatch(1); m.host.listener = { if (it is Prompt.GameOver) over.countDown() }
        m.clients[0].stop(); assertEquals("left 0", told.poll(20, TimeUnit.SECONDS)); assertTrue(over.await(20, TimeUnit.SECONDS))
        assertEquals(1, m.host.state.winner); assertTrue("You win! (a player left the match)" in (m.host.promptFor(1) as Prompt.GameOver).summary)
        end(m)
    }
}
