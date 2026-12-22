package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A Dash split into steps (fixed-bugs.md, "split Dash"): each step subtracts what it moved, also when the first step opens
 * another prompt (Black Heart before the RISKY roll). The app keeps its Dash mode across that prompt (GameScreen.kt).
 */
class SplitDashSessionTest {
    private val data = GameData.loadBundled()

    /** Plays the human's first activation as Dash steps of at most 5", answering Black Heart with yes; returns every prompt seen and the step costs. */
    private fun dashSteps(mine: Warband, theirs: Warband, scenario: Scenario, seed: Long, pick: (List<tc.engine.sim.ModelState>) -> tc.engine.sim.ModelState): Pair<List<Prompt>, List<Int>> {
        val s = InteractiveSession(data, mine, theirs, scenario, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false
        val seen = CopyOnWriteArrayList<Prompt>(); val costs = CopyOnWriteArrayList<Int>(); val done = CountDownLatch(1)
        var actions = 0
        s.listener = { p ->
            if (done.count > 0) seen += p
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> if (done.count > 0) s.chooseModel(pick(p.candidates)) else s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (done.count > 0 && actions < 3 && p.dashCells.isNotEmpty()) {
                    actions++
                    val best = p.dashCells.mapNotNull { c -> s.routeFor(c, dash = true)?.let { c to it.second } }.filter { it.second <= 5 }.maxBy { it.second }
                    costs += best.second
                    s.act(Action.Dash(best.first))
                } else { done.countDown(); s.endActivation() }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.CastBlackHeart -> s.castBlackHeart(true)
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
                is Prompt.MortalSuffering -> s.mortalSuffering(true)
                is Prompt.Perversion -> s.perversion(true)
                is Prompt.GoFirst -> s.goFirst(true)
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        s.stop()
        return seen.toList() to costs.toList()
    }

    private fun checkBudgets(seen: List<Prompt>, costs: List<Int>) {
        val acts = seen.filterIsInstance<Prompt.PickAction>().filter { it.active.id == seen.filterIsInstance<Prompt.PickAction>().first().active.id }
        val full = acts[0].dashBudget
        assertTrue(costs.isNotEmpty() && costs[0] in 1..5, "first step ${costs.firstOrNull()}")
        assertEquals(full - costs[0], acts[1].dashBudget, "Dash left after the first step")
        // steps are shown rounded up to the inch and what is left rounded down (moves are measured in hundredths, P3): after two steps that can differ by one
        if (costs.size > 1) assertTrue(acts[2].dashBudget - (full - costs[0] - costs[1]) in 0..1, "Dash left after the second step")
        assertTrue(costs.sum() <= full + costs.size - 1, "the steps (${costs.sum()}\") pass the Dash ($full\")")
    }

    @Test fun `a split Dash subtracts each step from what is left`() {
        val (seen, costs) = dashSteps(Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I, 5L) { it.first() }   // seed 5: the Risky Dash roll succeeds (re-chosen for the jump costs of MOVE-19; seed 2 for the 40" tables, SCENARIOS-12: with seed 4 the first step climbs the parapet, a Risky roll fails and the activation ends; seed 4 before, for the 36" tables)
        checkBudgets(seen, costs)
    }

    @Test fun `a split Dash keeps its count across the Black Heart prompt of its first step`() {
        val (seen, costs) = dashSteps(Warband("me", listOf("praetor+black-heart", "hell-knight")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.SKIRMISH, 1L) { c -> c.firstOrNull { "black-heart" in it.def.abilities } ?: c.first() }   // seed 1: the first Dash's Risky roll succeeds (re-chosen after the SCENARIOS-6 broken wall tops; seed 4 before, seed 2 before that)
        val first = seen.indexOfFirst { it is Prompt.PickAction }
        val second = seen.withIndex().indexOfFirst { (i, p) -> i > first && p is Prompt.PickAction }
        assertTrue(second > first + 1 && seen.subList(first + 1, second).any { it is Prompt.CastBlackHeart }, "the first Dash step asks about Black Heart before the next step: ${seen.map { it::class.simpleName }}")
        checkBudgets(seen, costs)
    }
}
