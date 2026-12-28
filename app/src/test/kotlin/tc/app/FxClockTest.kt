package tc.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tc.engine.play.Fx
import tc.engine.sim.Motion
import tc.engine.sim.Pos

/** APP-258: an action never shows its end before its dice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FxClockTest {
    @get:Rule val rule = createComposeRule()
    private var playing by mutableStateOf<Pair<Fx, Long>?>(null)
    private var shown by mutableStateOf(true)
    /** The progress each composition read, with the action it was read for. */
    private val seen = mutableListOf<Pair<Int, Float>>()

    private fun start() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            if (shown) {
                val clock = remember { FxClock() }
                val fx = playing?.first
                val at = playing?.second
                LaunchedEffect(fx?.id, at) { if (fx != null) clock.play(fx, at) }
                val t = clock.at(fx, at)
                if (fx != null) seen += fx.id to t
            }
        }
        rule.waitForIdle()
    }
    private fun fx(id: Int) = Fx(id, Motion.Travel(1, listOf(Pos(0, 0), Pos(5, 0)), "move"), 2000, false, "")
    private fun play(id: Int, ago: Long = 0) { rule.runOnUiThread { playing = fx(id) to uptimeMillis() - ago }; rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    private fun run(ms: Long) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun of(id: Int) = seen.filter { it.first == id }.map { it.second }

    @Test fun theNextActionStartsFromItsBeginning() {
        start()
        play(1); run(2500)
        assertEquals(1f, of(1).last(), 0.001f)
        play(2)
        assertTrue("from the first frame: ${of(2)}", of(2).isNotEmpty() && of(2).all { it < 0.05f })
        run(500)
        assertTrue("no more than what has elapsed: ${of(2).max()}", of(2).max() <= 0.3f)
        assertTrue("and it runs: ${of(2).last()}", of(2).last() > 0.2f)
    }

    /** APP-18: a pane made in the middle of an action shows it where it is, from its first frame. */
    @Test fun aPaneMadeInTheMiddleResumes() {
        start()
        rule.runOnUiThread { shown = false }; run(50)
        play(1, ago = 1000)
        rule.runOnUiThread { shown = true }; run(50)
        assertTrue("${of(1)}", of(1).isNotEmpty() && of(1).all { it in 0.45f..0.6f })
    }

    /** APP-73: a tap moves the start; no frame shows anything but the new place or what follows it. */
    @Test fun aMovedStartIsReadAtOnce() {
        start()
        play(1); run(300)
        seen.clear()
        play(1, ago = 1000)
        assertTrue("${of(1)}", of(1).all { it in 0.45f..0.6f })
    }
}
