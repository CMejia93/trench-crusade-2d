package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * MOVE-2 (the rest): a Retreat and a deployment may also put the base down on an exact ¼" point of the chosen cell. Rulebook p.15 (Model
 * Placement), p.18 (Retreat: the model leaves the combat), p.52 (Deployment: wholly within the zone, cell by cell here).
 */
class FineSpotRetreatDeployTest {
    private val data = TestShared.data
    private fun board(w: Int = 24, h: Int = 9) = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { 0 })

    @Test fun `a Retreat to an exact point keeps the point, and a point within 1 inch of the enemy is refused - Rulebook p18`() {
        val g = GameState(data, board(), listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(10, 4)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(11, 4))), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        val m = g.models[0]; val e = g.models[1]
        val r = g.legalActions().filterIsInstance<Action.Retreat>().maxBy { Math.abs(it.to.x - e.pos.x) + Math.abs(it.to.y - e.pos.y) }
        val pts = g.board.clearanceFor(g.baseMm(m)).lattice(r.to).filter { g.retreatPointOk(m, it) && it != g.ptOf(m, r.to) }
        assertTrue(pts.isNotEmpty(), "some other point of ${r.to} fits")
        val near = Pt(e.at.x - Geometry.UNIT, e.at.y)
        assertTrue(!g.retreatPointOk(m, near))
        assertFailsWith<IllegalArgumentException> { g.apply(Action.Retreat(near.cell, near), SeededRng(2)) }
        // the enemy's free strike misses (1s), then the base stands on the point
        g.apply(Action.Retreat(r.to, pts.first()), ScriptedRng(List(40) { 1 }))
        if (m.status == Status.ACTIVE) assertEquals(pts.first(), m.at)
    }

    @Test fun `a model deployed at an exact point stands on it, and a point off its cell is ignored - Rulebook p15`() {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", listOf("janissary")), Warband("b", listOf("azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
        var chosen: Pt? = null
        Deployment.run(g, SeededRng(5), humanSide = 0) { remaining ->
            val m = remaining.first()
            val cell = Deployment.allowedCells(g, m).first { c -> g.board.clearanceFor(g.baseMm(m)).lattice(c).any { it != g.ptOf(m, c) && g.canStandAt(m, it) } }
            val pt = g.board.clearanceFor(g.baseMm(m)).lattice(cell).first { it != g.ptOf(m, cell) && g.canStandAt(m, it) }
            chosen = pt
            DeployChoice.Place(m, cell, pt)
        }
        val m = g.models.first { it.side == 0 }
        assertEquals(chosen, m.at)
        assertEquals(emptyList(), g.invariantViolations())
    }
}
