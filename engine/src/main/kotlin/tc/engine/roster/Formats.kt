package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.i18n.Tr

/**
 * The match formats (APP-72): 700 ducats, 800 ducats with 6 Glory, and 900 ducats with 8 Glory "flex", where 30 ducats trade for 1 Glory Point
 * (Rulebook p.62; 700 and 800 are p.76). [key] is what the app stores and the template category ([Templates.CATEGORIES]).
 */
enum class Format(val key: Int) {
    F700(700), F800(800), F900(900);

    /** The name shown on the chips. */
    val label: String get() = when (this) {
        F700 -> Tr.t("format.700")
        F800 -> Tr.t("format.800")
        F900 -> Tr.t("format.900")
    }

    /** Whether [r] was built to this format's ducats and Glory. A variant's own changes apply on top, in [Rosters.validate]. */
    fun fits(r: Roster): Boolean = when (this) {
        F700 -> r.budget == 700 && r.glory == 0
        F800 -> r.budget == 800 && r.glory == 6
        F900 -> (8 - r.glory).let { s -> s in -5..5 && r.budget == 900 + 30 * s }
    }

    /** Whether [r] can be played in this format: it fits it and `Rosters.validate` finds no ERROR. */
    fun legal(data: GameData, r: Roster): Boolean =
        fits(r) && runCatching { Rosters.validate(data, r).none { it.severity == Severity.ERROR } }.getOrDefault(false)

    companion object {
        /** The format [r] fits, or null when it fits none. */
        fun of(r: Roster): Format? = entries.firstOrNull { it.fits(r) }
        fun byKey(key: Int): Format? = entries.firstOrNull { it.key == key }
    }
}
