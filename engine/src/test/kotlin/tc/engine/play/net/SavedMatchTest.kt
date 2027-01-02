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
import tc.engine.sim.Pavement
import tc.engine.sim.Paving
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.followerFor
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
        savesPlayOnAlike(game(Format.F700, 6, setOf(0, 1), Scenario.I.withMap(paved)), "two people")

    /** APP-249: what is saved when a player is asked holds everything up to that choice, for each seat, and the choice itself comes back. */
    @Test fun `a match saved when a player is asked goes on at that choice`() {
        for (seats in listOf(setOf(0), setOf(0, 1))) {
            val s = game(Format.F700, 7, seats); var asked = 0; val saves = LinkedHashMap<Int, String>(); val turns = HashMap<Int, String>()
            s.onAsked = { asked++; val n = s.answered.size; assertEquals(n, s.mark!!.answers); if (n in setOf(0, 15, 30)) { saves[n] = save(s); turns[n] = "${s.promptSeat} ${s.view.turn} ${s.view.history.size}" } }
            play(s)
            assertEquals(s.answered.size, asked, "asked once for each answer"); assertEquals(setOf(0, 15, 30), saves.keys)
            for ((n, text) in saves) {
                val again = opened(assertNotNull(MatchRecord.decode(text, data)))
                assertTrue(again.agrees || n == 0, "$seats after $n"); assertEquals(turns[n], "${again.promptSeat} ${again.view.turn} ${again.view.history.size}"); again.stopAndWait()
            }
            s.stopAndWait()
        }
    }

    /** SCENARIOS-32 (VIII, Rulebook p.91): a match saved when one player has halved the Force and the other is asked goes on there, and nothing of the first choice is shown. */
    @Test fun `a match saved between the two halved Forces goes on at the second`() {
        val s = game(Format.F700, 7, setOf(0, 1), Scenario.VIII).noPause(); var text = ""; val second = CountDownLatch(1); val on = CountDownLatch(1)
        s.pace = 0.0; s.listener = { p -> if (p is Prompt.PickForce && s.promptSeat == 1) { text = save(s); second.countDown() } else s.promptSeat?.let { answer(s, p, it) } }
        s.start(); assertTrue(second.await(60, TimeUnit.SECONDS)); val first = s.answered.toList(); s.stopAndWait()
        val again = opened(assertNotNull(MatchRecord.decode(text, data)))
        assertTrue(again.agrees); assertTrue(again.prompt is Prompt.PickForce); assertEquals(1, again.promptSeat); assertEquals(first, again.answered); assertEquals(emptyList(), again.viewFor(1).leftOut)
        again.listener = { p -> if (p !is Prompt.PickForce) on.countDown() }
        val card = (again.prompt as Prompt.PickForce).card; again.pickForce(card.suggested, card.auto.drop(1), 1); assertTrue(on.await(60, TimeUnit.SECONDS))
        assertTrue(again.viewFor(1).leftOut.map { again.state.model(it).side }.toSet() == setOf(0, 1)); again.stopAndWait()
    }

    /** SCENARIOS-20: the player's map has a road: the saved match keeps it, and one saved by the version before opens with none. */
    private val paved = tc.engine.sim.Places.crossroads.with(id = "own-abc123", name = "Mine", paving = listOf(Paving(Pavement.ROAD, 0, 17, 36, 3)))
    @Test fun `a saved match keeps the roads of its table, and an older one opens without`() {
        val s = game(Format.F700, 6, setOf(0, 1), Scenario.I.withMap(paved)); val text = MatchRecord(s, MatchPapers.of(s)).encode()
        val r = assertNotNull(MatchRecord.decode(text, data)); assertTrue(r.board.board().paving.isNotEmpty()); assertEquals(Maps.board(paved).paving, r.board.board().paving)
        val old = MatchRecord(s, MatchPapers.of(s)).copy(protocol = 12).let { it.copy(board = it.board.copy(paving = "")) }.encode()
        assertTrue("paving" !in old); assertTrue(assertNotNull(MatchRecord.decode(old, data)).board.board().paving.isEmpty())
    }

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
        // MOVE-29: a move the game no longer allows (a wall crossed with no roll in the build before) is refused, not a crash
        val i = r.played.steps.indexOfFirst { it.step().answer is Action.Move }; assertTrue(i >= 0, "the match has a Move")
        val gone = r.played.steps.mapIndexed { k, st -> if (k == i) StepDto(st.step().copy(answer = Action.Move(Pos(0, 0)))) else st }
        opened(r.copy(played = r.played.copy(steps = gone))).let { o -> assertFalse(o.agrees); assertNull(o.failure); o.stopAndWait() }
        assertNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":1"), data))
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":18"), data), "APP-242: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":19"), data), "SCENARIOS-26: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":20"), data), "SCENARIOS-25: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":21"), data), "SCENARIOS-29: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":22"), data), "SCENARIOS-25, its crates: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":25"), data), "SCENARIOS-27: a match saved two builds before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":26"), data), "SCENARIOS-28: a match saved two builds before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":27"), data), "SCENARIOS-33: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":28"), data), "SCENARIOS-31: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":29"), data), "SIM-68: a match saved by the build before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":30"), data), "SIM-70: a match saved two builds before still opens")
        assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":31"), data), "APP-269: a match saved by the build before still opens")
        for (v in 32..45) assertNotNull(MatchRecord.decode(text.replace("\"protocol\":$PROTOCOL", "\"protocol\":$v"), data), "MOVE-28 to MOVE-30: a match saved with $v still opens")
    }

    /** APP-255: a match saved before the warbands said their faction and variant opens, with none. */
    @Test fun `a match saved before the warbands said what they are still opens`() {
        val s = game(Format.F700, 6); val now = MatchRecord(s, MatchPapers.of(s))
        assertTrue(assertNotNull(MatchRecord.decode(now.encode(), data)).warbands.all { it.faction != null })
        val old = now.copy(protocol = 24, warbands = now.warbands.map { it.copy(faction = null, variant = null) }).encode()
        assertTrue("\"faction\"" !in old && "\"variant\"" !in old)
        assertTrue(assertNotNull(MatchRecord.decode(old, data)).session(data).warbands.all { it.faction == null && it.variant == null })
    }

    private fun MatchRecord.withoutPicks() = copy(played = played.copy(picks = null))
    /** What a session holds at its open choice: the table, the log, the rolls, the history, the answers and the picks. */
    private fun holds(s: InteractiveSession): List<Any?> = SoloMatch.lines(s).drop(1) + listOf(s.view.history, s.view.log, s.mark, s.answered, s.picksUpTo(s.answered.size))

    /** Plays [s] with [act] (false: the bot answers), saved at its last choice, and loads it with its picks and without them: both hold the same as [s] did. */
    private fun loadsAlike(s: InteractiveSession, what: String, act: (InteractiveSession, Prompt) -> Boolean = { _, _ -> false }): MatchRecord {
        var last: Pair<String, List<Any?>>? = null
        s.noPause(); s.pace = 0.0
        val over = CountDownLatch(1); var wrong: Throwable? = null
        s.listener = { p ->
            val seat = s.promptSeat
            if (SoloMatch.isOver(p)) over.countDown()
            else if (seat != null) try { if (s.answered.size > 8) last = save(s) to holds(s); if (!act(s, p)) answer(s, p, seat) } catch (e: Throwable) { wrong = e; over.countDown() }
        }
        s.start(); assertTrue(over.await(120, TimeUnit.SECONDS), "$what: the match ends"); wrong?.let { throw it }; assertNull(s.failure, what); s.stopAndWait()
        val (text, held) = assertNotNull(last, what); val r = assertNotNull(MatchRecord.decode(text, data))
        for ((how, x) in listOf("with its picks" to r, "without them" to r.withoutPicks())) {
            val o = opened(x); assertTrue(o.agrees, "$what, $how"); assertEquals(held, holds(o), "$what, $how"); o.stopAndWait()
        }
        return r
    }

    @Test fun `a match loads alike with the AI's picks and without them on three maps`() {
        for ((i, sc) in listOf(Scenario.I, Scenario.IX, Scenario.XII).withIndex())
            assertTrue(loadsAlike(game(Format.F700, 20L + i, scenario = sc), sc.id).played.picks!!.any { it.draws > 0 }, "the AI drew for its ties")
    }

    @Test fun `a match of two people loads alike`() { assertNotNull(loadsAlike(game(Format.F700, 23, setOf(0, 1)), "two people").played.picks) }

    @Test fun `a match with Faithful Followers on both sides loads alike`() {
        val w = Warband("tp", listOf("trench-pilgrim", "ammo-monk-pilgrims", "trench-pilgrim", "trench-pilgrim", "ammo-monk-pilgrims", "trench-pilgrim"))
        assertTrue((1L..20L).any { seed ->
            var switched = false
            loadsAlike(InteractiveSession(data, w, w, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true), "Faithful Followers, seed $seed") { s, p ->
                when {
                    p is Prompt.PickModel -> { s.chooseModel(p.candidates.firstOrNull { s.state.followerFor(it) != null } ?: p.candidates.first()); true }
                    p is Prompt.FaithfulFollowers -> { s.faithfulFollowers(true); true }
                    p is Prompt.PickAction && !switched && p.switchTo != null -> { switched = true; s.act(p.switchTo!!); true }
                    else -> false
                }
            }
            switched
        }, "no pair was Activated in 20 games")
    }

    @Test fun `a match with a shot at a point loads alike`() {
        val mine = Warband("me", listOf("feldkaplan+grenade-launcher", "yeoman", "yeoman")); val theirs = Warband("ai", listOf("janissary", "azeb-skirmisher", "azeb-skirmisher"))
        assertTrue((5L..16L).any { seed ->
            var shot = false
            loadsAlike(InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false), "a point shot, seed $seed") { s, p ->
                val at = if (shot || p !is Prompt.PickAction || s.pointWeapons().isEmpty()) null
                    else (0 until s.state.board.width).flatMap { x -> (0 until s.state.board.height).map { y -> Pos(x, y) } }.firstOrNull { s.previewPoint("grenade-launcher", it).legal }
                if (at != null) { shot = true; assertTrue(s.shootPoint("grenade-launcher", at)) }
                at != null
            }
            shot
        }, "no point shot was taken in seeds 5..16")
    }

    /** The match of [game] at the choice after [n] answers, and its record. */
    private fun stoppedAt(s: InteractiveSession, n: Int): MatchRecord {
        val at = CountDownLatch(1); s.noPause(); s.pace = 0.0
        s.listener = { p -> if (s.answered.size >= n && p is Prompt.PickAction || SoloMatch.isOver(p)) at.countDown() else answer(s, p, 0) }
        s.start(); assertTrue(at.await(60, TimeUnit.SECONDS)); assertFalse(SoloMatch.isOver(s.prompt))
        return assertNotNull(MatchRecord.decode(save(s), data))
    }

    @Test fun `a pick changed by hand is refused without a crash`() {
        val s = game(Format.F700, 24); val r = stoppedAt(s, 30); s.stopAndWait(); val picks = r.played.picks!!
        fun agrees(what: (List<PickDto>) -> List<PickDto>): Boolean {
            val o = opened(r.copy(played = r.played.copy(picks = what(picks)))); return (o.agrees && o.prompt !is Prompt.Failed).also { o.stopAndWait() }
        }
        assertTrue(agrees { it })
        fun change(i: Int, f: (PickDto) -> PickDto) = { l: List<PickDto> -> l.toMutableList().also { it[i] = f(it[i]) } }
        val act = picks.indexOfFirst { it.answer is AnswerDto.Act && (it.answer as AnswerDto.Act).action !is Action.End }; val model = picks.indexOfFirst { it.answer is AnswerDto.Model }
        assertFalse(agrees(change(act) { it.copy(draws = it.draws + 1) }), "dice out of step")
        assertFalse(agrees(change(act) { it.copy(answer = AnswerDto.Act(Action.End)) }), "another action")
        assertFalse(agrees(change(act) { it.copy(answer = AnswerDto.Act(Action.Charge(999))) }), "an impossible action")
        assertFalse(agrees(change(act) { it.copy(answer = AnswerDto.Model(0)) }), "no action")
        assertFalse(agrees(change(model) { it.copy(answer = AnswerDto.Model(0)) }), "a model of the other side")
    }

    @Test fun `after two Undos late in a match it goes on as without the picks, and a save keeps them all`() {
        val s = game(Format.F700, 25); val first = stoppedAt(s, 45)
        val once = assertNotNull(s.undone()).noPause(); val at = CountDownLatch(1)
        once.listener = { at.countDown() }; once.start(); assertTrue(at.await(60, TimeUnit.SECONDS))
        val twice = assertNotNull(once.undone()); var saved: MatchRecord? = null
        play(twice) { if (saved == null) saved = MatchRecord.decode(save(twice), data) }
        val r = assertNotNull(saved); assertTrue(r.played.steps.size < first.played.steps.size)
        assertEquals(first.played.picks!!.filter { it.at <= r.played.steps.size }, r.played.picks, "every pick up to the choice gone back to")
        for ((how, x) in listOf("with its picks" to r, "without them" to r.withoutPicks())) {
            val again = play(x.session(data)); assertTrue(again.agrees, how); assertEquals(SoloMatch.lines(twice), SoloMatch.lines(again), how); again.stopAndWait()
        }
        twice.stopAndWait()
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
        println("APP-223 load: $answers answers, Turn ${again.state.turn} of ${again.state.maxTurns}, ${text.length / 1024} KB with ${r.played.picks!!.size} picks, ${r.withoutPicks().encode().length / 1024} KB without, $ms ms: $spent")
        assertTrue(again.agrees); assertTrue(ms < 30_000, "$ms ms"); again.stopAndWait()
    }

    private companion object { val PARTS = setOf("pickAction", "pickModel", "askAction", "legalActions") }
}
