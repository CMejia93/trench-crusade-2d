package tc.engine.sim

import kotlinx.serialization.json.Json
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** APP-290: the picture of a cast says whether its Success Roll failed, so a failed one does not play as if it had worked. */
class FailedCastTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val g = GameState(data, Board(30, 8, List(240) { Terrain.OPEN }), ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, cache, ArrayList())
        for (s in 0..1) g.choosers[s] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    /** The pictures of the special ACTION [spell] cast on model 1, with every die showing [face]. */
    private fun cast(g: GameState, spell: String, face: Int): List<Motion.Special> {
        val seen = ArrayList<Motion.Special>()
        g.motion = { if (it is Motion.Special) seen += it }
        val rng: Rng = ScriptedRng(List(80) { face })
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == spell && it.targetId == 1 }, rng)
        return seen
    }

    private fun check(spell: String, caster: String, target: Int, name: String) {
        for ((face, failed) in listOf(6 to false, 1 to true)) {
            val g = game(Triple(0, caster, p(5, 3)), Triple(target, name, p(6, 3)), Triple(1, "janissary", p(25, 3)))
            val seen = cast(g, spell, face)
            assertEquals(listOf(failed), seen.map { it.failed }, "$spell with $face")
        }
    }

    @Test fun `APP-290 Necrotic Gaze says whether it failed`() = check("necrotic-gaze", "goetic-warlock", 1, "azeb-skirmisher")
    @Test fun `APP-290 Devour the Guilty says whether it failed`() {
        check("devour-the-guilty", "sin-eater", 1, "azeb-skirmisher")
        check("devour-the-guilty", "sin-eater", 0, "wretched")
    }
    @Test fun `APP-290 Torture says whether it failed`() = check("torture", "yoke-fiend+torture-instrument", 0, "wretched")

    @Test fun `APP-290 a frame from before the field reads as not failed`() {
        val old = Json.encodeToString(Motion.serializer(), Motion.Special(1, "x", 2))
        assertFalse("failed" in old)
        assertFalse((Json.decodeFromString(Motion.serializer(), old) as Motion.Special).failed)
    }
}
