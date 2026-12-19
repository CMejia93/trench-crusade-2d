package tc.app

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import tc.engine.play.FxTiming
import tc.engine.play.RollSpan

/** APP-93: the roll strip shows one roll test at a time, and a tap moves the sequence on. */
class DiceClockTest {
    private val beat = FxTiming.sequence(listOf(RollSpan(7, listOf(2, 2))), 1.0).single()

    @Test fun `the injury dice wait until the hit has shown for a moment`() {
        val c = DiceClock(10_000, beat)
        assertTrue(c.begun(0, 10_000)); assertFalse(c.settled(0, 10_459)); assertTrue(c.settled(0, 10_460))
        assertFalse(c.begun(1, 11_059)); assertTrue(c.begun(1, 11_060)); assertFalse(c.settled(1, 11_519)); assertTrue(c.settled(1, 11_520))
        assertTrue("the result still shows", c.busy(12_119)); assertFalse(c.busy(12_120))
    }

    @Test fun `a tap lands every die at once`() {
        val c = DiceClock(10_000, beat)
        c.start = 10_500L - FxTiming.skipTo(listOf(beat), 500)!!
        assertTrue(c.settled(0, 10_500)); assertTrue(c.settled(1, 10_500)); assertTrue("the result shows", c.busy(10_500)); assertEquals(10_500L + 600, c.over())
        assertFalse(c.rolling(10_500))
    }
}
