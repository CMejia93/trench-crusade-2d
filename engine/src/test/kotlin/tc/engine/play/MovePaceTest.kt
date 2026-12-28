package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * APP-45 and APP-46 (docs/plans/2026-12-13-movement-and-screen-fixes.md): a move plays at one pace along its path, and its length sets its time.
 */
class MovePaceTest {
    private fun near(a: Float, b: Float, msg: String) = assertTrue(abs(a - b) < 1e-4f, "$msg: $a vs $b")

    @Test fun `a long straight run takes as long as its length`() {
        // one 4" run, then four 1" steps: the run is half of the 8" path
        val path = listOf(Pos(0, 0), Pos(4, 0), Pos(5, 0), Pos(6, 0), Pos(7, 0), Pos(8, 0))
        assertEquals(8f, FxPose.pathLength(path))
        val (x, _) = FxPose.alongPath(path, 0.5f)
        near(4f, x, "halfway in time is halfway in distance")
        val (x2, _) = FxPose.alongPath(path, 0.25f)
        near(2f, x2, "a quarter of the time is 2\" along the run")
    }

    @Test fun `diagonal steps count their length`() {
        near(2 * Math.sqrt(2.0).toFloat(), FxPose.pathLength(listOf(Pos(0, 0), Pos(1, 1), Pos(2, 2))), "two diagonal steps")
    }

    @Test fun `move time goes by distance, not path points`() {
        val straight = Motion.Travel(1, listOf(Pos(0, 0), Pos(6, 0)), "move")
        val stepped = Motion.Travel(1, (0..6).map { Pos(it, 0) }, "move")
        assertEquals(travelBase(straight, false), travelBase(stepped, false))
        assertEquals(1520, travelBase(straight, false))         // x 1.375 at normal pace: about 2.1 s for 6"
        assertTrue(travelBase(straight, true) > travelBase(straight, false), "the AI's moves stay slower so they can be followed")
        assertEquals(travelBase(Motion.Travel(1, listOf(Pos(0, 0), Pos(10, 0)), "move"), false), travelBase(Motion.Travel(1, listOf(Pos(0, 0), Pos(20, 0)), "move"), false))
    }

    /** APP-208: the distance is the full Movement (Rulebook p.17); only the time it takes to cross it doubles. */
    @Test fun `your Move takes twice the time of your Dash and the opponent's is unchanged`() {
        for (inches in listOf(1, 6, 10)) {
            val move = Motion.Travel(1, listOf(Pos(0, 0), Pos(inches, 0)), "move"); val dash = move.copy(kind = "dash")
            assertEquals(2 * travelBase(dash, false), travelBase(move, false), "$inches inches")
            assertEquals(travelBase(move, true), travelBase(dash, true), "$inches inches, the opponent's")
            assertTrue(travelBase(move, false) < travelBase(move, true), "yours is still the quicker one")
        }
        for (kind in listOf("charge", "retreat", "evade", "forced")) {
            val m = Motion.Travel(1, listOf(Pos(0, 0), Pos(6, 0)), kind)
            assertEquals(760, travelBase(m, false), kind)
        }
        assertEquals(0, travelBase(Motion.Travel(1, listOf(Pos(0, 0)), "dash"), false), "no way left to walk")
    }

    // ---------- APP-261: a climb takes as long as walking the same inches ----------
    /** One row of cells with these heights. */
    private fun row(vararg h: Int, ladders: Set<Pos> = emptySet()) = Board(h.size, 1, List(h.size) { Terrain.OPEN }, h.toList(), ladders = ladders)
    private fun walk(cells: Int, kind: String = "move", back: Boolean = false) = Motion.Travel(1, (0..cells).map { Pos(if (back) cells - it else it, 0) }, kind)
    private fun time(b: Board, m: Motion.Travel, byAi: Boolean = false) = travelBase(m, byAi, FxPose.way(b, m))

    @Test fun `a climb takes as long as walking the same inches`() {
        // 3" walked, 3" climbed, 3" walked (25 mm: it climbs half an inch before the edge, so the wall's edge is 3.5" on)
        val b = row(0, 0, 0, 0, 3, 3, 3); val flat = row(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        for (kind in listOf("move", "dash")) for (ai in listOf(false, true)) assertEquals(time(flat, walk(9, kind), ai), time(b, walk(6, kind), ai), "$kind $ai")
        val w = FxPose.way(b, walk(6)); near(9f, w.total, "as 9\" walked")
        assertEquals(3f, w.at(1 / 3f).walked, 0.01f, "a third over the ground"); assertEquals(3f, w.at(2 / 3f).walked, 0.01f, "a third up"); assertEquals(1.5f, w.at(0.5f).y, 0.01f, "half way up in the middle")
        near(6f, FxPose.travelInches(walk(6)), "the inches of the history are those over the ground")
    }

    @Test fun `a drop takes a third of a climb, a ladder down as long as up, a step of 1 inch nothing`() {
        val b = row(0, 0, 0, 0, 3, 3, 3)
        near(7f, FxPose.way(b, walk(6, back = true)).total, "3\" down is an inch's time")
        near(9f, FxPose.way(row(0, 0, 0, 0, 3, 3, 3, ladders = setOf(Pos(4, 0))), walk(6, back = true)).total, "down a ladder")
        near(6f, FxPose.way(row(0, 0, 1, 1, 0, 0, 0), walk(6)).total, "steps of 1\"")
    }

    @Test fun `the 10 inch cap is for the ground, and a part that only climbs still plays`() {
        val b = Board(21, 1, List(21) { Terrain.OPEN }, List(21) { if (it > 15) 3 else 0 })
        near(13f, FxPose.way(b, walk(20)).total, "10\" and the 3\" climbed")
        val up = Motion.Travel(1, listOf(Pos(3, 0), Pos(4, 0)), "move", listOf(tc.engine.sim.Pt(400, 50), tc.engine.sim.Pt(400, 50)))
        assertEquals(0f, FxPose.travelInches(up)); near(3f, FxPose.way(row(0, 0, 0, 0, 3), up).total, "3\" up and nowhere else")
    }
}
