package tc.app

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-244: the sound files the app plays, all there, small, and free to give away. */
class SoundFilesTest {
    private val files = File("src/main/assets/sounds").listFiles().orEmpty().sortedBy { it.name }

    @Test fun `every cue has its files and every file a cue`() {
        assertEquals(Sounds.FILES.map { "$it.ogg" }, files.map { it.name })
        assertTrue("a cue with variants that nothing plays", Sounds.VARIANTS.keys.all { it in Sounds.CUES })
    }

    @Test fun `every file says where it comes from and is CC0`() {
        val told = Json.parseToJsonElement(File("../tools/sounds/sources.json").readText()).jsonObject.getValue("sounds").jsonArray.map { it.jsonObject }
        assertEquals(files.map { it.nameWithoutExtension }, told.map { it.getValue("file").jsonPrimitive.content }.sorted())
        val parts: List<Pair<String, JsonObject>> = told.flatMap { s -> (listOf(s) + s["with"]?.jsonArray.orEmpty().map { it.jsonObject }).map { s.getValue("file").jsonPrimitive.content to it } }
        for ((name, s) in parts) {
            assertEquals(name, "CC0-1.0", s.getValue("licence").jsonPrimitive.content)
            for (k in listOf("page", "author", "title", "read", "sha256")) assertTrue("$name: $k", s[k]?.jsonPrimitive?.content.orEmpty().isNotBlank())
        }
    }

    @Test fun `they are small and short`() {
        assertTrue("${files.sumOf { it.length() }} bytes", files.sumOf { it.length() } <= 1_500_000)
        for (f in files) assertTrue("${f.name}: ${seconds(f)} s", seconds(f) in 0.02..3.0)
    }

    /** The length of an Ogg Vorbis file: the sample count of its last page over the rate in its first. */
    private fun seconds(f: File): Double {
        val b = f.readBytes()
        fun int(at: Int, n: Int) = (0 until n).sumOf { (b[at + it].toLong() and 0xff) shl (8 * it) }
        val last = (b.size - 4 downTo 0).first { b[it] == 'O'.code.toByte() && b[it + 1] == 'g'.code.toByte() && b[it + 2] == 'g'.code.toByte() && b[it + 3] == 'S'.code.toByte() }
        val id = 28   // the first page's header is 27 bytes and one segment length; then 0x01 "vorbis", the version (4), the channels (1), the rate (4)
        assertEquals("${f.name}: mono", 1L, int(id + 11, 1)); assertEquals("${f.name}: rate", 44_100L, int(id + 12, 4))
        return int(last + 6, 8) / 44_100.0
    }
}
