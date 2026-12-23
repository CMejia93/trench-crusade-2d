package tc.engine.play

/**
 * APP-206: when the 3D table draws a frame. Drawing every screen refresh heats the phone, so a frame is drawn only while something is left to show
 * ([touch]), and never sooner than [MIN_GAP_NS] after the last one. Pure, so the renderer and its tests share it. Times are the refresh's own, in ns.
 */
class FramePacer {
    /** Frames still to draw. */
    var left = AFTER_CHANGE; private set
    private var last: Long? = null

    /** Something changed: at least [frames] more are drawn. A larger count already waiting stays. */
    fun touch(frames: Int = AFTER_CHANGE) { if (frames > left) left = frames }

    /** This refresh comes too soon after the last frame drawn (a 120 Hz screen draws every other refresh). */
    fun tooSoon(nowNs: Long): Boolean = last?.let { nowNs - it in 0 until MIN_GAP_NS } ?: false

    fun shouldDraw(nowNs: Long): Boolean = left > 0 && !tooSoon(nowNs)

    /** A frame was drawn. Not called for one the renderer refused, which is so tried again at the next refresh. */
    fun drawn(nowNs: Long) { if (left > 0) left--; last = nowNs }

    companion object {
        /** Frames drawn after a change, for the swap chain's buffers (APP-13). */
        const val AFTER_CHANGE = 4
        /** A little under the 16.7 ms of 60 frames a second, as refreshes are not perfectly even. */
        const val MIN_GAP_NS = 15_000_000L
    }
}
