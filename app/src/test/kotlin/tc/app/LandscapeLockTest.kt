package tc.app

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** APP-207: a match opens the way the phone is held, unless Options lock it to landscape. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LandscapeLockTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun fresh() { Settings.resetAll(ctx) }

    private fun orientationInAMatch(): Int {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        AndroidPlatform(activity).holdForMatch(Settings.landscape, Settings.immersive, Settings.keepAwake)
        return activity.requestedOrientation
    }

    @Test fun aFreshInstallHoldsNoOrientation() {
        Settings.load(ctx)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientationInAMatch())
    }

    @Test fun aSavedLockStillHoldsLandscape() {
        Settings.setLandscape(true)
        Settings.load(ctx)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, orientationInAMatch())
    }
}
