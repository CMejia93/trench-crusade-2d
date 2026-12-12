package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Rulebook p.20, Jumping Over Gaps (P3c of docs/tabletop-movement-v1.1.md). */
class JumpTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** Ground `side` inches high, with a gap of `gapDepth` below it over columns `gap`; the far side `far` inches higher than the near one. */
    private fun board(gap: IntRange, side: Int = 4, gapDepth: Int = 4, far: Int = 0, w: Int = 20, h: Int = 7): Board =
        Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> val x = i % w; if (x in gap) side - gapDepth else if (x > gap.last) side + far else side })

    private fun game(b: Board, id: String = "janissary", at: Pos = p(3, 3)): GameState {
        val models = listOf(ModelState(0, 0, 0, data.model(id), at), ModelState(1, 1, 0, data.model("azeb-skirmisher"), p(b.width - 1, 0)))
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `p20 a model with Movement 6 moves up to a 2 inch gap and jumps it`() {
        val g = game(board(5..6))
        val m = g.models[0]
        assertTrue(p(7, 3) in g.moveCells(m, 6), "the far side of a 2\" gap, 4\" deep")
        val plan = assertNotNull(g.movePlan(m, p(7, 3)))
        assertEquals(listOf(p(4, 3), p(7, 3)), plan.cells, "up to the gap, then over it")
        assertEquals(300, plan.len, "1\" to the edge plus the 2\" jump (placing it on the far side is free)")
        assertEquals(listOf(p(4, 3) to p(7, 3)), g.planHazards(m, plan), "the jump takes a Risky roll")
    }

    @Test fun `p20 no wider than half the Movement`() {
        val g = game(board(5..8))   // 4" wide: more than half of 6"
        assertFalse(p(9, 3) in g.moveCells(g.models[0], 6), "too wide to jump, and climbing out of the 4\" gap costs too much")
    }

    @Test fun `p20 the move up to the gap and the jump fit in the Movement`() {
        val g = game(board(5..7), at = p(1, 3))   // a 3" gap 3" from the model: 3" + 3" is 6"
        assertTrue(p(8, 3) in g.moveCells(g.models[0], 6))
        val h = game(board(5..7), at = p(0, 3))   // 4" away: 4" + 3" is more than 6"
        assertFalse(p(8, 3) in h.moveCells(h.models[0], 6))
    }

    @Test fun `p20 a far side higher than the takeoff adds its height to the jump`() {
        val g = game(board(5..6, far = 1))
        val plan = assertNotNull(g.movePlan(g.models[0], p(7, 3)))
        assertEquals(400, plan.len, "1\" + a 2\" jump + 1\" higher")
        assertTrue(Geometry.canJump(gap = 250, move = 600, movedSoFar = 0, climb = 100, baseMm = 25), "3.5\" in all: within the 6\" the model can move")
        assertFalse(Geometry.canJump(gap = 250, move = 600, movedSoFar = 300, climb = 100, baseMm = 25), "3\" moved first: 6.5\" in all")
    }

    @Test fun `p20 walking is used where it gets there, a jump only where it does not`() {
        // a ditch 1" deep: stepping down and up again is Open ground, so no Risky roll is taken for nothing
        val g = game(board(5..6, gapDepth = 1))
        val plan = assertNotNull(g.movePlan(g.models[0], p(7, 3)))
        assertTrue(plan.cells.zipWithNext().all { (a, b) -> cheb(a, b) == 1 } && cheb(p(3, 3), plan.cells.first()) == 1, "${plan.cells}")
        assertTrue(g.planHazards(g.models[0], plan).isEmpty())
    }

    @Test fun `p20 a gap narrower than the base is stepped across without a roll`() {
        // a 50mm Lion of Jabir (1.97") over a 1" gap: its base spans it
        val g = game(board(5..5), id = "lion-of-jabir")
        val m = g.models[0]
        val plan = assertNotNull(g.movePlan(m, p(6, 3)))
        assertTrue(cheb(plan.cells[plan.cells.size - 2], p(6, 3)) == 2, "${plan.cells}")
        var rolled = 0
        for (seed in 1L..20L) {
            val s = game(board(5..5), id = "lion-of-jabir"); val log = s.log!!
            s.apply(Action.Move(p(6, 3)), SeededRng(seed))
            assertEquals(p(6, 3), s.models[0].pos)
            if (log.any { "RISKY JUMP" in it }) rolled++
            assertTrue(log.any { "steps across the gap" in it }, "$log")
        }
        assertEquals(0, rolled)
    }

    @Test fun `p20 a failed jump falls into the gap and ends the Activation, a success lands on the far side`() {
        var landed = 0; var fell = 0
        for (seed in 1L..60L) {
            val g = game(board(5..6))
            val m = g.models[0]
            g.apply(Action.Move(p(7, 3)), SeededRng(seed))
            assertTrue(g.invariantViolations().isEmpty(), "seed $seed: ${g.invariantViolations()}")
            when (m.pos) {
                p(7, 3) -> landed++
                p(5, 3) -> { fell++; assertTrue(g.act.ended, "seed $seed: the Activation ends"); assertTrue(g.log!!.any { "falls" in it }) }
                else -> error("seed $seed: ended at ${m.pos}: ${g.log}")
            }
        }
        assertTrue(landed > 10 && fell > 3, "landed $landed, fell $fell")
    }
}
