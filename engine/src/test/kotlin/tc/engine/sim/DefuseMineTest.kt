package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SIM-40, Defuse Mine (Prussia V1.1 p.29; the same text for the Sultanate Sapper, Sultanate p.14): "When you move a Combat Engineer into contact with a
 * Marker or terrain piece with the MINED Keyword, you can say the Combat Engineer will halt and try to defuse the mine. If you do so, take a Risky
 * Success Roll". The Engineer has NEGATE MINED (p.30; Rulebook p.26), so walking past is safe; a failed Risky roll ends the Activation (Rulebook p.9).
 */
class DefuseMineTest {
    private val data = TestShared.data
    private val log = ArrayList<String>()

    /** Answers every question about a mine with [yes] and notes what it was asked. */
    private class Asker(val yes: Boolean) : BloodChooser by NoChoice {
        val own = ArrayList<Boolean>(); val lefts = ArrayList<Int>()
        override fun defuseMine(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean { own += ownMine; lefts += left; return yes }
    }

    /** Open ground; the Engineer (model 0) stands at 3,5 and is Activated. The mine at 8,6 is touched from 7,5 to 9,5. */
    private fun game(chooser: BloodChooser = NoChoice, setter: Int = 1, friend: Pos? = null): GameState {
        log.clear()
        val ms = listOfNotNull(ModelState(0, 0, 0, data.model("combat-engineer"), Pos(3, 5)), ModelState(1, 1, 0, data.model("yeoman"), Pos(38, 1)),
            friend?.let { ModelState(2, 0, 1, data.model("yeoman"), it) })
        val g = GameState(data, Board(40, 11, List(40 * 11) { Terrain.OPEN }), ms, 5, TestShared.cache, log)
        g.choosers[0] = chooser; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.mines += GameState.Mine(setOf(Pos(8, 6)), setter)
        return g
    }
    private val none get() = ScriptedRng(emptyList())

    @Test fun `declining walks past the mine with no roll (Prussia p29, NEGATE MINED p30)`() {
        val ask = Asker(false); val g = game(ask)
        g.apply(Action.Move(Pos(9, 5)), none)
        assertEquals(Pos(9, 5), g.models[0].pos, log.toString())
        assertEquals(1, g.mines.size); assertFalse(g.act.ended); assertEquals(0, g.models[0].blood)
        assertEquals(listOf(false), ask.own, "asked once, as it moves into contact: not again for each step beside the mine")
        assertEquals(listOf(200), ask.lefts, "2 inches of the route left")
    }

    @Test fun `a success removes the mine and the move ends there, not the Activation (Prussia p29)`() {
        val g = game(Asker(true)); g.multiStepSide = 0
        g.apply(Action.Move(Pos(8, 5)), ScriptedRng(listOf(6, 6)))
        assertEquals(Pos(7, 5), g.models[0].pos, log.toString())
        assertEquals(0, g.mines.size); assertFalse(g.act.ended, log.toString())
        assertFalse(g.act.moveOpen, "it halted: the inch it had left of this Move is gone")
        val open = g.legalActions()
        assertTrue(open.none { it is Action.Move } && open.any { it is Action.Dash }, "its other ACTIONs are still open: $open")
    }

