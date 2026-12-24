package tc.engine.i18n

import java.io.File
import kotlin.test.*

/** APP-64: every key the code asks for is in the catalog (a key typed wrong shows as itself on the screen), and every count text has both forms. */
class I18nKeysUsedTest {
    private val roots = listOf(File("src/main/kotlin"), File("../app/src/main/kotlin"), File("../app/src/commonMain/kotlin"), File("engine/src/main/kotlin"), File("app/src/main/kotlin"), File("app/src/commonMain/kotlin")).filter { it.isDirectory }.distinctBy { it.canonicalPath }
    private val sources: List<Pair<String, String>> by lazy { roots.flatMap { r -> r.walkTopDown().filter { it.isFile && it.extension == "kt" }.map { it.path to it.readText() }.toList() } }
    private val en = Tr.catalog(Lang.EN)

    private fun keysOf(call: Regex) = sources.flatMap { (f, text) -> call.findAll(text).map { f to it.groupValues[1] }.toList() }

    @Test fun `every text asked for with Tr t exists`() {
        val missing = keysOf(Regex("Tr\\.t\\(\"([a-z][A-Za-z0-9_.]*[A-Za-z0-9_])\"")).filter { it.second !in en }
        assertEquals(emptyList(), missing.take(10), "keys not in en.json")
    }

    @Test fun `every counted text asked for with Tr n has its one and many`() {
        val missing = keysOf(Regex("Tr\\.n\\(\"([a-z][A-Za-z0-9_.]*[A-Za-z0-9_])\"")).flatMap { (f, k) -> listOf("$k.one", "$k.many").filter { it !in en }.map { f to it } }
        assertEquals(emptyList(), missing.take(10), "keys not in en.json")
    }

    /** `tools/quicktest.py` and CI run only the text tests when a "ui." text is reworded; an engine use of one would make that miss tests. */
    @Test fun `only the app asks for ui texts`() {
        val engine = File("src/main/kotlin").takeIf { it.isDirectory } ?: File("engine/src/main/kotlin")
        val used = engine.walkTopDown().filter { it.isFile && it.extension == "kt" && "\"ui." in it.readText() }.map { it.name }.toList()
        assertEquals(emptyList(), used)
    }

    /** APP-230: a modifier's label shows in the calculation of a roll, so it is a catalog text or a rule's name, never a plain English one. */
    @Test fun `no modifier of a roll has its label written as a plain text`() {
        val files = setOf("GameAttacks.kt", "GameMovement.kt", "GameTurns.kt", "GameRolls.kt")
        val read = sources.filter { File(it.first).name in files }
        assertEquals(files, read.map { File(it.first).name }.toSet())
        val plain = Regex("add\\(\\(?\"[A-Z].*\" to ")
        assertEquals(emptyList(), read.flatMap { (f, text) -> text.lines().mapIndexedNotNull { i, l -> if (plain.containsMatchIn(l)) "${File(f).name}:${i + 1}" else null } }, "labels with no Spanish")
    }

    @Test fun `keys held as plain strings exist too`() {
        val missing = keysOf(Regex("\"((?:map|effect|offturn)\\.[a-z0-9_]+)\"")).filter { it.second !in en }
        assertEquals(emptyList(), missing.take(10))
    }
}
