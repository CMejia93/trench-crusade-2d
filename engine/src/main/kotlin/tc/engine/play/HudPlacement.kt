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

/** Where the roll strip can go, in the order they are tried (APP-49). */
enum class RollSpot { BOTTOM_CENTRE, TOP_CENTRE, BOTTOM_LEFT, TOP_RIGHT }

/** The spot picked and the strip's rectangle there. */
data class RollAnchor(val spot: RollSpot, val rect: ScreenRect)

/**
 * APP-49 (`docs/plans/2026-12-13-app-49-roll-strip.md`): where the HUD puts the roll strip so it covers neither the models taking part in the
 * action nor the other HUD pieces. Pure geometry, so the app only measures and the rules are tested here.
 */
object HudPlacement {
    /** Gap kept from the screen edges and the bands. */
    const val GAP = 6.0

    /**
     * The strip's spot on a [screenW] x [screenH] screen, for a strip of [cardW] x [cardH]:
     * the bottom centre (its bottom at [bottomY], above the action bar), the top centre (its top at [topY], under the calculation bars),
     * the bottom left, then the top right (its right edge at [rightX], left of the roster rail). The first whose rectangle misses [focus]
     * (the acting models on screen, null when not known) and every one of [reserved] (☰ row and camera bar, rail, target card, action bar...)
     * wins; when none does, the one with the least overlap, the focus counted double (covering the models is worse than covering a button).
     */
    fun rollAnchor(
        screenW: Double, screenH: Double, cardW: Double, cardH: Double, focus: ScreenRect?, reserved: List<ScreenRect>,
        topY: Double, bottomY: Double = screenH - GAP, rightX: Double = screenW - GAP,
    ): RollAnchor {
        val w = minOf(cardW, screenW - 2 * GAP)
        val cx = (screenW - w) / 2
        val bottomTop = (bottomY - cardH).coerceAtLeast(GAP)
        val candidates = listOf(
            RollAnchor(RollSpot.BOTTOM_CENTRE, ScreenRect(cx, bottomTop, cx + w, bottomTop + cardH)),
            RollAnchor(RollSpot.TOP_CENTRE, ScreenRect(cx, topY, cx + w, topY + cardH)),
            RollAnchor(RollSpot.BOTTOM_LEFT, ScreenRect(GAP, bottomTop, GAP + w, bottomTop + cardH)),
            RollAnchor(RollSpot.TOP_RIGHT, ScreenRect(rightX - w, topY, rightX, topY + cardH)),
        )
        val others = reserved.filterNot { it.isEmpty }
        fun cost(r: ScreenRect): Double = (focus?.let { 2 * r.overlap(it) } ?: 0.0) + others.sumOf { r.overlap(it) } +
            // off the screen is as bad as covering something
            maxOf(0.0, r.bottom - screenH) * r.width + maxOf(0.0, -r.left) * r.height + maxOf(0.0, r.right - screenW) * r.height
        return candidates.firstOrNull { cost(it.rect) == 0.0 } ?: candidates.minBy { cost(it.rect) }
    }
}