    @Test fun `the way to the mine is shown before the question, and the move's inches add up (Prussia p29, APP-192)`() {
        val motions = ArrayList<Motion.Travel>(); var shownWhenAsked = emptyList<Motion.Travel>()
        val decline = object : BloodChooser by NoChoice {
            override fun defuseMine(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean { shownWhenAsked = motions.toList(); return false }
        }
        val g = game(decline); g.motion = { if (it is Motion.Travel) motions += it }
        g.apply(Action.Move(Pos(9, 5)), none)
        val first = shownWhenAsked.single()
        assertTrue(first.part); assertEquals(Pos(3, 5), first.path.first()); assertEquals(Pos(7, 5), first.path.last())
        assertEquals(2, motions.size); assertFalse(motions[1].part)
        assertEquals((3..9).map { Pos(it, 5) }, motions[0].path + motions[1].path.drop(1))
        assertEquals(motions[0].pts.last(), motions[1].pts.first())
        assertEquals(600, motions.sumOf { t -> t.pts.zipWithNext().sumOf { (a, b) -> Math.round(a.distTo(b) * Geometry.UNIT).toInt() } })
    }

    @Test fun `halting in a Dash ends that Dash only (Prussia p29)`() {
        val g = game(Asker(true)); g.multiStepSide = 0
        g.apply(Action.Dash(Pos(8, 5)), ScriptedRng(listOf(6, 6, 6, 6)))
        assertEquals(Pos(7, 5), g.models[0].pos, log.toString())
        assertFalse(g.act.dashOpen); assertFalse(g.act.ended)
        assertTrue(g.legalActions().any { it is Action.Move })
    }

    @Test fun `halting at the end of a leg ends a move through ghosts (Prussia p29)`() {
        val g = game(Asker(true))
        g.apply(Action.Move(Pos(9, 5), Pt.centreOf(Pos(9, 5)), listOf(Pt.centreOf(Pos(7, 5)))), ScriptedRng(listOf(6, 6)))
        assertEquals(Pos(7, 5), g.models[0].pos, log.toString()); assertEquals(0, g.mines.size); assertFalse(g.act.ended)
    }

    @Test fun `a failure leaves the mine and ends the Activation (Prussia p29, Rulebook p9)`() {
        val g = game(Asker(true))
        g.apply(Action.Move(Pos(9, 5)), ScriptedRng(listOf(1, 1)))
        assertEquals(Pos(7, 5), g.models[0].pos, log.toString())
        assertEquals(1, g.mines.size); assertTrue(g.act.ended); assertEquals(EndReason.RISKY_FAILED, g.act.endReason)
        assertEquals(0, g.models[0].blood, "NEGATE MINED: it does not detonate")
    }

    @Test fun `a forced move past a mine takes no roll and asks nothing (Prussia p29, when you move)`() {
        val ask = Asker(true); val g = game(ask)
        g.forcedPath(g.models[0], (4..10).map { Pos(it, 5) }, by = 1, none)
        assertEquals(Pos(10, 5), g.models[0].pos, log.toString())
        assertEquals(1, g.mines.size); assertEquals(0, ask.own.size); assertFalse(g.act.ended)
    }

    @Test fun `its own mine is a mine like any other (Prussia p29)`() {
        val keep = Asker(false); val kept = game(keep, setter = 0)
        kept.apply(Action.Move(Pos(9, 5)), none)
        assertEquals(listOf(true), keep.own); assertEquals(1, kept.mines.size, "no free removal"); assertEquals(Pos(9, 5), kept.models[0].pos)
        val gone = game(Asker(true), setter = 0)
        gone.apply(Action.Move(Pos(9, 5)), ScriptedRng(listOf(6, 6)))
        assertEquals(0, gone.mines.size); assertEquals(Pos(7, 5), gone.models[0].pos)
    }

    @Test fun `a move that starts beside a mine does not move into contact with it (Prussia p29)`() {
        val ask = Asker(true); val g = game(ask); g.models[0].pos = Pos(7, 5)
        g.apply(Action.Move(Pos(11, 5)), none)
        assertEquals(Pos(11, 5), g.models[0].pos, log.toString()); assertEquals(0, ask.own.size)
    }

    @Test fun `the automatic choice halts for a friend near the mine or at the end of the move, never at its own mine`() {
        fun after(to: Pos, setter: Int = 1, friend: Pos? = null): Pos { val g = game(setter = setter, friend = friend); g.apply(Action.Move(to), ScriptedRng(listOf(6, 6))); return g.models[0].pos }
        assertEquals(Pos(9, 5), after(Pos(9, 5)), "nobody near, 2 inches left: it walks past")
        assertEquals(Pos(7, 5), after(Pos(8, 5)), "1 inch left")
        assertEquals(Pos(7, 5), after(Pos(9, 5), friend = Pos(8, 1)), "a friend 5 inches from the mine")
        assertEquals(Pos(9, 5), after(Pos(9, 5), friend = Pos(20, 6)), "a friend 12 inches from it")
        assertEquals(Pos(8, 5), after(Pos(8, 5), setter = 0, friend = Pos(8, 1)), "its own mine stays")
    }

    @Test fun `the automatic choice leaves a mine a friend set, and a person may still defuse it (SIM-43, Prussia p29)`() {
        val g = game(setter = 2, friend = Pos(8, 1))
        assertEquals(emptyList(), g.routeTests(g.models[0], g.movePlan(g.models[0], Pos(8, 5))!!, false), "the preview agrees")
        g.apply(Action.Move(Pos(8, 5)), none)
        assertEquals(Pos(8, 5), g.models[0].pos, log.toString()); assertEquals(1, g.mines.size)
        val ask = Asker(true); val person = game(ask, setter = 2, friend = Pos(8, 1))
        person.apply(Action.Move(Pos(8, 5)), ScriptedRng(listOf(6, 6)))
        assertEquals(listOf(false), ask.own, "the Engineer did not set it itself"); assertEquals(0, person.mines.size)
    }

    @Test fun `the route preview shows the roll only where the move will halt for it (Prussia p29)`() {
        fun tests(chooser: BloodChooser, to: Pos): List<String> { val g = game(chooser); return g.routeTests(g.models[0], g.movePlan(g.models[0], to)!!, false).map { it.first } }
        assertEquals(listOf("DEFUSE MINE"), tests(NoChoice, Pos(8, 5)))
        assertEquals(emptyList(), tests(NoChoice, Pos(9, 5)))
        val player = object : BloodChooser by NoChoice { override fun expectsDefuse(g: GameState, m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int) = false }
        assertEquals(emptyList(), tests(player, Pos(8, 5)), "the player has not been asked yet")
    }
}
