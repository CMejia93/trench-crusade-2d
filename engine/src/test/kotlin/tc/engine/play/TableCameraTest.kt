package tc.engine.play

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** APP-275: the wheel zooms to the pointer in 3D. */
class TableCameraTest {
    private val w = 1000.0; private val h = 700.0

    /** The ground under a pixel. */
    private fun ground(c: TableCamera, x: Double, y: Double): V3 { val d = c.ray(x, y, w, h); return c.eye + d * (c.eye.y / -d.y) }

    @Test fun thePointUnderThePointerStaysThere() {
        val r = Random(275); var kept = 0
        repeat(200) {
            val c = TableCamera(24, 30, r.nextDouble(8.0, 16.0), r.nextDouble(10.0, 20.0), r.nextInt(16), r.nextDouble(1.2, 3.0))
            val x = r.nextDouble(100.0, 900.0); val y = r.nextDouble(100.0, 600.0)
            val to = c.zoomedAt(r.nextDouble(0.8, 1.4), x, y, w, h)
            // held at the table's edge, the view can not follow
            if (to.targetX in 0.01..23.99 && to.targetZ in 0.01..29.99) {
                val at = assertNotNull(to.project(ground(c, x, y), w, h)); kept++
                assertTrue(abs(at.x - x) < 1e-6 && abs(at.y - y) < 1e-6, "$c at $x, $y went to ${at.x}, ${at.y}")
            }
        }
        assertTrue(kept > 150, "$kept were free to follow")
    }

    @Test fun theZoomKeepsItsLimitsAndTheTableItsEdge() {
        val c = TableCamera(24, 30)
        val near = (1..40).fold(c) { a, _ -> a.zoomedAt(1.15, 10.0, 10.0, w, h) }
        assertEquals(TableCamera.MAX_ZOOM, near.zoom)
        assertTrue(near.targetX in 0.0..24.0 && near.targetZ in 0.0..30.0, "$near")
        assertEquals(near, near.zoomedAt(1.15, 900.0, 600.0, w, h), "at the limit nothing slides")
        val far = (1..80).fold(near) { a, _ -> a.zoomedAt(1 / 1.15, 990.0, 690.0, w, h) }
        assertEquals(TableCamera.MIN_ZOOM, far.zoom)
        assertTrue(far.targetX in 0.0..24.0 && far.targetZ in 0.0..30.0, "$far")
    }
}
