package tc.engine.i18n

import java.security.MessageDigest
import kotlinx.serialization.json.*
import tc.engine.data.ModelInfo
import kotlin.test.*

/** APP-64 L3: the Spanish card texts say what the English ones say. Files still to translate are in [cardEsPending]. */
class CardTextEsTest {
    /** Overlay files not written yet (one per session); nothing is added back once a file is done. */
    private val cardEsPending = setOf("rule-info", "item-info")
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
    private fun text(o: JsonObject) = o["text"]!!.jsonPrimitive.content

    @Test fun `every card has a Spanish text made from the English it has now`() {
        assertTrue("model-info" !in cardEsPending)
        val entries = modelEntries()
        assertEquals(emptyList(), entries.filter { it.third == null }.map { it.first }, "no Spanish")
        assertEquals(emptyList(), entries.filter { hash(it.second) != it.third!!["enHash"]!!.jsonPrimitive.content }.map { it.first }, "the English changed: translate again")
    }

    @Test fun `keywords and numbers are all still there`() {
        val caps = Regex("\\b[A-Z]{3,}(?: [A-Z]{3,})*\\b")
        fun numbers(s: String) = Regex("\\d+(\\.\\d+)?").findAll(s.replace(Regex("(?<=\\d)[.,](?=\\d{3}\\b)"), "").replace(Regex("(?<=\\d),(?=\\d)"), ".")).map { it.value }.groupingBy { it }.eachCount()
        for ((id, en, es) in modelEntries()) {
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
        val leaks = modelEntries().flatMap { (id, _, es) ->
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
}
