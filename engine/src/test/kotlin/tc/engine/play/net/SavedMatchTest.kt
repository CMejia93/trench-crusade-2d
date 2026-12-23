package tc.engine.play.net

import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.noPause
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Templates
import tc.engine.sim.Action
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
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

/** APP-211: a match saved at any choice is the same match when it is loaded, and one that is not is refused. */
class SavedMatchTest {
    private val data = TestShared.data
    private fun lists(f: Format): List<Roster> = Templates.rosters(data).asSequence().filter { r -> f.fits(r) && Rosters.validate(data, r).none { it.severity == Severity.ERROR } }.take(2).toList()

    private fun game(f: Format, seed: Long, seats: Set<Int> = setOf(0), scenario: Scenario = Scenario.I): InteractiveSession {
        val (a, b) = lists(f)
        return InteractiveSession(data, Rosters.warband(data, a, "Mine"), Rosters.warband(data, b, "Theirs"), scenario, seed, 0, blessingPrompts = true, seats = seats)
    }

    /** The bot, which also Dashes now and then; what it does depends only on what it sees. */
    private fun answer(s: InteractiveSession, p: Prompt, seat: Int) {
        if (p is Prompt.PickAction && p.dashCells.isNotEmpty() && s.view.history.size % 3 == 0) s.act(Action.Dash(p.dashCells.minWith(compareBy({ it.y }, { it.x }))), seat)
        else Bot(5L + seat).play(s, p, seat)
    }

    /** Plays [s] to its end; [see] gets each choice before it is answered. */
    private fun play(s: InteractiveSession, see: (Prompt) -> Unit = {}): InteractiveSession {
        s.noPause(); s.pace = 0.0
        val over = CountDownLatch(1); var wrong: Throwable? = null
        s.listener = { p ->
            val seat = s.promptSeat
            if (SoloMatch.isOver(p)) over.countDown()
            else if (seat != null) { try { see(p) } catch (e: Throwable) { wrong = e; over.countDown() }; answer(s, p, seat) }
        }
        s.start()
        assertTrue(over.await(120, TimeUnit.SECONDS), "the match ends"); wrong?.let { throw it }; assertNull(s.failure)
        return s
    }
    private fun save(s: InteractiveSession) = MatchRecord(s, MatchPapers.of(s)).encode()
    private fun load(text: String): InteractiveSession = assertNotNull(MatchRecord.decode(text, data)).session(data)

    /** Plays a match, saving it at a model just picked, in the middle of an Activation, after a Dash, at another prompt and between two choices, and each save to the same end. */
    private fun savesPlayOnAlike(s: InteractiveSession, what: String) {
        val saves = LinkedHashMap<String, String>(); var choices = 0
        s.onAnswered = { if (s.answered.size == 25) saves["between two choices"] = save(s) }
        play(s) { p ->
            choices++
            val a = (p as? Prompt.PickAction)?.let { s.view.active }
            val at = when {
                choices < 12 -> null
                p is Prompt.PickModel -> "a pick"
                a != null && a.dashed -> "a Dash"
                a != null && a.moved -> "an Activation"
                p !is Prompt.Deploy && p !is Prompt.PickAction -> "a prompt"
                else -> null
            }
            if (at != null && at !in saves) saves[at] = save(s)
        }
        assertEquals(setOf("between two choices", "a pick", "a Dash", "an Activation", "a prompt"), saves.keys, what)
        for ((at, text) in saves) {
            val again = load(text); var first = true
            assertFalse(again.agrees, "not known yet")
            play(again) { if (first) { first = false; assertTrue(again.agrees, "$what, saved at $at") } }
            assertEquals(SoloMatch.lines(s), SoloMatch.lines(again), "$what, saved at $at"); assertEquals(s.answered, again.answered)
            again.stopAndWait()
        }
        s.stopAndWait()
    }

    @Test fun `a match against the AI saved at any choice plays on alike`() = savesPlayOnAlike(game(Format.F700, 5), "against the AI")

    @Test fun `a match of two people on a map of their own plays on alike`() =
        savesPlayOnAlike(game(Format.F700, 6, setOf(0, 1), Scenario.I.withMap(Maps.gallowsRedoubt.with(id = "own-abc123", name = "Mine"))), "two people")

    /** A session at its first choice after the answers of [text], or at its end. */
    private fun opened(r: MatchRecord): InteractiveSession {
        val s = r.session(data).noPause(); val at = CountDownLatch(1)
        s.listener = { at.countDown() }; s.start(); assertTrue(at.await(60, TimeUnit.SECONDS)); return s
    }

