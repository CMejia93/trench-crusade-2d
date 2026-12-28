package tc.app

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import org.junit.Assert.fail

/**
 * TEST-25: waits for [ok], not for a fixed time: idle, move the clock, idle, a short real pause, until it holds. The clock moves at most
 * [CLOCK_MS]; after that only real time passes, at most [REAL_MS]. A failure says [what] and what [last] gives then.
 */
internal fun ComposeContentTestRule.until(what: String, last: () -> Any? = { null }, ok: () -> Boolean) {
    val end = System.currentTimeMillis() + REAL_MS
    var moved = 0L
    waitForIdle()
    while (!ok()) {
        if (System.currentTimeMillis() >= end) fail(what + (last()?.let { ": $it" } ?: ""))
        if (moved < CLOCK_MS) { mainClock.advanceTimeBy(STEP_MS); moved += STEP_MS }
        waitForIdle()
        Thread.sleep(10)
    }
}
private const val STEP_MS = 100L
private const val CLOCK_MS = 5_000L
private const val REAL_MS = 20_000L
