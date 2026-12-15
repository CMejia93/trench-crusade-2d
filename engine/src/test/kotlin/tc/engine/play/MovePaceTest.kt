package tc.engine.play

import tc.engine.sim.Motion
import tc.engine.sim.Pos
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * APP-45 and APP-46 (docs/plans/2026-12-13-movement-and-screen-fixes.md): a move plays at one pace along its path, its length sets its time,
 * and a two-finger twist settles on the 45° steps.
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

    @Test fun `a twist settles on the nearest 45 degree step`() {
        val cam = TableCamera(24, 24)
        val yaw0 = cam.yaw
        fun deg(c: TableCamera) = Math.toDegrees(c.yaw - yaw0)
        // APP-46 step 2: two thumbs at the lower corners, dragged sideways together
        assertTrue(TableCamera.thumbGrip(100.0, 600.0, 1400.0, 650.0, 1600.0, 800.0) && TableCamera.thumbGrip(1400.0, 650.0, 100.0, 600.0, 1600.0, 800.0))
        assertTrue(!TableCamera.thumbGrip(100.0, 300.0, 1400.0, 650.0, 1600.0, 800.0) && !TableCamera.thumbGrip(700.0, 600.0, 900.0, 650.0, 1600.0, 800.0), "a pinch in the middle is not a grip")
        assertEquals(-45.0, cam.thumbed(400.0, 1600.0).spinDeg, 1e-9); assertEquals(Math.floorMod(cam.turn - 1, TableCamera.STEPS), cam.thumbed(400.0, 1600.0).settled().turn)
        val small = cam.twisted(10.0).settled()
        assertEquals(cam.turn, small.turn, "a 10 degree twist goes back")
        assertEquals(10.0, deg(small), 1e-6, "and starts from where the fingers left it")
        val one = cam.twisted(30.0).settled()
        assertEquals(Math.floorMod(cam.turn + 1, TableCamera.STEPS), one.turn, "30 degrees is one step")
        assertEquals(30.0, deg(one), 1e-6, "the view does not jump when the fingers lift")
        assertEquals(Math.floorMod(cam.turn + 2, TableCamera.STEPS), cam.twisted(100.0).settled().turn, "100 degrees is two steps")
        assertEquals(Math.floorMod(cam.turn - 1, TableCamera.STEPS), cam.twisted(-20.0).settled().turn, "the other way")
    }
}
