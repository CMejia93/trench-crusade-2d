package tc.engine.roster

import kotlinx.serialization.Serializable
import tc.engine.data.GameData

/** One core ("Special") rule of a faction or variant. [sim] is false when the simulator prices/validates it but does not apply it. */
@Serializable data class CoreRule(val name: String, val text: String, val sim: Boolean = true)
/** The core rules of one faction or variant warband. */
/** [keyword] is the faction's Faction Keyword (PILGRIM is shared by the Trench Pilgrims and the Procession; Mercenaries are hired by it), [alignment] Faithful or Fallen. */
/** [name]: a faction's full name, as on its book's cover ("The Court of the Seven-Headed Serpent"); the short key ("Court") stays the id everywhere (APP-12). */
@Serializable data class RuleSet(val title: String, val name: String = "", val summary: String = "", val rules: List<CoreRule> = emptyList(), val keyword: String = "", val alignment: String = "")
@Serializable private data class CoreRulesFile(val rulesVersion: String, val factions: Map<String, RuleSet>, val variants: Map<String, RuleSet>)

/** The core rules every warband plays by: its faction's, plus its variant's (data/v1.1/faction-rules.json, tools/faction-rules-gen.py). */
object WarbandRules {
    private val file: CoreRulesFile by lazy {
        val raw = WarbandRules::class.java.getResourceAsStream("/data/v1.1/faction-rules.json")!!.readBytes().toString(Charsets.UTF_8)
        tc.engine.data.DataReads.readAll("faction-rules.json")   // BUILD-19: the test map records the file, not its entries
        tc.engine.data.InfoJson.decodeFromString(CoreRulesFile.serializer(), raw)
    }
    fun faction(faction: String): RuleSet? = file.factions[faction]
    /** Every faction key (the data's short names). */
    val factionKeys: Set<String> get() = file.factions.keys
    /** The full name to show for [faction], a short key such as "Court" (APP-12); the key itself when the data has no name for it. */
    fun displayName(faction: String): String = file.factions[faction]?.name?.takeIf { it.isNotBlank() } ?: faction
    fun variant(id: String?): RuleSet? = id?.let { file.variants[it] }
    /** Faction rules first, then the variant's, for a roster of [faction] playing [variantId] (null = the standard warband). */
    fun forRoster(faction: String, variantId: String?): List<RuleSet> = listOfNotNull(faction(faction), variant(variantId))

    /** The Goetic Powers only the Court variant [variantId] (pride, greed, ...) can take, on top of the general ones. */
    fun variantPowers(data: GameData, variantId: String): List<String> =
        data.rules.values.filter { r -> "VARIANT-ITEM:$variantId" in r.tags && PowerClass.boughtGoetic(data, r.id) }.map { it.name.substringBefore(" (") }
}
