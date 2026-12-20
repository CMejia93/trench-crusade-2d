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
class LoopbackMatchTest {
    private val data = TestShared.data
    private val rosters = Templates.rosters(data).filter { r -> Rosters.validate(data, r).none { it.severity == Severity.ERROR } }

    /** A player that looks only at its prompt, so it plays the same from a local session and over the wire. */
    private class Bot(seed: Long) {
        private val rng = SeededRng(seed)
        private var acts = 0
        private fun <T> pick(l: Collection<T>): T = l.elementAt(rng.nextInt(l.size))
        fun play(d: GameDriver, p: Prompt, seat: Int) {
            when (p) {
                is Prompt.Deploy -> p.remaining.firstOrNull()?.takeIf { p.zoneOf(it).isNotEmpty() && !p.redeploy }?.let { d.deploy(it, pick(p.zoneOf(it).sortedWith(compareBy({ c -> c.y }, { c -> c.x }))), seat = seat) } ?: d.deployRest(seat)
                is Prompt.PickModel -> d.chooseModel(pick(p.candidates), seat)
                is Prompt.PickAction -> {
                    val hits = (p.charges + p.fights + p.shoots).map { it.action }
                    val moves = p.moveCells.sortedWith(compareBy({ it.y }, { it.x }))
                    d.act(if (++acts > 300) Action.End else if (hits.isNotEmpty() && rng.nextInt(4) > 0) pick(hits) else if (moves.isNotEmpty() && rng.nextInt(3) > 0) Action.Move(pick(moves)) else Action.End, seat)
                }
                else -> d.answerSuggested(p, seat)
            }
        }
    }

    private class Match(val host: InteractiveSession, val seats: List<HostSeat>, val lines: List<LoopbackTransport>, val clients: List<RemoteSession>)

    /** Both players join; [set] gets each client before the match starts. */
    private fun match(seed: Long, rosters: List<Roster>, langs: List<Lang> = listOf(Lang.EN, Lang.EN), host: (InteractiveSession) -> Unit = {}, set: (RemoteSession) -> Unit): Match {
        val lines = (0..1).map { LoopbackTransport.pair() }
        val joins = arrayOfNulls<Pair<ClientFrame.Join, tc.engine.sim.Warband>>(2); val joined = CountDownLatch(2); val started = CountDownLatch(2)
        val clients = arrayOfNulls<RemoteSession>(2)
        lines.forEachIndexed { i, (h, c) ->
            JoinDesk(data, h) { j, w -> joins[i] = j.copy(lang = langs[i]) to w; joined.countDown() }
            RemoteSession.join(data, c, "Player $i", rosters[i], onError = { throw AssertionError(it) }) { s -> clients[i] = s; set(s); started.countDown() }
        }
        assertTrue(joined.await(20, TimeUnit.SECONDS), "both join")
        val s = InteractiveSession(data, joins[0]!!.second, joins[1]!!.second, Scenario.I, seed, 0, blessingPrompts = true, seats = setOf(0, 1)).also { it.endPauseMs = 0; it.pace = 0.0; host(it) }
        val seats = lines.mapIndexed { i, (h, _) -> HostSeat(s, i, h, "match", joins[i]!!.first) }
        assertTrue(started.await(20, TimeUnit.SECONDS), "both start")
        return Match(s, seats, lines.map { it.first }, clients.map { it!! })
    }
    private fun end(m: Match) { m.host.stopAndWait(); m.clients.forEach { it.stop() } }

    /** Plays one match with nobody remote and one over the line, with the same players and seed, and compares them. Returns the line's host ends. */
    private fun same(seed: Long, a: Roster, b: Roster): List<LoopbackTransport> {
        val local = InteractiveSession(data, Rosters.warband(data, a, "Player 0"), Rosters.warband(data, b, "Player 1"), Scenario.I, seed, 0, blessingPrompts = true, seats = setOf(0, 1)).also { it.endPauseMs = 0; it.pace = 0.0 }
        val over = CountDownLatch(1); val bots = listOf(Bot(seed), Bot(seed + 1))
        local.listener = { p -> val seat = local.promptSeat; if (p is Prompt.GameOver || p is Prompt.Failed) over.countDown() else if (seat != null) bots[seat].play(local, p, seat) }
        local.start(); assertTrue(over.await(90, TimeUnit.SECONDS), "the local game finishes"); assertNull(local.failure)

        val done = CountDownLatch(2); val far = listOf(Bot(seed), Bot(seed + 1)); val wrong = CopyOnWriteArrayList<String>()
        val m = match(seed, listOf(a, b)) { c ->
            c.listener = { p ->
                if (p is Prompt.GameOver || p is Prompt.Failed) done.countDown()
                else if (p !== Prompt.Watching && p !== Prompt.Starting) {
                    // the host waits for this seat now, so both ends can be compared
                    val h = hostOf!!
                    if (c.view != h.viewFor(c.humanSide)) wrong += "the view of ${c.humanSide} at ${p::class.simpleName}: ${differs(c.view, h.viewFor(c.humanSide))}"
                    if (c.rollHistory() != h.rollHistory()) wrong += "the rolls"
                    for (x in h.state.models) c.state.models[x.id].let { y -> if (x.at != y.at || x.status != y.status || x.blood != y.blood || x.sin != y.sin || x.inside != y.inside) wrong += "the copy of model ${x.id}" }
                    if (BoardDto.of(h.state.board) != BoardDto.of(c.state.board)) wrong += "the table"
                    far[c.humanSide].play(c, p, c.humanSide)
                }
            }
        }
        hostOf = m.host
        m.host.start()
        assertTrue(done.await(180, TimeUnit.SECONDS), "the match finishes"); assertNull(m.host.failure); assertEquals(emptyList(), wrong.distinct())
        assertEquals(local.log, m.host.log, "the same game"); assertEquals(local.state.vp.toList(), m.host.state.vp.toList()); assertEquals(local.state.winner, m.host.state.winner)
        for (i in 0..1) { assertEquals(local.promptFor(i), m.clients[i].prompt); assertEquals(local.viewFor(i), m.clients[i].view) }
        end(m)
        return m.lines
    }
    @Volatile private var hostOf: InteractiveSession? = null
    private fun differs(a: ViewState, b: ViewState) = ViewState::class.java.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.filter { it.isAccessible = true; it.get(a) != it.get(b) }.map { it.name }

