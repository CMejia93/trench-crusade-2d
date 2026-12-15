package tc.engine.i18n

import java.util.Locale
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import tc.engine.data.InfoJson

/** The languages the player can read the game in (APP-64). Game terms and names are English in both: `docs/i18n-glossary-es.md`. */
enum class Lang { EN, ES }

/**
 * Every text the player reads, for the app and the engine (APP-64). The catalogs are `resources/i18n/en.json` and `es.json`: flat `{key: template}`,
 * keys sorted. A template names its placeholders (`"{model} charges {target}"`) so each language can order them its own way.
 *
 * Only texts go through here. Nothing may decide anything by reading a translated text: compare ids, enums or the markers of [tc.engine.play.LogText].
 */
object Tr {
    /** The language in use. The app sets it from its options; tests use [with] and never assign it. Read from the UI and the game thread. */
    @Volatile var lang: Lang = Lang.EN

    private val catalogs: Map<Lang, Map<String, String>> by lazy { Lang.entries.associateWith(::load) }
    private fun load(l: Lang): Map<String, String> {
        val file = "/i18n/${l.name.lowercase(Locale.ROOT)}.json"
        val raw = Tr::class.java.getResourceAsStream(file)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("missing $file")
        return InfoJson.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw)
    }
    /** The whole catalog of [l], for the tests that check it. */
    fun catalog(l: Lang): Map<String, String> = catalogs.getValue(l)

    private val PLACEHOLDER = Regex("\\{([A-Za-z][A-Za-z0-9]*)\\}")
    /** The placeholder names of a template. */
    fun placeholders(template: String): Set<String> = PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    /** The text of [key] in [lang] with its placeholders filled: English when the language lacks it, the key itself when English does too. */
    fun t(key: String, vararg args: Pair<String, Any?>): String {
        val template = catalogs.getValue(lang)[key] ?: catalogs.getValue(Lang.EN)[key] ?: return key
        return fill(template, args.toMap())
    }

    /** A text that counts something: `key.one` for exactly 1, `key.many` for any other number, with the number as `{n}`. */
    fun n(key: String, count: Int, vararg args: Pair<String, Any?>): String = t(if (count == 1) "$key.one" else "$key.many", "n" to count, *args)

    /** One pass, so a value that holds braces is never filled again; a placeholder with no value stays visible. */
    internal fun fill(template: String, args: Map<String, Any?>): String =
        if ('{' !in template) template else PLACEHOLDER.replace(template) { m -> if (m.groupValues[1] in args) args[m.groupValues[1]].toString() else m.value }

    /** Runs [block] in language [l] and puts the language back, also when it throws. The language is one for the whole process, not per thread. */
    fun <T> with(l: Lang, block: () -> T): T {
        val before = lang
        lang = l
        try { return block() } finally { lang = before }
    }

    /** `58.3` in English, `58,3` in Spanish, whatever the phone's own number format is. */
    fun num(x: Double, decimals: Int = 1): String {
        val s = String.format(Locale.ROOT, "%.${decimals}f", x)
        return if (lang == Lang.ES) s.replace('.', ',') else s
    }

    /** A chance from 0 to 1 as a percentage: `58.3%` in English, `58,3 %` in Spanish (with a no-break space, so the sign never wraps alone). */
    fun pct(p: Double, decimals: Int = 1): String = num(p * 100, decimals) + if (lang == Lang.ES) " %" else "%"
}
