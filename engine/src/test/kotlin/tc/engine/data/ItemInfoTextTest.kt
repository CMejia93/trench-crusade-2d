package tc.engine.data

import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * APP-155: the item cards (`item-info.json`) keep no spill from the PDF extraction: control characters (a broken hyphen), a neighbouring
 * item's header ("Assassins only, Limit: 2"), the table of spells that follows the Bow of Lethe, the Goetic Powers List heading, or a cut-off
 * "Digital Rulebook)". A real reference ("see ... in the Trench Crusade Digital Rulebook)") is allowed.
 */
class ItemInfoTextTest {
    private val items = (Json.parseToJsonElement(ItemInfoTextTest::class.java.getResourceAsStream("/data/v1.1/item-info.json")!!.readBytes().toString(Charsets.UTF_8)) as JsonObject)["items"]!!.jsonObject

    /** (where, text) for every lore, rule name and rule text. */
    private val texts: List<Pair<String, String>> = items.entries.flatMap { (id, v) ->
        val o = v.jsonObject
        listOfNotNull(o["lore"]?.jsonPrimitive?.content?.let { "$id lore" to it }) +
            o["rules"]?.jsonArray.orEmpty().flatMap { r -> listOf("$id rule name" to r.jsonObject["name"]!!.jsonPrimitive.content, "$id rule ${r.jsonObject["name"]!!.jsonPrimitive.content}" to r.jsonObject["text"]!!.jsonPrimitive.content) }
    }

    private val spills = listOf(Regex("[\\u0000-\\u001f]"), Regex("\\| Spell \\(Cost"), Regex("only, Limit"), Regex("Goetic Powers List"), Regex("(?<!Trench Crusade )Digital Rulebook\\)"), Regex("VM \\u00aa"))

    @Test fun `no item card holds text spilled from the PDF extraction (APP-155)`() {
        assertTrue(texts.size > 400, "${texts.size} texts")
        val bad = texts.flatMap { (where, t) -> spills.filter { it.containsMatchIn(t) }.map { "$where: ${it.pattern}" } }
        assertEquals(emptyList(), bad)
    }

    @Test fun `no item lore starts with a lower-case word or a header tail (APP-155)`() {
        val bad = texts.filter { (where, t) -> where.endsWith(" lore") && (t.firstOrNull()?.isLowerCase() == true || t.startsWith("only,")) }.map { it.first }
        assertEquals(emptyList(), bad)
    }

    private fun rule(id: String, name: String) = items.getValue(id).jsonObject["rules"]!!.jsonArray.map { it.jsonObject }.singleOrNull { it["name"]!!.jsonPrimitive.content == name }?.get("text")?.jsonPrimitive?.content
    private fun ruleNames(id: String) = items.getValue(id).jsonObject["rules"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content }

    @Test fun `the Torture Instrument card has its Torture ACTION (Court p9) and the Bow of Lethe its Fell Arrows (Court p13)`() {
        val torture = rule("torture-instrument", "Torture ACTION")!!
        for (part in listOf("Instead of a Fight ACTION", "friendly model within 1\"", "DEMONIC", "1 SIN MARKER", "no Injury Roll")) assertTrue(part in torture, part)
        for (bow in listOf("bow-of-lethe-poison", "bow-of-lethe-bolt")) assertEquals(listOf("Fell Arrows"), ruleNames(bow), bow)
    }

    @Test fun `the Gas Bombs card holds only its own rule (Heretic Legions p16) and the Explosive Charges go on a piece that can be removed (Sultanate p20)`() {
        assertEquals(listOf("Choking Gas"), ruleNames("gas-bombs"))
        val hidden = rule("explosive-charges", "Hidden Explosives")!!
        assertTrue("can be removed from the battlefield" in hidden && "Victory Points" !in hidden, hidden)
    }
}
