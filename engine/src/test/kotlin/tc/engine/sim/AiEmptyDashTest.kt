package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SIM-51: a Dash is a Risky roll that ends the Activation when it fails (Rulebook p.17), so the AI takes none that gains nothing. */
class AiEmptyDashTest {
    private val data = TestShared.data
    private val ai = HeuristicAi(Personality.BALANCED)
    private fun p(x: Int, y: Int) = Pos(x, y)
    /** Unarmed models on an open table: nothing to hit, nothing to hide from and no objective. */
    private fun game(move: Boolean): GameState {
        val def: ModelDef = data.model("yeoman").copy(weapons = emptyList(), gear = emptyList())
        val ms = listOf(ModelState(0, 0, 0, def, p(4, 5)), ModelState(1, 1, 0, def, p(36, 5)))
        val g = GameState(data, Board(40, 11, List(40 * 11) { Terrain.OPEN }), ms, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        if (!move) g.act.movedOrCharged = true
        assertTrue(g.legalActions().any { it is Action.Dash })
        return g
    }
    private fun dashes(move: Boolean) = (1L..50L).count { seed -> game(move).let { g -> ai.pickAction(g, g.legalActions(), SeededRng(seed)) is Action.Dash } }

    @Test fun `a model with nothing to gain anywhere never Dashes, over 50 seeds`() = assertEquals(0, dashes(move = true))
    @Test fun `nor once its Move is spent`() = assertEquals(0, dashes(move = false))

    @Test fun `the dice of the rest of the game stay the same, one random number for every option`() {
        class Counting(private val r: Rng) : Rng { var n = 0; override fun nextInt(bound: Int): Int { n++; return r.nextInt(bound) } }
        val g = game(true); val rng = Counting(SeededRng(1)); val legal = g.legalActions()
        ai.pickAction(g, legal, rng)
        assertEquals(legal.count { it is Action.Move || it is Action.Dash }, rng.n)
    }
}
