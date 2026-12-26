package tc.engine.sim

/**
 * APP-169: how far each aura reaches, in inches from the edge of the source's base ([GameState.within]). The helper that applies an aura and the list
 * the screens draw rings from ([tc.engine.play.Auras]) both read these, so a ring can never show a different reach than the rule uses.
 */
object AuraRadius {
    const val ONWARD = 8
    const val BAGPIPES = 8
    const val INSTRUMENT = 4
    /** The Angelic Instrument of a campaign (Rulebook p.61). */
    const val ANGELIC_INSTRUMENT = 8
    const val WRATH = 8
    const val LUST = 4
    const val SLOTH = 8
    const val BANSHEE = 8
    const val WHISPERS = 3
    const val MAW = 6
    const val SIN = 6
    const val HYMNS = 8
    /** Mounting Madness (Drowned Choir, Naval Raiders p.36): the Unholy Hymns reach this much further. */
    const val HYMNS_MADNESS = 4
    const val LANX = 8
    const val BUZZING = 8
    const val HARMONY = 8
    const val RIGHTEOUSNESS = 6
    const val MERIDIANUM = 6
    const val SANDSTORM = 12
    const val AMASS_WEALTH = 8
    const val HORN = 4
    const val WRETCHED = 8
}
