package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.LogAction
import tc.engine.play.LogActivation
import tc.engine.play.LogKind
import tc.engine.play.LogTurn
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.sim.Pos
import tc.engine.sim.Status

/** APP-92 (docs/plans/2026-12-17-app-92-structured-log.md): the structured log's filters, as the roll history's (APP-52). */
class GameLogFilterTest {
    private fun mv(id: Int, mine: Boolean) = ModelView(id, 'x', "m$id", mine, Pos(0, 0), Status.ACTIVE, 0, 6, false, 0)
    private val view = ViewState.EMPTY.copy(models = listOf(mv(1, true), mv(2, false), mv(3, true)))
    private fun act(actor: Int, target: Int?) = LogAction(actor, LogKind.FIGHT, "", target, emptyList(), "", emptyList(), false)
    private val log = listOf(
        LogTurn(1, listOf(LogActivation(1, 1, 1, listOf(act(1, 2))), LogActivation(1, 2, 2, listOf(act(2, 1))))),
        LogTurn(2, listOf(LogActivation(2, 3, 3, listOf(act(3, null))))),
    )

    @Test fun mineAndOpponentKeepTheActivationsOfThatSideAndDropEmptyTurns() {
        assertEquals(log, filterLog(log, view, RollFilter.ALL))
        assertEquals(listOf(1 to listOf(1), 2 to listOf(3)), filterLog(log, view, RollFilter.MINE).map { t -> t.turn to t.activations.map { it.no } })
        assertEquals(listOf(1 to listOf(2)), filterLog(log, view, RollFilter.THEIRS).map { t -> t.turn to t.activations.map { it.no } })
    }

    @Test fun aModelKeepsTheActivationsItActedOrWasActedOnIn() {
        assertEquals(listOf(1, 2), filterLog(log, view, RollFilter.MODEL, 2).flatMap { t -> t.activations.map { it.no } })
        assertEquals(emptyList<LogTurn>(), filterLog(log, view, RollFilter.MODEL, null))
    }

    @Test fun anActivationsKeyIsItsTurnAndNumber() {
        assertEquals("2/3", logKey(log[1].activations[0]))
    }

    /** APP-157: an action with a marker carries its text and the pill colour of its kind. */
    @Test fun aMarkerPillIsColouredByItsKind() {
        val a = act(1, 2).copy(markers = listOf(tc.engine.play.LogMarker(tc.engine.play.MarkerKind.BLOOD, "+1 Blood Marker on m2")))
        assertEquals(P.crimson, markerColor(a.markers.single().kind))
        assertEquals(listOf(P.crimson, P.crimson, P.amber, P.gold), tc.engine.play.MarkerKind.entries.map(::markerColor))
    }
}
