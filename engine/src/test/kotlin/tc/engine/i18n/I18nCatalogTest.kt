package tc.engine.i18n

import kotlin.test.*
import tc.engine.roster.Variants
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared

/** APP-64: the Spanish catalog says the same things as the English one. */
class I18nCatalogTest {
    private val en = Tr.catalog(Lang.EN)
    private val es = Tr.catalog(Lang.ES)

    /** English keys still without Spanish. Phases L1 to L3 shrink this to empty; nothing is added once its phase is done. */
    private val esPending = emptySet<String>()

    @Test fun `every English text has a Spanish one`() {
        assertEquals(emptySet(), en.keys - es.keys - esPending, "no Spanish")
        assertEquals(emptySet(), es.keys - en.keys, "Spanish with no English")
        assertEquals(emptySet(), esPending - (en.keys - es.keys), "listed as pending but translated or gone")
    }

    @Test fun `both languages use the same placeholders`() {
        for ((k, v) in es) assertEquals(Tr.placeholders(en.getValue(k)), Tr.placeholders(v), k)
    }

    @Test fun `no text is empty, has loose spaces or holds a log marker`() {
        for ((k, v) in en.entries + es.entries) {
            assertTrue(v.isNotBlank() && v == v.trim(), k)
            assertFalse(v.startsWith("---") || v.startsWith("==="), "$k: the engine adds the marker (LogText)")
        }
    }

    @Test fun `keys are sorted`() {
        assertEquals(en.keys.sorted(), en.keys.toList()); assertEquals(es.keys.sorted(), es.keys.toList())
    }

    /** Words that are both a name in the data and an ordinary word, a keyword or a term that stays in English (docs/i18n-glossary-es.md). */
    private val sameInBoth = setOf("Warband", "Turn", "Fireteam", "Trench Companion",
        "Crushed", "Defiant")   // the Dragon's rules (SCENARIOS-26); the texts found name Crushed Inside and Defiant Rebellion

    @Test fun `no Spanish text has an English name written into it`() {
        val d = TestShared.data
        val names = (d.models.values.map { it.name } + d.weapons.values.map { it.name } + d.rules.values.map { it.name } +
            Variants.all.map { it.name } + listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII).map { it.name }).map { it.substringBefore(" (") }
            .filter { n -> n.length > 3 && n != n.uppercase() && n !in sameInBoth }.toSet()
        val glued = es.flatMap { (k, v) -> names.filter { Regex("(?<![\\p{L}])" + Regex.escape(it) + "(?![\\p{L}])").containsMatchIn(v) }.map { "$k: $it" } }
        assertEquals(emptyList(), glued, "put the name in through a placeholder (Names)")
    }
}
