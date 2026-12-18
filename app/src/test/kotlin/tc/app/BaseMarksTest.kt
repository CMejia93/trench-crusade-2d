package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.sim.Pos
import tc.engine.sim.Status

/** APP-127: which bases are filled in their side's colour (the models that can still activate this round), and which show the ring alone. */
class BaseMarksTest {
    private fun m(id: Int, mine: Boolean, status: Status = Status.ACTIVE, activated: Boolean = false, pos: Pos = Pos(id, 0)) =
        ModelView(id, 'x', "m$id", mine, pos, status, 0, 6, activated, 0)

    private val mine = m(1, true)
    private val theirs = m(2, false)
    private val doneMine = m(3, true, activated = true)
    private val doneTheirs = m(4, false, activated = true)
    private val active = m(5, true)
    private val paired = m(6, true)
    private val down = m(7, false, status = Status.DOWN)
    private val out = m(8, true, status = Status.OUT)
    private val offTable = m(9, false, pos = Pos(-1, -1))
    private val view = ViewState.EMPTY.copy(models = listOf(mine, theirs, doneMine, doneTheirs, active, paired, down, out, offTable), activeId = 5, pairId = 6)

    @Test fun bothSidesAreFilledUntilTheyActivate() {
        assertTrue("yours, not yet activated", baseFilled(mine, view, null))
        assertTrue("the enemy's, not yet activated", baseFilled(theirs, view, null))
        assertFalse("yours, activated", baseFilled(doneMine, view, null))
        assertFalse("the enemy's, activated", baseFilled(doneTheirs, view, null))
    }

    @Test fun theActiveModelAndThePairedHalfShowTheRingAlone() {
        assertFalse("the active model", baseFilled(active, view, null))
        assertFalse("the waiting half of a paired Activation", baseFilled(paired, view, null))
    }

    @Test fun aDownModelThatHasNotActivatedIsFilled() {
        assertTrue(baseFilled(down, view, null))
    }

    @Test fun modelsOutOfActionOrOffTheTableAreNotFilled() {
        assertFalse(baseFilled(out, view, null))
        assertFalse(baseFilled(offTable, view, null))
    }

    /** While you pick a model, your side is filled exactly for the candidates; the enemy's side is unchanged. */
    @Test fun whilePickingYourSideFollowsTheCandidates() {
        val other = m(10, true)
        val v = view.copy(models = view.models + other)
        val candidates = setOf(1)
        assertTrue("a candidate", baseFilled(mine, v, candidates))
        assertFalse("yours, not activated, but a rule keeps it from activating", baseFilled(other, v, candidates))
        assertTrue("the enemy's stays filled", baseFilled(theirs, v, candidates))
        assertEquals(setOf(1, 2, 7), filledBases(v, candidates))
    }
}
