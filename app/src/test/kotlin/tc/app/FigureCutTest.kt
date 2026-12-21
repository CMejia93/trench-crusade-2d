package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-146: the part of an idle frame shown outside the table, for frames of 96 and 128 px. */
class FigureCutTest {
    @Test fun aShortFigureKeepsTheCutFromBefore() {
        assertEquals(FigureCut(8, 20, 72), FigureCut.of(96, 43))
        assertEquals(FigureCut(11, 27, 96), FigureCut.of(128, 40))
    }

    @Test fun aTallFigureKeepsItsHead() {
        for (frame in listOf(96, 128)) for (top in 0..frame / 3) {
            val c = FigureCut.of(frame, top)
            assertTrue("$frame/$top: $c", c.y <= top)
            assertTrue("$frame/$top: $c", c.x >= 0 && c.x + c.size <= frame && c.y + c.size <= frame)
        }
    }
}
