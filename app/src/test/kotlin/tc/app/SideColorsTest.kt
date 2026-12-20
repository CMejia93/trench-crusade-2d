package tc.app

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.sqrt

/** APP-132: the side colours come from one place, the enemy never shares the player's, and none is mistaken for the red of Injury dice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SideColorsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    @Before fun fresh() { Settings.resetAll(ctx) }
    @After fun clean() { Settings.resetAll(ctx) }

    private fun dist(a: Color, b: Color): Double {
        val dr = (a.red - b.red) * 255.0; val dg = (a.green - b.green) * 255.0; val db = (a.blue - b.blue) * 255.0
        return sqrt(dr * dr + dg * dg + db * db)
    }

    @Test fun theEnemyNeverTakesThePlayersColour() {
        for (c in SideColors.PALETTE) {
            Settings.setSideColor(c.id)
            assertEquals(c.color, SideColors.mine)
            assertNotEquals("enemy of ${c.id}", SideColors.mine, SideColors.theirs)
            assertEquals(SideColors.mine, SideColors.side(true)); assertEquals(SideColors.theirs, SideColors.side(false))
        }
    }

    @Test fun theDefaultIsBlueAgainstOrangeAndOrangeGetsBlue() {
        assertEquals("blue", Settings.sideColor)
        assertEquals(SideColors.of("blue").color, SideColors.mine); assertEquals(SideColors.of("orange").color, SideColors.theirs)
        Settings.setSideColor("orange")
        assertEquals(SideColors.of("blue").color, SideColors.theirs)
    }

    @Test fun everyColourIsFarFromInjuryRedAndFromTheOthers() {
        for (a in SideColors.PALETTE) {
            assertTrue("${a.id} vs injury", dist(a.color, P.injury) >= 80.0)
            for (b in SideColors.PALETTE) if (a.id < b.id) assertTrue("${a.id} vs ${b.id}", dist(a.color, b.color) >= 50.0)
        }
    }

    @Test fun anUnknownIdFallsBackToBlue() {
        Settings.setSideColor("magenta")
        assertEquals("blue", Settings.sideColor)
    }
}
