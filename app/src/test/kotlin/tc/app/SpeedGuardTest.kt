package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** APP-120: the look the 3D table gives up when the graphics card is slow. */
class SpeedGuardTest {
    private val guard = SpeedGuard()
    private var now = 1L
    private var step = 0
    /** [n] frames, [ms] apart. */
    private fun frames(n: Int, ms: Int, moving: Boolean = true) = repeat(n) { now += ms * 1_000_000L; if (guard.drawn(now, moving)) step = SpeedGuard.next(step) }

    @Test fun aSteadyTableKeepsItsLook() { frames(600, 17); frames(200, 33); assertEquals(0, step) }

    @Test fun oneSlowMomentChangesNothing() {
        frames(100, 17); frames(1, 900); frames(100, 17); assertEquals(0, step)
        frames(10, 100); frames(300, 17); assertEquals("a second of it", 0, step)
    }

    @Test fun aSlowCardGivesUpOneThingAfterAnother() {
        frames(30, 50); assertEquals(0, step)
        frames(20, 50); assertEquals(1, step)
        frames(300, 17); assertEquals("fast again: it stays", 1, step)
        frames(100, 50); assertEquals(2, step)
        frames(300, 50); assertEquals(2, step)
    }

    @Test fun framesAtRestDoNotCount() { frames(100, 200, moving = false); frames(5, 3000); assertEquals(0, step) }
}
