package tc.engine.play

import tc.engine.sim.TestShared
import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

class FullGameStressTest {
    private val data = TestShared.data
    private val sets = listOf(
        mapOf("yuzbasi" to 1, "janissary" to 1, "lion-of-jabir" to 2, "sultanate-sapper" to 2, "azeb-flamer" to 2),
        mapOf("yuzbasi" to 1, "jabirean-alchemist" to 1, "janissary" to 1, "lion-of-jabir" to 1, "azeb-skirmisher" to 1, "azeb-flamer" to 3),
        mapOf("praetor" to 1, "hell-knight" to 1, "pit-locust" to 3, "yoke-fiend-muzzled" to 2),
        mapOf("praetor" to 1, "sorcerer" to 1, "hunter-left-hand-path" to 1, "yoke-fiend-muzzled" to 3, "desecrated-saint" to 1),
        mapOf("lieutenant" to 1, "yeoman" to 4, "shock-trooper" to 2, "combat-engineer" to 1, "mech-infantry" to 2, "combat-medic" to 1),
        mapOf("lieutenant" to 1, "sniper-priest" to 2, "yeoman" to 2, "shock-trooper" to 3, "combat-engineer" to 1, "mech-infantry" to 1),
    ).map { m -> m.flatMap { (k, n) -> List(n) { k } } }

    @org.junit.jupiter.api.Tag("slow")
    @Test fun `random human play against the AI never throws`() {
        val errors = CopyOnWriteArrayList<String>()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> errors += e.toString() + " @ " + e.stackTrace.take(5).joinToString(" < ") }
        var games = 0; var finished = 0
        try {
            for (sc in listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII)) for (i in sets.indices) for (k in 0..2) {
                val side = (i + k) % 2      // each warband set and deployment mode is played from both seats across the three variants, not all six
                val a = sets[i]; val b = sets[(i + 1 + k * 2) % sets.size]
                val s = InteractiveSession(data, Warband("me", a), Warband("ai", b), sc, 31L * i + k, side, manualDeploy = k != 1).noPause()
                val done = CountDownLatch(1); val rnd = java.util.Random(i * 10L + k)
                val steps = java.util.concurrent.atomic.AtomicInteger()
                s.listener = { p ->
                    steps.incrementAndGet()
                    when (p) {
                        is Prompt.Deploy -> if (rnd.nextBoolean()) s.deployRest() else s.deploy(p.remaining.first(), p.zoneOf(p.remaining.first()).filter { z -> s.view.models.none { it.pos == z } }.let { it[rnd.nextInt(it.size)] })
                        is Prompt.PickModel -> s.chooseModel(p.candidates[rnd.nextInt(p.candidates.size)])
                        is Prompt.PickAction -> {
                            val all = ArrayList<Action>()
                            all += p.shoots.map { it.action }; all += p.fights.map { it.action }; all += p.charges.map { it.action }; all += p.casts.map { it.action }
                            p.moveCells.firstOrNull()?.let { all += Action.Move(p.moveCells.elementAt(rnd.nextInt(p.moveCells.size))) }
                            p.dashCells.firstOrNull()?.let { all += Action.Dash(p.dashCells.elementAt(rnd.nextInt(p.dashCells.size))) }
                            p.retreatCells.firstOrNull()?.let { all += Action.Retreat(p.retreatCells.elementAt(rnd.nextInt(p.retreatCells.size))) }
                            if (all.isEmpty() || rnd.nextInt(4) == 0) s.endActivation() else s.act(all[rnd.nextInt(all.size)])
                        }
                        is Prompt.SpendOnTest -> s.spendOnTest(0)
                        is Prompt.SpendOnAttack -> s.spendOnAttack(rnd.nextInt(p.maxMarkers + 1))
                        is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend(0, false))
                        is Prompt.GameOver -> done.countDown()
                        else -> s.answerSuggested(p)
                    }
                }
                s.pace = 0.0
                games++
                s.start()
                // TEST-2: a game fails only when it stops making progress (no prompt for 5 s) or takes over 2 minutes, so a machine busy
                // with other test classes in parallel no longer fails a game that is merely slow
                val began = System.nanoTime(); var seen = -1; var stuck = false
                while (!done.await(5, TimeUnit.SECONDS)) {
                    val now = steps.get()
                    if (now == seen || System.nanoTime() - began > 120_000_000_000L) { stuck = true; break }
                    seen = now
                }
                if (!stuck) finished++ else errors += "unfinished ${sc.id}/$side/$i/$k at ${s.prompt::class.simpleName} after ${steps.get()} prompts, turn ${s.view.turn}"
                s.stopAndWait()
            }
        } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
        println("games=$games finished=$finished errors: ${errors.take(8)}")
        assertTrue(errors.isEmpty(), errors.take(8).toString())
    }
}
