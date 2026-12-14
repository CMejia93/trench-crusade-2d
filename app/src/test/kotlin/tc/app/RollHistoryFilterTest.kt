package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.sim.Pos
import tc.engine.sim.RollEvent
import tc.engine.sim.Status
import tc.engine.sim.Tone

/** APP-52 (docs/plans/2026-12-13-app-52-roll-history.md): the roll history sheet's filters and its grouping by Turn. */
class RollHistoryFilterTest {
    private fun mv(id: Int, mine: Boolean) = ModelView(id, 'A', "m$id", mine, Pos(0, 0), Status.ACTIVE, 0, 6, false, 0)
    private val view = ViewState.EMPTY.copy(models = listOf(mv(1, true), mv(2, true), mv(7, false), mv(8, false)))
    private fun roll(id: Int, turn: Int, actor: Int?, target: Int?) = RollEvent(id, turn, "r$id", actor, target, emptyList(), "", Tone.NEUTRAL)
    private val rolls = listOf(roll(1, 1, 1, 7), roll(2, 1, 7, 1), roll(3, 2, 2, 8), roll(4, 2, 8, 2), roll(5, 3, null, 7))

    @Test fun mineAreTheRollsMadeByMyModelsAndOpponentTheirs() {
        assertEquals(listOf(1, 3), filterRolls(rolls, view, RollFilter.MINE).map { it.id })
        assertEquals(listOf(2, 4, 5), filterRolls(rolls, view, RollFilter.THEIRS).map { it.id })
        assertEquals(rolls, filterRolls(rolls, view, RollFilter.ALL))
    }

    @Test fun aModelFilterKeepsTheRollsItMadeOrTookPartIn() {
        assertEquals(listOf(1, 2, 5), filterRolls(rolls, view, RollFilter.MODEL, 7).map { it.id })
        assertEquals(emptyList<Int>(), filterRolls(rolls, view, RollFilter.MODEL, null).map { it.id })
    }

    @Test fun rollsGroupByTurnNewestTurnAndRollFirst() {
        val g = rollsByTurn(rolls)
        assertEquals(listOf(3, 2, 1), g.map { it.first })
        assertEquals(listOf(2, 1), g[2].second.map { it.id })
    }
}
