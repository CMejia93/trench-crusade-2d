package tc.app

/**
 * APP-206: a phone that reports SEVERE heat during a match turns the battery saver on for the rest of that match ([Holder.hotMatch]), also after it has
 * cooled down, an Undo, or the view has gone to 2D and back. The saved option (Options > Display) does not change.
 */
internal object HeatGuard {
    /** PowerManager.THERMAL_STATUS_SEVERE, which needs Android 10. */
    const val SEVERE = 3

    /** Whether the 3D table saves battery now. */
    val saving: Boolean get() = Settings.batterySaver || Holder.hotMatch

    /** The phone's thermal [status]; true when this turned the saver on, to tell the player once. Nothing happens outside a match (the map builder). */
    fun report(status: Int?): Boolean {
        if (status == null || status < SEVERE || Holder.session == null || saving) return false
        Holder.hotMatch = true
        return true
    }
}
