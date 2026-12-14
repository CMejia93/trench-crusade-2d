package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-17: Rapid Redeployment (Sultanate of the Iron Wall p.19, Defenders of the Iron Wall: "you can redeploy any friendly model using the Deployment
 * rules in the Scenario you are playing"). A model may stay where it is, so its own cell is always one of the cells it is offered.
 */
class RapidRedeployHumanTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    @Test fun `every redeployable model is offered its own cell (Sultanate p19)`() {
        for (seed in 1..10) {
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("silahdar", "janissary", "janissary", "azeb-skirmisher")),
                Warband("b", listOf("yuzbasi", "janissary", "azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
            Deployment.run(g, SeededRng(seed.toLong()), humanSide = null) { error("no human") }
            assertEquals(emptyList(), g.invariantViolations())
            for (m in g.models.filter { it.side == 0 && it.alive && it in g.deployedModels && !Deployment.isInfiltrator(it) }) {
                val cells = Deployment.redeployCells(g, m)
                assertTrue(m.pos in cells, "seed $seed: ${m.def.name} at ${m.pos} is not offered its own cell")
                assertTrue(m in g.deployedModels, "the model is put back after the check")
            }
        }
    }

    @Test fun `a cell another friendly model stands on is not offered`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("silahdar", "janissary", "janissary")),
            Warband("b", listOf("yuzbasi", "janissary")), true, Scenario.SKIRMISH, ArrayList())
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        val mine = g.models.filter { it.side == 0 && it.alive }
        for (m in mine) for (o in mine) if (o !== m) assertTrue(o.pos !in Deployment.redeployCells(g, m), "${m.def.name} offered ${o.def.name}'s cell")
    }
}
