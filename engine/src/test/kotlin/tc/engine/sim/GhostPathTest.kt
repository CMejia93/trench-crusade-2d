package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-14 M2 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): a Move or Dash through ghosts (waypoints) is one ACTION whose legs are each
 * measured from where the one before ended, within one budget. Rulebook p.17 (a Move goes up to the Movement characteristic by any path, never within
 * 1" of an enemy), p.19 (Difficult ground), p.25-26 (Dangerous terrain, mines); Move and Dash stay separate ACTIONS in either order (Christian,
 * 2026-12-18).
 */
class GhostPathTest {
    private val data = TestShared.data
    private val w = 30; private val h = 30
    private val start = Pt(1030, 1050)

    private fun board(terrain: (Pos) -> Terrain = { Terrain.OPEN }) = Board(w, h, List(w * h) { terrain(Pos(it % w, it / w)) }, List(w * h) { 0 })

    private fun game(b: Board, enemyAt: Pos = Pos(w - 1, h - 1), id: String = "azeb-skirmisher"): GameState {
        val m = ModelState(0, 0, 0, data.model(id), start.cell)
        val e = ModelState(1, 1, 1, data.model("azeb-skirmisher"), enemyAt)
        val g = GameState(data, b, listOf(m, e), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(m)
        g.multiStepSide = 0
        m.at = start
        return g
    }

    private fun len(a: Pt, b: Pt) = Math.round(a.distTo(b) * 100).toInt()

    @Test fun `p17 a path through two ghosts costs the sum of its legs and ends at the last one`() {
        // a crate (Impassable) in the way: the ghosts take the model round its far side
        val g = game(board({ p -> if (p.x == 12 && p.y in 10..11) Terrain.WALL else Terrain.OPEN })); val m = g.models[0]
        val a = Pt(1175, 1250); val b = Pt(1325, 1250); val end = Pt(1375, 1075)
        val legs = assertNotNull(g.pathLegs(m, listOf(a, b), end, 600))
        assertEquals(listOf(len(start, a), len(start, a) + len(a, b), len(start, a) + len(a, b) + len(b, end)), legs, "open legs: straight runs")
        assertEquals(start, m.at, "measuring moves nothing")
        g.apply(Action.Move(end.cell, end, listOf(a, b)), SeededRng(3))
        assertEquals(end, m.at)
        assertEquals(600 - legs.last(), g.act.moveLeft, "what is left of the Move")
    }

    @Test fun `p17 a ghost nearer the model leaves a larger range round the last one`() {
        val g = game(board()); val m = g.models[0]
        val end = Pt(1250, 1250)
        val farGhost = Pt(1300, 1000); val nearGhost = Pt(1150, 1100)
        val leftFar = 600 - g.pathLegs(m, listOf(farGhost), end, 600)!!.last()
        val leftNear = 600 - g.pathLegs(m, listOf(nearGhost), end, 600)!!.last()
        assertTrue(leftNear > leftFar, "nearer the model: $leftNear left against $leftFar")
        val ringNear = g.reachField(m, end, leftNear, MoveMode.MOVE).points().size
        val ringFar = g.reachField(m, end, leftFar, MoveMode.MOVE).points().size
        assertTrue(ringNear > ringFar, "the range round the last ghost grows: $ringNear points against $ringFar")
    }

    @Test fun `p17 a path that would go within 1in of an enemy on any leg is refused`() {
        val g = game(board(), enemyAt = Pos(13, 13)); val m = g.models[0]
        // a ghost beside the enemy, then away
        val ghost = Pt(1350, 1175)
        assertNull(g.pathLegs(m, listOf(ghost), Pt(1600, 1050), 1200), "the ghost is within 1\" of the enemy")
        assertFalse(g.pointMoveLegal(m, Action.Move(Pos(16, 10), Pt(1600, 1050), listOf(ghost))))
        assertFailsWith<IllegalArgumentException> { g.apply(Action.Move(Pos(16, 10), Pt(1600, 1050), listOf(ghost)), SeededRng(1)) }
    }

    @Test fun `p17 a path longer than the budget is refused`() {
        val g = game(board()); val m = g.models[0]
        val a = Pt(1400, 1050); val end = Pt(1000, 1300)
        assertNull(g.pathLegs(m, listOf(a), end, 600), "3.7\" out and 5.7\" back is more than 6\"")
        assertFalse(g.pointMoveLegal(m, Action.Move(end.cell, end, listOf(a))))
    }

    @Test fun `p26 a mine on the second leg goes off there, not at the end`() {
        val g = game(board()); val m = g.models[0]
        // the first leg ends 2 cells from the mine; the second passes beside it on the way down
        val a = Pt(1250, 1050); val end = Pt(1250, 1375)
        val mine = GameState.Mine(setOf(Pos(13, 12)), 1)
        g.mines += mine
        g.apply(Action.Move(a.cell, a), SeededRng(4))
        assertTrue(mine in g.mines, "the first leg alone does not set it off")
        val g2 = game(board()); val m2 = g2.models[0]
        val mine2 = GameState.Mine(setOf(Pos(13, 12)), 1)
        g2.mines += mine2
        g2.apply(Action.Move(end.cell, end, listOf(a)), SeededRng(4))
        assertFalse(mine2 in g2.mines, "the second leg sets it off on the way")
        assertTrue(m2.status != Status.ACTIVE || m2.at == end, "a model still standing goes on to its end point")
    }

    @Test fun `p25 a Dangerous patch avoided by a ghost costs no Risky roll`() {
        // a Dangerous patch straight between the model and the end; the ghost goes round it
        val g = game(board({ p -> if (p.x == 12 && p.y == 10) Terrain.DANGEROUS else Terrain.OPEN })); val m = g.models[0]
        val end = Pt(1400, 1050)
        val straight = g.movePlanH(m, end.cell, budget = 900)!!
        val ghost = Pt(1250, 1200)
        // the ghost's legs avoid the patch: no RISKY WIRE on either
        m.at = start
        val leg1 = g.movePlanH(m, ghost.cell, budget = 900)!!
        assertTrue(g.routeTests(m, leg1, dash = false).none { it.first == "RISKY WIRE" })
        m.at = ghost
        val leg2 = g.movePlanH(m, end.cell, budget = 900)!!
        assertTrue(g.routeTests(m, leg2, dash = false).none { it.first == "RISKY WIRE" })
        m.at = start
        assertTrue(g.routeTests(m, straight, dash = false).any { it.first == "RISKY WIRE" }, "the straight route crosses the patch")
        val dice = ScriptedRng(emptyList())
        g.apply(Action.Move(end.cell, end, listOf(ghost)), dice)
        assertEquals(end, m.at, "walked round the patch with no roll")
    }

    @Test fun `a two ghost Dash takes one Risky roll before moving, and a failure moves nothing`() {
        val g = game(board()); val m = g.models[0]
        val a = Pt(1250, 1150); val b = Pt(1400, 1150); val end = Pt(1500, 1000)
        // the Risky Dash roll fails (all ones): the model does not move and its Activation ends
        g.apply(Action.Dash(end.cell, end, listOf(a, b)), ScriptedRng(List(20) { 1 }))
        assertEquals(start, m.at)
        assertTrue(g.act.ended)
    }

    @Test fun `Move then Shoot then Dash, and a Dash then a Move, each its own ACTION (Christian 2026-12-18)`() {
        val g = game(board(), id = "janissary"); val m = g.models[0]
        val a = Pt(1200, 1150); val end1 = Pt(1300, 1200)
        g.apply(Action.Move(end1.cell, end1, listOf(a)), SeededRng(5))
        assertEquals(end1, m.at)
        // another ACTION in between: whatever is listed that is not a move
        val other = g.legalActions().firstOrNull { it !is Action.Move && it !is Action.Dash && it !is Action.End }
        if (other != null) g.apply(other, ScriptedRng(List(20) { 1 }))   // a miss: a hit on the only enemy would end the game, and a walk stops at its first cell then
        assertTrue(g.dashBudgetH() > 0, "the Dash is still to take")
        val b = Pt(1450, 1300); val end2 = Pt(1550, 1200)
        g.apply(Action.Dash(end2.cell, end2, listOf(b)), ScriptedRng(List(20) { 6 }))
        assertEquals(end2, m.at, "the Dash through its ghost after the Move")

        val g2 = game(board(), id = "janissary"); val m2 = g2.models[0]
        val d = Pt(1300, 1050)
        g2.apply(Action.Dash(d.cell, d), ScriptedRng(List(20) { 6 }))
        assertEquals(d, m2.at)
        val c = Pt(1400, 1200); val e = Pt(1500, 1050)
        g2.apply(Action.Move(e.cell, e, listOf(c)), SeededRng(7))
        assertEquals(e, m2.at, "a Move after the Dash")
    }

    @Test fun `a point past its cell's centre is in reach when the point is, though the cell is not`() {
        val g = game(board()); val m = g.models[0]
        // 5.95" to the right: its cell's centre is 6.2" away
        val p = Pt(1625, start.y)
        assertTrue(Math.round(start.distTo(Pt.centreOf(p.cell)) * 100) > 600)
        assertTrue(g.pointMoveLegal(m, Action.Move(p.cell, p)))
        g.apply(Action.Move(p.cell, p), SeededRng(8))
        assertEquals(p, m.at)
    }
}
