package tc.engine.i18n

import kotlin.test.*

/** APP-64: the Spanish catalog says the same things as the English one. */
class I18nCatalogTest {
    private val en = Tr.catalog(Lang.EN)
    private val es = Tr.catalog(Lang.ES)

    /** English keys still without Spanish. Phases L1 to L3 shrink this to empty; nothing is added once its phase is done. */
    private val esPending = setOf(
        "ui.builder.notNow", "ui.options.language.auto", "ui.options.language.note", "ui.options.language.title",
    )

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
}
