package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SIM-41: the player picks the target of each later shot of an AUTOMATIC weapon (Rulebook p.24), and Undo replays the pick. */
class AutomaticTargetPromptTest {
    private val mine = Warband("me", List(4) { "yeoman+automatic-pistol" })
    private val theirs = Warband("ai", List(10) { "wretched" })
    private fun session(seed: Long) = InteractiveSession(TestShared.data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause().apply { pace = 0.0 }

    private fun fp(s: InteractiveSession) = "t${s.state.turn} " + s.state.models.joinToString(";") { "${it.id}@${it.pos.x},${it.pos.y}:${it.status}:${it.blood}:${it.activated}" } + " log${s.log.size}"

    /** Shoots when it can and moves every later shot off the suggested target; stops at the first action prompt for which [stop] holds. */
    private fun play(s: InteractiveSession, fps: MutableList<String>, picks: MutableList<Prompt.AutomaticTarget>, stop: () -> Boolean): Boolean {
        val done = CountDownLatch(1); var stopped = false
        s.listener = { p ->
            val action = p is Prompt.Deploy || p is Prompt.PickModel || p is Prompt.PickAction
            if (action) fps += fp(s)
            if (action && stop()) { stopped = true; done.countDown() }
            else when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = p.shoots.map { it.action }.firstOrNull { it is Action.Shoot && it.weaponId == "automatic-pistol" } ?: p.moveCells.maxByOrNull { it.x }?.takeIf { p.active.pos.x < 15 }?.let { Action.Move(it) }
                    if (a != null) s.act(a) else s.endActivation()
                }
                is Prompt.AutomaticTarget -> { picks += p; s.automaticTarget(p.options.first { it !== p.suggested }) }
                is Prompt.GameOver, is Prompt.Failed -> done.countDown()
                else -> s.answerSuggested(p)
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        return stopped
    }

    @Test fun `a later shot asks for its target and Undo replays the pick (p 24)`() {
        for (seed in 1L..12L) {
            val a = session(seed); val all = ArrayList<String>(); val picks = ArrayList<Prompt.AutomaticTarget>(); var after = 0
            val found = play(a, all, picks) { picks.isNotEmpty() && after++ >= 1 }
            if (!found) { a.stop(); continue }
            val q = picks.first()
            assertTrue(q.options.size > 1 && q.suggested in q.options && q.shot in 2..q.shots, "$q")
            assertTrue(a.log.any { "shot ${q.shot} of ${q.shots}" in it }, "the log names the new target")
            val b = assertNotNull(a.undone()); a.stop()
            val again = ArrayList<String>()
            assertTrue(play(b, again, ArrayList()) { true })
            b.stop()
            assertEquals(all[all.size - 2], again.first(), "the undone game replayed the picks")
            return
        }
        error("no game asked for a later target")
    }
}
