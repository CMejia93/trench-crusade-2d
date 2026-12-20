package tc.engine.play

/** A rectangle on screen, left/top/right/bottom in any one unit (the app uses dp). Empty when it has no width or no height. */
data class ScreenRect(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top
    val isEmpty: Boolean get() = width <= 0.0 || height <= 0.0
    /** The area the two share (0 when they only touch or miss). */
    fun overlap(o: ScreenRect): Double {
        val w = minOf(right, o.right) - maxOf(left, o.left)
        val h = minOf(bottom, o.bottom) - maxOf(top, o.top)
        return if (w > 0 && h > 0) w * h else 0.0
    }
    fun overlaps(o: ScreenRect): Boolean = overlap(o) > 0.0
    companion object {
        fun around(points: List<Pair<Double, Double>>, pad: Double): ScreenRect? {
            if (points.isEmpty()) return null
            return ScreenRect(points.minOf { it.first } - pad, points.minOf { it.second } - pad, points.maxOf { it.first } + pad, points.maxOf { it.second } + pad)
        }
    }
}
