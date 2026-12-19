package tc.engine.i18n

import java.security.MessageDigest
import kotlinx.serialization.json.*
import tc.engine.data.ItemInfo
import tc.engine.data.ModelInfo
import tc.engine.data.RuleInfo
import kotlin.test.*

/** APP-64 L3: the Spanish card texts (models, rules, items and their lore) say what the English ones say. */
class CardTextEsTest {
    private fun read(name: String): JsonObject? = javaClass.getResourceAsStream("/data/v1.1/$name")?.use { Json.parseToJsonElement(it.readBytes().toString(Charsets.UTF_8)).jsonObject }
    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(16)

    /** (id and name, English text, Spanish entry or null) for every entry of the model card file. */
    private fun modelEntries(): List<Triple<String, String, JsonObject?>> {
        val en = read("model-info.json")!!["items"]!!.jsonObject
        val es = read("model-info.es.json")!!["items"]!!.jsonObject
        return en.entries.flatMap { (id, list) ->
            list.jsonArray.map { it.jsonObject }.map { r ->
                val name = r["name"]!!.jsonPrimitive.content
                Triple("$id / $name", r["text"]!!.jsonPrimitive.content, es[id]?.jsonArray?.map { it.jsonObject }?.firstOrNull { it["name"]!!.jsonPrimitive.content == name })
            }
        }
    }
    /** The same for the rules file and for every rule and lore text of the items file. */
    private fun ruleEntries(): List<Triple<String, String, JsonObject?>> {
        val es = read("rule-info.es.json")!!["items"]!!.jsonObject
        return read("rule-info.json")!!["items"]!!.jsonObject.entries.filter { it.value.jsonObject["text"]!!.jsonPrimitive.content.isNotBlank() }
            .map { (id, r) -> Triple("rule $id", text(r.jsonObject), es[id]?.jsonObject) }
    }
    private fun itemEntries(): List<Triple<String, String, JsonObject?>> {
        val es = read("item-info.es.json")!!["items"]!!.jsonObject
        return read("item-info.json")!!["items"]!!.jsonObject.entries.flatMap { (id, item) ->
            val mine = es[id]?.jsonObject
            val lore = item.jsonObject["lore"]?.jsonPrimitive?.content.orEmpty()
            (item.jsonObject["rules"]?.jsonArray.orEmpty().map { it.jsonObject }.map { r ->
                val name = r["name"]!!.jsonPrimitive.content
                Triple("item $id / $name", text(r), mine?.get("rules")?.jsonArray?.map { it.jsonObject }?.firstOrNull { it["name"]!!.jsonPrimitive.content == name })
            }) + (if (lore.isBlank()) emptyList() else listOf(Triple("item $id / lore", lore, mine?.get("lore")?.jsonObject)))
        }
    }
    private val all by lazy { modelEntries() + ruleEntries() + itemEntries() }
    private fun text(o: JsonObject) = o["text"]!!.jsonPrimitive.content

    @Test fun `every card has a Spanish text made from the English it has now`() {
        val entries = all
        assertTrue(ruleEntries().size > 200 && itemEntries().size > 300, "${ruleEntries().size} rules, ${itemEntries().size} item texts")
        assertEquals(emptyList(), entries.filter { it.third == null }.map { it.first }, "no Spanish")
        assertEquals(emptyList(), entries.filter { hash(it.second) != it.third!!["enHash"]!!.jsonPrimitive.content }.map { it.first }, "the English changed: translate again")
    }

    @Test fun `keywords and numbers are all still there`() {
        val caps = Regex("\\b[A-Z]{3,}(?: [A-Z]{3,})*\\b")
        fun numbers(s: String) = Regex("\\d+(\\.\\d+)?").findAll(s.replace(Regex("(?<=\\d)[.,](?=\\d{3}\\b)"), "").replace(Regex("(?<=\\d),(?=\\d)"), ".")).map { it.value }.groupingBy { it }.eachCount()
        for ((id, en, es) in all) {
            val t = text(es!!)
            for (k in caps.findAll(en)) assertTrue(k.value in t, "$id: ${k.value} is gone")
            val have = numbers(t)
            for ((n, c) in numbers(en)) assertTrue((have[n] ?: 0) >= c, "$id: the number $n is missing")
            if ("not simulated" in en.lowercase()) assertTrue("no simulado" in t.lowercase() || "no se simulan" in t.lowercase(), "$id: not simulated")
        }
    }

    @Test fun `no Spanish card text writes a name in English that has a Spanish one`() {
        val data = tc.engine.sim.TestShared.data
        val names = (data.models.values.map { it.name } + data.weapons.values.map { it.name } + data.rules.values.map { it.name })
            .map { it.substringBefore(" (") }.distinct().filter { n -> n.length > 3 && n != n.uppercase() && Tr.with(Lang.ES) { Names.shown(n) } != n }
        val leaks = all.flatMap { (id, _, es) ->
            val t = text(es!!)
            // "(Trench Pilgrims p.11)" is a book's name, not a model's
            names.filter { n -> Regex("(?<![\\p{L}])" + Regex.escape(n) + "(?![\\p{L}])(?!\\s*p\\.)").containsMatchIn(t) }.map { "$id: $it" }
        }
        assertEquals(emptyList(), leaks.take(10))
    }

    @Test fun `a card text in Spanish is what the card shows`() {
        assertEquals("Suma -1 INJURY DICE a las tiradas de herida de un Toro de bronce.", Tr.with(Lang.ES) { ModelInfo.abilities("brazen-bull").first { "-1 INJURY DICE" in it.text }.text })
        assertTrue(ModelInfo.abilities("brazen-bull").any { it.text.startsWith("Add -1 INJURY DICE") })
    }

    @Test fun `the rule and item cards show their Spanish and the code still reads the English`() {
        val data = tc.engine.sim.TestShared.data
        val ruleEs = read("rule-info.es.json")!!["items"]!!.jsonObject; val itemEs = read("item-info.es.json")!!["items"]!!.jsonObject
        val book = RuleInfo.bookText("black-heart")
        Tr.with(Lang.ES) {
            assertEquals(text(ruleEs["black-heart"]!!.jsonObject), RuleInfo.text("black-heart"))
            assertEquals(book, RuleInfo.bookText("black-heart"), "code searches the English whatever the language")
            for ((id, item) in itemEs) if (data.weapons[id] != null || data.rules[id] != null) {
                val rows = ItemInfo.rows(data, id)
                item.jsonObject["lore"]?.jsonObject?.let { l -> assertEquals(text(l), rows.last { it.lore }.value, id) }
                for (r in item.jsonObject["rules"]?.jsonArray.orEmpty()) assertTrue(rows.any { text(r.jsonObject) in it.value }, "$id: ${r.jsonObject["name"]}")
                assertTrue(rows.none { "(not simulated)" in it.value }, id)
            }
        }
        assertEquals(book, RuleInfo.text("black-heart"))
    }
}
