package tc.app

/**
 * APP-120, APP-239: the web page runs on any graphics card, so the 3D table watches how fast it draws there. Too slow over [WINDOW_NS] of movement, its one
 * longest stop left out: the battery saver's settings for the rest of the match; still too slow with them: no bloom either. The player is not told.
 */
internal class SpeedGuard {
    private var last: Long? = null
    private var time = 0L
    private var frames = 0
    private var longest = 0L

    /** A frame was drawn at [nowNs], while something [moving] or at rest. True when the last [WINDOW_NS] of movement were too slow; it then starts counting afresh. */
    fun drawn(nowNs: Long, moving: Boolean): Boolean {
        val gap = last?.let { nowNs - it }
        last = if (moving) nowNs else null
        // from one frame of movement to the next; a longer gap is a pause (another tab, a table being built), not a slow card
        if (!moving || gap == null || gap !in 1..PAUSE_NS) return false
        time += gap; frames++; longest = maxOf(longest, gap)
        val steady = time - longest
        if (steady < WINDOW_NS) return false
        val slow = (frames - 1) * 1_000_000_000L < MIN_FPS * steady
        time = 0; frames = 0; longest = 0
        return slow
    }

    companion object {
        const val WINDOW_NS = 1_000_000_000L
        const val PAUSE_NS = 1_000_000_000L
        /** A little under 45, which is what a 90 Hz screen gets when every other refresh is drawn ([tc.engine.play.FramePacer]). */
        const val MIN_FPS = 44
        /** [Holder.slowMatch] after another slow stretch: 0 the full look, 1 the battery saver's settings, 2 no bloom either. */
        fun next(step: Int): Int = (step + 1).coerceAtMost(2)
    }
}
