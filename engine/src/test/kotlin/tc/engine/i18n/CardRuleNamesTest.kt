package tc.engine.i18n

import kotlinx.serialization.json.*
import kotlin.test.*

/** APP-154 N2: under Spanish every rule heading of an item card is shown in Spanish (names approved by Christian 2026-12-19, `docs/i18n-card-rules-es.md`). */
class CardRuleNamesTest {
    /** Headings that stay as they are: a foreign or proper name, or a CAPS keyword. */
    private val stays = setOf("NEGATE GAS", "Othismos", "Trench Companion (1.1)")
    private val headings: Set<String> = (Json.parseToJsonElement(javaClass.getResourceAsStream("/data/v1.1/item-info.json")!!.readBytes().toString(Charsets.UTF_8)).jsonObject["items"]!!.jsonObject)
        .values.flatMap { it.jsonObject["rules"]?.jsonArray.orEmpty().map { r -> r.jsonObject["name"]!!.jsonPrimitive.content } }.toSet()

    @Test fun `every item card rule heading reads in Spanish`() {
        assertTrue(headings.size > 170, "${headings.size} headings")
        Tr.with(Lang.ES) {
            val english = headings.filter { h -> val base = h.removeSuffix(" (not simulated)"); base !in stays && Names.heading(h) == base }
            assertEquals(emptyList(), english)
            assertEquals("Aporrear (no simulado)", Names.heading("Batter (not simulated)"))
            assertEquals("Tratar (ACTION)", Names.heading("Treat ACTION"))
        }
        assertEquals("Batter", Names.heading("Batter"), "English stays English")
    }
}
