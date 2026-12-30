package tc.engine.play.net

import tc.engine.play.Prompt
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.soloAtOneTable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-117: a match against the AI whose host is on the same device, as in a browser: Undo, a new start, and going on with a saved match. */
class SoloHostTest {
    private val match = SoloMatch(TestShared.data)
    private val data = match.data

    /** One player's side: each prompt it must answer, and the end, come out of [asked]. */
    private inner class Player {
        val asked = LinkedBlockingQueue<Prompt>(); val saves = CopyOnWriteArrayList<String?>(); val bot = match.bot()
        lateinit var d: RemoteSession; lateinit var host: SoloHost
        var rig: (tc.engine.play.InteractiveSession) -> Unit = {}
        private fun set(s: RemoteSession) { d = s; s.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) asked.put(p) } }
        fun join(setup: SoloSetup = match.setup, mine: tc.engine.roster.Roster = match.mine): Player = apply { open(setup) { line -> RemoteSession.join(data, line, SoloMatch.NAME, mine, onError = { throw AssertionError(it) }, half = { SoloMatch.NONCE }, onStart = ::set) } }
        fun rejoin(record: String, ticket: SeatTicket): Player = apply { open(SoloSetup.of(MatchRecord.decode(record, data)!!)) { line -> RemoteSession.rejoin(data, line, ticket, onError = { throw AssertionError(it) }, onStart = ::set) } }
        private fun open(setup: SoloSetup, go: (Transport) -> Unit) {
            val (h, c) = LoopbackTransport.pair(local = true)
            host = SoloHost(data, h, SoloSetup.decode(setup.encode()), { saves += it }) { it.endPauseMs = 0; it.pace = 0.0; rig(it); it.start() }
            go(c)
        }
        fun swap(next: RemoteSession?) { asked.clear(); set(assertNotNull(next)); d.start() }
        fun next(): Prompt = assertNotNull(asked.poll(90, TimeUnit.SECONDS), "a prompt")
        /** The next choice of an ACTION, the questions before it answered. */
        fun nextAction(): Prompt.PickAction { var p = next(); while (p !is Prompt.PickAction) { assertFalse(SoloMatch.isOver(p) || p is Prompt.PickModel, "$p"); bot.play(d, p, 0); p = next() }; return p }
        /** Answers [n] prompts and returns the one after them, or the end. */
        fun play(n: Int, first: Prompt = next()): Prompt { var p = first; repeat(n) { if (SoloMatch.isOver(p)) return p; bot.play(d, p, 0); p = next() }; return p }
        fun end() { host.session!!.stopAndWait(); d.stop() }
    }

    @Test fun `with Undo and a saved match on the way it ends as at one table`() {
        val local = soloAtOneTable(match); assertNull(local.failure)
        val a = Player().join()
        var p = a.play(25)
        assertTrue(a.d.canUndo)
        val before = a.host.session!!.answered.size; val view = a.d.view
        a.swap(a.d.undone())
        assertEquals(view.models, a.d.view.models, "the table stays until the match has been played again"); assertTrue(a.d.state.models.any { it.onTable })
        p = a.next()
        assertNull(a.d.busy); assertTrue(a.host.session!!.answered.size < before)
        p = a.play(15, p)
        assertFalse(SoloMatch.isOver(p))
        val record = assertNotNull(a.saves.last()); val ticket = a.d.ticket; val seen = a.d.view
        a.end()
        val b = Player().rejoin(record, ticket)
        p = b.next()
        assertEquals(seen.told(), b.d.view.told(), "the saved match goes on where it was")
        p = b.play(10_000, p)
        assertTrue(p is Prompt.GameOver, "$p"); assertEquals(SoloMatch.lines(local), SoloMatch.lines(b.d)); assertNull(b.saves.last(), "nothing to go on with")
        assertNull(b.d.checkDice(), "no dice to prove to oneself")
        b.swap(b.d.undone()); p = b.play(10_000)
        assertEquals(SoloMatch.lines(local), SoloMatch.lines(b.d), "Undo after the end")
        b.end(); local.stopAndWait()
    }
    @Test fun `APP-281 developer dice work through the Worker's host`() {
        val a = Player().join()
        var p = a.next()
        a.d.autoSuccess = true; a.d.pickDice = true
        var asked = false
        for (i in 1..60) {
            if (p is Prompt.PickDice) { asked = true; a.d.pickDice(p.rolled) } else a.bot.play(a.d, p, 0)
            if (asked) break
            p = a.next()
        }
        assertTrue(asked, "a roll was offered over the line")
        a.next()
        assertTrue(a.host.session!!.options(0).pickDice && a.d.autoSuccess && a.d.pickDice)
        a.end()
    }

    /** APP-269 (Court p.9): a Slavemaster's Move Command over the line, taken in two steps, and the match saved in the middle of it. */
    @Test fun `a commanded Move is answered over the line and a match saved during it plays again the same`() {
        val court = tc.engine.roster.Templates.rosters(data).first { r -> tc.engine.roster.Rosters.warband(data, r, "w").modelIds.let { ids -> ids.any { "slavemaster" in it } && ids.any { it.startsWith("yoke-fiend") } } }
        val rich: (tc.engine.play.InteractiveSession) -> Unit = { s -> s.state.models.filter { "slavemaster" in it.def.abilities }.forEach { it.sin = 3 } }
        val a = Player(); a.rig = rich; a.join(mine = court)
        var p = a.next(); var n = 0
        while (!(p is Prompt.PickAction && p.casts.any { it.action.spell == "slavemaster" && it.action.cmd == "move" })) {
            assertTrue(n++ < 200 && !SoloMatch.isOver(p), "no Command to give: $p")
            if (p is Prompt.PickModel) a.d.chooseModel(p.candidates.firstOrNull { "slavemaster" in it.def.abilities } ?: p.candidates.first()) else if (p is Prompt.PickAction) a.d.endActivation() else a.bot.play(a.d, p, 0)
            p = a.next()
        }
        val caster = (p as Prompt.PickAction).active.id
        a.d.act(p.casts.first { it.action.spell == "slavemaster" && it.action.cmd == "move" }.action)
        val one = a.nextAction()
        assertEquals(tc.engine.sim.Command.MOVE, one.command); assertEquals("Slavemaster", one.commandRule); assertNotEquals(caster, one.active.id)
        a.d.act(tc.engine.sim.Action.Move(one.moveCells.minBy { kotlin.math.abs(it.x - one.active.pos.x) + kotlin.math.abs(it.y - one.active.pos.y) }))
        val two = a.nextAction()
        assertEquals(tc.engine.sim.Command.MOVE, two.command); assertTrue(two.moveBudget < one.moveBudget)
        val record = assertNotNull(a.saves.last()); val ticket = a.d.ticket; val seen = a.d.view
        a.end()
        val b = Player(); b.rig = rich; b.rejoin(record, ticket)
        val again = b.next() as Prompt.PickAction
        assertEquals(two.active.id, again.active.id); assertEquals(two.moveCells, again.moveCells); assertEquals(tc.engine.sim.Command.MOVE, again.command); assertEquals(seen.told(), b.d.view.told())
        b.d.endActivation()
        val back = b.nextAction()
        assertEquals(caster, back.active.id); assertNull(back.command)
        b.end()
    }

    /** APP-200: a player's own map needs nothing of the host but the board it is sent. */
    @Test fun `a match is played on the board of an own map`() {
        val own = tc.engine.sim.Places.crossroads.with(id = "own-abc123", name = "Mine")
        val setup = SoloSetup.of(match.setup.opponent, Scenario.I.withMap(own), secret = match.setup.secret)
        val a = Player().join(setup)
        a.play(3)
        val played = a.host.session!!.state.board; val mine = Maps.board(own)
        assertEquals(mine.width, played.width); assertEquals(mine.height, played.height)
        for (x in 0 until mine.width) for (y in 0 until mine.height) assertEquals(mine.at(Pos(x, y)), played.at(Pos(x, y)), "cell $x/$y")
        a.end()
    }
    private fun tc.engine.play.ViewState.told() = copy(rollsSettled = 0)

    @Test fun `an Undo says so, takes no answer and saves the match it goes back to`() {
        val a = Player().join(); a.play(12)
        val old = a.d; val undone = assertNotNull(old.undone())
        assertEquals("Undoing...", undone.busy); assertFalse(old.canUndo); assertNull(old.undone(), "only once"); assertFalse(undone.canUndo); assertFalse(undone.running)
        val n = a.host.session!!.answered.size
        a.swap(undone); a.next()
        assertTrue(undone.running)
        assertEquals(a.host.session!!.answered.size, MatchRecord.decode(a.saves.last()!!, data)!!.played.steps.size); assertTrue(a.host.session!!.answered.size < n)
        a.end()
    }

    @Test fun `a new start has other dice and the same warbands, and the seat can still be taken back`() {
        val a = Player().join(); a.play(12); val seed = a.host.session!!.seed; val names = a.d.state.models.map { it.def.id }
        a.swap(a.d.restarted()); assertNull(a.d.busy)
        val p = a.next(); assertTrue(p is Prompt.Deploy, "$p"); assertNotEquals(seed, a.host.session!!.seed); assertFalse(a.d.canUndo); assertEquals(names, a.d.state.models.map { it.def.id })
        a.play(5, p); val record = assertNotNull(a.saves.last()); val ticket = a.d.ticket; val seen = a.d.view; a.end()
        val b = Player().rejoin(record, ticket); b.next(); assertEquals(seen.told(), b.d.view.told()); b.end()
    }

    @Test fun `to concede ends the match with its result, on a line that stays open`() {
        val a = Player().join(); a.play(12)
        a.d.concede()
        val p = a.next()
        assertTrue(p is Prompt.GameOver, "$p"); assertTrue(p.summary.startsWith("The AI wins. You conceded."), p.summary)
        assertEquals(1, a.host.session!!.state.winner); assertNull(a.saves.last(), "nothing to go on with")
        a.swap(a.d.restarted()); assertTrue(a.next() is Prompt.Deploy, "Play again")
        a.end()
    }

    @Test fun `the pace reaches the host, and no match over a network offers Undo`() {
        val a = Player().join(); a.next()
        a.d.setPace(0.5, 500, false); a.d.paused = true; a.d.paused = false; a.d.query(tc.engine.play.Ask.pointWeapons()) {}
        val s = a.host.session!!; val until = System.nanoTime() + 5_000_000_000
        while (s.endPauseMs != 500 && System.nanoTime() < until) Thread.sleep(5)
        assertEquals(listOf<Any>(0.5, 500, false), listOf(s.pace, s.endPauseMs, s.diceAnimation))
        a.end()
        val (h, c) = LoopbackTransport.pair()
        SoloHost(data, h, match.setup, {}) { it.start() }
        val got = LinkedBlockingQueue<RemoteSession>(); RemoteSession.join(data, c, "x", match.mine) { got += it }
        val d = assertNotNull(got.poll(20, TimeUnit.SECONDS)); assertNull(d.restarted()); assertFalse(d.canUndo); d.stop()
    }
}
