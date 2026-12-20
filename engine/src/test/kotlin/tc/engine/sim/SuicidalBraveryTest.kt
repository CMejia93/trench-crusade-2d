package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-37: Suicidal Bravery (Rulebook p.79, Scenario I): a model successfully charges two models with the same charge move (a charge succeeds within 1" of its target, p.18). */
class SuicidalBraveryTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private val open = Board(24, 24, List(24 * 24) { Terrain.OPEN })

    /** Side 0's charger at (2,10) and side 1's models; the first of them is the charge's target. */
    private fun game(vararg enemies: Pos, sc: Scenario = Scenario.I): GameState {
        val all = listOf(Triple(0, "janissary", Pos(2, 10))) + enemies.map { Triple(1, "azeb-skirmisher", it) }
        return GameState(data, open, all.mapIndexed { i, (s, id, p) -> ModelState(i, s, i, data.model(id), p) }, 4, cache, scenario = sc)
    }

    private fun charge(g: GameState, seed: Long) {
        val rng = SeededRng(seed)
        g.startTurn(rng); g.beginActivation(g.models[0], rng)
        g.apply(Action.Charge(1), rng)
    }

    @Test fun `p79 a charge that ends within 1 inch of its target and a second enemy scores Suicidal Bravery`() {
        var scored = 0; var plain = 0
        for (seed in 1L..60L) {
            val g = game(Pos(10, 10), Pos(10, 11))
            charge(g, seed)
            val m = g.models[0]
            val both = g.near(m, g.models[1]) && g.near(m, g.models[2])
            assertEquals(both, "Suicidal Bravery" in g.deeds[0], "seed $seed ended at ${m.pos}")
            if (both) scored++ else plain++
        }
        assertTrue(scored > 5 && plain > 0, "both outcomes occur: $scored scored, $plain not")
    }

    @Test fun `p18 a charge that reaches only its target scores nothing`() {
        // (a route that passes within 1 inch of another enemy stops there as an engagement, so a short charge cannot end near a second enemy only)
        var reached = 0
        for (seed in 1L..40L) {
            val g = game(Pos(10, 10), Pos(10, 20))
            charge(g, seed)
            if (g.near(g.models[0], g.models[1])) reached++
            assertFalse("Suicidal Bravery" in g.deeds[0], "seed $seed")
        }
        assertTrue(reached > 5, "the charge reached its target: $reached")
    }

    @Test fun `p18 a charge that falls short near a different enemy scores nothing`() {
        // every die a 1: the smallest Charge Bonus, so a target at the farthest legal distance is not reached
        fun run(g: GameState) {
            val rng = ScriptedRng(List(80) { 1 })
            g.startTurn(rng); g.beginActivation(g.models[0], rng)
            assertTrue(Action.Charge(1) in g.legalActions(), "charge legal with enemies at ${g.models.drop(1).map { it.pos }}")
            g.apply(Action.Charge(1), rng)
        }
        val x = (14 downTo 8).first { x -> game(Pos(x, 10), Pos(20, 20)).let { g -> g.startTurn(SeededRng(1)); g.beginActivation(g.models[0], SeededRng(1)); Action.Charge(1) in g.legalActions() } }
        val probe = game(Pos(x, 10), Pos(20, 20)).also { run(it) }
        assertFalse(probe.near(probe.models[0], probe.models[1]), "the charge falls short: ended at ${probe.models[0].pos}")
        assertFalse("Suicidal Bravery" in probe.deeds[0])
    }

    @Test fun `p79 the deed is only scored in a scenario that lists it`() {
        for (seed in 1L..40L) {
            val g = game(Pos(10, 10), Pos(10, 11), sc = Scenario.SKIRMISH)
            charge(g, seed)
            assertFalse("Suicidal Bravery" in g.deeds[0], "seed $seed")
        }
        assertTrue("Suicidal Bravery" in Scenario.I.deedVp && Scenario.I.unscoredDeeds.isEmpty())
    }
}
