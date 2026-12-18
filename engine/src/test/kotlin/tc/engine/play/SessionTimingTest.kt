package tc.engine.play

import org.junit.jupiter.api.Tag
import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * APP-39 L1: where the time goes after a human answers with an action, on the JVM (a phone is about 5-10 times slower). Prints each action's
 * [ActionTiming] and writes them to build/session-timings.txt. Animation waits are cut short here (as a skip), so they measure the engine only.
 */
@Tag("slow")
class SessionTimingTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("janissary", "janissary", "janissary", "azeb-skirmisher", "azeb-skirmisher", "yuzbasi"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir", "janissary", "janissary", "janissary"))

    @Test fun `timings of a human's Dash, Move and attacks`() {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, 7, 0, blessingPrompts = true).noPause()
        s.fxListener = { fx, _, _ -> s.skipFx(fx.id) }
        val done = CountDownLatch(1)
        var n = 0
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    n++
                    val a = (p.fights.firstOrNull() ?: p.shoots.firstOrNull() ?: p.charges.firstOrNull())?.action
                    when {
                        a != null && a !is Action.End -> s.act(a)
                        p.dashCells.isNotEmpty() && n % 2 == 0 -> s.act(Action.Dash(p.dashCells.maxBy { it.x }))
                        p.moveCells.isNotEmpty() -> s.act(Action.Move(p.moveCells.maxBy { it.x }))
                        else -> s.endActivation()
                    }
                }
                is Prompt.GameOver -> done.countDown()
                Prompt.Starting, Prompt.Watching -> {}
                else -> s.answerSuggested(p)
            }
        }
        s.start()
        assertTrue(done.await(300, TimeUnit.SECONDS))
        val lines = s.timings.map { it.text() }
        lines.forEach { println(it) }
        java.io.File("build/session-timings.txt").writeText(lines.joinToString("\n") + "\n")
        assertTrue(lines.isNotEmpty())
    }
}
