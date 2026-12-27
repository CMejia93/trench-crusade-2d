package tc.engine.play

import tc.engine.sim.Places
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.climbs
import tc.engine.sim.movePlanH
import tc.engine.sim.moveBudgetH
import tc.engine.sim.planHazards
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** MOVE-23: the notes of a Move's preview name a Climb's Risky roll (Rulebook p.19), but none for a model with Levitate (Artillery Witch, Heretic Legions p.12), which rolls none. */
class ClimbNotesTest {
    /** The notes of every one-step climb on the Crossroads (Move left permitting) for a model [id] put at its foot. */
    private fun climbNotes(id: String): List<List<String>> {
        val s = InteractiveSession(TestShared.data, Warband("me", listOf(id)), Warband("ai", listOf("azeb-skirmisher")), Scenario.I.withMap(Places.crossroads), 7L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1); val out = ArrayList<List<String>>(); val errors = CopyOnWriteArrayList<Throwable>()
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (done.count > 0) {
                    try {
                        val g = s.state; val m = p.active; val b = g.board; val home = m.pos
                        for (i in 0 until b.width * b.height) for (to in b.neighbors(Pos(i % b.width, i / b.width))) {
                            m.pos = Pos(i % b.width, i / b.width)
                            if (!g.climbs(m.pos, to, m)) continue
                            val plan = g.movePlanH(m, to, budget = g.moveBudgetH()) ?: continue
                            if (plan.cells == listOf(to) && g.planHazards(m, plan) == listOf(m.pos to to)) out += s.routeNotes(to)
                        }
                        m.pos = home
                    } catch (e: Throwable) { errors += e }
                    done.countDown(); s.endActivation()
                }
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        s.stop()
        assertTrue(errors.isEmpty(), errors.joinToString { it.toString() })
        return out
    }

    @Test fun `a climb is noted with its Risky roll, and not for a model that levitates`() {
        val walks = climbNotes("janissary"); val floats = climbNotes("artillery-witch")
        assertTrue(walks.isNotEmpty() && walks.all { n -> n.any { "risky roll" in it } }, "${walks.firstOrNull { n -> n.none { "risky roll" in it } }} of ${walks.size}")
        assertTrue(floats.isNotEmpty(), "it climbs too")
        assertEquals(emptyList(), floats.flatten().filter { "risky roll" in it })
    }
}