    @Test fun `a match that does not come back the same is refused`() {
        var text = ""; val s = game(Format.F700, 7); val at = CountDownLatch(1)
        s.noPause(); s.pace = 0.0
        s.listener = { p -> if (s.answered.size == 20) { text = save(s); at.countDown() } else answer(s, p, 0) }
        s.start(); assertTrue(at.await(60, TimeUnit.SECONDS)); s.stopAndWait()
        val r = assertNotNull(MatchRecord.decode(text, data)); assertEquals(20, r.mark!!.answers)
        fun agrees(x: MatchRecord): Boolean { val o = opened(x); val yes = o.agrees; o.stopAndWait(); return yes }
        assertTrue(agrees(r))
        assertFalse(agrees(r.copy(mark = r.mark.copy(table = "0"))), "another table")
        assertFalse(agrees(r.copy(papers = r.papers.copy(ownSeed = 8))), "other dice")
        assertFalse(agrees(r.copy(played = r.played.copy(steps = r.played.steps.drop(1)))), "an answer the game does not take, or one too few")
        assertNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":1"), data))
    }

    @Test fun `the host of a Worker's match refuses it in words`() {
        val match = SoloMatch(data); val saves = LinkedBlockingQueue<String>()
        fun host(line: Transport, setup: SoloSetup) = SoloHost(data, line, setup, { if (it != null) saves.put(it) }) { it.noPause(); it.start() }
        val (h, c) = LoopbackTransport.pair(local = true); val joined = LinkedBlockingQueue<RemoteSession>()
        val first = host(h, match.setup)
        RemoteSession.join(data, c, SoloMatch.NAME, match.mine, onError = { throw AssertionError(it) }) { it.listener = {}; joined.put(it) }
        val d = assertNotNull(joined.poll(30, TimeUnit.SECONDS)); val r = assertNotNull(MatchRecord.decode(assertNotNull(saves.poll(30, TimeUnit.SECONDS)), data))
        assertNotNull(r.mark); first.session!!.stopAndWait(); d.stop(); saves.clear()
        fun reopen(x: MatchRecord): String {
            val (h2, c2) = LoopbackTransport.pair(local = true); val said = LinkedBlockingQueue<String>()
            val again = host(h2, SoloSetup.decode(SoloSetup.of(x).encode()))
            RemoteSession.rejoin(data, c2, d.ticket, onError = { said.put(it) }) { s -> s.listener = { if (it !== Prompt.Starting) said.put("open") } }
            return assertNotNull(said.poll(30, TimeUnit.SECONDS)).also { again.session!!.stopAndWait(); c2.close() }
        }
        assertEquals("open", reopen(r)); saves.clear()
        assertEquals("This match was saved by another version of the game and cannot go on.", reopen(r.copy(mark = r.mark!!.copy(table = "0"))))
        assertTrue(saves.isEmpty(), "a refused match is not saved over the good one")
    }

    @Test fun `an Undo and a load keep the match's id, a new start has another`() {
        var s = game(Format.F700, 9); val at = CountDownLatch(1); s.noPause(); s.pace = 0.0
        s.listener = { p -> if (s.answered.size == 5) at.countDown() else answer(s, p, 0) }
        s.start(); assertTrue(at.await(60, TimeUnit.SECONDS))
        fun id(x: InteractiveSession) = SavedMatch.idOf(MatchRecord(x, MatchPapers.of(x)))
        val before = id(s); assertEquals(before, id(load(save(s))))
        s = assertNotNull(s.undone()); assertEquals(before, id(s)); assertNotEquals(before, id(s.restarted()))
    }

    @Test fun `the entry of the list and the title are read back`() {
        val m = SavedMatch("a1", "0.2.1 (1)", 12L, MatchTitle("700", "Scenario I", "A", "B", true), 2, 5, listOf(3, 1))
        assertEquals(m, SavedMatch.decode(m.encode())); assertEquals(m.title, MatchTitle.decode(m.title.encode())); assertNull(SavedMatch.decode("{}")); assertNull(SavedMatch.decode("no"))
    }

    /** [run], with where the game's thread spent its time, looked at every few milliseconds: the share of each of [PARTS], the outermost one on the stack. */
    private fun <T> sampled(run: () -> T): Pair<T, String> {
        val seen = HashMap<String, Int>(); val stop = java.util.concurrent.atomic.AtomicBoolean()
        val watcher = kotlin.concurrent.thread {
            while (!stop.get()) {
                Thread.getAllStackTraces().filter { (t, st) -> t.name == "game" && st.any { it.className.startsWith("tc.engine") } }.values.forEach { st ->
                    seen.merge(st.lastOrNull { it.methodName in PARTS }?.methodName ?: "the rest", 1, Int::plus)
                }
                Thread.sleep(3)
            }
        }
        val out = try { run() } finally { stop.set(true); watcher.join() }
        val all = seen.values.sum().coerceAtLeast(1)
        return out to seen.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value * 100 / all}%" }
    }

    @Test fun `a whole match at 800 loads in good time`() {
        var text = ""; val s = game(Format.F800, 11)
        s.onAnswered = { text = save(s) }
        play(s); val answers = s.answered.size; s.stopAndWait()
        val r = MatchRecord.decode(text, data)!!
        opened(r).stopAndWait()   // the first load also warms the engine up
        val t = System.nanoTime(); val (again, spent) = sampled { opened(r) }
        val ms = (System.nanoTime() - t) / 1_000_000
        println("APP-223 load: $answers answers, Turn ${again.state.turn} of ${again.state.maxTurns}, ${text.length / 1024} KB, $ms ms: $spent")
        assertTrue(again.agrees); assertTrue(ms < 60_000, "$ms ms"); again.stopAndWait()
    }

    private companion object { val PARTS = setOf("pickAction", "pickModel", "askAction", "legalActions") }
}
