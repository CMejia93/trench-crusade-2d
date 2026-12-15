package tc.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** APP-55: the Library's catalog, how a file finds its book, and what an import keeps. No PDF is in the repo, so the files here are stand-ins. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LibraryStoreTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    @Before fun empty() { File(ctx.filesDir, "library").deleteRecursively() }
    private fun add(name: String, text: String = name, ok: Boolean = true) = LibraryStore.add(ctx, name, text.byteInputStream()) { ok }

    @Test fun everyBookIsFoundByItsOwnFileName() {
        val names = mapOf(
            "Trench-Crusade-Digital-Rulebook_V1.1.pdf" to "rulebook", "Trench-Crusade-quickstart-rules.pdf" to "quickstart", "Free-State-of-Prussia-Compendium.pdf" to "prussia",
            "Heretic-Legions-Compendium.pdf" to "heretic-legions", "Heretic-Naval-Raiders-Compendium.pdf" to "naval-raiders", "Mercenaries-Compendium.pdf" to "mercenaries",
            "Procession-of-the-Sacred-Affliction-Compendium.pdf" to "sacred-affliction", "The-Court-of-the-Seven-Headed-Serpent-Compendium.pdf" to "court",
            "The-Cult-of-the-Black-Grail-Compendium.pdf" to "black-grail", "The Principality of New Antioch Compendium (1).PDF" to "new-antioch",
            "The-Sultanate-of-the-Iron-Wall-Compendium.pdf" to "sultanate", "Trench_Pilgrims_Compendium.pdf" to "trench-pilgrims",
        )
        val c = LibraryStore.catalog(ctx)
        assertEquals(names.values.toSet(), c.map { it.id }.toSet())
        for ((file, id) in names) assertEquals(file, id, LibraryStore.match(c, file)?.id)
        assertNull(LibraryStore.match(c, "house-rules.pdf"))
    }

    @Test fun anImportedBookIsKeptAndAnUnknownFileIsAnExtra() {
        assertTrue(LibraryStore.books(ctx).all { it.file == null })
        assertEquals("Mercenaries", add("Mercenaries-Compendium.pdf", "one"))
        assertEquals("Club FAQ, May", add("Club FAQ, May.pdf"))
        val books = LibraryStore.books(ctx)
        assertEquals("one", books.single { it.id == "mercenaries" }.file!!.readText())
        assertEquals("Club FAQ, May", books.single { it.group == LibraryStore.EXTRA }.title)
        assertEquals(1, books.count { it.group != LibraryStore.EXTRA && it.file != null })
        assertEquals("Mercenaries 1.1.pdf", LibraryStore.fileName(books.single { it.id == "mercenaries" }))
    }

    @Test fun aFileThatCannotBeReadChangesNothing() {
        add("Mercenaries-Compendium.pdf", "good")
        assertNull(add("Mercenaries-Compendium.pdf", "broken", ok = false))
        assertEquals("good", LibraryStore.books(ctx).single { it.id == "mercenaries" }.file!!.readText())
        assertEquals(1, File(ctx.filesDir, "library").listFiles()!!.size)
    }

    @Test fun aCopyIsTheSameFileAndRemovingForgetsThePage() {
        add("Trench-Pilgrims-Compendium.pdf", "pages")
        val b = LibraryStore.books(ctx).single { it.id == "trench-pilgrims" }
        LibraryStore.setLastPage(ctx, b.id, 12); assertEquals(12, LibraryStore.lastPage(ctx, b.id))
        assertEquals("pages", ByteArrayOutputStream().also { LibraryStore.copyTo(b, it) }.toString())
        LibraryStore.delete(ctx, b)
        assertNull(LibraryStore.books(ctx).single { it.id == b.id }.file); assertEquals(0, LibraryStore.lastPage(ctx, b.id))
    }

    @Test fun theGalleryComposes() {
        rule.setContent { TcTheme { LibraryScreen({}, {}) } }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Rulebook", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
