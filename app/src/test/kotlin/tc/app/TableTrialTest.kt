package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-239: the table's size on a sharp screen, and what "Time the 3D table" works out. */
class TableTrialTest {
    @Test fun noMoreThanTwoPixelsToThePoint() {
        assertEquals("an iPhone 17 Pro", 1748 to 804, tablePixels(2622, 3.0, 2.0) to tablePixels(1206, 3.0, 2.0))
        assertEquals(1311, tablePixels(2622, 3.0, 1.5))
        assertEquals("a screen no sharper keeps its own", 1920, tablePixels(1920, 1.0, 2.0))
        assertEquals(2400, tablePixels(2400, 2.0, 2.0))
        assertEquals(1, tablePixels(1, 3.0, 2.0))
    }

    @Test fun aScreenThatIsNotSharperHasFewerLooks() {
        assertEquals(TrialLook.entries, TrialLook.on(3.0))
        assertFalse(TrialLook.FULL in TrialLook.on(2.0)); assertTrue(TrialLook.LESS in TrialLook.on(2.0))
        assertFalse(TrialLook.LESS in TrialLook.on(1.0))
    }

    @Test fun framesASecondAndTheSlowestOnes() {
        val even = List(101) { it * 20.0 }
        assertEquals(50.0, TableTimes(even, 0, 0.0).fps, 0.01)
        val at = ArrayList<Double>(); var t = 0.0
        repeat(101) { at += t; t += if (it % 10 == 9) 100.0 else 10.0 }
        assertEquals(100.0, TableTimes(at, 0, 0.0).slowest, 0.01)
        assertEquals(0.0, TableTimes(listOf(5.0), 3, 1.0).fps, 0.0)
        assertTrue(TableTimes(even, 7, 101.0).line("x", 10, 20).let { "10x20" in it && "50 fps" in it && "7 " in it })
    }

    @Test fun theViewEndsWhereItBegan() {
        assertEquals(0.0, TableTrial.spin(0), 1e-9)
        assertEquals(0.0, TableTrial.spin(TableTrial.WARM_MS + TableTrial.COUNT_MS), 1e-9)
    }
}
