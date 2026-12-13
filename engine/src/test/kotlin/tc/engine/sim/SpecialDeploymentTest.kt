package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SIM-8: the AI's INFILTRATOR placement and Rapid Redeployment for a human side (Rulebook INFILTRATOR; Sultanate, Defenders of the Iron Wall). */
class SpecialDeploymentTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    private fun undeployed(a: List<String>, b: List<String>, seed: Int = 1) =
        Simulator.newGameUndeployed(data, cache, Warband("a", a), Warband("b", b), true, Scenario.SKIRMISH, ArrayList())

    @Test fun `the AI's Assassin is placed legally and within charge reach of an enemy more often than a random legal cell`() {
        var scored = 0; var random = 0
        for (seed in 1..20) {
            val g = undeployed(listOf("sultanate-assassin", "janissary"), listOf("yuzbasi", "azeb-skirmisher", "azeb-skirmisher"))
            Deployment.run(g, SeededRng(seed.toLong()), humanSide = null) { error("no human") }
            assertEquals(emptyList(), g.invariantViolations())
            val a = g.models.first { it.def.id == "sultanate-assassin" }
            val foes = g.models.filter { it.side != a.side }
            val reach = g.moveStat(a) + 4.0
            if (foes.any { g.gapIn(a, a.pos, it, it.pos) <= reach }) scored++
            // a random legal cell for comparison
            g.deployedModels -= a
            val cells = Deployment.allowedCells(g, a).toList()
            val r = cells[SeededRng(seed.toLong()).nextInt(cells.size)]
            if (foes.any { g.gapIn(a, r, it, it.pos) <= reach }) random++
            g.deployedModels += a
        }
        assertTrue(scored >= random, "scored $scored, random $random")
        assertTrue(scored > 0)
    }

    private class Hooks(val yes: Boolean, val moves: Int) : AltarHooks {
        var asked = 0; var placed = 0
        lateinit var g: GameState
        override fun torture(carrier: ModelState) = false
        override fun place(carrier: ModelState, anchors: Set<Pos>): Pos? = null
        override fun rapidRedeploy(side: Int): Boolean { asked++; return yes }
        override fun redeploy(remaining: List<ModelState>): DeployChoice {
            if (placed >= moves) return DeployChoice.Auto
            val m = remaining.first()
            val to = Deployment.redeployCells(g, m).first { it != m.pos }
            placed++
            return DeployChoice.Place(m, to)
        }
    }

    @Test fun `Rapid Redeployment - a human side is asked and may re-place its models`() {
        fun run(yes: Boolean): Pair<Hooks, List<String>> {
            val g = undeployed(listOf("silahdar", "janissary", "janissary"), listOf("brazen-bull", "azeb-skirmisher"))
            val h = Hooks(yes, 1).also { it.g = g }
            val order = Deployment.run(g, SeededRng(5), humanSide = 0, altarHooks = h) { rem -> DeployChoice.Place(rem.first(), Deployment.allowedCells(g, rem.first()).first()) }
            assertEquals(emptyList(), g.invariantViolations())
            return h to order
        }
        val (h, order) = run(true)
        assertEquals(1, h.asked); assertEquals(1, h.placed)
        assertTrue(order.any { "redeployed from" in it } && order.any { "Rapid Redeployment" in it })
        val (n, nOrder) = run(false)
        assertEquals(1, n.asked)
        assertTrue(nOrder.none { "Rapid Redeployment" in it })
    }

    @Test fun `Automaton Destrier - a Mamluk Faris deploys after the Infiltrators, in its zone or near an edge more than 8 inches from enemies (Mercenaries p7)`() {
        for (seed in 1..10) {
            val g = undeployed(listOf("mamluk-faris-sultanate", "janissary"), listOf("yuzbasi", "azeb-skirmisher", "sultanate-assassin"))
            val log = Deployment.run(g, SeededRng(seed.toLong()), humanSide = null) { error("no human") }
            assertEquals(emptyList(), g.invariantViolations())
            val faris = g.models.first { it.def.id == "mamluk-faris-sultanate" }
            assertTrue(Deployment.isDestrier(faris))
            val idxF = log.indexOfFirst { it.contains(g.name(faris)) }; val idxA = log.indexOfFirst { it.contains("infiltrating") }
            if (idxA >= 0) assertTrue(idxF > idxA, "after the Infiltrators: $log")
            if (!Deployment.inZone(g, faris.side, faris.pos)) assertTrue(g.models.filter { it.side != faris.side }.all { g.gapIn(faris, faris.pos, it, it.pos) > 8 })
        }
    }
}
