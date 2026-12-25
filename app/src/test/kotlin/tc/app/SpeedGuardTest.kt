package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** APP-120, APP-239: the look the 3D table gives up when the graphics card is slow. */
class SpeedGuardTest {
    private val guard = SpeedGuard()
    private var now = 1L
    private var step = 0
    /** [n] frames, [ms] apart. */
    private fun frames(n: Int, ms: Double, moving: Boolean = true) = repeat(n) { now += (ms * 1_000_000).toLong(); if (guard.drawn(now, moving)) step = SpeedGuard.next(step) }

    /** 60 frames a second, and the 45 a 90 Hz screen gets when every other refresh is drawn. */
    @Test fun aSteadyTableKeepsItsLook() { frames(600, 16.7); frames(600, 22.2); assertEquals(0, step) }

    @Test fun oneSlowMomentChangesNothing() {
        frames(100, 17.0); frames(1, 900.0); frames(100, 17.0); assertEquals(0, step)
        frames(3, 100.0); frames(300, 17.0); assertEquals("a few slow frames", 0, step)
    }

    @Test fun aSlowCardGivesUpOneThingAfterAnother() {
        frames(20, 50.0); assertEquals("not a second yet", 0, step)
        frames(5, 50.0); assertEquals(1, step)
        frames(300, 17.0); assertEquals("fast again: it stays", 1, step)
        frames(50, 50.0); assertEquals(2, step)
        frames(300, 50.0); assertEquals(2, step)
    }

    @Test fun thirtyFramesASecondAreTooFew() { frames(40, 33.3); assertEquals(1, step) }

    @Test fun framesAtRestDoNotCount() { frames(100, 200.0, moving = false); frames(5, 3000.0); assertEquals(0, step) }
}
