package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MovementTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun board(w: Int = 24, h: Int = 5, terrain: Map<Pos, Terrain> = emptyMap(), heights: Map<Pos, Int> = emptyMap()) =
        Board(w, h, List(w * h) { terrain[p(it % w, it / w)] ?: Terrain.OPEN }, List(w * h) { heights[p(it % w, it / w)] ?: 0 })
    private fun game(b: Board, a: Pair<String, Pos>, e: Pair<String, Pos>, multi: Boolean = false): GameState {
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model(a.first), a.second), ModelState(1, 1, 1, data.model(e.first), e.second)), 5, cache, scenario = Scenario.SKIRMISH)
        if (multi) g.multiStepSide = 0
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    @Test fun `flying models cross walls and rough ground in a straight line`() {
        val terr = (0..4).associate { y -> p(5, y) to Terrain.WALL } + (6..8).flatMap { x -> (0..4).map { y -> p(x, y) to Terrain.DIFFICULT } }
        val g = game(board(terrain = terr), "pit-locust" to p(2, 2), "azeb-skirmisher" to p(23, 0))
        val m = g.models[0]
        assertTrue(p(10, 2) in g.moveCells(m, m.def.move))               // 8" over a wall and difficult ground
        val plan = g.movePlan(m, p(10, 2))!!
        assertEquals(8, plan.cost)
        assertTrue(g.planHazards(m, plan).isEmpty())
        g.apply(Action.Move(p(10, 2)), SeededRng(2))
        assertEquals(p(10, 2), m.pos)
        // a ground model could not
        val g2 = game(board(terrain = terr), "janissary" to p(2, 2), "azeb-skirmisher" to p(23, 0))
        assertFalse(p(10, 2) in g2.moveCells(g2.models[0], 8))
    }

    @Test fun `flying models take no climbing risk and no fall injury`() {
        val hts = (5..8).flatMap { x -> (0..4).map { y -> p(x, y) to 6 } }.toMap()
        val g = game(board(heights = hts), "pit-locust" to p(2, 2), "azeb-skirmisher" to p(23, 0))
        val m = g.models[0]
        g.apply(Action.Move(p(7, 2)), SeededRng(2))
        assertEquals(p(7, 2), m.pos); assertEquals(Status.ACTIVE, m.status); assertFalse(g.act.ended)
    }

    @Test fun `a flying charge goes straight over difficult ground`() {
        val terr = (6..9).flatMap { x -> (0..4).map { y -> p(x, y) to Terrain.DIFFICULT } }.toMap()
        val g = game(board(terrain = terr), "pit-locust" to p(2, 2), "azeb-skirmisher" to p(12, 2))
        val plan = g.chargePlan(g.models[0], g.models[1])
        assertNotNull(plan)
        assertEquals(9, plan.cost)                                         // 10" away, ends touching
        assertTrue(cheb(plan.cells.last(), p(12, 2)) <= 1)
    }

    @Test fun `a move can be split into steps until the movement is spent, and another action closes it`() {
        val g = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(20, 2), multi = true)
        val m = g.models[0]
        val mv = m.def.move
        assertEquals(mv, g.moveBudget())
        g.apply(Action.Move(p(4, 2)), SeededRng(2))
        assertEquals(mv - 2, g.moveBudget())
        assertTrue(g.legalActions().any { it is Action.Move })
        assertFalse(g.legalActions().any { it is Action.Charge })         // a Move and a Charge exclude each other
        assertTrue(g.legalActions().none { it is Action.Move && Math.max(Math.abs(it.to.x - 4), Math.abs(it.to.y - 2)) > mv - 2 })
        g.apply(Action.Move(p(4 + (mv - 2), 2)), SeededRng(2))
        assertEquals(0, g.moveBudget())
        assertTrue(g.legalActions().none { it is Action.Move })
    }

    @Test fun `any other action ends the open move`() {
        val g = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(10, 2), multi = true)
        g.apply(Action.Move(p(3, 2)), SeededRng(2))
        assertTrue(g.legalActions().any { it is Action.Move })
        val shoot = g.legalActions().filterIsInstance<Action.Shoot>().first()
        g.apply(shoot, SeededRng(5))
        assertEquals(0, g.moveBudget())
        assertTrue(g.legalActions().none { it is Action.Move })
    }

    @Test fun `without multi-step a move still uses all the movement at once`() {
        val g = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(20, 2), multi = false)
        g.apply(Action.Move(p(4, 2)), SeededRng(2))
        assertTrue(g.legalActions().none { it is Action.Move })
    }

    @Test fun `dash first and then charge is allowed, and the dash has its own movement`() {
        val g = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(14, 2), multi = true)
        val m = g.models[0]
        g.apply(Action.Dash(p(2 + m.def.move, 2)), ScriptedRng(listOf(6, 5)))
        assertFalse(g.act.ended)
        assertEquals(p(2 + m.def.move, 2), m.pos)
        assertTrue(g.legalActions().any { it is Action.Charge })
        // dash steps are split too
        val g2 = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(23, 4), multi = true)
        g2.apply(Action.Dash(p(4, 2)), ScriptedRng(listOf(6, 5)))
        assertEquals(g2.models[0].def.move - 2, g2.dashBudget())
        assertTrue(g2.legalActions().any { it is Action.Dash })
    }

    @Test fun `charge chance follows the distance needed`() {
        val g = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(2 + 12, 2))
        val m = g.models[0]
        val plan = g.chargePlan(m, g.models[1])!!                          // 12 cells apart: 10" brings the bases within 1" (p.18), 11" into contact
        assertEquals(10, plan.need); assertEquals(11, plan.cost)
        val need = plan.need - m.def.move
        assertEquals(if (need <= 1) 1.0 else if (need > 6) 0.0 else (7 - need) / 6.0, g.chargeChance(m, plan), 1e-9)
    }

    @Test fun `no charge without sight or beyond 12 inches`() {
        val wall = (0..4).associate { y -> p(6, y) to Terrain.WALL }
        val g = game(board(terrain = wall), "janissary" to p(2, 2), "azeb-skirmisher" to p(10, 2))
        assertTrue(g.legalActions().none { it is Action.Charge })
        val g2 = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(16, 2))
        assertTrue(g2.legalActions().none { it is Action.Charge })
    }

    @Test fun `a straight move stays on its row and a diagonal one stays diagonal`() {
        val g = game(board(w = 24, h = 9), "janissary" to p(2, 4), "azeb-skirmisher" to p(23, 0))
        val m = g.models[0]
        val row = g.movePlan(m, p(6, 4))!!
        assertTrue(row.cells.all { it.y == 4 }, row.cells.toString())
        val col = g.movePlan(m, p(2, 7))!!
        assertTrue(col.cells.all { it.x == 2 }, col.cells.toString())
        val diag = g.movePlan(m, p(5, 7))!!
        assertEquals(listOf(p(3, 5), p(4, 6), p(5, 7)), diag.cells)
        val bend = g.movePlan(m, p(7, 6))!!                      // 5 across, 2 down: no wandering above the start row
        assertTrue(bend.cells.all { it.y in 4..6 }, bend.cells.toString())
    }

    @Test fun `switching between move and dash ends the one that was left`() {
        val g = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(23, 0), multi = true)
        val m = g.models[0]
        g.apply(Action.Move(p(4, 2)), SeededRng(2))
        assertTrue(g.moveBudget() > 0)
        g.apply(Action.Dash(p(6, 2)), ScriptedRng(List(12) { 6 }))
        if (!g.act.ended) {
            assertEquals(0, g.moveBudget())                       // the Move's leftover is gone
            assertTrue(g.dashBudget() > 0)
            g.apply(Action.Dash(p(8, 2)), SeededRng(2))           // a second Dash step is still fine
        }
        val g2 = game(board(), "janissary" to p(2, 2), "azeb-skirmisher" to p(23, 0), multi = true)
        g2.apply(Action.Dash(p(4, 2)), ScriptedRng(List(12) { 6 }))
        if (!g2.act.ended) {
            assertTrue(g2.dashBudget() > 0)
            g2.apply(Action.Move(p(5, 2)), SeededRng(2))
            assertEquals(0, g2.dashBudget())                      // the Dash's leftover is gone after a Move
            assertTrue(g2.legalActions().none { it is Action.Dash })
        }
    }

    @Test fun `a risky dash and a climb report their chances`() {
        val g = game(board(heights = mapOf(p(4, 2) to 3)), "janissary" to p(2, 2), "azeb-skirmisher" to p(23, 0))
        val m = g.models[0]
        val dash = g.movePlan(m, p(3, 2))!!
        val tests = g.routeTests(m, dash, dash = true)
        assertEquals(1, tests.size)
        assertEquals(tc.engine.dice.SuccessRoll.passChance(g.dashDice(m)).toDouble(), tests[0].second, 1e-9)
        assertTrue(tests[0].second in 0.5..0.95)
        val plain = g.routeTests(m, dash, dash = false)
        assertTrue(plain.isEmpty())
        val climb = g.movePlan(m, p(4, 2))
        if (climb != null) assertTrue(g.routeTests(m, climb, dash = false).any { it.first == "RISKY CLIMB" })
    }
}
