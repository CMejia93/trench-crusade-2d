package tc.app

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tc.engine.play.InteractiveSession
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/** APP-206: severe heat turns the battery saver on for the rest of the match, and says so once. */
class HeatGuardTest {
    private fun match() = InteractiveSession(Holder.data, Warband("You", listOf("lieutenant", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")),
        Scenario.I, 7L, 0, manualDeploy = false)

    @Before @After fun reset() { Holder.session = null; Holder.hotMatch = false; Settings.setBatterySaver(false) }

    @Test fun severeHeatSavesForTheRestOfTheMatch() {
        Holder.session = match()
        assertFalse(HeatGuard.report(null)); assertFalse(HeatGuard.report(2))
        assertFalse(HeatGuard.saving)
        assertTrue(HeatGuard.report(3))
        assertFalse("told once", HeatGuard.report(4))
        assertFalse(HeatGuard.report(0))
        assertTrue("stays on after the phone cools", HeatGuard.saving)
        Holder.session = match()   // what an Undo does: the same match in a new session
        assertTrue("stays on after an Undo", HeatGuard.saving)
        assertFalse("not told again", HeatGuard.report(3))
        assertFalse("the saved option does not change", Settings.batterySaver)
    }

    @Test fun nothingIsSaidWhenTheOptionIsOnOrNoMatchIsPlayed() {
        assertFalse(HeatGuard.report(3)); assertFalse(HeatGuard.saving)
        Holder.session = match()
        Settings.setBatterySaver(true)
        assertFalse(HeatGuard.report(3))
        assertTrue(HeatGuard.saving)
    }
}
