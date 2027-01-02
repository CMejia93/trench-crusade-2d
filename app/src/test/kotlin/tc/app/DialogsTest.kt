package tc.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-277: the shared screens and the web page use the app's own dialogs (Dialogs.kt), or the web's Back would pass them by. */
class DialogsTest {
    @Test fun onlyTheAppsOwnDialogsAreUsed() {
        val sources = listOf("src/commonMain/kotlin", "src/wasmJsMain/kotlin").flatMap { d -> File(d).walk().filter { it.extension == "kt" && it.name != "Dialogs.kt" } }
        assertTrue("sources not found", sources.size > 20)
        val composes = Regex("androidx\\.compose\\.(material3\\.(AlertDialog|BasicAlertDialog|DropdownMenu)|ui\\.window\\.Dialog)(?![A-Za-z])")
        val found = sources.flatMap { f -> f.readLines().withIndex().filter { composes.containsMatchIn(it.value) }.map { "${f.name}:${it.index + 1}" } }
        assertEquals("drop the import: tc.app has its own", emptyList<String>(), found)
    }
}
