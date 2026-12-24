package tc.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr

/** APP-64: every text of the app comes from the catalogs, so none is left in English when the app is in Spanish. */
class NoHardcodedUiTextTest {
    // APP-118: the Android app's own sources and the screens it shares with the web
    private val sources = listOf("src/main/kotlin/tc/app", "src/commonMain/kotlin/tc/app", "src/wasmJsMain/kotlin/tc/app").flatMap { d -> File(d).walk().filter { it.extension == "kt" } }.sorted().toList()

    /** The same in both languages: the app's name, the languages in their own words, keywords, letters of a list and what only another app reads. */
    private val allowed = setOf(
        "Trench Crusade 2D Alpha", "Turn", "English", "Español", "Warbands", "SKIRMISHER", "FIRETEAM", "✚ TOUGH", "TC", "2D", "3D", "A", "B", "C",
    )

    /** English ids of the data and the engine that the code compares. */
    private val ids = setOf("New Antioch", "Trench Pilgrims", "Heretic Legions", "Heretic Naval Raiders", "Black Grail", "BLACK GRAIL", "NO EFFECT", "MINOR HIT", "OUT OF ACTION", "Aura of", "markers, no roll")

    /** What shows a literal: the composables that take a text first, and the named text arguments. */
    private val shown = Regex("(?:\\b(?:Text|Pill|Chip|LobbyChip|TacticalButton|Label|Section|ChoiceRow|SwitchRow|SheetHeading|MenuGroup|IconBtn|MapButton|btn)\\(|\\b(?:text|contentDescription|badge|tapNote|note) = )\"((?:[^\"\\\\$]|\\\\.)*)")

    @Test fun noTextIsWrittenInTheCode() {
        assertTrue("sources not found", sources.size > 20)
        val found = sources.flatMap { f ->
            f.readLines().withIndex().filter { !it.value.trimStart().startsWith("//") && !it.value.trimStart().startsWith("*") }.flatMap { (i, l) ->
                shown.findAll(l).map { it.groupValues[1].trim() }.filter { t -> Regex("\\p{L}{2,}").containsMatchIn(t.replace(Regex("\\\\u[0-9A-Fa-f]{4}"), "")) && t !in allowed }
                    .map { "${f.name}:${i + 1} \"$it\"" }
            }
        }
        assertEquals("move these to the ui.* keys of en.json and es.json", emptyList<String>(), found)
    }

    /** The same for a text chosen by a condition (`Text(if (x) "Some words" else ...)`): two or more plain words in a row are a sentence, not an id. */
    @Test fun noSentenceIsWrittenInTheCode() {
        // whole literals in pairs, then their plain words (a template's code is dropped)
        val literal = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        val sentence = Regex("\\p{L}{2,} \\p{L}{2,}")
        val notShown = Regex("ruleName|removePrefix\\(tc|(Name|modelName)\\(\"|Log\\.|log3d\\(|step\\(|failure|error\\(|@Suppress|newPlainText")
        val found = sources.flatMap { f ->
            f.readLines().withIndex().filter { (_, l) -> !l.trimStart().startsWith("//") && !l.trimStart().startsWith("*") && !l.trimStart().startsWith("/*") }.flatMap { (i, l) ->
                val code = l.substringBefore(" // ")
                if (notShown.containsMatchIn(code)) emptyList()
                else literal.findAll(code).map { it.groupValues[1].trim() }.filter { t -> sentence.containsMatchIn(t.replace(Regex("\\$\\{.*"), "")) && t !in allowed && t !in ids }.map { "${f.name}:${i + 1} \"$it\"" }.toList()
            }
        }
        assertEquals("move these to the ui.* keys of en.json and es.json", emptyList<String>(), found)
    }

    /** A wrong key would show itself on the screen instead of a text. Keys built at run time end in `.$...` and are checked by their prefix. */
    @Test fun everyKeyTheAppUsesExists() {
        val en = Tr.catalog(Lang.EN).keys
        val used = sources.flatMap { f -> Regex("\"(ui\\.[A-Za-z0-9.]*[A-Za-z0-9])(\\.?)([\"$])").findAll(f.readText()).map { it.groupValues }.toList() }
        val missing = used.filter { (_, key, dot, end) -> if (end == "$" || dot == ".") en.none { it.startsWith("$key.") } else key !in en && "$key.one" !in en }.map { it[1] }
        assertEquals(emptyList<String>(), missing.distinct())
        val whole = used.map { it[1] }.toSet()
        val unused = en.filter { it.startsWith("ui.") }.filter { k -> k.removeSuffix(".one").removeSuffix(".many") !in whole && used.none { (_, p, dot, end) -> (end == "$" || dot == ".") && k.startsWith("$p.") } }
        assertEquals("in the catalog but never shown", emptyList<String>(), unused)
    }
}
