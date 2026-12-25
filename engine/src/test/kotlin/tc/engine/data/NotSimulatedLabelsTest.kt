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
    private val labelAllow = emptyMap<String, String>()

    @Test fun `every not simulated label names something the engine leaves out`() {
        val stale = ArrayList<String>()
        for (file in listOf("item-info.json", "rule-info.json", "model-info.json")) for ((id, name) in labels(file)) {
            val b = base(name)
            val backed = unmodeled(id) || norm(b) in notSimulatedText || "$id|$b" in labelAllow
            if (!backed) stale += "$file: $id '$name'"
        }
        assertTrue(stale.isEmpty(), "labels with nothing behind them (the engine applies it, or the flag is missing): $stale")
    }

    /** Texts that rightly say "not simulated" in part, with nothing else flagging it: "file|id|rule name" to the reason. */
    private val textAllow = mapOf(
        "faction-rules|prussia|Tank-Splitter Sword" to "Patron Skills are a campaign rule: the Dragonslayer exemption has nothing to exempt",
        "rule-info|amalgam-rules|Absorb, Trample, Unstoppable, Curse on Creation" to "Curse on Creation is a campaign rule",
    )

    /** DOCS-15: seven texts said "not simulated" inside them, where the label check does not look, of rules the engine applies. */
    @Test fun `a not simulated note inside a text names something the engine leaves out`() {
        val stale = ArrayList<String>(); val used = HashSet<String>()
        fun check(file: String, id: String, rule: JsonObject, backed: Boolean) {
            fun s(k: String) = (rule[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (!s("text").contains("not simulated", ignoreCase = true) && !s("text").contains("the simulator never", ignoreCase = true)) return
            val key = "$file|$id|${s("name")}"
            if (key in textAllow) used += key
            else if (!backed && (rule["sim"] as? JsonPrimitive)?.boolean != false && !isLabel(s("name"))) stale += key
        }
        for ((id, v) in res("item-info.json")["items"] as JsonObject)
            for (r in ((v as? JsonObject)?.get("rules") as? JsonArray).orEmpty()) check("item-info", id, r as JsonObject, unmodeled(id))
        // DOCS-16: the rule and model texts too
        for (file in listOf("rule-info", "model-info")) for ((id, v) in res("$file.json")["items"] as JsonObject)
            for (r in if (v is JsonArray) v.toList() else listOf(v)) check(file, id, r as JsonObject, unmodeled(id))
        val f = res("faction-rules.json")
        for (section in listOf("factions", "variants")) for ((id, v) in f[section] as JsonObject)
            for (r in ((v as? JsonObject)?.get("rules") as? JsonArray).orEmpty()) check("faction-rules", id, r as JsonObject, false)
        assertTrue(stale.isEmpty(), "texts that say 'not simulated' of a rule the engine applies, or that need a flag: $stale")
        assertTrue(used == textAllow.keys, "allowed texts that no longer say it: ${textAllow.keys - used}")
    }

    @Test fun `every unmodeled item that has an info entry says so`() {
        val items = res("item-info.json")["items"] as JsonObject
        val missing = ArrayList<String>()
        for ((id, v) in items) {
            if (!unmodeled(id)) continue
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

    /** DOCS-17: the Builder said "not simulated" of BLAST, CUMBERSOME and PISTOL weapons, which are all played. */
    @Test fun `a BLAST, CUMBERSOME or PISTOL weapon gets no not simulated warning`() {
        fun warns(vararg models: Pair<String, Int>) =
            tc.engine.roster.Rosters.validate(data, tc.engine.roster.Roster("t", mapOf(*models), 700)).map { it.text }
        val keys = listOf("BLAST", "CUMBERSOME", "PISTOL").map { tag ->
            tag to data.models.keys.first { k -> data.model(k).weapons.any { w -> data.weapon(w).tags.any { it.startsWith(tag) } } }
        }
        for ((tag, key) in keys) assertTrue(warns(key to 1).none { it.startsWith("Weapon rules") || (tag in it && "not simulated" in it) }, "$tag $key: ${warns(key to 1)}")
        val hospital = "combat-engineer+field-hospital"
        assertTrue(warns(hospital to 1).any { "Field Hospital" in it && "not simulated" in it }, "$hospital: ${warns(hospital to 1)}")
    }
}
