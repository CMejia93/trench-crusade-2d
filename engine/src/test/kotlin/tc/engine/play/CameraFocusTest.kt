package tc.engine.play

import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Status
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-98: which model the camera goes to when the player is asked something, and when it goes there. */
class CameraFocusTest {
    private val def = tc.engine.sim.TestShared.data.model("yeoman")
    private fun state(id: Int) = ModelState(id, if (id < 10) 0 else 1, id % 10, def, Pos(2 * id % 20, id))
    private val a = state(1); private val b = state(2); private val c = state(3); private val foe = state(11)
    private fun mv(m: ModelState, x: Int, y: Int) = ModelView(m.id, 'A', "m${m.id}", m.id < 10, Pos(x, y), Status.ACTIVE, 0, 6, false, 10)
    private val view = ViewState.EMPTY.copy(models = listOf(mv(a, 2, 2), mv(b, 20, 20), mv(c, 10, 2), mv(foe, 15, 15)))
    /** APP-253: once at the start of an Activation of yours, not again until the next, and not when the camera is on that unit already. */
    @Test fun `the camera goes to the next active model once`() {
        assertEquals(true, CameraFocus.starts(4 to 1, null, null)); assertEquals(true, CameraFocus.starts(6 to 2, 4 to 1, 1))
        assertEquals(false, CameraFocus.starts(4 to 1, 4 to 1, null), "you look round the table"); assertEquals(true, CameraFocus.starts(9 to 1, 4 to 1, null), "the next Turn")
        assertEquals(false, CameraFocus.starts(6 to 2, 4 to 1, 2), "the unit you had selected")
    }
    private fun at(p: Prompt, x: Double = 0.0, y: Double = 0.0) = CameraFocus.focusOf(p, view, x, y)

    @Test fun aChoiceOfModelsGoesToTheOneNearestTheView() {
        val p = Prompt.PickModel(listOf(a, b, c))
        assertEquals(a.id, at(p)); assertEquals(b.id, at(p, 22.0, 18.0)); assertEquals(c.id, at(p, 11.0, 0.0))
        assertEquals(b.id, at(Prompt.PickModel(listOf(b, c)), 18.0, 18.0), "only the candidates count")
        assertEquals(foe.id, at(Prompt.MorpheanMind(0, listOf(foe)))); assertEquals(c.id, at(Prompt.PettyNoble(0, listOf(b, c))))
    }

    @Test fun aDecisionGoesToTheModelItAffects() {
        val decisions = listOf(
            Prompt.EvadeChoice(a, foe, 0.5, 0.5, true) to a, Prompt.EvadeWhere(a, foe, 2, listOf(Pos(1, 1)), Pos(1, 1)) to a,
            Prompt.SpendOnInjury(a, foe, false, 2, 6) to foe, Prompt.SpendOnAttack(foe, a, 1) to a, Prompt.SpendOnTest(b, "Dash", 2, 1, emptyList()) to b,
            Prompt.MeatShield(a, b, foe) to a, Prompt.BlessedIcon(c, "x") to c, Prompt.Unsummon(b) to b, Prompt.SpendBlessingOnInjury(a, foe, 2, 1) to a,
            Prompt.FaithfulFollowers(a, b) to b, Prompt.StrayShot(a, tc.engine.sim.TestShared.data.weapons.values.first(), b, listOf(b, c)) to b,
            Prompt.PaySin(a, "x", 1, listOf(b)) to a,
            Prompt.ChooseCell(tc.engine.sim.CellCard(c, "t", "x", listOf(Pos(1, 1)), Pos(1, 1))) to c,
        )
        for ((p, m) in decisions) assertEquals(m.id, at(p), p::class.simpleName)
    }

    @Test fun aQuestionAboutNoModelOnTheTableLeavesTheCamera() {
        for (p in listOf(Prompt.Watching, Prompt.Starting, Prompt.GoFirst(0, 1, 2, 3), Prompt.SoundRetreat(0), Prompt.GameOver("x"), Prompt.PickModel(emptyList()))) assertNull(at(p))
        val off = view.copy(models = view.models.map { if (it.id == a.id) it.copy(pos = Pos(-1, -1)) else it })
        assertNull(CameraFocus.focusOf(Prompt.Unsummon(a), off, 0.0, 0.0), "not on the table")
    }

    @Test fun theCameraMovesWhenTheTurnPassesOrAnotherQuestionIsAsked() {
        val pick = Prompt.PickModel(listOf(a)); val evade = Prompt.EvadeChoice(a, foe, 0.5, 0.5, true)
        assertTrue(CameraFocus.moves(pick, null, true), "the turn passed")
        assertTrue(!CameraFocus.moves(pick, evade, false), "the player goes on choosing")
        assertTrue(CameraFocus.moves(evade, pick, false) && CameraFocus.moves(evade, null, false), "a new question")
        assertTrue(!CameraFocus.moves(evade.copy(target = b), evade, true), "the same question again")
    }
}
