package tc.engine.play

import kotlin.math.floor

/** Which cells of the map are on screen, so the app draws only those. */
object Viewport {
    /**
     * The cell indices along one axis that touch the screen, plus a margin of one cell on each side (a sheer edge belongs to two cells).
     * @param offset where cell 0 starts on screen, in pixels (negative when the map is scrolled)
     * @param cell the size of one cell in pixels
     * @param extent the size of the screen along that axis, in pixels
     * @param count how many cells the map has along it
     */
    fun visible(offset: Float, cell: Float, extent: Float, count: Int): IntRange {
        if (cell <= 0f || count <= 0) return IntRange.EMPTY
        val first = maxOf(0, floor((-offset / cell).toDouble()).toInt() - 1)
        val last = minOf(count - 1, floor(((extent - offset) / cell).toDouble()).toInt() + 1)
        return first..last
    }
}
