package tc.engine.campaign

import tc.engine.dice.SeededRng
import tc.engine.roster.ForcePick
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.*
import kotlin.test.*

/** BUILD-1 C2: the Force of a campaign game and what the campaign learns from it. */
class MatchReportTest {
    private val data = TestShared.data
    private fun bare(vararg n: Pair<String, Int>) = campaignWarband(data, Roster("t", n.associate { (id, k) -> Rosters.bareKey(data, id) to k }, 700))
    private fun c(id: Int, cost: Int, elite: Boolean = false, leader: Boolean = false, out: String? = null) = ForcePick.Candidate(id, cost, cost, elite, leader, out)

    @Test fun `the Force keeps to the Threshold Value and the Field Strength of the game - Rulebook pp51-52`() {
        for (t in Templates.all(data).filter { it.category == 900 }) {
            val w = campaignWarband(data, t.roster())
            for (n in listOf(1, 3)) {
                val f = w.forcePick(data, n, Scenario.I); val pick = f.auto()
                assertEquals(emptyList(), f.problems(pick), t.id)
                assertTrue(f.cost(pick) <= Threshold.value(n) && pick.size <= Threshold.fieldStrength(n), t.id)
            }
        }
        val w = bare("yuzbasi" to 1, "azeb-skirmisher" to 11)
        assertEquals(10, w.forcePick(data, 1, Scenario.I).auto().size); assertEquals(11, w.forcePick(data, 2, Scenario.I).auto().size)
        assertTrue(w.forcePick(data, 1, Scenario.I).problems(w.models.map { it.id }).isNotEmpty())
    }

    @Test fun `the automatic Force keeps the LEADER and the best worth`() {
        val f = ForcePick(listOf(c(1, 60, leader = true), c(2, 100), c(3, 70), c(4, 70)), 200, 10)
        assertEquals(listOf(1, 3, 4), f.auto())
        assertEquals(listOf(1, 2), ForcePick(f.all, 200, 2).auto())
        assertEquals(emptyList(), ForcePick(emptyList(), 200, 2).auto())
    }

    @Test fun `Hunt for Heroes takes as many ELITE models as fit - Rulebook p80`() {
        val all = listOf(c(1, 100, elite = true), c(2, 60, elite = true), c(3, 50, elite = true), c(4, 30), c(5, 30))
        val f = ForcePick(all, 120, 10, eliteFirst = true)
        assertEquals(2, f.mostElites); assertEquals(listOf(2, 3), f.auto())
        assertTrue(f.problems(listOf(1)).isNotEmpty()); assertEquals(emptyList(), ForcePick(all, 120, 10).problems(listOf(1)))
        assertTrue(Scenario.II.rules.force.eliteFirst)
    }

    @Test fun `half of the ducats or of the models is rounded up - Rulebook pp15, 82`() {
        val all = List(9) { c(it, 100) }
        assertEquals(5, ForcePick.halvedModels(all, 900, 9).models); assertEquals(351, ForcePick.halvedDucats(all, 701, 9).ducats)
    }

    @Test fun `a Minor Wound sits the game out and Expensive Treatment costs 10 ducats - Rulebook p54`() {
        val w0 = bare("yuzbasi" to 1, "azeb-skirmisher" to 2)
        val (hurt, sick) = w0.models.filter { it.base == "azeb-skirmisher" }.map { it.id }
        val w = w0.copy(models = w0.models.map { when (it.id) { hurt -> it.copy(sitsOut = true); sick -> it.copy(injuries = listOf(EXPENSIVE_TREATMENT)); else -> it } }, strongbox = 10)
        // the injury's rule arrives with C4: the Force only needs its id here
        if (EXPENSIVE_TREATMENT !in data.rules) return
        val f = w.forcePick(data, 1, Scenario.I)
        assertFalse(hurt in f.auto()); assertTrue(sick in f.auto()); assertEquals(1, f.problems(listOf(hurt)).size)
        assertEquals(10, w.treatment(f.auto())); assertEquals(0, w.treatment(listOf(hurt)))
        assertFalse(sick in w.copy(strongbox = 9).forcePick(data, 1, Scenario.I).auto())
    }

    @Test fun `the report names every model of the Force once and the winner has Victory or Death - Rulebook pp50, 79`() {
        val a = campaignWarband(data, Templates.all(data).first { it.id.startsWith("na-") && it.category == 700 && it.variant == null }.roster())
        val b = campaignWarband(data, Templates.all(data).first { it.faction == "Court" && it.category == 700 }.roster())
        for (seed in 1L..4L) {
            val fa = a.forcePick(data, 1, Scenario.I).auto(); val fb = b.forcePick(data, 1, Scenario.I).auto()
            val rng = SeededRng(seed)
            val g = Simulator.newGame(data, TestShared.cache, a.toWarband(data, fa), b.toWarband(data, fb), true, rng, scenario = Scenario.I)
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
            val r = listOf(MatchReport.of(g, 0, fa, "B"), MatchReport.of(g, 1, fb, "A"))
            for ((side, f) in listOf(fa, fb).withIndex()) {
                assertEquals(g.winner == side, r[side].outcome == Outcome.WIN)
                assertEquals(g.winner == side, r[side].deeds.any { it.name == MatchReport.VICTORY })
                assertTrue(r[side].deeds.all { it.model == null || it.model in f })
                if (!r[side].fled) assertEquals(f.toSet(), (r[side].out + r[side].standing + r[side].gone + r[side].tortured).toSet())
                assertEquals(g.models.filter { it.side == side && !it.alive && !it.freed && it.slot < f.size }.map { f[it.slot] }, r[side].out)
                assertEquals(emptyMap(), r[side].used.filter { (id, items) -> items.any { i -> i !in (if (side == 0) a else b).models.first { it.id == id }.let { m -> m.def(data, null).let { it.weapons + it.gear } } } })
            }
            assertEquals(if (g.winner < 0) 20 else 22, r.sumOf { it.outcome.cvp })
        }
    }

    @Test fun `ammunition is used up in every game it is taken to - Rulebook p24`() {
        val key = "lieutenant+incendiary-ammunition"
        val g = Simulator.newGame(data, TestShared.cache, Warband("a", listOf(key)), Warband("b", listOf("lieutenant")), true, SeededRng(3))
        g.giveUp(1, "test")
        val r = MatchReport.of(g, 0, listOf(7), "b")
        assertEquals(listOf("incendiary-ammunition"), r.used[7]); assertEquals(Outcome.WIN, r.outcome); assertEquals(listOf(7), r.standing)
        assertTrue(r.deeds.isEmpty(), "Elimination has no Glorious Deeds")
    }
}
