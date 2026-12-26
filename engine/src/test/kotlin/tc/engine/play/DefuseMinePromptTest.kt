package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.GameState
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.canStandAt
import tc.engine.sim.movePlanH
import tc.engine.sim.moveBudgetH
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SIM-40: the player is asked whether a Combat Engineer halts to defuse a mine it moves into contact with (Prussia p.29, "you can say"). */
class DefuseMinePromptTest {
    private val mine = Warband("me", listOf("combat-engineer", "combat-engineer", "lieutenant", "yeoman"))
    private val theirs = Warband("ai", listOf("janissary", "janissary", "dervish"))

    private class Seen { var card: Prompt.DefuseMine? = null; var contact = Pos(-1, -1); var end = Pos(-1, -1); var after = Pos(-1, -1); var minesLeft = -1; var preview: List<TestView>? = null }

    /** Moves the first Engineer along a route with a mine on its fourth cell, answering the card with [yes]. */
    private fun run(yes: Boolean): Seen {
        val s = InteractiveSession(TestShared.data, mine, theirs, Scenario.SKIRMISH, 4, 0, manualDeploy = false, blessingPrompts = true).noPause()
        val seen = Seen(); val done = CountDownLatch(1); var moved = false
        s.listener = { p ->
            when {
                p is Prompt.GameOver || p is Prompt.Failed -> done.countDown()
                p is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { "defuse-mine" in it.def.abilities } ?: p.candidates.first())
                p is Prompt.DefuseMine -> { seen.card = p; seen.contact = p.engineer.pos; s.defuseMine(yes) }
                p is Prompt.PickAction && moved -> {
                    seen.card?.let { seen.after = it.engineer.pos }; seen.minesLeft = s.state.mines.size
                    done.countDown()
                }
                p is Prompt.PickAction -> {
                    val g = s.state; val m = p.active
                    // it halts on the cell before the mine, so its base can stand there (Rulebook p.19)
                    val route = if ("defuse-mine" !in m.def.abilities) null else p.moveCells.mapNotNull { g.movePlanH(m, it, budget = g.moveBudgetH()) }.filter { pl ->
                        pl.cells.size >= 5 && pl.cells[3].let { c -> cheb(c, m.pos) > 1 && pl.cells.take(2).none { cheb(c, it) <= 1 } } && g.canStandAt(m, tc.engine.sim.Pt.centreOf(pl.cells[2])) }.maxByOrNull { it.cells.size }
                    if (route == null) s.endActivation()
                    else {
                        moved = true; g.mines += GameState.Mine(setOf(route.cells[3]), 99); seen.end = route.cells.last()
                        seen.preview = s.routeTests(seen.end)
                        s.act(Action.Move(seen.end))
                    }
                }
                else -> s.answerSuggested(p)
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "the game did not get there: ${s.prompt}")
        s.stop()
        return seen
    }
    private fun cheb(a: Pos, b: Pos) = maxOf(Math.abs(a.x - b.x), Math.abs(a.y - b.y))

    @Test fun `walking past goes on to where the model was sent and leaves the mine (Prussia p29)`() {
        val seen = run(false)
        val card = assertNotNull(seen.card, "no Defuse Mine card")
        assertFalse(card.ownMine)
        assertEquals(1, cheb(seen.contact, card.mineCells.single()), "asked where it touches the mine")
        assertEquals(seen.end, seen.after); assertEquals(1, seen.minesLeft)
        assertTrue(seen.preview!!.none { "MINE" in it.label.uppercase() }, "the preview does not guess the player's answer: ${seen.preview}")
    }

    @Test fun `saying yes halts the model at the mine (Prussia p29)`() {
        val seen = run(true)
        assertNotNull(seen.card, "no Defuse Mine card")
        assertEquals(seen.contact, seen.after, "it halts whatever the roll")
    }
}
