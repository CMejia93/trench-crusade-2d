package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.Command
import tc.engine.sim.InjurySpend
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-269: a Slavemaster's Command (Court p.9) is answered with the prompt of any other ACTION, the Yoke Fiend acting ([Prompt.PickAction.command]). */
class CommandSessionTest {
    private val asked = LinkedBlockingQueue<Prompt>()
    private lateinit var s: InteractiveSession
    private fun open(kit: String = "") {
        play(InteractiveSession(TestShared.data, Warband("me", listOf("sorcerer+slavemaster", "yoke-fiend$kit")), Warband("ai", listOf("janissary", "azeb-skirmisher")),
            Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 5L, 0, manualDeploy = false, blessingPrompts = true).noPause())
    }
    private fun play(n: InteractiveSession) { s = n; asked.clear(); s.endPauseMs = 0; s.state.models.first { it.side == 0 }.sin = 3; s.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) asked.put(p) }; s.start() }
    @AfterTest fun stop() { if (::s.isInitialized) s.stop() }

    /** The next choice of a model or an ACTION; the questions before it are answered. */
    private fun next(): Prompt {
        while (true) when (val p = assertNotNull(asked.poll(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")) {
            is Prompt.GoFirst -> s.goFirst(true)
            is Prompt.SpendOnTest -> s.spendOnTest(0)
            is Prompt.SpendOnAttack -> s.spendOnAttack(0)
            is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
            is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
            is Prompt.MortalSuffering -> s.mortalSuffering(false)
            else -> return p
        }
    }
    private val fiend get() = s.state.models[1]
    private fun act() = next().let { it as? Prompt.PickAction ?: error("$it") }
    /** Activates the caster, with the first enemy in sight of the Fiend, [at] cells from it or more, and orders [cmd]. */
    private fun order(cmd: String, at: Int? = null): Prompt.PickAction {
        val m = next() as Prompt.PickModel
        // the nearest spot in sight: the zone trench the Fiend stands in hides some
        if (at != null) { val foe = s.state.models.first { it.side == 1 }; (at..12).first { d -> foe.pos = Pos(fiend.pos.x + d, fiend.pos.y); s.state.sees(fiend, foe) } }
        s.chooseModel(m.candidates.first { it.id == 0 })
        val p = act(); assertNull(p.command)
        val mine = p.casts.filter { it.action.spell == "slavemaster" }
        assertTrue(mine.size <= 4 && mine.all { ':' !in it.action.cmd }, "${mine.map { it.action }}")
        s.act(assertNotNull(mine.firstOrNull { it.action.cmd == cmd }, "$cmd: ${mine.map { it.action.cmd }}, the Fiend at ${fiend.pos}, ${s.state.models.map { "${it.def.id} ${it.pos}" }}").action)
        return act()
    }

    @Test fun `the Yoke Fiend moves in two steps through a ghost and the caster goes on (Court p9)`() {
        open(); val one = order("move"); val from = fiend.pos
        assertEquals(Command.MOVE, one.command); assertEquals("Slavemaster", one.commandRule); assertEquals(1, one.active.id)
        assertTrue(one.casts.isEmpty() && one.dashCells.isEmpty() && one.charges.isEmpty() && one.retreatCells.isEmpty() && one.blockedCasts.isEmpty() && one.ranges.isEmpty())
        val at = one.active.at; val dx = if (from.x > 18) -100 else 100
        val path = assertNotNull(s.pathPreview(listOf(Pt(at.x + dx, at.y), Pt(at.x + dx, at.y + 100))))
        s.act(assertNotNull(path.action))
        val two = act()
        assertEquals(Command.MOVE, two.command); assertNotEquals(from, fiend.pos); assertTrue(two.moveBudget in 1 until one.moveBudget)
        s.act(Action.Move(two.moveCells.first()))
        var p = act(); if (p.command != null) { s.endActivation(); p = act() }
        assertNull(p.command); assertEquals(0, p.active.id); assertFalse(fiend.activated, "it can still be Activated this Turn")
    }

    @Test fun `Undo steps back through the choices of the Fiend and then the cast`() {
        open(); val one = order("move"); val from = fiend.pos
        s.act(Action.Move(one.moveCells.first { kotlin.math.abs(it.x - from.x) + kotlin.math.abs(it.y - from.y) == 1 })); act()
        play(assertNotNull(s.undone())); val back = act()
        assertEquals(Command.MOVE, back.command); assertEquals(from, fiend.pos); assertEquals(one.moveCells, back.moveCells); assertEquals(2, s.state.models[0].sin)
        play(assertNotNull(s.undone())); val cast = act()
        assertNull(cast.command); assertEquals(0, cast.active.id); assertEquals(3, s.state.models[0].sin); assertTrue(cast.casts.any { it.action.cmd == "move" })
    }

    @Test fun `a commanded Fight and Shoot offer their targets with the odds, and Done closes the order only`() {
        open(); val f = order("fight", 1)
        assertEquals(Command.FIGHT, f.command); assertTrue(f.fights.isNotEmpty() && f.fights.all { it.stats != null } && f.moveCells.isEmpty() && f.shoots.isEmpty())
        s.act(f.fights.first().action); var p = act(); if (p.command != null) { s.endActivation(); p = act() }
        assertNull(p.command); assertEquals(0, p.active.id); s.stop()
        open("+pistol"); val shot = order("shoot", 3)
        assertEquals(Command.SHOOT, shot.command); assertTrue(shot.shoots.isNotEmpty() && shot.ranges.isNotEmpty() && shot.fights.isEmpty() && shot.moveCells.isEmpty())
        s.endActivation(); p = act()
        assertNull(p.command); assertEquals(0, p.active.id); assertEquals(2, s.state.models[0].sin); assertFalse(fiend.activated)
    }
}
