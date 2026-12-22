package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-17: the AI's INFILTRATOR placement (Rulebook INFILTRATOR) also weighs the Scenario's objectives, as its moves do: in Claim No Man's Land
 * (2 VP per objective each Turn) an infiltrating Assassin ends nearer an objective than with the objective term left out.
 */
class InfiltratorObjectiveTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    // On a bare 36" table, the term's own measure. SCENARIOS-7 P5 measured it on Scenario I's tables (50 placements each, summed gap to the nearest objective
    // piece, with the term and without): Gallows Redoubt 51 and 31, Cinder Shelf 100 and 210, Burnt Convoy 0 and 123, Angel's Rest 89 and 110, Four Towers 61 and 101
    private val bare = tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())

    @Test fun `an infiltrator ends nearer an objective when the Scenario scores objectives`() {
        var withTerm = 0; var without = 0; var nearer = 0; var farther = 0
        for (seed in 1..50) {
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("sultanate-assassin", "janissary", "janissary")),
                Warband("b", listOf("yuzbasi", "janissary", "azeb-skirmisher")), true, Scenario.I.withMap(bare), ArrayList())
            Deployment.run(g, SeededRng(seed.toLong()), humanSide = null) { error("no human") }
            assertEquals(emptyList(), g.invariantViolations())
            val a = g.models.first { it.def.id == "sultanate-assassin" }
            g.deployedModels -= a
            fun dist(p: Pos) = g.scenario.objectives.minOf { cheb(p, it) }
            val on = Deployment.aiInfiltrate(g, a, SeededRng(seed * 31L), objectiveTerm = true)
            val off = Deployment.aiInfiltrate(g, a, SeededRng(seed * 31L), objectiveTerm = false)
            assertTrue(on in Deployment.allowedCells(g, a) && off in Deployment.allowedCells(g, a))
            g.deployedModels += a
            withTerm += dist(on); without += dist(off)
            if (dist(on) < dist(off)) nearer++ else if (dist(on) > dist(off)) farther++
        }
        println("SIM-17 infiltrator: summed distance to the nearest objective $withTerm with the term, $without without; nearer in $nearer seeds, farther in $farther")
        assertTrue(withTerm < without, "with $withTerm, without $without")
        assertTrue(nearer > farther, "nearer $nearer, farther $farther")
    }

    @Test fun `with no objectives in the Scenario the placement is unchanged`() {
        for (seed in 1..10) {
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("sultanate-assassin", "janissary")),
                Warband("b", listOf("yuzbasi", "azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
            Deployment.run(g, SeededRng(seed.toLong()), humanSide = null) { error("no human") }
            val a = g.models.first { it.def.id == "sultanate-assassin" }
            g.deployedModels -= a
            assertEquals(Deployment.aiInfiltrate(g, a, SeededRng(seed.toLong()), objectiveTerm = false), Deployment.aiInfiltrate(g, a, SeededRng(seed.toLong())))
            g.deployedModels += a
        }
    }
}
