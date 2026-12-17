package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertTrue

/** SIM-31: a failed Risky roll ends the Activation, so the AI takes a sure ACTION before a Risky one when that loses nothing (Rulebook, Risky Success Rolls). */
class AiSureFirstTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>, setUp: (GameState) -> Unit = {}): GameState {
        val slots = IntArray(2)
        val g = GameState(data, Board(40, 12, List(40 * 12) { Terrain.OPEN }), ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }, 5, cache, ArrayList())
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }; g.models[0].sin = 4
        setUp(g)
        return g
    }
    private fun pick(g: GameState) = HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(3))

    @Test fun `Uncaring Gluttony is cast before a Risky Dash (Court p 33)`() {
        val g = game(Triple(0, "praetor+uncaring-gluttony", p(2, 5)), Triple(1, "lieutenant+medi-kit+musical-instrument", p(24, 5))) { it.act.movedOrCharged = true }
        assertTrue(g.legalActions().any { it is Action.Dash })
        val first = pick(g)
        assertTrue(first is Action.Cast && first.spell == "uncaring-gluttony", "$first")
        g.apply(first, SeededRng(1))
        assertTrue(pick(g) is Action.Dash, "the Dash follows")
    }

    @Test fun `with nothing sure to do the AI still Dashes`() {
        val g = game(Triple(0, "praetor", p(2, 5)), Triple(1, "lieutenant", p(24, 5))) { it.act.movedOrCharged = true }
        assertTrue(pick(g) is Action.Dash)
    }
}
