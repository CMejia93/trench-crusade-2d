package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Terrain
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-285: the camera that follows a shot, turned and brought closer by the player. */
class FollowCameraTest {
    private val open = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private val ahead = V3(1.0, 0.0, 0.0)
    private fun near(a: V3, b: V3, why: String = "") = assertTrue((a - b).length < 1e-6, "$why $a, not $b")

    /** Inside something solid, not only grazing its edge. */
    private fun deep(b: Board, p: V3) = listOf(-0.1, 0.1).all { dx -> listOf(-0.1, 0.1).all { dz -> FollowCamera.solid(b, p + V3(dx, 0.1, dz)) } }

    @Test fun `left alone it is the chase camera`() {
        val p = V3(10.0, 1.5, 5.0)
        val (eye, look) = FollowCamera().place(open, p, ahead)
        near(eye, V3(7.0, 2.9, 5.0)); near(look, V3(11.5, 1.5, 5.0))
        val (e2, l2) = FollowCamera().turned(1e-9, 0.0).place(open, p, ahead)
        near(e2, eye, "no jump as it starts to turn"); near(l2, look)
    }

    @Test fun `its height and its distance have limits`() {
        val c = FollowCamera()
        assertEquals(80 * PI / 180, c.turned(0.0, 9.0).pitch); assertEquals(5 * PI / 180, c.turned(0.0, -9.0).pitch)
        assertEquals(1.5, c.zoomed(100.0).dist); assertEquals(15.0, c.zoomed(0.01).dist)
        assertTrue(abs(c.turned(100.0, 0.0).yaw) <= PI); assertEquals(c, c.zoomed(0.0))
    }

    /** The scene goes with the hand: dragged to the right, the camera goes to the left of the flight. */
    @Test fun `a drag to the right shows the left side`() {
        val (eye, _) = FollowCamera().turned(PI / 2, 0.0).place(open, V3(10.0, 1.5, 5.0), ahead)
        assertTrue(eye.z < 2.5 && abs(eye.x - 10.0) < 1e-6, "$eye")   // flying to +x, the left is -z
    }

    @Test fun `from the side and the front the projectile is in the middle`() {
        val p = V3(10.0, 1.5, 5.0)
        for (yaw in listOf(PI / 2, 2.0, PI, -PI / 2, -2.5)) near(FollowCamera(yaw = yaw).place(open, p, ahead).second, p, "at $yaw")
    }

    @Test fun `the eye is never inside a wall, the ground or a pit's side, and nothing solid hides the projectile`() {
        val cells = MutableList(300) { Terrain.OPEN }; val heights = MutableList(300) { 0 }
        for (y in 0 until 10) cells[y * 30 + 18] = Terrain.WALL
        for (y in 2..7) for (x in 6..9) heights[y * 30 + x] = -2
        val b = Board(30, 10, cells, heights)
        val at = listOf(V3(17.8, 0.6, 5.5), V3(18.9 + 0.3, 0.6, 5.5), V3(15.0, 0.1, 5.5), V3(8.0, -1.9, 5.0), V3(6.1, -1.0, 4.0), V3(10.3, 0.5, 5.0), V3(0.2, 0.5, 0.2))
        for (p in at) for (i in 0 until 24) for (pitch in listOf(5, 25, 60, 80)) for (dist in listOf(1.5, 3.3, 15.0)) {
            val c = FollowCamera(i * PI / 12 - PI, pitch * PI / 180, dist)
            val (eye, look) = c.place(b, p, V3(cos(0.3), 0.0, sin(0.3)))
            assertTrue(!FollowCamera.solid(b, eye), "$c of $p: $eye")
            assertTrue((eye - look).length > 0.2, "$c of $p looks at itself")
            for (k in 1..19) assertTrue(!deep(b, p + (eye - p) * (k / 20.0)), "$c of $p: something at $k from $eye")
        }
    }
}
