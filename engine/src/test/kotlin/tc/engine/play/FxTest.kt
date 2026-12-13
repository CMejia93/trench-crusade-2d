package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Motion
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FxTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    @Test
    fun `the AI's moves and attacks arrive as animations the game waits for`() {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, 7L, 0, manualDeploy = false).noPause()
        s.pace = 0.02
        val fx = CopyOnWriteArrayList<Fx>(); val prompts = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.fxListener = { f, p, _ -> fx += f; prompts += p }
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> s.endActivation()
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend.NONE)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        assertTrue(fx.any { it.byAi && it.motion is Motion.Activate }, "the AI's activations are announced")
        assertTrue(fx.any { it.byAi && it.motion is Motion.Travel }, "the AI's moves are animated")
        assertTrue(prompts.any { it === Prompt.Watching }, "the UI is told to just watch")
        assertEquals(fx.map { it.id }, fx.map { it.id }.sorted())
        assertTrue(fx.all { it.ms > 0 && it.text.isNotEmpty() })
    }

    @Test
    fun `without a listener nothing waits`() {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, 8L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> s.endActivation()
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend.NONE)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(30, TimeUnit.SECONDS))
    }

    @Test
    fun `a unit can be previewed before it is activated`() {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, 9L, 0, manualDeploy = false).noPause()
        val got = CountDownLatch(1); var pv: Preview? = null
        s.listener = { p ->
            if (p is Prompt.PickModel && pv == null) {
                val m = p.candidates.first()
                pv = s.preview(m)
                got.countDown()
                s.stop()
            }
        }
        s.start()
        assertTrue(got.await(30, TimeUnit.SECONDS))
        assertTrue(pv!!.moveCells.isNotEmpty())
        assertTrue(pv!!.dashCells.isNotEmpty())
    }
}
