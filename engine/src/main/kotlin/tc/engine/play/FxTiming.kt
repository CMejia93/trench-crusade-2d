package tc.engine.play

/**
 * Timing of an action's animation as the app shows it (APP-18). An [Fx] has a start time in the app and lasts [Fx.ms]; a board that
 * appears while it plays (the 2D/3D switch, any recomposition that recreates the pane) resumes it where it is instead of replaying it,
 * and a finished one is never shown again.
 */
object FxTiming {
    /** Fraction of an animation of [ms] already played after [elapsed] ms, from 0 up to below 1; null once it has ended (nothing to play). */
    fun resume(ms: Int, elapsed: Long): Float? {
        if (ms <= 0) return null
        val e = elapsed.coerceAtLeast(0)
        return if (e >= ms) null else e.toFloat() / ms
    }

    /** The camera swings to follow an action only when the board sees it from its first quarter; later it jumps to the end framing. */
    const val FOLLOW_UNTIL = 0.25f
}
