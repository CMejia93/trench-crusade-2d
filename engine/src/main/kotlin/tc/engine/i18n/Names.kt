package tc.engine.i18n

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import tc.engine.data.GameData
import tc.engine.data.InfoJson
import tc.engine.data.ModelDef
import tc.engine.roster.Variants
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import tc.engine.sim.ScenarioBrief
import tc.engine.platform.resourceText
import tc.engine.platform.nfd

/** What a name belongs to. Two kinds may use the same id. */
enum class NameKind { MODEL, WEAPON, RULE, FACTION, VARIANT, SCENARIO, MAP, PIECE, CARD, DEED }

/**
 * The names the player sees (APP-64). The Spanish table is `resources/i18n/names.es.json` (`{kind: {id: name}}`, approved by Christian:
 * `docs/i18n-names-es.md`). For display only: the data, the ids, the saved files and every comparison keep the English name.
 * A name the table lacks shows in English.
 */
object Names {
    private val table: Map<NameKind, Map<String, String>> by lazy {
        val raw = resourceText("/i18n/names.es.json") ?: error("missing names.es.json")
        InfoJson.decodeFromString(MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer())), raw)
            .mapKeys { NameKind.valueOf(it.key.uppercase()) }
    }

    /** The ids and English names of every kind, so that a name can be found by what the data calls it as well as by its id. */
    private val english: Map<NameKind, List<Pair<String, String>>> by lazy {
        val data = GameData.loadBundled()
        mapOf(
            NameKind.MODEL to data.models.values.map { it.id to it.name } + (GameData.DRAGON to data.model(GameData.DRAGON).name),
            NameKind.WEAPON to data.weapons.values.map { it.id to it.name },
            NameKind.RULE to data.rules.values.map { it.id to it.name },
            NameKind.FACTION to (data.models.values.map { it.faction }.distinct() + "Iron Sultanate").map { idOf(it) to it },
            NameKind.VARIANT to Variants.all.map { it.id to it.name },
            NameKind.SCENARIO to Scenario.all.map { it.id to it.name },
            NameKind.MAP to Maps.all.map { it.id to it.name },
            // APP-173: a deed has no id of its own; Petty Noble, a warband's own deed, is a rule and has its name there (Gather Knowledge is none)
            NameKind.DEED to (Scenario.all.flatMap { it.deedVp.keys + it.unscoredDeeds } + ScenarioBrief.savedMatchDeeds + "Gather Knowledge").distinct().map { ScenarioBrief.slug(it) to it },
        )
    }
    private val byEnglish: Map<NameKind, Map<String, String>> by lazy {
        NameKind.entries.associateWith { kind ->
            val full = english[kind].orEmpty().mapNotNull { (id, en) -> table[kind]?.get(id)?.let { en to it } }.toMap()
            // "Blood Magic (Spell, cost 1)" is shown as "Blood Magic" in places: the name without its bracket reads in Spanish too
            val short = full.entries.filter { " (" in it.key }.associate { it.key.substringBefore(" (") to it.value.substringBefore(" (") }
            short + full
        }
    }

    /** [english], when it is exactly a name of the data, as the player reads it now; any other text unchanged. The screens' one call for a name. */
    fun shown(english: String): String = Tr.each { if (Tr.lang != Lang.ES) english else known(english) ?: english }

    /** A rule's printed heading as the player reads it: its name, with the note "(not simulated)" that some carry in the player's language too. */
    fun heading(english: String): String = Tr.each { if (english.endsWith(NOT_SIMULATED)) cardHeading(english.removeSuffix(NOT_SIMULATED)) + " " + Tr.t("info.not_simulated") else if (english.endsWith(CAMPAIGN)) cardHeading(english.removeSuffix(CAMPAIGN)) + " " + Tr.t("info.campaign") else cardHeading(english) }
    /** APP-154: an item card's rule heading: the `card` table, else the name of the data, else a rule or weapon with the same id. */
    private fun cardHeading(english: String): String = if (Tr.lang != Lang.ES) english else table[NameKind.CARD]?.get(idOf(english)) ?: shown(english).takeIf { it != english } ?: table[NameKind.RULE]?.get(idOf(english)) ?: table[NameKind.WEAPON]?.get(idOf(english)) ?: english
    private const val NOT_SIMULATED = " (not simulated)"
    private const val CAMPAIGN = " (campaign)"

    /** The name to show for [id], whose name in the data is [english]: the Spanish one under Spanish, found by id or else by the English name. */
    fun show(kind: NameKind, id: String, english: String): String =
        Tr.each { if (Tr.lang != Lang.ES) english else byEnglish[kind]?.get(english) ?: table[kind]?.get(id) ?: english }

    fun model(def: ModelDef): String = show(NameKind.MODEL, def.id, def.name)
    fun faction(english: String): String = show(NameKind.FACTION, idOf(english), english)

    /** A rule, ability, spell or item named in a text by its English name. */
    fun rule(english: String): String = show(NameKind.RULE, idOf(english), english)
    fun variantNamed(english: String): String = show(NameKind.VARIANT, idOf(english), english)
    fun weaponNamed(english: String): String = show(NameKind.WEAPON, idOf(english), english)
    fun modelNamed(english: String): String = show(NameKind.MODEL, idOf(english), english)

    /**
     * The Spanish for [value] when it is exactly a name of the data (or a ", " list of names), else null. [Tr] applies it to every value it puts
     * into a Spanish text, so a name handed over as the data has it still reads in Spanish.
     */
    fun known(value: String): String? {
        if (value.isEmpty()) return null
        one(value)?.let { return it }
        if (", " !in value) return null
        val parts = value.split(", ").map { one(it) ?: return null }
        return parts.joinToString(", ")
    }
    private fun one(value: String): String? = NameKind.entries.firstNotNullOfOrNull { byEnglish[it]?.get(value) }

    /** Whether [query] is found in the English name or in the shown one, accents and case ignored (the search boxes, APP-64). */
    fun matches(query: String, english: String, shown: String): Boolean = fold(query).let { q -> q in fold(english) || q in fold(shown) }
    private val MARKS = Regex("\\p{Mn}+")
    fun fold(s: String): String = nfd(s).replace(MARKS, "").lowercase()

    private val NOT_ID = Regex("[^a-z0-9]+")
    /** The id the data gives an entry with this name: "Iscariot's Rope" is `iscariots-rope`. */
    fun idOf(english: String): String = english.lowercase().replace("'", "").replace(NOT_ID, "-").trim('-')
}
