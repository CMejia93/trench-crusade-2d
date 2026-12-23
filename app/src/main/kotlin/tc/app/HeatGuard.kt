package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.lang.ref.WeakReference

/**
 * APP-206: a phone that reports SEVERE heat during a match turns the battery saver on for the rest of that match, also after it has cooled down or the
 * view has gone to 2D and back. The saved option (Options > Display) does not change.
 */
internal object HeatGuard {
    /** PowerManager.THERMAL_STATUS_SEVERE, which needs Android 10. */
    const val SEVERE = 3
    private var hot by mutableStateOf<WeakReference<Any>?>(null)

    /** Whether the 3D table saves battery in [match] (null: no match, such as the map builder). */
    fun saving(match: Any?): Boolean = Settings.batterySaver || (match != null && hot?.get() === match)

    /** The phone's thermal [status] during [match]; true when this turned the saver on, to tell the player once. */
    fun report(status: Int?, match: Any?): Boolean {
        if (status == null || status < SEVERE || match == null || saving(match)) return false
        hot = WeakReference(match)
        return true
    }
}
