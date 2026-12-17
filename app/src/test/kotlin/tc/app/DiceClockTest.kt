package tc.app

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import tc.engine.play.FxTiming
import tc.engine.play.RollSpan

/** APP-93: the roll strip shows one roll test at a time, and a tap moves the sequence on. */
class DiceClockTest {
    private val beat = FxTiming.sequence(listOf(RollSpan(7, 2, FxTiming.DICE_MS)), 1.0).single()

    @Test fun `the injury dice wait until the hit has shown for a second`() {
        val c = DiceClock(10_000, beat)
        assertTrue(c.begun(0, 10_000)); assertFalse(c.settled(0, 10_999)); assertTrue(c.settled(0, 11_000))
        assertFalse(c.begun(1, 11_999)); assertTrue(c.begun(1, 12_000)); assertFalse(c.settled(1, 12_999)); assertTrue(c.settled(1, 13_000))
        assertTrue("the result still shows", c.busy(13_999)); assertFalse(c.busy(14_000))
    }

    @Test fun `a tap moves the whole sequence`() {
        val c = DiceClock(10_000, beat)
        c.start = 10_500L - FxTiming.tapTo(listOf(beat), 500)!!
        assertTrue(c.settled(0, 10_500)); assertFalse(c.begun(1, 10_500)); assertEquals(10_500L + 3000, c.over())
    }
}
