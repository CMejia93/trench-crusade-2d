package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * MOVE-7 (docs/plans/2026-12-15-move-7-stand-on-crates-and-wrecks.md). Rulebook V1.1 p.19: the players decide which surfaces can be stood on; Christian
 * decided on 2026-12-15 that flat-topped crate stacks and wrecks can be (they replace the MOVE-3 call of 2026-12-12 for these two looks). p.17: a raised
 * level is reached by Climbing; p.15: a model stands at the height of the cell under its centre. Barrels and single crates are still not stood on.
 */
class StandOnPiecesTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private val w = 20; private val h = 11

    /** Pieces of 3" `look` on `cells`, and optionally a 2" Line-of-Sight blocker line down column 9. */
    private fun board(look: Look, cells: Set<Pos>, wall: Boolean = false): Board {
        val piece = { i: Int -> Pos(i % w, i / w) in cells }
        val line = { i: Int -> wall && i % w == 9 }
        return Board(w, h, List(w * h) { i -> if (piece(i) || line(i)) Terrain.BLOCKER else Terrain.OPEN },
            obstacles = List(w * h) { i -> if (piece(i)) 3 else if (line(i)) 2 else 0 },
            looks = List(w * h) { i -> if (piece(i)) look else if (line(i)) Look.STONE_WALL else Look.NONE })
    }

    private fun game(b: Board, id: String, at: Pos, enemy: Pos? = null): GameState {
        val ms = listOfNotNull(ModelState(0, 0, 0, data.model(id), at), enemy?.let { ModelState(1, 1, 1, data.model("yeoman"), it) })
        val g = GameState(data, b, ms, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        return g
    }

    private val stack = setOf(p(6, 5), p(7, 5), p(6, 6), p(7, 6))
    private val wreck = setOf(p(6, 5), p(7, 5), p(8, 5), p(6, 6), p(7, 6))

    @Test fun `p19 a 32mm model ends a Move on top of a crate stack and on a wreck`() {
        for ((look, cells) in listOf(Look.CRATE_STACK to stack, Look.WRECK to wreck)) {
            val g = game(board(look, cells), "shock-trooper", p(4, 5))
            val m = g.models[0]
            assertTrue(Look.CRATE_STACK.standable && Look.WRECK.standable)
            assertTrue(g.fits(p(6, 5), m), "$look: it can be set up on top")
            assertTrue(p(6, 5) in g.moveCells(m, 6), "$look: climbing 3\" onto the top is within a 6\" Move")
            val spot = assertNotNull(g.standAt(p(6, 5), m), "$look")
            assertEquals(3.0, g.standing(spot.cell), "$look: it stands at the top's height")
        }
    }

    @Test fun `p19 barrels and single crates still cannot be stood on`() {
        for (look in listOf(Look.BARREL, Look.CRATES, Look.PILLAR)) {
            val g = game(board(look, stack), "shock-trooper", p(4, 5))
            assertFalse(g.fits(p(6, 5), g.models[0]), "$look")
        }
    }

    @Test fun `p19 from the top of a crate stack a model sees over a 2in wall it could not see over from the ground`() {
        val e = p(12, 5)
        val g = game(board(Look.CRATE_STACK, stack, wall = true), "shock-trooper", p(4, 8), e)
        val m = g.models[0]; val t = g.models[1]
        assertFalse(g.seesAt(m, p(6, 8), t, e), "from the ground the wall hides the target")
        assertTrue(g.seesAt(m, p(6, 5), t, e), "from the top (3\") the wall is below the line of sight")
        assertEquals(3.0, g.standing(p(6, 5)))
    }
}
