package tc.engine.campaign

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.platform.resourceText

/** A Patron (Rulebook pp.45-50): [keywords] the warbands that may have it, [skills] its six Skills. */
@Serializable data class Patron(val id: String, val name: String, val keywords: List<String>, val skills: List<String>)

/** `campaign.json`: the Trauma Table by D66 roll (what is not in it is a Full Recovery), the Skill Tables from 2 to 12, and the Patrons. */
@Serializable
data class CampaignTables(val rulesVersion: String, val trauma: Map<String, String>, val skills: Map<String, List<String>>, val patrons: List<Patron>,
    /** The Exploration Location Tables (Rulebook pp.60-63): common, rare and legendary, the Location by Exploration Roll. */
    val locations: Map<String, Map<String, String>>) {
    /** The table that has [skill] (not a Patron Skill), or null. */
    fun tableOf(skill: String): String? = skills.entries.firstOrNull { skill in it.value }?.key

    companion object {
        const val PATRON = "patron"
        val all: CampaignTables by lazy {
            tc.engine.data.DataReads.readAll("campaign.json")
            Json.decodeFromString(serializer(), resourceText("/data/v1.1/campaign.json") ?: error("missing campaign.json"))
        }
    }
}

/** The Patrons a warband may have: those of its Faction's Keyword (Rulebook p.45), read from its people. */
fun patronsFor(data: GameData, models: Collection<ModelDef>, variant: String? = null): List<Patron> {
    val all = CampaignTables.all.patrons
    // Followers of Saint Patrick and of Saint Methodius, Worship Mammon: always this one
    ONLY_PATRON[variant]?.let { id -> return all.filter { it.id == id } }
    // Followers of Saint Lazarus, The Prince of Greed: this one too
    return all.filter { p -> p.id == MORE_PATRON[variant] || models.any { d -> "MERCENARY" !in d.keywords && p.keywords.any { it in d.keywords } } }
}
private val ONLY_PATRON = mapOf("eire" to "learned-saint", "methodius" to "learned-saint", "avarice" to "bank-of-mammon")
private val MORE_PATRON = mapOf("lazarus" to "temporal-lord", "greed" to "bank-of-mammon")

/** The ACTIONs Skill & Expertise may name (Rulebook p.57): a Common ACTION apart from Fight and Shoot, or one of the model's own entry. */
enum class Expertise { MOVE, CHARGE, RETREAT, DASH, OWN }
