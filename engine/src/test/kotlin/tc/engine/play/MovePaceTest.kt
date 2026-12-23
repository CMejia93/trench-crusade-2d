package tc.engine.play

import tc.engine.sim.Motion
import tc.engine.sim.Pos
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
        assertEquals(760, travelBase(straight, false))          // x 1.375 at normal pace: about 1.05 s for 6"
        assertTrue(travelBase(straight, true) > travelBase(straight, false), "the AI's moves stay slower so they can be followed")
        assertEquals(travelBase(Motion.Travel(1, listOf(Pos(0, 0), Pos(10, 0)), "move"), false), travelBase(Motion.Travel(1, listOf(Pos(0, 0), Pos(20, 0)), "move"), false))
    }

    /** APP-195: the distance is the full Movement (Rulebook p.17); only the time it takes to cross it doubles. */
    @Test fun `your Dash takes twice the time of your Move and the opponent's is unchanged`() {
        for (inches in listOf(1, 6, 10)) {
            val move = Motion.Travel(1, listOf(Pos(0, 0), Pos(inches, 0)), "move"); val dash = move.copy(kind = "dash")
            assertEquals(2 * travelBase(move, false), travelBase(dash, false), "$inches inches")
            assertEquals(travelBase(move, true), travelBase(dash, true), "$inches inches, the opponent's")
            assertTrue(travelBase(dash, false) < travelBase(dash, true), "yours is still the quicker one")
        }
        for (kind in listOf("charge", "retreat", "evade", "forced")) {
            val m = Motion.Travel(1, listOf(Pos(0, 0), Pos(6, 0)), kind)
            assertEquals(760, travelBase(m, false), kind)
        }
        assertEquals(0, travelBase(Motion.Travel(1, listOf(Pos(0, 0)), "dash"), false), "no way left to walk")
    }
}
