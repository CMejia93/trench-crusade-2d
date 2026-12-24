package tc.app

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import tc.engine.play.Fx
import tc.engine.play.FxTiming
import tc.engine.play.RollSpan
import tc.engine.play.ViewState
import tc.engine.sim.AttackFx
import tc.engine.sim.DiceStep
import tc.engine.sim.Motion
import tc.engine.sim.RollEvent
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Tone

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

    // APP-209: a hit shown before a question, then the finished roll under the same id
    private fun step(label: String) = DiceStep(label, listOf(4, 4), listOf(true, true), 0, 0, 8, "SUCCESS", Tone.GOOD)
    private fun roll(vararg steps: String, id: Int = 7, open: Boolean = false) = RollEvent(id, 1, "Hellblade -> Yeoman", 1, 2, steps.map { step(it) }, "HIT", Tone.GOOD, open = open)

    @Test fun `the hit a question has shown does not roll again with the injury`() {
        val clocks = DiceClocks(); val view = ViewState.EMPTY
        val hit = roll("HIT", open = true); val first = clocks.of(hit, view, null, null)
        assertSame(first, clocks.of(hit, view, null, null))
        val spans = listOf(RollSpan(7, listOf(2, 2), shown = 1)); val beats = FxTiming.sequence(spans, 1.0)
        val fx = Fx(1, Motion.Strike(1, 2, "Hellblade", false, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.SMASH)), 3000, false, "", rollIds = listOf(7), beats = beats)
        val c = clocks.of(roll("HIT", "INJURY"), view, fx, 50_000)
        assertNotSame(first, c)
        assertTrue("the hit is down", c.settled(0, 50_000)); assertTrue(c.begun(1, 50_000)); assertFalse(c.settled(1, 50_459)); assertTrue(c.settled(1, 50_460))
        assertSame("the strip may still draw the hit alone for a moment", c, clocks.of(hit, view, fx, 50_000))
    }

    @Test fun `another roll that took the id rolls on its own`() {
        val clocks = DiceClocks(); val hit = roll("HIT", open = true)
        val first = clocks.of(hit, ViewState.EMPTY, null, null)
        val fall = RollEvent(7, 1, "FALL", 2, null, listOf(step("INJURY").copy(dice = listOf(1, 2))), "DOWN", Tone.BAD)
        assertNotSame(first, clocks.of(fall, ViewState.EMPTY, null, null)); assertSame(first, clocks.of(hit, ViewState.EMPTY, null, null))
    }
}
