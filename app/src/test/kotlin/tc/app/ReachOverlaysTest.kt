package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.data.GameData
import tc.engine.play.Prompt
import tc.engine.sim.ModelState
import tc.engine.sim.Pos

/** MOVE-9: every cell the Dash (or the Move) reaches is drawn as such; a Retreat cell never hides one. */
class ReachOverlaysTest {
    private val a = Pos(1, 1); private val b = Pos(2, 1); private val c = Pos(3, 1); private val d = Pos(4, 1)
    private val p = Prompt.PickAction(ModelState(0, 0, 0, GameData.loadBundled().model("janissary"), Pos(0, 0)), emptyList(), emptyList(), emptyList(),
        moveCells = setOf(a), retreatCells = setOf(b, d), dashCells = setOf(a, b, c))

    @Test fun everyDashCellIsDrawnAsDash() =
        assertEquals(mapOf(a to Overlay.DASH, b to Overlay.DASH, c to Overlay.DASH, d to Overlay.RETREAT), reachOverlays(p, dashOn = true))

    @Test fun everyMoveCellIsDrawnAsMove() =
        assertEquals(mapOf(a to Overlay.MOVE, b to Overlay.RETREAT, d to Overlay.RETREAT), reachOverlays(p, dashOn = false))

    /** MOVE-13: a cell only a refused climb leads to is struck through, for the mode that is on; a cell the model can reach keeps its own overlay. */
    @Test fun refusedClimbsAreStruckThroughForTheirMode() {
        val e = Pos(5, 1); val f = Pos(6, 1)
        val q = p.copy(blockedClimbs = mapOf(e to "room", c to "movement"), dashBlockedClimbs = mapOf(f to "movement"))
        assertEquals(Overlay.BLOCKED, reachOverlays(q, dashOn = false)[e])
        assertEquals(null, reachOverlays(q, dashOn = false)[f])
        assertEquals(Overlay.BLOCKED, reachOverlays(q, dashOn = true)[f])
        assertEquals(Overlay.DASH, reachOverlays(q, dashOn = true)[c])
        assertEquals("room", blockedClimbs(q, dashOn = false)[e])
    }
}
