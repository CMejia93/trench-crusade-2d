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

    // ---------- texts two players read (APP-172) ----------
    /** This thread makes its texts in every language at once ([forAll]). [telling]: some thread has, so a game with one reader never looks it up. */
    @PublishedApi internal val teller = PerThread<Boolean>()
    @PublishedApi @Volatile internal var telling = false

    /**
     * APP-172: runs [block], the game of two people who may read different languages. A text it makes ([t], [Names]) holds its wording in each language,
     * between marks, wherever they differ; put together, kept or handed on, it stays so, and [read] takes out the one a player reads. [readAs] inside it
     * makes texts in one language again.
     */
    inline fun <T> forAll(block: () -> T): T {
        telling = true
        val before = teller.get()
        teller.set(true)
        try { return block() } finally { teller.set(before) }
    }
    @PublishedApi internal val forAllNow: Boolean get() = telling && teller.get() == true && reader.get() == null

    /** What [block] words, in each language when this thread makes its texts [forAll]. For a text whose making looks at [lang] or at the letters of another text. */
    inline fun each(block: () -> String): String {
        if (!forAllNow) return block()
        val en = readAs(Lang.EN) { read(block()) }
        val es = readAs(Lang.ES) { read(block()) }
        return if (en == es) en else "$OPEN$en$NEXT$es$CLOSE"
    }

    /** [text] as [l] has it: of every part made [forAll], the wording in that language. Any other text is given back as it is. */
    fun read(text: String, l: Lang = lang): String {
        if (!telling || text.indexOf(OPEN) < 0) return text
        val sb = StringBuilder(text.length)
        var inPart = false; var at = 0
        for (c in text) when (c) {
            OPEN -> { inPart = true; at = 0 }
            NEXT -> at++
            CLOSE -> inPart = false
            else -> if (!inPart || at == l.ordinal) sb.append(c)
        }
        return sb.toString()
    }
    /** The marks: private characters that no text of the game, no font and no keyboard has. */
    @PublishedApi internal const val OPEN = '\uE000'
    @PublishedApi internal const val NEXT = '\uE001'
    @PublishedApi internal const val CLOSE = '\uE002'

    /** What the caches of texts are kept by: the language they are made in, or that it is all of them. */
    internal val MAKINGS = Lang.entries.size + 1
    internal val making: Int get() = if (forAllNow) Lang.entries.size else lang.ordinal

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
    fun t(key: String, vararg args: Pair<String, Any?>): String = each { worded(key, args) }
    private fun worded(key: String, args: Array<out Pair<String, Any?>>): String {
        val template = catalogs.getValue(lang)[key] ?: run {
            val en = catalogs.getValue(Lang.EN)[key]
            misses.add((if (en == null) "no text: " else "no ${lang.name} text: ") + key)
            en
        } ?: return key
        if ('{' !in template) return template
        return scan(template) { name -> args.firstOrNull { it.first == name }?.let { shownValue(it) } }
    }

    /** The keys asked for that the current language lacked (an English fallback) or that no language has, since the last [resetMisses]. A test reads it. */
    val misses: MutableSet<String> = concurrentSet()
    fun resetMisses() = misses.clear()

    /** Under Spanish a value that is a name of the data goes in as its Spanish name ([Names.known]); any other value goes in as it is ([read] in this language). */
    private fun shownValue(arg: Pair<String, Any?>): Pair<String, Any?> {
        val given = arg.second as? String ?: return arg
        val s = read(given)
        val shown = (if (lang == Lang.ES) Names.known(s) else null) ?: s
        return if (shown === given) arg else arg.first to shown
    }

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
    fun num(x: Double, decimals: Int = 1): String = each {
        val s = "%.${decimals}f".formatted(x)
        if (lang == Lang.ES) s.replace('.', ',') else s
    }

    /** A chance from 0 to 1 as a percentage: `58.3%` in English, `58,3 %` in Spanish (with a no-break space, so the sign never wraps alone). */
    fun pct(p: Double, decimals: Int = 1): String = each { num(p * 100, decimals) + if (lang == Lang.ES) " %" else "%" }
}
