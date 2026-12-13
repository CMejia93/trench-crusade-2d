package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertTrue

class HumanMoveStressTest {
    private val data = GameData.loadBundled()
    private val sets = listOf(
        listOf("yuzbasi", "janissary", "lion-of-jabir", "sultanate-sapper", "azeb-flamer"),
        listOf("praetor", "hell-knight", "pit-locust", "yoke-fiend-muzzled"),
        listOf("lieutenant", "yeoman", "shock-trooper", "mech-infantry"),
    )

    @Test fun `every offered cell has a route and every move is accepted`() {
        val problems = java.util.concurrent.CopyOnWriteArrayList<String>()
        val moves = AtomicInteger()
        for (sc in listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII)) for (side in 0..1) for ((i, a) in sets.withIndex()) {
            val b = sets[(i + 1) % sets.size]
            val s = InteractiveSession(data, Warband("me", a), Warband("ai", b), sc, 11L + i, side, manualDeploy = false).noPause()
            val done = CountDownLatch(1); val prompts = AtomicInteger()
            val rnd = java.util.Random(5)
            s.listener = { p ->
                if (prompts.incrementAndGet() > 60) done.countDown()
                when (p) {
                    is Prompt.PickModel -> s.chooseModel(p.candidates[rnd.nextInt(p.candidates.size)])
                    is Prompt.PickAction -> {
                        for (c in p.moveCells) if (s.routeFor(c) == null) problems += "${sc.id}/$side no move route $c"
                        for (c in p.dashCells) if (s.routeFor(c, dash = true) == null) problems += "${sc.id}/$side no dash route $c"
                        for (c in p.retreatCells) if (s.routeFor(c, retreat = true) == null) problems += "${sc.id}/$side no retreat route $c"
                        if (p.moveCells.isNotEmpty() && rnd.nextInt(3) > 0) { moves.incrementAndGet(); s.act(Action.Move(p.moveCells.elementAt(rnd.nextInt(p.moveCells.size)))) }
                        else if (p.dashCells.isNotEmpty() && rnd.nextBoolean()) s.act(Action.Dash(p.dashCells.first()))
                        else s.endActivation()
                    }
                    is Prompt.GameOver -> done.countDown()
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend(0, false))
                    else -> {}
                }
            }
            s.start(); val fin = done.await(20, TimeUnit.SECONDS); s.stop(); if (!fin) problems += "stalled ${sc.id}/$side/$i at ${s.prompt::class.simpleName} after ${prompts.get()} prompts"
        }
        println("moves tried: ${moves.get()}; problems: ${problems.take(10)}")
        assertTrue(problems.isEmpty(), problems.take(10).toString())
        assertTrue(moves.get() > 20)
    }
}
