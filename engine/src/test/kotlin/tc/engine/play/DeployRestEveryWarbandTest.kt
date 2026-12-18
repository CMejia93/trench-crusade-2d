package tc.engine.play

import org.junit.jupiter.api.Tag
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.MapLayout
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * APP-121 (`docs/plans/2026-12-18-app-121-auto-deploy-crash.md`): ⚡ Deploy rest (auto deploy) as the app plays it, for every warband template that
 * Quick match draws from, against a template of another faction, on every Quick-match table of every scenario, on both edges: answered at the first
 * deployment prompt, or after 1 or 3 models placed by hand, or with "Deploy my models myself" off. The game thread must not throw (an uncaught
 * exception there closes the app) and the game must reach the first Activation. Deployment.run checks each cell against `allowedCells`
 * (wholly within the Deployment Zone, Rulebook p.77, or where the model's own rule allows). TEST-4: a quick sample in the quick suite, the full set tagged slow.
 */
class DeployRestEveryWarbandTest {
    private val data = TestShared.data

    private data class Case(val mine: Roster, val theirs: Roster, val scenario: Scenario, val map: MapLayout, val side: Int, val placeN: Int, val manual: Boolean) {
        val play: Scenario get() = if (map.id == scenario.mapId) scenario else scenario.withMap(map)
        override fun toString() = "${mine.name} vs ${theirs.name}, ${scenario.id} on ${map.id}, side $side, ${if (manual) "$placeN by hand then Deploy rest" else "automatic deployment"}"
    }

    private fun faction(r: Roster) = data.model(r.models.keys.first()).faction

    /** Every template once as the player's list (and once more as the opponent), the tables and edges taken in turn so each one comes up. */
    private val cases: List<Case> by lazy {
        val all = Templates.rosters(data)
        val pool = Format.entries.flatMap { QuickMatch.eligible(data, all, it) }.distinctBy { it.models to it.variant }
        val tables = Scenario.all.flatMap { sc -> QuickMatch.tables(sc).map { sc to it } }
        pool.mapIndexed { i, mine ->
            val others = pool.filter { faction(it) != faction(mine) }.ifEmpty { pool }
            val (sc, map) = tables[i % tables.size]
            Case(mine, others[(i * 7 + 3) % others.size], sc, map, i % 2, listOf(0, 1, 3)[i % 3], i % 5 != 4)
        }
    }

    @Test fun deployRestQuickSample() = check(cases.filterIndexed { i, _ -> i % 12 == 0 })

    @Tag("slow")
    @Test fun deployRestForEveryTemplateTableAndEdge() = check(cases)

    private fun check(list: List<Case>) {
        val errors = CopyOnWriteArrayList<String>()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        val current = java.util.concurrent.atomic.AtomicReference("")
        Thread.setDefaultUncaughtExceptionHandler { _, e -> errors += "${current.get()}: $e @ " + e.stackTrace.take(5).joinToString(" < ") }
        try {
            for (c in list) {
                current.set(c.toString())
                val s = InteractiveSession(data, Rosters.warband(data, c.mine, "You"), Rosters.warband(data, c.theirs, "AI"), c.play, 1000L + list.indexOf(c), c.side,
                    manualDeploy = c.manual, blessingPrompts = true).noPause()
                val reached = CountDownLatch(1); var placed = 0
                s.listener = { p ->
                    when (p) {
                        is Prompt.Deploy -> {
                            val free = if (placed < c.placeN && !p.redeploy) p.remaining.firstNotNullOfOrNull { m -> p.zoneOf(m).firstOrNull { z -> s.view.models.none { it.pos == z } }?.let { m to it } } else null
                            if (free != null) { placed++; s.deploy(free.first, free.second) } else s.deployRest()
                        }
                        is Prompt.PickModel, is Prompt.PickAction, is Prompt.GameOver -> reached.countDown()
                        Prompt.Starting, Prompt.Watching -> {}
                        else -> s.answerSuggested(p)
                    }
                }
                s.start()
                val ok = reached.await(20, TimeUnit.SECONDS)
                s.stopAndWait()
                if (!ok) errors += "$c: no Activation after deployment, stuck at ${s.prompt::class.simpleName}"
            }
        } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
        println("APP-121 deploy rest: ${list.size} games, ${errors.size} errors")
        errors.take(20).forEach { println("  $it") }
        assertTrue(errors.isEmpty(), "${errors.size} of ${list.size} games failed:\n" + errors.take(10).joinToString("\n"))
    }
}