    @Test fun `two players on other devices play the same match as at one table`() {
        val lines = same(7, rosters[0], rosters[1])
        for ((i, l) in lines.withIndex()) println("APP-106 size, seat $i: ${l.sent} messages, ${l.bytes.get() / 1024} KB in all, the longest ${l.longest / 1024} KB")
    }

    @Tag("slow")
    @Test fun `many matches over the line are the same as at one table`() {
        val longest = (0 until 12).maxOf { i -> same(100L + i, rosters[(2 * i) % rosters.size], rosters[(2 * i + 5) % rosters.size]).maxOf { it.longest } }
        println("APP-106 size: the longest message of 12 matches ${longest / 1024} KB")
        assertTrue(longest < 64 * 1024, "the relay takes messages up to 64 KB (BUILD-21): $longest")
    }

    /** Stops the match at the first prompt of [kind]; every other prompt gets the suggested answer. */
    private fun until(m: Match, kind: Class<out Prompt>): Pair<RemoteSession, Prompt> {
        val at = CountDownLatch(1); var found: Pair<RemoteSession, Prompt>? = null
        for (c in m.clients) c.listener = { p ->
            if (kind.isInstance(p) && found == null) { found = c to p; at.countDown() }
            else if (found == null) when (p) {
                Prompt.Watching, Prompt.Starting -> {}
                is Prompt.Deploy -> c.deployRest()
                is Prompt.PickModel -> c.chooseModel(p.candidates.first())
                is Prompt.PickAction -> c.endActivation()
                else -> c.answerSuggested(p)
            }
        }
        m.host.start(); assertTrue(at.await(60, TimeUnit.SECONDS), "a ${kind.simpleName}"); return found!!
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
    private fun transport(c: RemoteSession): Transport = RemoteSession::class.java.getDeclaredField("transport").also { it.isAccessible = true }.get(c) as Transport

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

    @Test fun `a list with an error or another version of the app is refused in words`() {
        fun tryJoin(roster: Roster, change: (ByteArray) -> ByteArray = { it }): String {
            val (h, c) = LoopbackTransport.pair(); val said = java.util.concurrent.LinkedBlockingQueue<String>()
            JoinDesk(data, h) { _, _ -> said += "joined" }
            val through = object : Transport by c { override fun send(bytes: ByteArray) = c.send(change(bytes)) }
            RemoteSession.join(data, through, "x", roster, onError = { said += it }) {}
            return assertNotNull(said.poll(20, TimeUnit.SECONDS)).also { c.close() }
        }
        assertEquals("joined", tryJoin(rosters[0]))
        assertTrue("cannot play" in tryJoin(rosters[0].copy(budget = 1)) || "cannot play" in tryJoin(Roster("none", emptyMap())))
        assertTrue("cannot play" in tryJoin(Roster("bad", mapOf("no-such-model" to 1), variant = rosters[0].variant)))
        assertTrue("versions" in tryJoin(rosters[0]) { it.decodeToString().replace("\"version\":$PROTOCOL", "\"version\":99").encodeToByteArray() })
    }

    @Test fun `the host is told when a player leaves or the line drops`() {
        val m = match(11, rosters.take(2)) {}
        val gone = java.util.concurrent.LinkedBlockingQueue<Pair<Int, Boolean>>(); m.seats.forEach { s -> s.onGone = { gone += s.seat to it } }
        val lost = CountDownLatch(1); m.clients[1].onLost = { lost.countDown() }
        until(m, Prompt.PickAction::class.java)
        m.clients[0].stop(); assertEquals(0 to true, gone.poll(20, TimeUnit.SECONDS))
        m.lines[1].close(); assertEquals(1 to false, gone.poll(20, TimeUnit.SECONDS)); assertTrue(lost.await(20, TimeUnit.SECONDS))
        assertTrue(m.host.running, "the match itself waits for the host to decide"); m.host.stopAndWait()
    }
}
