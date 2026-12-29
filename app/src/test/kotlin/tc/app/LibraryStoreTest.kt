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
    @Before fun empty() { File(ctx.filesDir, "library").deleteRecursively(); LibraryStore.inbox(ctx)?.deleteRecursively(); ctx.getSharedPreferences("library", Context.MODE_PRIVATE).edit().clear().commit() }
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

    /** APP-66: the engine's page references name books by the catalog's ids. */
    @Test fun thePageReferencesUseTheCatalogsBooks() {
        assertEquals(LibraryStore.catalog(ctx).map { it.id }.toSet(), tc.engine.data.BookRefs.SHORT.keys)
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

    @Test fun anIdenticalReImportKeepsThePageAndAChangedFileResetsIt() {
        // APP-65 F2: same length and same SHA-256 means nothing changes.
        assertEquals("Mercenaries", add("Mercenaries-Compendium.pdf", "same bytes"))
        LibraryStore.setLastPage(ctx, "mercenaries", 7)
        val again = LibraryStore.put(ctx, "Mercenaries-Compendium.pdf", "same bytes".byteInputStream()) { true }!!
        assertTrue(again.same); assertEquals(7, LibraryStore.lastPage(ctx, "mercenaries"))
        // Same length, other bytes: a new file, the page goes back to the start.
        val changed = LibraryStore.put(ctx, "Mercenaries-Compendium.pdf", "same BYTES".byteInputStream()) { true }!!
        assertTrue(!changed.same); assertEquals(0, LibraryStore.lastPage(ctx, "mercenaries"))
        assertEquals("same BYTES", LibraryStore.books(ctx).single { it.id == "mercenaries" }.file!!.readText())
    }

    @Test fun theInboxIsTakenInAndEmptied() {
        val inbox = LibraryStore.inbox(ctx)!!.apply { mkdirs() }
        File(inbox, "Mercenaries-Compendium.pdf").writeText("m"); File(inbox, "Club-FAQ.PDF").writeText("f"); File(inbox, "notes.txt").writeText("x"); File(inbox, "Broken.pdf").writeText("b")
        val r = LibraryStore.drainInbox(ctx) { it.readText() != "b" }
        assertEquals(1, r.books); assertEquals(1, r.extra); assertEquals(listOf("Broken.pdf"), r.bad)
        assertEquals(listOf("Broken.pdf", "notes.txt"), inbox.list()!!.sorted())  // taken-in files are deleted; the rest stays
        assertEquals("m", LibraryStore.books(ctx).single { it.id == "mercenaries" }.file!!.readText())
        assertEquals(0, LibraryStore.drainInbox(ctx) { it.readText() != "b" }.total)
    }

    @Test fun aFolderListingKeepsOnlyItsPdfs() {
        val u = android.net.Uri.parse("content://x/doc")
        fun e(n: String, m: String?) = LibraryStore.TreeEntry(n, m, u)
        val kept = LibraryStore.pdfsIn(listOf(
            e("a.pdf", "application/pdf"), e("B.PDF", null), e("c", "application/pdf"), e("text", android.provider.DocumentsContract.Document.MIME_TYPE_DIR),
            e("readme.md", "text/markdown"), e("scan.pdf.txt", "text/plain"), e("folder.pdf", android.provider.DocumentsContract.Document.MIME_TYPE_DIR),
        )).map { it.name }
        assertEquals(listOf("a.pdf", "B.PDF", "c"), kept)
    }

    /** APP-55b: no link is committed yet, so the downloads here come from a stand-in answer. */
    private fun linked(sha: String? = null) = LibraryStore.catalog(ctx).single { it.id == "mercenaries" }.copy(url = "https://example.test/m.pdf", sha256 = sha)
    private fun answer(text: String, length: Long = text.length.toLong()): (String) -> LibraryDownload.Answer = { LibraryDownload.Answer(200, length, text.byteInputStream()) }
    private fun kept() = File(ctx.filesDir, "library").listFiles().orEmpty().map { it.name }

    @Test fun aDownloadedBookIsKeptAndSaysHowFarItIs() {
        val seen = mutableListOf<Float>()
        val r = LibraryDownload.fetch(ctx, linked(), answer("book"), { true }) { seen += it }
        assertEquals(LibraryDownload.Result.Done(false), r)
        assertEquals("book", LibraryStore.books(ctx).single { it.id == "mercenaries" }.file!!.readText())
        assertEquals(1f, seen.last(), 0f)
    }

    @Test fun aDownloadThatFailsLeavesTheLibraryAsItWas() {
        assertEquals(LibraryDownload.Result.Refused(403), LibraryDownload.fetch(ctx, linked(), { LibraryDownload.Answer(403, -1, null) }, { true }))
        assertEquals(LibraryDownload.Result.NotPdf, LibraryDownload.fetch(ctx, linked(), answer("<html>"), { false }))
        assertEquals(LibraryDownload.Result.Failed, LibraryDownload.fetch(ctx, linked(), answer("half", 900), { true }))
        assertEquals(LibraryDownload.Result.Failed, LibraryDownload.fetch(ctx, linked().copy(url = "http://example.test/m.pdf"), answer("plain"), { true }))
        assertEquals(emptyList<String>(), kept())
    }

    @Test fun anotherPrintingIsFlaggedByItsChecksum() {
        // SHA-256 of "abc".
        val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(LibraryDownload.Result.Done(false), LibraryDownload.fetch(ctx, linked(sha), answer("abc"), { true }))
        assertEquals(LibraryDownload.Result.Done(false), LibraryDownload.fetch(ctx, linked(sha.uppercase()), answer("abc"), { true }))
        File(ctx.filesDir, "library").deleteRecursively()
        LibraryStore.put(ctx, "m.pdf", "abd".byteInputStream(), linked(sha)) { true }
        assertTrue(ctx.getSharedPreferences("library", Context.MODE_PRIVATE).getBoolean("other:mercenaries", false))
    }

    @Test fun theCatalogCarriesALinkAndAChecksum() {
        val b = LibraryStore.parse("""{"books":[{"id":"a","title":"A","group":"Core","version":"1","color":"#000000","fileHints":[],"url":"https://x/a.pdf","sha256":"00"}]}""").single()
        assertEquals("https://x/a.pdf", b.url); assertEquals("00", b.sha256)
    }

    @Test fun packedBooksAreTakenInOnceAndStayRemoved() {
        add("Mercenaries-Compendium.pdf", "mine")
        fun seed() = LibraryStore.seedBundled(ctx, { true }, listOf("Mercenaries-Compendium.pdf", "Trench-Pilgrims-Compendium.pdf", "catalog.json")) { "packed".byteInputStream() }
        assertEquals(1, seed().books)
        fun book(id: String) = LibraryStore.books(ctx).single { it.id == id }
        assertEquals("mine", book("mercenaries").file!!.readText())
        LibraryStore.delete(ctx, book("trench-pilgrims"))
        assertEquals(0, seed().total); assertNull(book("trench-pilgrims").file)
    }

    @Test fun theGalleryComposes() {
        rule.setContent { TcTheme { LibraryScreen({}, {}) } }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Rulebook", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
