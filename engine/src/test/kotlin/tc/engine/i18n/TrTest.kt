package tc.engine.i18n

import kotlin.test.*

/** APP-64: the one place every text comes from. */
class TrTest {
    @Test fun `placeholders are filled in one pass and an unknown one stays visible`() {
        assertEquals("Yeoman charges {target}", Tr.fill("{model} charges {target}", mapOf("model" to "Yeoman")))
        assertEquals("{b} and 2", Tr.fill("{a} and {b}", mapOf("a" to "{b}", "b" to 2)), "a value with braces is not filled again")
        assertEquals("costs \$5 \\1", Tr.fill("costs {c}", mapOf("c" to "\$5 \\1")), "values are literal text")
        assertEquals(setOf("model", "target"), Tr.placeholders("{model} charges {target}, {model}!"))
    }

    @Test fun `a key Spanish lacks is shown in English and an unknown key as itself`() {
        val en = Tr.catalog(Lang.EN); val es = Tr.catalog(Lang.ES)
        en.keys.firstOrNull { it !in es }?.let { k -> Tr.with(Lang.ES) { assertEquals(en[k], Tr.t(k)) } }
        assertEquals("no.such.key", Tr.t("no.such.key"))
        assertEquals("Language", Tr.t("ui.options.language.title"))
    }

    @Test fun `with puts the language back even when the block throws`() {
        assertEquals(Lang.EN, Tr.lang, "the engine is English unless told otherwise")
        assertFailsWith<IllegalStateException> { Tr.with(Lang.ES) { assertEquals(Lang.ES, Tr.lang); error("x") } }
        assertEquals(Lang.EN, Tr.lang)
    }

    @Test fun `numbers follow the language, not the machine`() {
        val before = java.util.Locale.getDefault()
        try {
            for (l in listOf("en-US", "es-ES", "de-DE")) {
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(l))
                assertEquals("58.3%", Tr.pct(0.5833)); assertEquals("58%", Tr.pct(0.5833, 0)); assertEquals("1.25", Tr.num(1.25, 2))
                Tr.with(Lang.ES) { assertEquals("58,3 %", Tr.pct(0.5833)); assertEquals("1,25", Tr.num(1.25, 2)) }
            }
        } finally { java.util.Locale.setDefault(before) }
    }
}
