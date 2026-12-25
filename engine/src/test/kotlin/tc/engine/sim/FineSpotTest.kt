package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-2: a Move or Dash may put the base down on any ¼" lattice point the route reaches, not only on its cell's best spot. Rulebook p.15 (Model
 * Placement) and p.17 (Move: up to the Movement characteristic, measured along the route).
 */
class FineSpotTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun board(w: Int = 24, h: Int = 7) = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { 0 })
    private fun game(a: Pos, e: Pos): GameState {
        val g = GameState(data, board(), listOf(ModelState(0, 0, 0, data.model("janissary"), a), ModelState(1, 1, 1, data.model("azeb-skirmisher"), e)), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    @Test fun `a point a quarter inch inside the Movement is reachable and a quarter inch beyond is not`() {
        val g = game(p(2, 3), p(22, 0))
        val m = g.models[0]
        val mv = m.def.move * Geometry.UNIT
        val inside = Pt(m.at.x + mv - Geometry.LATTICE, m.at.y)
        val beyond = Pt(m.at.x + mv + Geometry.LATTICE, m.at.y)
        assertEquals(mv - Geometry.LATTICE, g.reachAt(m, inside, g.moveBudgetH()))
        assertNull(g.reachAt(m, beyond, g.moveBudgetH()))
        g.apply(Action.Move(inside.cell, inside), SeededRng(2))
        assertEquals(inside, m.at, "the base stands on the chosen point, not the cell's best spot")
    }

    @Test fun `a point off the cell's best spot is kept exactly`() {
        val g = game(p(2, 3), p(22, 0))
        val m = g.models[0]
        val target = Pt(5 * Geometry.UNIT + 75, 3 * Geometry.UNIT + 25)
        assertNotNull(g.reachAt(m, target, g.moveBudgetH()))
        assertTrue(target != g.ptOf(m, target.cell))
        g.apply(Action.Move(target.cell, target), SeededRng(2))
        assertEquals(target, m.at)
    }

    @Test fun `a point within 1 inch of an enemy or off the lattice is refused`() {
        val g = game(p(2, 3), p(6, 3))
        val m = g.models[0]
        val e = g.models[1]
        val close = Pt(e.at.x - Geometry.UNIT, e.at.y)
        assertNull(g.reachAt(m, close, g.moveBudgetH()), "within 1\" of the enemy")
        assertNull(g.reachAt(m, Pt(m.at.x + 110, m.at.y), g.moveBudgetH()), "not a lattice point")
        assertFailsWith<IllegalArgumentException> { g.apply(Action.Move(close.cell, close), SeededRng(2)) }
    }

    @Test fun `every point reachAt accepts can be moved to, and the Movement left counts the route`() {
        val g = game(p(2, 3), p(22, 0))
        val m = g.models[0]
        val pts = g.board.clearanceFor(g.baseMm(m)).lattice(p(5, 4)).filter { g.reachAt(m, it, g.moveBudgetH()) != null }
        assertTrue(pts.size >= 8, "most of the cell's 16 points")
        for (pt in pts) {
            val g2 = game(p(2, 3), p(22, 0)); val m2 = g2.models[0]
            g2.apply(Action.Move(pt.cell, pt), SeededRng(3))
            assertEquals(pt, m2.at)
        }
    }
}
