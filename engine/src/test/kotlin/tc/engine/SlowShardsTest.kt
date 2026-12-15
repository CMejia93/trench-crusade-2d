package tc.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// BUILD-16: engine/slow-shards.txt says which of the 4 "Slow tests" shards runs each slow class; this keeps the file honest.
// Plain file reading: every listed class has a source file under src/test with the slow tag in it (as @Tag or @org.junit.jupiter.api.Tag).
class SlowShardsTest {
    private val shards = 4
    private val entries: List<Pair<String, Int>> = File("slow-shards.txt").readLines()
        .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line -> line.split(Regex("\\s+")).let { it[0] to it[1].toInt() } }

    private fun isSlow(f: File) = Regex("""Tag\("slow"\)""").containsMatchIn(f.readText())

    @Test
    fun `slow shard list is not empty`() {
        assertTrue(entries.isNotEmpty(), "engine/slow-shards.txt has no classes")
    }

    @Test
    fun `slow shard indices are within the shard count`() {
        entries.forEach { (name, shard) -> assertTrue(shard in 0 until shards, "$name has shard $shard, expected 0..${shards - 1}") }
    }

    @Test
    fun `no class is listed twice`() {
        val dupes = entries.groupBy { it.first }.filter { it.value.size > 1 }.keys
        assertEquals(emptySet(), dupes, "listed twice: $dupes")
    }

    private fun declares(f: File, name: String) = Regex("""\bclass $name\b""").containsMatchIn(f.readText())

    @Test
    fun `every listed class exists and is tagged slow`() {
        val files = File("src/test").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        entries.forEach { (name, _) ->
            val file = files.firstOrNull { declares(it, name) }
            assertTrue(file != null, "$name is in slow-shards.txt but no source file under engine/src/test declares it")
            assertTrue(isSlow(file!!), "$name is in slow-shards.txt but its file has no slow Tag")
        }
    }

    @Test
    fun `every file with slow tests has a listed class`() {
        val listed = entries.map { it.first }
        val unlisted = File("src/test").walkTopDown().filter { it.isFile && it.extension == "kt" && isSlow(it) }
            .filter { f -> listed.none { declares(f, it) } }.map { it.name }.toList()
        assertEquals(emptyList(), unlisted, "files with slow tests but no class in slow-shards.txt (they would run unbalanced): $unlisted")
    }
}
