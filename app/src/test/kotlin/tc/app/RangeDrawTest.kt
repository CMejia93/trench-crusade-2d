package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.data.GameData
import tc.engine.play.Prompt
import tc.engine.play.ReachView
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt

/** MOVE-14: the ranges drawn are those of the mode that is on (MOVE-9), with its own refused climbs (MOVE-13). */
class RangeDrawTest {
    private fun box(n: Int) = listOf(listOf(Pt(0, 0), Pt(n, 0), Pt(n, n), Pt(0, n)))
    private val reach = ReachView(move = box(600), dash = box(1200), moveBlocked = mapOf(Pos(2, 0) to "room"), dashBlocked = mapOf(Pos(4, 0) to "movement"))
    private val p = Prompt.PickAction(ModelState(0, 0, 0, GameData.loadBundled().model("janissary"), Pos(0, 0)), emptyList(), emptyList(), emptyList(),
        moveCells = setOf(Pos(1, 0)), retreatCells = emptySet(), dashCells = setOf(Pos(1, 0), Pos(2, 0), Pos(3, 0)), reach = reach)

    @Test fun onlyTheRangeOfTheModeThatIsOnIsDrawn() {
        assertEquals(listOf(RangeArea(Overlay.MOVE, reach.move)), rangeOf(p, dashOn = false).areas)
        assertEquals(listOf(RangeArea(Overlay.DASH, reach.dash)), rangeOf(p, dashOn = true).areas)
    }

    @Test fun aRetreatRangeIsDrawnToo() =
        assertEquals(listOf(Overlay.RETREAT), rangeOf(p.copy(reach = ReachView(retreat = box(300))), dashOn = false).areas.map { it.kind })

    /** Each is marked where it crosses the edge of the range: the side shared with a cell in reach. */
    @Test fun refusedClimbsAreMarkedForTheirMode() {
        assertEquals(listOf(Pt(200, 50)), rangeOf(p, dashOn = false).climbs)
        assertEquals(listOf(Pt(400, 50)), rangeOf(p, dashOn = true).climbs)
        assertEquals("room", blockedClimbs(p, dashOn = false)[Pos(2, 0)])
    }

    /** APP-167: the Long Range mark sits half the range plus the base's radius from the shooter's centre, on the line, and only when the line reaches it. */
    @Test fun theAimLineMarksWhereLongRangeBegins() {
        val a = tc.engine.play.ModelView(0, 'x', "a", true, Pos(2, 5), tc.engine.sim.Status.ACTIVE, 0, 6, false, 0, baseMm = 25, atX = 2.5f, atY = 5.5f)
        val far = aimLine(a, 22.5, 5.5, 19.5, 24, true)
        val mark = far.mark!!
        assertEquals(2.5 + 12.0 + 25 / 50.8, mark.first, 1e-6); assertEquals(5.5, mark.second, 1e-6)
        assertEquals("19.5\" / 24\" · long range", far.label)
        assertEquals(12.0, far.halfRange!!, 1e-9)
        val near = aimLine(a, 9.5, 5.5, 6.5, 24, false)
        assertEquals(null, near.mark)
        assertEquals("6.5\" / 24\"", near.label)
    }
}
