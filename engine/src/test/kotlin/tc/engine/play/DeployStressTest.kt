package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

class DeployStressTest {
    private val data = GameData.loadBundled()
    private val sets = listOf(
        listOf("yuzbasi", "janissary", "lion-of-jabir", "sultanate-sapper", "azeb-flamer", "azeb-skirmisher", "brazen-bull"),
        listOf("praetor", "hell-knight", "pit-locust", "pit-locust", "pit-locust", "yoke-fiend-muzzled", "yoke-fiend-muzzled", "desecrated-saint"),
        listOf("lieutenant", "yeoman", "yeoman", "yeoman", "yeoman", "shock-trooper", "shock-trooper", "mech-infantry", "mech-infantry", "combat-medic"),
    )

    @Test fun `placing some units then deploying the rest never throws`() {
        val errors = CopyOnWriteArrayList<String>()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> errors += e.toString() + " @ " + e.stackTrace.take(4).joinToString(" < ") }
        try {
            for (sc in listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII)) for (side in 0..1) for ((i, a) in sets.withIndex()) for (placeN in listOf(0, 1, 3, 5)) {
                val b = sets[(i + 1) % sets.size]
                val s = InteractiveSession(data, Warband("me", a), Warband("ai", b), sc, 100L * placeN + i, side, manualDeploy = true).noPause()
                val reached = CountDownLatch(1); var placed = 0
                s.listener = { p ->
                    when (p) {
                        is Prompt.Deploy -> {
                            if (placed < placeN) {
                                placed++
                                val m = p.remaining[(placed * 3) % p.remaining.size]   // not always the first: each model has its own cells
                                val free = p.zoneOf(m).filter { z -> s.view.models.none { it.pos == z } }
                                s.deploy(m, free[(placed * 7) % free.size])
                            } else s.deployRest()
                        }
                        is Prompt.PickModel, is Prompt.PickAction, is Prompt.GameOver -> reached.countDown()
                        else -> {}
                    }
                }
                s.start()
                val ok = reached.await(20, TimeUnit.SECONDS)
                s.stop()
                Thread.sleep(20)
                if (!ok) errors += "no prompt after deploy: ${sc.id}/$side/$i/$placeN at ${s.prompt::class.simpleName}"
            }
        } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
        println("deploy errors: ${errors.take(8)}")
        assertTrue(errors.isEmpty(), errors.take(8).toString())
    }
}
