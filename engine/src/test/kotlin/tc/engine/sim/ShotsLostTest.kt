package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-287: the enemies a model could Shoot but for having Fought or Charged (Rulebook p.17: only an ASSAULT weapon can do both). */
class ShotsLostTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(model: String, vararg foes: Pos): GameState {
        val ms = listOf(ModelState(0, 0, 0, data.model(model), p(5, 2)), ModelState(1, 0, 1, data.model("wretched"), p(5, 3))) +
            foes.mapIndexed { i, at -> ModelState(i + 2, 1, i + 2, data.model("azeb-skirmisher"), at) }
        val g = GameState(data, Board(30, 5, List(150) { Terrain.OPEN }), ms, 5, cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        return g
    }
    private fun dice(face: Int) = ScriptedRng(List(60) { face })
    private fun GameState.lost() = shotsLost().mapValues { it.value.id }

    @Test fun `after a Fight, once its enemy is gone`() {
        val g = game("yoke-fiend+arquebus", p(6, 2), p(16, 2))
        g.apply(g.legalActions().first { it is Action.Fight }, dice(1))
        assertTrue(g.lost().isEmpty(), "engaged: ${g.lost()}")
        g.models[2].status = Status.OUT
        assertEquals(mapOf(3 to "arquebus"), g.lost())
    }

    @Test fun `after a Charge`() {
        val g = game("yoke-fiend+arquebus", p(10, 2), p(20, 2))
        g.apply(g.legalActions().filterIsInstance<Action.Charge>().first { it.targetId == 2 }, dice(6))
        g.models[2].status = Status.OUT
        assertEquals(mapOf(3 to "arquebus"), g.lost())
    }

    @Test fun `none after a Torture alone`() {
        val g = game("yoke-fiend+torture-instrument+arquebus", p(16, 2))
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "torture" }, dice(1))
        assertTrue(g.lost().isEmpty())
    }

    @Test fun `none with an ASSAULT weapon`() {
        val g = game("yoke-fiend+automatic-pistol", p(6, 2), p(12, 2))
        g.apply(g.legalActions().first { it is Action.Fight }, dice(1))
        g.models[2].status = Status.OUT
        assertTrue(g.lost().isEmpty(), "${g.lost()}")
    }

    @Test fun `none for a hidden enemy`() {
        val g = game("yoke-fiend+arquebus", p(6, 2), p(16, 2))
        g.apply(g.legalActions().first { it is Action.Fight }, dice(1))
        g.models[2].status = Status.OUT
        g.models[3].hidden = true
        assertTrue(g.lost().isEmpty())
    }
}
