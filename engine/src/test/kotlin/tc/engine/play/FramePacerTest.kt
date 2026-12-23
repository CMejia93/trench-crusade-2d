package tc.engine.play

import tc.engine.sim.Status
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** APP-206: the 3D table is drawn only when something changes, and at most 60 times a second ([FramePacer]). */
class FramePacerTest {
    private val hz120 = 1_000_000_000L / 120
    private fun rested() = FramePacer().apply { var t = 0L; while (left > 0) { drawn(t); t += 1 } }

    /** Runs [seconds] of refreshes every [step] ns from [from] and counts the frames drawn. */
    private fun run(p: FramePacer, step: Long, seconds: Int = 1, from: Long = 10_000_000_000L, each: (Long) -> Unit = {}): Int {
        var n = 0
        for (i in 0 until seconds * 1_000_000_000L / step) { val now = from + i * step; each(now); if (p.shouldDraw(now)) { p.drawn(now); n++ } }
        return n
    }

    @Test fun `a new table is drawn and then rests`() {
        assertEquals(FramePacer.AFTER_CHANGE, run(FramePacer(), hz120))
        assertEquals(0, run(rested(), hz120))
    }

    @Test fun `sixteen idle figures draw five frames a second`() {
        val dir = listOf(File("../app/src/main/assets/sprites/court"), File("app/src/main/assets/sprites/court")).first { it.isDirectory }
        val atlas = SpriteAtlas.parse(File(dir, "praetor.json").readText())
        // also after days without a restart, when the phone's clock no longer fits a Float exactly
        for (upMs in listOf(10_000L, 400_000_000L)) {
            fun frames(now: Long) = (1..16).map { SpriteRows.atRest(atlas, it, Status.ACTIVE)!!.frameAt(SpriteRows.idleClock(upMs + now / 1_000_000)) }
            val p = rested(); var shown = frames(0)
            val n = run(p, hz120, seconds = 4, from = 50_000_000L) { now -> val f = frames(now); if (f != shown) { shown = f; p.touch(1) } }
            assertEquals(4 * 5, n, "up $upMs ms")
        }
    }

    @Test fun `at most 60 frames a second at 120 Hz and every refresh at 60 Hz`() {
        val fast = FramePacer(); assertEquals(60, run(fast, hz120) { fast.touch() })
        val slow = FramePacer(); assertEquals(60, run(slow, 1_000_000_000L / 60) { slow.touch() })
    }

    @Test fun `a refused frame is drawn at the next refresh`() {
        val p = rested(); val t = 5_000_000_000L
        p.touch(1)
        assertTrue(p.shouldDraw(t))                 // refused: drawn() is not called
        assertTrue(p.shouldDraw(t + hz120))
        p.drawn(t + hz120)
        assertFalse(p.shouldDraw(t + 10 * hz120))
    }

    @Test fun `an idle change keeps the larger count of a change before it`() {
        val p = rested()
        p.touch(); p.touch(1)
        assertEquals(FramePacer.AFTER_CHANGE, p.left)
        p.drawn(1L); p.touch(1)
        assertEquals(FramePacer.AFTER_CHANGE - 1, p.left)
    }
}
