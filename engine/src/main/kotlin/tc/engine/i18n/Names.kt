package tc.engine.i18n

/** What a name belongs to. Two kinds may use the same id. */
enum class NameKind { MODEL, WEAPON, RULE, FACTION, VARIANT, SCENARIO, MAP }

/**
 * The names the player sees (APP-64). A name never stands inside a template of [Tr]: it goes in through a placeholder, filled from here, so that
 * phase LN can show it in Spanish by changing [show] alone. For display only: the data, the ids, the saved files and every comparison keep the
 * English name.
 */
object Names {
    /** The name to show for [id], whose name in the data is [english]. Still English in both languages until the Spanish table (phase LN). */
    @Suppress("UNUSED_PARAMETER")
    fun show(kind: NameKind, id: String, english: String): String = english

    /** A rule, ability, spell or item named in a text by its English name. */
    fun rule(english: String): String = show(NameKind.RULE, idOf(english), english)
    fun variantNamed(english: String): String = show(NameKind.VARIANT, idOf(english), english)
    fun weaponNamed(english: String): String = show(NameKind.WEAPON, idOf(english), english)
    fun modelNamed(english: String): String = show(NameKind.MODEL, idOf(english), english)

    private val NOT_ID = Regex("[^a-z0-9]+")
    /** The id the data gives an entry with this name: "Iscariot's Rope" is `iscariots-rope`. */
    fun idOf(english: String): String = english.lowercase(java.util.Locale.ROOT).replace("'", "").replace(NOT_ID, "-").trim('-')
}
