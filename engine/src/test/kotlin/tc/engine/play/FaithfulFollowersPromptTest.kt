package tc.engine.play

import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.followerFor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SIM-3, the player's side of Faithful Followers (Mendelist Ammo Monk, Mercenaries compendium V1.1 p.7): the question, the switch and Undo. */
class FaithfulFollowersPromptTest {
    private val mine = Warband("tp", listOf("trench-pilgrim", "ammo-monk-pilgrims", "trench-pilgrim", "trench-pilgrim", "ammo-monk-pilgrims", "trench-pilgrim"))
    private val theirs = Warband("ai", listOf("azeb-skirmisher", "azeb-skirmisher"))
    private val open = ArrayList<InteractiveSession>()
    @AfterTest fun stop() { for (s in open) s.stopAndWait() }

    /** Runs [s] until a prompt [until] accepts; picks a model next to a Monk whenever it can. */
    private fun drive(s: InteractiveSession, until: (Prompt) -> Boolean): Prompt? {
        open += s
        val stop = CountDownLatch(1); var hit: Prompt? = null
        s.listener = { p ->
            if (until(p)) { hit = p; stop.countDown() }
            else when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { s.state.followerFor(it) != null } ?: p.candidates.first())
                is Prompt.PickAction -> s.endActivation()
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.FaithfulFollowers -> s.faithfulFollowers(true)
                is Prompt.GameOver -> stop.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(stop.await(90, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}")
        return hit
    }
    /** A game stopped at its first Faithful Followers question. */
    private fun asked(): Pair<InteractiveSession, Prompt.FaithfulFollowers> {
        for (seed in 1L..20L) {
            val s = InteractiveSession(TestShared.data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true)
            s.pace = 0.0; s.endPauseMs = 0
            (drive(s) { it is Prompt.FaithfulFollowers } as? Prompt.FaithfulFollowers)?.let { return s to it }
        }
        error("no model started its Activation next to a Monk in 20 games")
    }
    /** Answers the open prompt with [go] and waits for the next one [want] accepts. */
    private fun next(s: InteractiveSession, want: (Prompt) -> Boolean, go: () -> Unit): Prompt {
        val l = CountDownLatch(1); var got: Prompt? = null
        s.listener = { p -> if (got == null && want(p)) { got = p; l.countDown() } }
        go()
        assertTrue(l.await(30, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}")
        return got!!
    }

    @Test fun `yes Activates both, the switch is offered apart from the ACTIONS, and each ends on its own`() {
        val (s, q) = asked()
        assertFalse(q.monk.activated, "asked before the Monk is Activated")
        val a = next(s, { it is Prompt.PickAction }) { s.faithfulFollowers(true) } as Prompt.PickAction
        assertEquals(q.monk.id, a.active.id, "the Monk acts first")
        assertEquals(q.model.id, s.view.pairId, "the view names the waiting model")
        assertTrue(a.casts.none { it.action == a.switchTo }, "switching is not listed as an ACTION")
        val b = next(s, { it is Prompt.PickAction }) { s.act(assertNotNull(a.switchTo)) } as Prompt.PickAction
        assertEquals(q.model.id, b.active.id)
        assertEquals(q.monk.id, s.view.pairId)
        val c = next(s, { it is Prompt.PickAction }) { s.endActivation() } as Prompt.PickAction
        assertEquals(q.monk.id, c.active.id, "the other half carries on")
        assertNull(c.switchTo); assertNull(s.view.pairId)
    }

    @Test fun `no leaves the Monk for a later Activation`() {
        val (s, q) = asked()
        val a = next(s, { it is Prompt.PickAction }) { s.faithfulFollowers(false) } as Prompt.PickAction
        assertEquals(q.model.id, a.active.id)
        assertFalse(q.monk.activated); assertNull(a.switchTo); assertNull(s.view.pairId)
    }

    @Test fun `Undo after the answer goes back to picking a model`() {
        val (s, _) = asked()
        next(s, { it is Prompt.PickAction }) { s.faithfulFollowers(true) }
        val n = assertNotNull(s.undone())
        val first = drive(n) { it !== Prompt.Starting && it !== Prompt.Watching }
        assertTrue(first is Prompt.PickModel, "back at ${first?.let { it::class.simpleName }}")
        assertTrue(n.state.models.none { it.side == 0 && it.activated && it.id == s.state.active?.id })
    }
}
