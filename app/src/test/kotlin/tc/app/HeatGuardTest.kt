package tc.app

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-206: severe heat turns the battery saver on for the rest of that match only, and says so once. */
class HeatGuardTest {
    @After fun off() = Settings.setBatterySaver(false)

    @Test fun severeHeatSavesForTheRestOfTheMatch() {
        val match = Any()
        assertFalse(HeatGuard.report(null, match)); assertFalse(HeatGuard.report(2, match))
        assertFalse(HeatGuard.saving(match))
        assertTrue(HeatGuard.report(3, match))
        assertFalse("told once", HeatGuard.report(4, match))
        assertFalse(HeatGuard.report(0, match))
        assertTrue("stays on after the phone cools", HeatGuard.saving(match))
        assertFalse("the saved option does not change", Settings.batterySaver)
        assertFalse("the next match starts without it", HeatGuard.saving(Any()))
    }

    @Test fun nothingIsSaidWhenTheOptionIsOnOrNoMatchIsPlayed() {
        assertFalse(HeatGuard.report(3, null)); assertFalse(HeatGuard.saving(null))
        Settings.setBatterySaver(true)
        assertFalse(HeatGuard.report(3, Any()))
        assertTrue(HeatGuard.saving(null))
    }
}
