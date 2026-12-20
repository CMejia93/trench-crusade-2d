package tc.engine.roster

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import tc.engine.data.GameData
import tc.engine.platform.resourceText
import kotlin.concurrent.Volatile

/**
 * A ready-made warband a player can play or start their own from (BUILDER-16, docs/plans/2026-12-12-warband-templates-and-faction-names.md).
 * [category] is the game size: 700 (no Glory), 800 (6 Glory, Rulebook p.76) or 900 flexible ([swap] from -5 to 5: 900 + 30 x swap ducats and
 * 8 - swap Glory, the Rulebook's 30 ducats per Glory, p.62). [style] is "elite" (few, expensive models) or "horde" (about the Field Strength, p.52).
 * [armoury]: the pieces it keeps there ([Roster.armoury]: gun batteries, SIM-25). [source] is a printed sample list (book and page) or "built".
 */
data class Template(
    val id: String, val name: String, val faction: String, val variant: String?, val category: Int, val swap: Int, val style: String,
    val models: Map<String, Int>, val note: String, val source: String, val armoury: Map<String, Int> = emptyMap(),
) {
    /** The Threshold Value in ducats the list is built for (a variant's own budget change applies on top, in [Rosters.validate]). */
    val ducats: Int get() = if (category == 900) 900 + 30 * swap else category
    /** The Glory allowance the list is built for. */
    val glory: Int get() = when (category) { 700 -> 0; 800 -> 6; else -> 8 - swap }
    /** The warband to play or copy, named as the app lists ready-made warbands. */
    fun roster(): Roster = Roster(Templates.PREFIX + name, models, ducats, variant, glory, armoury)
}

object Templates {
    /** The name prefix of a template's [Roster], so the app can tell it from a saved warband. */
    const val PREFIX = "Template: "
    val CATEGORIES = listOf(700, 800, 900)

    @Volatile private var cache: Pair<GameData, List<Template>>? = null

    /** Every template in `templates.json`, model entries resolved to roster keys (a printed list's kit through [Rosters.bareKey]). */
    fun all(data: GameData): List<Template> {
        cache?.let { (d, t) -> if (d === data) return t }
        val text = resourceText("/data/v1.1/templates.json")!!
        tc.engine.data.DataReads.readAll("templates.json")   // BUILD-19: the test map records the file, not its entries
        val t = parse(data, text)
        cache = data to t
        return t
    }

    fun parse(data: GameData, text: String): List<Template> =
        Json.parseToJsonElement(text).jsonObject.getValue("items").jsonArray.map { e ->
            val o = e.jsonObject
            fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull
            val models = LinkedHashMap<String, Int>()
            for (m in o.getValue("models").jsonArray) {
                val mo = m.jsonObject
                val key = mo["key"]?.jsonPrimitive?.contentOrNull
                    ?: Rosters.bareKey(data, mo.getValue("id").jsonPrimitive.content, mo["kit"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty())
                models[key] = (models[key] ?: 0) + (mo["n"]?.jsonPrimitive?.intOrNull ?: 1)
            }
            Template(s("id")!!, s("name")!!, s("faction")!!, s("variant"), o.getValue("category").jsonPrimitive.int, o["swap"]?.jsonPrimitive?.intOrNull ?: 0,
                s("style")!!, models, s("note") ?: "", s("source") ?: "built",
                o["armoury"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty())
        }

    /** The templates as warbands, in file order (sorted by id). */
    fun rosters(data: GameData): List<Roster> = all(data).map { it.roster() }

    fun byFaction(data: GameData, faction: String): List<Template> = all(data).filter { it.faction == faction }
    fun bySubfaction(data: GameData, faction: String, variant: String?): List<Template> = all(data).filter { it.faction == faction && it.variant == variant }
    fun byCategory(data: GameData, category: Int): List<Template> = all(data).filter { it.category == category }
    /** The template a warband name belongs to, if it is one. */
    fun named(data: GameData, rosterName: String): Template? = all(data).firstOrNull { PREFIX + it.name == rosterName }
}
