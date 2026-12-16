package tc.engine.roster

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.GameData

/**
 * A list the books sell as its own class of purchase, with its own limit and campaign cost; every power of the class carries the tag `CLASS:<tag>`
 * (`ABILITY` / `SPELL` stay the kind). The Builder groups them under [heading]; [quartermasterGlory] is what the campaign must add per model when one is
 * bought in the Quartermaster Step (not charged: there is no campaign mode yet, BUILD-1; pinned by `PowerClassTest`).
 */
enum class PowerClass(val tag: String, private val headingKey: String, val quartermasterGlory: Int) {
    /** Court p.6: "Goetic Powers are divided into Goetic Abilities and Goetic Spells"; 1 Glory per model in the Quartermaster Step. Slots: [Rosters.powerSlots]. */
    GOETIC("GOETIC", "power.goetic_powers", 1),
    /** Sultanate p.22, House of Wisdom: one per Jabirean Alchemist, no two Alchemists with the same. */
    SECRET("SECRET", "power.secrets_of_the_house_of", 0),
    /** Sultanate p.17, Assassins of Alamut: one per Assassin, no two Assassins with the same. */
    ART("ART", "power.art_of_assassination", 0),
    /** Sultanate p.25: a Takwin Homunculus "cannot have any Battlekit but can have Alchemical Formulas", any number, each once. */
    FORMULA("FORMULA", "power.alchemical_formulas", 0),
    /** Black Grail p.13: up to 1 per Grail Thrall (2 at a Threshold of 1,000 ducats or more). */
    GRAIL_STRAIN("GRAIL-STRAIN", "power.grail_strains", 0),
    /** Black Grail p.11: one Rank per Plague Knight. */
    PLAGUE_RANK("PLAGUE-RANK", "power.ranks", 0);

    /** The heading shown for the class, in the language in use. */
    val heading: String get() = Tr.t(headingKey, "model" to Names.modelNamed("Plague Knight"))

    companion object {
        fun of(tags: List<String>?): PowerClass? = tags?.firstOrNull { it.startsWith("CLASS:") }?.removePrefix("CLASS:")?.let { t -> entries.firstOrNull { it.tag == t } }
        /** The class of a rule or weapon id, or null for plain kit and upgrades. */
        fun of(data: GameData, id: String): PowerClass? = of(data.rules[id]?.tags ?: data.weapons[id]?.tags)
        fun has(tags: List<String>?, c: PowerClass) = tags?.contains("CLASS:${c.tag}") == true
        /** A Goetic Power the model bought, which takes one of its power slots (innate ones such as Burning Inferno do not, Court p.11). */
        fun boughtGoetic(data: GameData, id: String): Boolean = data.rules[id]?.tags?.let { has(it, GOETIC) && "INNATE" !in it } == true
    }
}
