package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * RULES-32, Moving While Within 1" of Enemies (Rulebook V1.1 p.17): a model that starts within 1" of enemies may Move or Dash if it stays within 1" of every one of
 * them for the whole move; else it Retreats. Only a Charge brings it within 1" of another enemy.
 */
class EngagedMoveTest {
    private val data = TestShared.data
    private val log = ArrayList<String>()

    private fun game(vararg ms: Triple<Int, String, Pos>, b: Board = Board.open(24, 20)): GameState {
        log.clear()
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, at) -> ModelState(i, side, i, data.model(id), at) }, 5, TestShared.cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun t(side: Int, id: String, x: Int, y: Int) = Triple(side, id, Pos(x, y))
    private fun GameState.moves() = legalActions().filterIsInstance<Action.Move>().map { it.to }.toSet()
    private fun GameState.dashes() = legalActions().filterIsInstance<Action.Dash>().map { it.to }.toSet()

    @Test fun `it walks round its enemy, never leaving it, with no free strike (Rulebook p17)`() {
        val g = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10)); val m = g.models[0]; val e = g.models[1]
        val moves = g.moves()
        assertTrue(Pos(11, 10) in moves, "the far side of the enemy: $moves")
        assertTrue(moves.all { g.touch(it, m, e) })
        for (to in moves) for (c in g.movePlan(m, to)!!.cells) assertTrue(g.touch(c, m, e), "to $to by $c")
        assertTrue(g.legalActions().any { it is Action.Retreat }, "a Retreat stays open")
        g.apply(Action.Move(Pos(11, 10)), ScriptedRng(emptyList()))
        assertEquals(Pos(11, 10), m.pos); assertTrue(g.near(m, e)); assertTrue(g.act.movedOrCharged)
        assertTrue(g.legalActions().any { it is Action.Fight }); assertTrue(g.legalActions().none { it is Action.Retreat })
    }

    @Test fun `between two enemies it stays within 1 inch of both (Rulebook p17)`() {
        val g = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10), t(1, "azeb-skirmisher", 9, 12)); val m = g.models[0]
        assertEquals(2, g.engagers(m).size)
        val moves = g.moves()
        assertTrue(moves.isNotEmpty() && moves.all { c -> g.touch(c, m, g.models[1]) && g.touch(c, m, g.models[2]) }, "$moves")
        val one = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10)).moves()
        assertTrue(moves.size < one.size, "fewer than beside one: $moves of $one")
    }

    @Test fun `it does not come within 1 inch of a third model, and a Down enemy counts as one it stays with`() {
        val g = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10), t(1, "azeb-skirmisher", 12, 10)); val m = g.models[0]
        assertEquals(listOf(1), g.engagers(m).map { it.id })
        assertTrue(g.moves().isNotEmpty() && g.moves().none { g.touch(it, m, g.models[2]) })
        assertFalse(Pos(11, 10) in g.moves(), "between the two: only a Charge goes there")
        g.models[1].status = Status.DOWN
        assertTrue(g.moves().isNotEmpty() && g.moves().all { g.touch(it, m, g.models[1]) })
    }

    @Test fun `a Dash keeps the same rule after its Risky Success Roll, and leaves the Move open`() {
        val g = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10)); val m = g.models[0]
        assertEquals(g.moves(), g.dashes())
        g.apply(Action.Dash(Pos(10, 9)), ScriptedRng(listOf(6, 6)))
        assertEquals(Pos(10, 9), m.pos); assertTrue(g.moves().isNotEmpty(), "the Move is still to come")
        val failed = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10))
        failed.apply(Action.Dash(Pos(10, 9)), ScriptedRng(listOf(1, 1)))
        assertEquals(Pos(9, 10), failed.models[0].pos); assertTrue(failed.act.ended)
    }

    @Test fun `an exact point is legal only beside the enemy, with ghosts and in the range the screen shows`() {
        val g = game(t(0, "janissary", 9, 10), t(1, "azeb-skirmisher", 10, 10)); val m = g.models[0]; val e = g.models[1]
        val f = g.reachField(m, m.at, g.moveBudgetH(), MoveMode.MOVE)
        assertTrue(f.points().isNotEmpty())
        for (p in f.points().keys) assertTrue(Geometry.edgeDistance(p, g.rad(m), 0.0, e.at, g.rad(e), 0.0) <= 1 + Geometry.EPS && g.pointMoveLegal(m, Action.Move(p.cell, p)), "$p")
        val far = Pt(1200, 1050); val top = Pt(1050, 925)
        assertTrue(g.pointMoveLegal(m, Action.Move(far.cell, far, listOf(top)))); assertTrue(g.pointMoveLegal(m, Action.Dash(far.cell, far, listOf(top))))
        val away = Pt.centreOf(Pos(6, 10))
        assertFalse(g.pointMoveLegal(m, Action.Move(away.cell, away))); assertFalse(g.pointMoveLegal(m, Action.Dash(away.cell, away)))
        assertFalse(g.pointMoveLegal(m, Action.Move(far.cell, far, listOf(away))), "not by way of a point that leaves the enemy")
        g.apply(Action.Move(far.cell, far, listOf(top)), ScriptedRng(emptyList()))
        assertEquals(far, m.at)
    }

    @Test fun `a FLYING model stays beside its enemy and flies past no other (Rulebook p17)`() {
        val g = game(t(0, "pit-locust", 9, 10), t(1, "azeb-skirmisher", 10, 10), t(1, "azeb-skirmisher", 10, 14)); val m = g.models[0]
        assertTrue(g.isFlying(m)); assertEquals(1, g.engagers(m).size)
        assertTrue(g.moves().isNotEmpty())
        for (to in g.moves()) { assertTrue(g.touch(to, m, g.models[1])); assertTrue(g.board.lineFrom(m.pos, to).none { g.touch(it, m, g.models[2]) }, "$to") }
    }

    /** SCENARIOS-21: found on the Canal Docks: the AI looked for the Dash among its Moves' routes and stopped the game. */
    @Test fun `a Dash that jumps a gap beside an enemy that does not hold it has a route, for the AI too (Rulebook p17, p20)`() {
        val b = Board(12, 12, List(144) { Terrain.OPEN }, List(144) { if (it % 12 in 5..7 && it != 8 * 12 + 6) 0 else 9 })
        val g = game(t(0, "anchorite-shrine+anchorite-armoury+grand-anchorite", 4, 7), t(1, "azeb-skirmisher", 6, 8), b = b); val m = g.models[0]
        assertFalse(g.held(m))
        val only = g.dashes().filter { it !in g.allMovePlans(m) }
        assertTrue(only.isNotEmpty(), "a cell only the Dash reaches: ${g.dashes()}")
        for (c in only) assertEquals(c, g.movePlanH(m, c, budget = g.dashBudgetH(), dash = true)!!.cells.last())
        HeuristicAi(Personality.BALANCED).pickAction(g, only.map { Action.Dash(it) } + Action.End, SeededRng(1))
    }

    @Test fun `one its enemies do not hold may walk away or stay, but a Dash leaves nobody`() {
        val g = game(t(0, "anchorite-shrine+anchorite-armoury+grand-anchorite", 9, 10), t(1, "azeb-skirmisher", 11, 10)); val m = g.models[0]; val e = g.models[1]
        assertTrue(g.near(m, e)); assertFalse(g.held(m))
        val (by, away) = g.moves().partition { g.touch(it, m, e) }
        assertTrue(by.isNotEmpty() && away.isNotEmpty(), "beside it $by, away $away")
        for (to in g.moves()) { val plan = assertNotNull(g.movePlan(m, to), "$to"); assertEquals(to, plan.cells.last()); assertEquals(1, plan.cells.map { g.touch(it, m, e) }.toSet().size, "one way or the other: $to") }
        assertTrue(g.dashes().isNotEmpty() && g.dashes().all { g.touch(it, m, e) })
        val p = Pt.centreOf(away.maxBy { cheb(it, e.pos) })
        assertTrue(g.pointMoveLegal(m, Action.Move(p.cell, p))); assertFalse(g.pointMoveLegal(m, Action.Dash(p.cell, p)))
        assertNull(g.reachField(m, m.at, g.dashBudgetH(), MoveMode.DASH).costAt(p))
    }
}
