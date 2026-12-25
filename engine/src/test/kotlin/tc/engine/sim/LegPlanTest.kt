package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** MOVE-18: the ruler, the preview and the walk of a drag to an exact point use one route ([legPlan]). */
class LegPlanTest {
    private val data = TestShared.data
    private val top = Pos(4, 4)

    /** Ground, a 1" terrace beside it (x 4 and up, y 3 and less) and a 2" top (x 4 and up, y 4 and up): from (3, 3) the top is a Climb across the corner, or two steps by the terrace. */
    private fun game(at: Pt): GameState {
        val w = 12; val h = 10
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> if (i % w < 4) 0 else if (i / w < 4) 1 else 2 })
        val models = listOf(ModelState(0, 0, 0, data.model("janissary"), at.cell), ModelState(1, 1, 0, data.model("azeb-skirmisher"), Pos(w - 1, h - 1)))
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        models[0].at = at
        return g
    }

    @Test fun `p19 two low steps on a straight run are Open ground for the ruler, the preview and the walk`() {
        val start = Pt(325, 375)
        val g = game(start); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, top))
        assertEquals(1, g.planHazards(m, plan).size, "the route to the middle of the cell Climbs across the corner: ${plan.cells}")
        var stepped = 0; var climbed = 0
        for (q in g.board.clearanceFor(g.baseMm(m)).lattice(top)) {
            val cost = g.reachAt(m, q, 600) ?: continue
            val leg = assertNotNull(g.legPlan(m, q, g.movePlanH(m, top, budget = 600 + ROUTE_MARGIN)))
            val climbs = g.planHazards(m, leg).isNotEmpty()
            if (climbs) { climbed++; assertTrue(cost >= 200, "$q: a 2\" Climb costs at least 2\", not $cost") }
            else { stepped++; assertEquals(Math.round(start.distTo(q) * 100).toInt(), cost, "$q: straight there"); assertEquals(listOf(start, q), g.legLine(m, q, leg)) }
            for (seed in 1L..6L) {
                val s = game(start)
                s.apply(Action.Move(top, q), SeededRng(seed))
                assertEquals(climbs, s.log!!.any { "RISKY CLIMB" in it }, "$q, seed $seed: the walk rolls when the preview says so: ${s.log}")
                if (!climbs) assertEquals(q, s.models[0].at, "seed $seed")
            }
        }
        assertTrue(stepped > 0, "no point is reached by the terrace")
        assertTrue(climbed > 0, "no point is reached by the Climb")
    }
}
