package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The map shows what the ground does only while a move is being planned. */
class TerrainViewTest {
    private val data = GameData.loadBundled()
    private val me = ModelState(0, 0, 0, data.model("janissary"), Pos(3, 3))
    private val foe = ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(9, 3))

    private fun pick(moves: Set<Pos> = setOf(Pos(4, 3)), retreats: Set<Pos> = emptySet()) =
        Prompt.PickAction(me, emptyList(), emptyList(), emptyList(), moves, retreats, moves, moveBudget = 6, dashBudget = 6)

    private fun vis(prompt: Prompt, armed: Action? = null, route: Boolean = false, intent: Boolean = false, legend: Boolean = false, previewing: Boolean = false) =
        TerrainView.propsVisible(prompt, armed, route, intent, legend, previewing)

    @Test fun hiddenWhileAUnitSimplyWaitsForAnOrder() {
        assertFalse(vis(pick()))
        assertFalse(vis(pick(retreats = setOf(Pos(2, 3)))), "a Retreat that is only offered does not show the ground")
    }

    @Test fun shownOnceMoveOrDashWasPressed() {
        assertTrue(vis(pick(), intent = true))
    }

    @Test fun shownWhileARouteWaitsForConfirmationWhicheverMoveItIs() {
        assertTrue(vis(pick(), route = true))
        assertTrue(vis(pick(retreats = setOf(Pos(2, 3))), route = true), "a Retreat route")
    }

    @Test fun shownWhenAChargeIsLockedInButNotForAnAttack() {
        assertTrue(vis(pick(), armed = Action.Charge(foe.id)))
        assertTrue(vis(pick(), armed = Action.Charge(foe.id, dive = true)))
        assertFalse(vis(pick(), armed = Action.Shoot(foe.id, "rifle")), "a shot does not move the model")
        assertFalse(vis(pick(), armed = Action.Fight(foe.id, "sword")))
    }

    @Test fun shownWhenAChargeCanWrapRoundItsTarget() {
        assertTrue(vis(Prompt.ChargeWrap(me, foe, Pos(8, 3), emptyList(), 2)))
    }

    @Test fun shownWhileAUnitsReachIsPreviewedButNotWhenNoUnitIsPicked() {
        val pm = Prompt.PickModel(listOf(me))
        assertTrue(vis(pm, previewing = true))
        assertFalse(vis(pm, previewing = false))
    }

    @Test fun theLegendKeyAlwaysShowsIt() {
        for (p in listOf(pick(), Prompt.PickModel(listOf(me)), Prompt.Watching, Prompt.Starting, Prompt.GameOver("x"))) assertTrue(vis(p, legend = true), "$p")
    }

    @Test fun hiddenWhereNothingIsBeingMoved() {
        for (p in listOf(Prompt.Watching, Prompt.Starting, Prompt.GameOver("x"), Prompt.Deploy(listOf(me), mapOf(me.id to setOf(Pos(0, 0)))),
            Prompt.SpendOnTest(me, "Dash", 1, 1, listOf(0.5, 0.3)), Prompt.PaySin(me, "spell", 1, listOf(me)))) {
            assertFalse(vis(p), "$p")
            // a stale flag from the previous prompt must not leak through
            assertFalse(vis(p, route = true, intent = true), "$p with stale flags")
        }
    }
}
