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

    // SCENARIOS-7 P3: on a bare 36" table, the term's own measure. On the new tables the infiltrator lands in the cover round the
    // objectives with or without the term (with 194, without 180 on Gallows Redoubt): the term's weight is for SCENARIOS-7 P5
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
