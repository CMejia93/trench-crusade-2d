package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.i18n.Tr
import tc.engine.play.Prompt

/** APP-239: the page's own timings of a match played in its Worker, with a clock that goes by hand. */
class AnswerClockTest {
    private var told = 0
    private val clock = AnswerClock { told++ }
    private val choice = Prompt.Failed("", "")
    private fun frames(from: Long, to: Long, step: Long = 10) { for (t in from..to step step) clock.frame(t) }
    private fun line(shows: String, first: Int, next: Int, gap: Int) = Tr.t("ui.timings.answer", "to" to "Failed", "shows" to shows, "first" to first, "choice" to next, "gap" to gap)

    @Test fun theFirstNewsTheNextChoiceAndTheLongestStop() {
        clock.asked(0, choice)
        frames(0, 1000)
        clock.tap(1005)
        frames(1010, 1200)
        clock.news(1230, "Travel")
        frames(1290, 3000)          // 90 ms without a frame
        clock.asked(3005, choice)
        frames(3310, 3500)          // 310 ms: the choice being drawn counts
        assertEquals("not told before the screen has drawn it", emptyList<String>(), clock.lines)
        frames(3510, 3600)
        assertEquals(listOf(line("Travel", 225, 2000, 310)), clock.lines)
        assertEquals(1, told)
    }

    @Test fun twoAnswersInARow() {
        clock.asked(0, choice); frames(0, 100)
        clock.tap(100); clock.asked(300, choice)
        frames(110, 400)
        clock.tap(400); clock.asked(500, choice)     // before the first one's half second is over
        assertEquals(listOf(line("Failed", 200, 200, 10)), clock.lines)
        frames(410, 1100)
        assertEquals(listOf(line("Failed", 200, 200, 10), line("Failed", 100, 100, 10)), clock.lines)
    }

    @Test fun onlyAnAnswerCounts() {
        clock.tap(10); clock.asked(20, choice)       // nothing was asked yet
        clock.tap(30); clock.tap(800)                // the last tap is the answer
        clock.news(900, "Travel"); clock.tap(950)    // nobody asks: a tap on the map
        clock.asked(1000, Prompt.Watching); clock.asked(2000, choice)
        frames(2010, 3000)
        assertEquals(listOf(line("Travel", 100, 1200, 10)), clock.lines)
    }

    @Test fun theLastFewAreKept() {
        clock.asked(0, choice)
        for (i in 1..6) { clock.tap(i * 1000L); clock.asked(i * 1000L + i, choice); frames(i * 1000L + 10, i * 1000L + 600) }
        assertEquals(TIMINGS_SHOWN, clock.lines.size)
        assertEquals(line("Failed", 6, 6, 400), clock.lines.last().replace(Regex("\\d+ ms$"), "400 ms"))
        assertTrue("frames a second: ${clock.fps}", clock.fps in 1..110)
    }
}
