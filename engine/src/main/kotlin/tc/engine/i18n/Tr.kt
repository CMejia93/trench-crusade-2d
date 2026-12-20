package tc.engine.i18n

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import tc.engine.data.InfoJson
import tc.engine.platform.resourceText
import tc.engine.platform.concurrentSet
import tc.engine.platform.PerThread
import tc.engine.platform.formatted
import kotlin.concurrent.Volatile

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
    var lang: Lang
        get() = if (reading) reader.get() ?: own else own
        set(l) { own = l }
    @Volatile private var own = Lang.EN
    /** APP-106: the language of this thread only, inside [readAs]. [reading]: [readAs] has been used, so the usual game never looks it up. */
    @PublishedApi internal val reader = PerThread<Lang>()
    @PublishedApi @Volatile internal var reading = false

    /** APP-106: runs [block] with the texts this thread makes in [l] (the language of a player on another device); null: in [lang] as it is. */
    inline fun <T> readAs(l: Lang?, block: () -> T): T {
        if (l == null) return block()
        reading = true
        val before = reader.get()
        reader.set(l)
        try { return block() } finally { reader.set(before) }
    }

    private val catalogs: Map<Lang, Map<String, String>> by lazy { Lang.entries.associateWith(::load) }
    private fun load(l: Lang): Map<String, String> {
        val file = "/i18n/${l.name.lowercase()}.json"
        val raw = resourceText(file) ?: error("missing $file")
        return InfoJson.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw)
    }
    /** The whole catalog of [l], for the tests that check it. */
    fun catalog(l: Lang): Map<String, String> = catalogs.getValue(l)

    private val PLACEHOLDER = Regex("\\{([A-Za-z][A-Za-z0-9]*)\\}")
    /** The placeholder names of a template. */
    fun placeholders(template: String): Set<String> = PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    /** The text of [key] in [lang] with its placeholders filled: English when the language lacks it, the key itself when English does too. */
    fun t(key: String, vararg args: Pair<String, Any?>): String {
        val template = catalogs.getValue(lang)[key] ?: run {
            val en = catalogs.getValue(Lang.EN)[key]
            misses.add((if (en == null) "no text: " else "no ${lang.name} text: ") + key)
            en
        } ?: return key
        if ('{' !in template) return template
        return scan(template) { name -> args.firstOrNull { it.first == name }?.let { spanishName(it) } }
    }

    /** The keys asked for that the current language lacked (an English fallback) or that no language has, since the last [resetMisses]. A test reads it. */
    val misses: MutableSet<String> = concurrentSet()
    fun resetMisses() = misses.clear()

    /** Under Spanish a value that is a name of the data goes in as its Spanish name ([Names.known]); any other value goes in as it is. */
    private fun spanishName(arg: Pair<String, Any?>): Pair<String, Any?> =
        if (lang != Lang.ES) arg else (arg.second as? String)?.let { Names.known(it) }?.let { arg.first to it } ?: arg

    /** A text that counts something: `key.one` for exactly 1, `key.many` for any other number, with the number as `{n}`. */
    fun n(key: String, count: Int, vararg args: Pair<String, Any?>): String = t(if (count == 1) "$key.one" else "$key.many", "n" to count, *args)

    /** One pass, so a value that holds braces is never filled again; a placeholder with no value stays visible. */
    internal fun fill(template: String, args: Map<String, Any?>): String =
        if ('{' !in template) template else scan(template) { name -> if (name in args) name to args[name] else null }

    /** The same fill, without a regex or a map: the engine builds a text for nearly every roster check and log line. [find] gives the (name, value) of a placeholder, null when it has none. */
    private inline fun scan(template: String, find: (String) -> Pair<String, Any?>?): String {
        val sb = StringBuilder(template.length + 24)
        var i = 0
        val n = template.length
        while (i < n) {
            val c = template[i]
            if (c == '{') {
                val end = template.indexOf('}', i + 1)
                if (end > i + 1 && isName(template, i + 1, end)) {
                    val found = find(template.substring(i + 1, end))
                    if (found != null) sb.append(found.second.toString()) else sb.append(template, i, end + 1)
                    i = end + 1
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }
    private fun isName(s: String, from: Int, to: Int): Boolean {
        if (!s[from].isAsciiLetter()) return false
        for (k in from + 1 until to) if (!s[k].isAsciiLetter() && s[k] !in '0'..'9') return false
        return true
    }
    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    /** Runs [block] in language [l] and puts the language back, also when it throws. The language is one for the whole process, not per thread. */
    fun <T> with(l: Lang, block: () -> T): T {
        val before = lang
        lang = l
        try { return block() } finally { lang = before }
    }

    /** `58.3` in English, `58,3` in Spanish, whatever the phone's own number format is. */
    fun num(x: Double, decimals: Int = 1): String {
        val s = "%.${decimals}f".formatted(x)
        return if (lang == Lang.ES) s.replace('.', ',') else s
    }

    /** A chance from 0 to 1 as a percentage: `58.3%` in English, `58,3 %` in Spanish (with a no-break space, so the sign never wraps alone). */
    fun pct(p: Double, decimals: Int = 1): String = num(p * 100, decimals) + if (lang == Lang.ES) " %" else "%"
}
