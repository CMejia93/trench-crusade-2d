package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * MOVE-11, Rulebook p.19, Climbing & Jumping: a model climbing a sheer surface "must have enough movement to clear the entire surface"; placing it on the
 * top is free. Terrain up to 1" high and Trench Walls up to 3" are Open terrain. Wherever on the top the base is put down, the climb costs its height.
 */
class ClimbCostTest {
    private val data = TestShared.data

    /** Ground on columns 0-4, a platform [high]" up from column 5. */
    private fun board(high: Int, ladders: Set<Pos> = emptySet(), trench: Boolean = false): Board {
        val w = 12; val h = 7
        return Board(w, h, List(w * h) { i -> if (trench && i % w < 5) Terrain.TRENCH else Terrain.OPEN }, List(w * h) { i -> if (i % w >= 5) high else 0 }, ladders = ladders)
    }

    private fun game(b: Board, id: String = "janissary", at: Pos = Pos(4, 3)): GameState {
        val m = ModelState(0, 0, 0, data.model(id), at)
        return GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(m) }
    }

    /** What a drag onto each legal point of the first cell of the top costs. */
    private fun dragCosts(g: GameState, to: Pos = Pos(5, 3)): List<Int> {
        val m = g.models[0]
        return g.board.clearanceFor(g.baseMm(m)).spots(to).mapNotNull { g.reachAt(m, it, 600) }.also { assertTrue(it.isNotEmpty(), "somewhere to stand") }
    }

    @Test fun `p19 a tap on the top of a sheer surface costs its height`() {
        for (high in 2..6) assertEquals(high * 100, game(board(high)).let { it.movePlanH(it.models[0], Pos(5, 3), budget = 600) }!!.len, "$high\"")
    }

    @Test fun `p19 a drag onto the top never costs less than its height`() {
        for (high in 2..4) for (c in dragCosts(game(board(high)))) assertTrue(c >= high * 100, "$high\" climbed for $c hundredths")
    }

    @Test fun `p19 a drag up a ladder costs its height too`() {
        for (c in dragCosts(game(board(3, ladders = setOf(Pos(5, 3)))))) assertTrue(c >= 300, "3\" ladder for $c hundredths")
    }

    @Test fun `p19 a low step and a trench wall are Open terrain and cost only their length`() {
        for (b in listOf(board(1), board(3, trench = true))) {
            val g = game(b)
            assertEquals(100, g.movePlanH(g.models[0], Pos(5, 3), budget = 600)!!.len)
            assertTrue(dragCosts(g).all { it < 200 })
        }
    }

    @Test fun `p19 a flying model is measured in a straight line`() {
        val g = game(board(4), "pit-locust")
        // MOVE-14 M0: from where its base stands (its cell's best spot, not always the centre) to the centre of the cell
        val m = g.models[0]
        assertEquals(Math.round(m.at.distTo(Pt.centreOf(Pos(5, 3))) * 100).toInt(), g.movePlanH(m, Pos(5, 3), budget = 600)!!.len)
    }

    @Test fun `p19 a climb without the movement for all of it is not offered, in a Move or a Dash`() {
        val g = game(board(4)); val m = g.models[0]
        assertFalse(Pos(5, 3) in g.moveCellsH(m, 399)); assertTrue(Pos(5, 3) in g.moveCellsH(m, 400))
        val legal = g.legalActions()
        for (a in listOf(Action.Move(Pos(8, 3)), Action.Dash(Pos(8, 3)))) assertFalse(a in legal, "4\" up and 3\" on is 7\" of a 6\" $a")
        assertTrue(Action.Move(Pos(7, 3)) in legal && Action.Dash(Pos(7, 3)) in legal, "4\" up and 2\" on")
    }

    @Test fun `p19 a dragged climb leaves only the rest of the Move`() {
        for (high in 2..4) {
            val g = game(board(high)); val m = g.models[0]; g.multiStepSide = 0
            val at = assertNotNull(g.board.clearanceFor(g.baseMm(m)).spots(Pos(5, 3)).filter { g.reachAt(m, it, 600) != null }.minByOrNull { it.x })
            g.applyAction(Action.Move(Pos(5, 3), at), ScriptedRng(listOf(6, 6, 6, 6)))
            assertEquals(Pos(5, 3), m.pos, "the climb succeeds")
            assertTrue(g.moveBudgetH() <= 600 - high * 100, "$high\" climbed, ${g.moveBudgetH()} hundredths left of 600")
        }
    }

    // ---- MOVE-16: a side of raised ground up to 3" high is Open terrain (Rulebook p.30, Raised Ground; p.19, Terrain) ----
    /** Ground on columns 0-4, a piece of raised ground [high]" up from column 5 (a RAISED_GROUND feature, no trench); [wall] puts a 2" blocker on the cell (5,3). */
    private fun raised(high: Int, wall: Boolean = false): Board {
        val w = 12; val h = 7
        val cells = List(w * h) { i -> if (wall && i == 3 * w + 5) Terrain.BLOCKER else Terrain.OPEN }
        val obst = List(w * h) { i -> if (wall && i == 3 * w + 5) 2 else 0 }
        val top = (0 until w * h).filter { it % w >= 5 }.map { Pos(it % w, it / w) }.toSet()
        return Board(w, h, cells, List(w * h) { i -> if (i % w >= 5) high else 0 }, obstacles = obst, features = listOf(TerrainFeature("rg", FeatureKind.RAISED_GROUND, "Raised ground", top)))
    }

    @Test fun `p30 a side of raised ground 3 inches high is walked up with no climb and down with no fall`() {
        val g = game(raised(3)); val m = g.models[0]
        assertFalse(g.climbs(Pos(4, 3), Pos(5, 3)), "3\" up is Open terrain"); assertFalse(g.falls(Pos(5, 3), Pos(4, 3)), "3\" down is no Fall")
        assertTrue(g.movePlanH(m, Pos(5, 3), budget = 600)!!.len < 200, "only its length, no climb cost (3\" would be 300)")
        assertTrue(dragCosts(g).all { it < 200 })
    }

    @Test fun `p30 a side of raised ground 2 inches high is Open too`() {
        val g = game(raised(2))
        assertFalse(g.climbs(Pos(4, 3), Pos(5, 3))); assertFalse(g.falls(Pos(5, 3), Pos(4, 3)))
    }

    @Test fun `p30 a side of raised ground 4 inches high is still a climb up and a Fall down`() {
        val g = game(raised(4))
        assertTrue(g.climbs(Pos(4, 3), Pos(5, 3))); assertTrue(g.falls(Pos(5, 3), Pos(4, 3)))
        assertEquals(400, game(raised(4)).let { it.movePlanH(it.models[0], Pos(5, 3), budget = 600) }!!.len)
    }

    @Test fun `p30 a wall standing on raised ground is not its side and is still a climb`() {
        val g = game(raised(1, wall = true))     // 1" of raised ground and a 2" blocker: 3" in all
        assertEquals(3, g.board.heightAt(Pos(5, 3)))
        assertTrue(g.climbs(Pos(4, 3), Pos(5, 3)), "up onto the blocker")
        assertFalse(g.climbs(Pos(4, 3), Pos(5, 2)), "the 1\" side beside it is a low step")
    }
}
