package tc.engine.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import tc.engine.roster.Variants
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * DOCS-3: a "(not simulated)" label in an info file must name something the engine really leaves out, and what the engine
 * leaves out must say so. An info entry counts as backed when its id is tagged UNMODELED in rules.json / weapons.json, or its
 * name appears in a `"sim": false` core rule (faction-rules.json) or a variant's `notSimulated` list. The two allow-lists
 * name the known exceptions, each with its reason; a stale label (a rule the engine now applies) fails the first test.
 */
class NotSimulatedLabelsTest {
    private val data = GameData.loadBundled()
    private val json = Json { ignoreUnknownKeys = true }
    private fun res(name: String): JsonObject =
        json.parseToJsonElement(NotSimulatedLabelsTest::class.java.getResourceAsStream("/data/v1.1/$name")!!.readBytes().toString(Charsets.UTF_8)) as JsonObject

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    private fun isLabel(name: String) = name.trim().endsWith("(not simulated)")
    private fun base(name: String) = name.trim().removeSuffix("(not simulated)").trim()

    /** Every (id, rule name) of an info file whose name ends "(not simulated)". Info files are `items: { id: [rules] | { rules: [...] } }`. */
    private fun labels(file: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val items = res(file)["items"] as JsonObject
        for ((id, v) in items) {
            val rules = when (v) { is JsonArray -> v; is JsonObject -> v["rules"] as? JsonArray ?: JsonArray(emptyList()); else -> JsonArray(emptyList()) }
            for (r in rules) { val n = (r as? JsonObject)?.get("name")?.let { (it as? JsonPrimitive)?.contentOrNull } ?: continue; if (isLabel(n)) out += id to n }
        }
        return out
    }

    /** Names and texts of every core rule flagged `"sim": false`, plus every variant's own `notSimulated` notes, normalised. */
    private val notSimulatedText: String by lazy {
        val parts = ArrayList<String>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> { if ((e["sim"] as? JsonPrimitive)?.boolean == false) { parts += (e["name"] as? JsonPrimitive)?.contentOrNull ?: ""; parts += (e["text"] as? JsonPrimitive)?.contentOrNull ?: "" }; e.values.forEach(::walk) }
                is JsonArray -> e.forEach(::walk)
                else -> {}
            }
        }
        walk(res("faction-rules.json"))
        for (v in Variants.all) parts += v.notSimulated
        norm(parts.joinToString(" | "))
    }

    private fun unmodeled(id: String) = "UNMODELED" in (data.rules[id]?.tags ?: data.weapons[id]?.tags ?: emptyList())

    /** Labels that stay although nothing flags the rule: the engine really lacks it, and the item is not tagged UNMODELED (tagging it would add a Builder warning). */
    private val labelAllow = mapOf(
        "infernal-bomb|Infernal Strike" to "no engine code (06 finding)",
        "infernal-bomb|Mighty Explosion" to "no engine code (06 finding)",
        "infernal-bomb|Duck" to "no engine code (06 finding)",
        "gluttonous-arsenal|Putrid Spray" to "no engine code (06 finding)",
        "gluttonous-arsenal-ranged|Putrid Spray" to "no engine code (06 finding)",
        "goetic-warlock-legions|Goetic Magick in a Heretic Legions warband" to "flagged in the Heretic Legions core rule 'Goetic Warlock' under another name",
        "goetic-warlock-naval|Goetic Magick in a Heretic Legions warband" to "flagged in the Heretic Legions core rule 'Goetic Warlock' under another name",
    )

    @Test fun `every not simulated label names something the engine leaves out`() {
        val stale = ArrayList<String>()
        for (file in listOf("item-info.json", "rule-info.json", "model-info.json")) for ((id, name) in labels(file)) {
            val b = base(name)
            val backed = unmodeled(id) || norm(b) in notSimulatedText || "$id|$b" in labelAllow
            if (!backed) stale += "$file: $id '$name'"
        }
        assertTrue(stale.isEmpty(), "labels with nothing behind them (the engine applies it, or the flag is missing): $stale")
    }

    /**
     * UNMODELED items whose info panel does not say so yet (found by this test on 2026-12-14; 06 finding: each needs its book text checked
     * before a label goes in). Remove an id here when its label is added; the list only shrinks.
     */
    private val unlabelledAllow = setOf(
        "masterwork-jezzail",
        "mobile-grand-cannon",
        "explosive-charges",
        "iron-wall-kalkan",
        "knighthood",
        "battlefield-title",
        "sniper-scope",
        "field-hospital",
        "ducal-winged-armour",
        "great-banner-of-new-antioch",
        "resurrection-engine",
        "salvage-golem",
        "smokescreen",
        "bestial-skin-cloak",
        "cruel-helmet",
        "lordship-of-this-world",
        "piece-of-silver",
        "regimental-kasik",
        "trench-companion",
        "petals-of-blood-roses",
        "esaus-bargain",
        "hallowed-anchorite",
    )

    @Test fun `every unmodeled item that has an info entry says so`() {
        val items = res("item-info.json")["items"] as JsonObject
        val missing = ArrayList<String>()
        for ((id, v) in items) {
            if (!unmodeled(id) || id in unlabelledAllow) continue
            val rules = ((v as? JsonObject)?.get("rules") as? JsonArray) ?: continue
            if (rules.isEmpty()) continue
            val said = rules.any { r -> val o = r as? JsonObject; listOf("name", "text").any { k -> (o?.get(k) as? JsonPrimitive)?.contentOrNull?.contains("not simulated", ignoreCase = true) == true } }
            if (!said) missing += id
        }
        assertTrue(missing.isEmpty(), "UNMODELED items whose info text never says 'not simulated': $missing")
    }

    @Test fun `the Troop Flag is a LEADER so the builder does not call it useless`() {
        val w = tc.engine.roster.Rosters.validate(data, tc.engine.roster.Roster("t", mapOf("praetor+troop-flag" to 1, "wretched" to 2), 700)).map { it.text }
        assertTrue(w.none { "Troop Flag" in it && "no effect" in it }, "Troop Flag still warned as useless: $w")
        assertTrue(w.none { it.startsWith("No LEADER") }, "a Troop Flag counts as the LEADER: $w")
    }
}
