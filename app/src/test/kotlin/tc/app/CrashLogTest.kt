package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-121 (docs/plans/2026-12-18-app-121-auto-deploy-crash.md, step 3): what the crash log keeps for one crash. */
class CrashLogTest {
    @Test fun aReportHoldsTimeVersionThreadAndTheWholeTrace() {
        val e = IllegalArgumentException("(3, 4) is not a legal cell for Janissary")
        val text = CrashLog.report(java.util.Date(0), "0.2.500 (500)", "game", CrashLog.stackOf(e))
        val lines = text.lines()
        assertTrue(lines[0], lines[0].startsWith("Time: 19"))
        assertEquals("Version: 0.2.500 (500)", lines[1])
        assertEquals("Thread: game", lines[2])
        assertEquals("java.lang.IllegalArgumentException: (3, 4) is not a legal cell for Janissary", lines[4])
        assertTrue(text, "CrashLogTest" in text)
        assertTrue(text.endsWith("\n"))
    }
}
