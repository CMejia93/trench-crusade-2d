package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.i18n.Tr

/**
 * The match formats (APP-72): 700 ducats, 800 ducats with 6 Glory, and 900 ducats with 8 Glory "flex", where 30 ducats trade for 1 Glory Point
 * (Rulebook p.62; 700 and 800 are p.76). [key] is what the app stores and the template category ([Templates.CATEGORIES]).
 */
enum class Format(val key: Int, val startDucats: Int, val startGlory: Int) {
    F700(700, 700, 0), F800(800, 800, 6), F900(900, 900, 8);

    /** The name shown on the chips. */
    val label: String get() = when (this) {
        F700 -> Tr.t("format.700")
        F800 -> Tr.t("format.800")
        F900 -> Tr.t("format.900")
    }

    /** Whether [r] was built to this format's ducats and Glory. A variant's own changes apply on top, in [Rosters.validate]. */
    fun fits(r: Roster): Boolean = when (this) {
        F700, F800 -> r.budget == startDucats && r.glory == startGlory
        F900 -> r.glory in FLEX_GLORY && r.budget == flex(r.glory)
    }

    /** Whether [r] can be played in this format: it fits it and `Rosters.validate` finds no ERROR. */
    fun legal(data: GameData, r: Roster): Boolean =
        fits(r) && runCatching { Rosters.validate(data, r).none { it.severity == Severity.ERROR } }.getOrDefault(false)

    companion object {
        /** The Glory a Flex list may have: up to 5 either way of its 8 (BUILDER-27; Christian's own format, not in the books). */
        val FLEX_GLORY = 3..13
        /** The ducats of a Flex list with [glory] Glory: 30 for each Glory Point traded. */
        fun flex(glory: Int): Int = F900.startDucats + 30 * (F900.startGlory - glory)

        /** The format [r] fits, or null when it fits none. */
        fun of(r: Roster): Format? = entries.firstOrNull { it.fits(r) }
        fun byKey(key: Int): Format? = entries.firstOrNull { it.key == key }
    }
}
