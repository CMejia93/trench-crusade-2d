package tc.engine.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ViewportTest {
    @Test fun aMapThatFitsOnScreenShowsEveryCell() {
        assertEquals(0..36, Viewport.visible(offset = 10f, cell = 10f, extent = 400f, count = 37))
    }

    @Test fun aZoomedMapShowsOnlyWhatTouchesTheScreenPlusOneCell() {
        // cell 100 px, map scrolled 1234 px left: cell 12 starts at -34, cells 12..? cover 0..400 px
        val r = Viewport.visible(offset = -1234f, cell = 100f, extent = 400f, count = 43)
        assertEquals(11..17, r)
        // every cell that touches the screen is inside the range
        for (i in 0 until 43) {
            val left = -1234f + i * 100f
            if (left + 100f > 0f && left < 400f) assertTrue(i in r, "cell $i touches the screen")
        }
    }

    @Test fun neverLeavesTheMap() {
        assertTrue(Viewport.visible(offset = 500f, cell = 100f, extent = 250f, count = 3).isEmpty(), "a map scrolled off to the right shows nothing")
        val far = Viewport.visible(offset = -100000f, cell = 10f, extent = 400f, count = 37)
        assertTrue(far.isEmpty() || far.last <= 36)
        assertTrue(Viewport.visible(offset = 0f, cell = 10f, extent = 400f, count = 37).last <= 36)
    }

    @Test fun degenerateInputsGiveNothingInsteadOfCrashing() {
        assertTrue(Viewport.visible(0f, 0f, 400f, 10).isEmpty())
        assertTrue(Viewport.visible(0f, 10f, 400f, 0).isEmpty())
    }

    @Test fun everySamplePanAndZoomKeepsAllVisibleCells() {
        for (cellPx in listOf(8f, 22f, 37.5f, 80f, 150f)) for (off in listOf(40f, 0f, -17.3f, -500f, -2000f)) {
            val r = Viewport.visible(off, cellPx, 700f, 43)
            for (i in 0 until 43) {
                val left = off + i * cellPx
                if (left + cellPx > 0f && left < 700f) assertTrue(i in r, "cell $i at cell=$cellPx offset=$off")
            }
        }
    }
}
