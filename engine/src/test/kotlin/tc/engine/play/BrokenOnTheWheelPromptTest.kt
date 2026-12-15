package tc.engine.play

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.sim.Deployment
import tc.engine.sim.Game
import tc.engine.sim.HeuristicAi
import tc.engine.sim.OddsCache
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.Status
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * SIM-22: Broken on the Wheel (Anchorite Shrine, Trench Pilgrims compendium V1.1 p.12; Procession of the Sacred Affliction p.26) is the player's
 * choice: "At the start of each game, before deployment, you can say that one ... will be broken on the wheel".
 */
class BrokenOnTheWheelPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("pilgrims", listOf("anchorite-shrine", "trench-pilgrim", "ecclesiastic-prisoner", "trench-pilgrim"))
    private val theirs = Warband("ai", listOf("janissary", "janissary", "azeb-skirmisher"))
    private val shrine = 0; private val pilgrim = 1; private val prisoner = 2

    /** Plays to the first prompt after deployment (or the first Deploy prompt), answering the wheel with [pick]; returns every prompt seen. */
    private fun start(s: InteractiveSession, pick: (Prompt.BreakOnWheel) -> Int?, until: (Prompt) -> Boolean): List<Prompt> {
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.listener = { p ->
            seen += p
            if (until(p)) done.countDown()
            else if (p is Prompt.BreakOnWheel) s.breakOnWheel(pick(p))
            else if (p is Prompt.PainEngine) s.painEngine(true)
            else if (p is Prompt.Deploy) s.deployRest()
        }
        s.start()
        assertTrue(done.await(30, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}")
        return seen
    }

    private fun session(manual: Boolean, me: Warband = mine) = InteractiveSession(data, me, theirs, Scenario.SKIRMISH, 5L, 0, manualDeploy = manual).noPause()
    private fun live(p: Prompt) = p is Prompt.PickModel || p is Prompt.PickAction || p is Prompt.GoFirst || p is Prompt.GameOver

    @Test fun `the player may break a Pilgrim instead of the suggested Prisoner (Trench Pilgrims p12)`() {
        val s = session(manual = true)
        val seen = start(s, { pilgrim }) { it is Prompt.Deploy }
        val ask = seen.filterIsInstance<Prompt.BreakOnWheel>().single()
        assertEquals(listOf(1, 2, 3), ask.options.map { it.id }); assertEquals(prisoner, ask.suggested?.id)
        val victim = s.state.models[pilgrim]
        assertEquals(Status.OUT, victim.status); assertTrue(victim.freed)
        assertEquals(Status.ACTIVE, s.state.models[prisoner].status)
        assertTrue("on-the-wheel" in s.state.models[shrine].def.key.split('+'))
        assertFalse((s.prompt as Prompt.Deploy).remaining.any { it.id == pilgrim }, "the victim is not deployed")
        s.stopAndWait()
    }

    @Test fun `the player may break no one`() {
        val s = session(manual = true)
        start(s, { null }) { it is Prompt.Deploy }
        assertTrue(s.state.models.filter { it.side == 0 }.all { it.status == Status.ACTIVE })
        assertFalse("on-the-wheel" in s.state.models[shrine].def.key)
        s.stopAndWait()
    }

    @Test fun `a Procession is asked about its Leper-Pilgrims and Prisoners (Procession p26)`() {
        val s = session(manual = true, Warband("procession", listOf("procession-anchorite-shrine", "leper-pilgrim", "procession-ecclesiastic-prisoner")))
        val ask = start(s, { it.options.first().id }) { it is Prompt.Deploy }.filterIsInstance<Prompt.BreakOnWheel>().single()
        assertEquals(setOf("leper-pilgrim", "procession-ecclesiastic-prisoner"), ask.options.map { it.def.id }.toSet())
        s.stopAndWait()
    }

    @Test fun `automatic deployment asks the wheel too, and nothing about placing (SIM-22 D1)`() {
        val s = session(manual = false)
        val seen = start(s, { pilgrim }, ::live)
        assertEquals(1, seen.count { it is Prompt.BreakOnWheel })
        assertTrue(seen.none { it is Prompt.Deploy })
        assertEquals(Status.OUT, s.state.models[pilgrim].status)
        s.stopAndWait()
    }

    @Test fun `automatic deployment asks the Pain Engine and leaves the Altar's place to the AI (SIM-22 D1)`() {
        val s = session(manual = false, Warband("court", listOf("yoke-fiend+altar-of-torment", "wretched", "wretched")))
        val seen = start(s, { null }, ::live)
        assertEquals(1, seen.count { it is Prompt.PainEngine })
        assertTrue(seen.none { it is Prompt.DeployAltar || it is Prompt.Deploy })
        s.stopAndWait()
    }

    @Test fun `a game goes on after a model left the warband before deployment (the wheel p12, the Pain Engine)`() {
        for ((i, me) in listOf(mine, Warband("court", listOf("yoke-fiend+altar-of-torment", "wretched", "yoke-fiend"))).withIndex()) {
            val g = Simulator.newGameUndeployed(data, OddsCache(data), me, theirs, true, Scenario.SKIRMISH, ArrayList())
            val rng = SeededRng(7L + i)
            Deployment.run(g, rng, null) { error("the AI deploys everything") }
            assertEquals(1, g.models.count { it.side == 0 && it.status == Status.OUT && it.freed }, "one model left the warband")
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
            assertEquals(emptyList(), g.invariantViolations())
            assertTrue(g.turn >= 1)
        }
    }

    @Test fun `Undo after the first deployment keeps the choice`() {
        val s = session(manual = true)
        val parked = CountDownLatch(1); var placed = false
        s.listener = { p ->
            if (p is Prompt.BreakOnWheel) s.breakOnWheel(pilgrim)
            else if (p is Prompt.Deploy) {
                if (placed) parked.countDown()
                else { placed = true; val m = p.remaining.first(); s.deploy(m, p.zones.getValue(m.id).first()) }
            }
        }
        s.start()
        assertTrue(parked.await(30, TimeUnit.SECONDS))
        val n = assertNotNull(s.undone())
        val seen = start(n, { error("asked again") }) { it is Prompt.Deploy }
        assertTrue(seen.none { it is Prompt.BreakOnWheel }, "the answer was replayed")
        assertEquals(Status.OUT, n.state.models[pilgrim].status)
        n.stopAndWait()
    }
}
