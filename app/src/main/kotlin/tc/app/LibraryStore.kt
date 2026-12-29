package tc.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** One book of the Library (APP-55): a catalog entry, or a player's own PDF (`group` Extra). `file` is null while the PDF is not on this phone. */
data class Book(
    val id: String, val title: String, val group: String, val version: String, val color: Int, val hints: List<String> = emptyList(), val file: File? = null,
    /** APP-55b: where the book can be downloaded from, and the checksum of the printing the catalog knows; both from the catalog, both optional. */
    val url: String? = null, val sha256: String? = null, val otherPrinting: Boolean = false,
)

/**
 * APP-55: the Library's books. The catalog (`assets/library/catalog.json`) names the game's books and carries no PDF: the player imports their own copies, which
 * are kept in `filesDir/library/` as `<book id>.pdf`, or `extra-<name>.pdf` when no book matches. The last page read is kept per book.
 */
object LibraryStore {
    const val EXTRA = "Extra"
    private const val EXTRA_COLOR = 0xFF6B645B.toInt()
    private fun dir(ctx: Context) = File(ctx.filesDir, "library").apply { mkdirs() }
    private fun covers(ctx: Context) = File(ctx.cacheDir, "library-covers").apply { mkdirs() }
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun parse(json: String): List<Book> {
        val a = JSONObject(json).getJSONArray("books")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i); val h = o.getJSONArray("fileHints")
            Book(o.getString("id"), o.getString("title"), o.getString("group"), o.getString("version"), android.graphics.Color.parseColor(o.getString("color")),
                (0 until h.length()).map { h.getString(it) },
                url = o.optString("url").ifEmpty { null }, sha256 = o.optString("sha256").ifEmpty { null })
        }
    }
    fun catalog(ctx: Context): List<Book> = parse(ctx.assets.open("library/catalog.json").bufferedReader().use { it.readText() })

    /** A file name as hints are written: lowercase, without its extension, anything else than letters and digits as one dash. */
    fun normal(name: String): String = name.substringBeforeLast('.', name).lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    /** The book a file name belongs to: the one with the longest hint found in the name; null when none fits. */
    fun match(catalog: List<Book>, name: String): Book? {
        val n = normal(name)
        return catalog.mapNotNull { b -> b.hints.filter { it in n }.maxOfOrNull { it.length }?.let { b to it } }.maxByOrNull { it.second }?.first
    }

    /** Every catalog book, with its file when it was imported, then the player's other PDFs by name. */
    fun books(ctx: Context): List<Book> {
        val files = dir(ctx).listFiles { f -> f.name.endsWith(".pdf") }.orEmpty().associateBy { it.name.removeSuffix(".pdf") }
        val listed = catalog(ctx).map { it.copy(file = files[it.id], otherPrinting = it.id in files && prefs(ctx).getBoolean("other:${it.id}", false)) }
        val ids = listed.map { it.id }.toSet()
        val extra = files.filterKeys { it !in ids }.map { (id, f) ->
            Book(id, prefs(ctx).getString("title:$id", null) ?: id.removePrefix("extra-").replace('-', ' '), EXTRA, "", EXTRA_COLOR, file = f) }
        return listed + extra.sortedBy { it.title.lowercase() }
    }

    /** What one import did: `books` catalog books and `extra` other PDFs handled, of which `same` were already there unchanged, `bad` the names that could not be read. */
    data class ImportResult(val books: Int = 0, val extra: Int = 0, val same: Int = 0, val bad: List<String> = emptyList(), val titles: List<String> = emptyList()) {
        val total get() = books + extra
        operator fun plus(o: ImportResult) = ImportResult(books + o.books, extra + o.extra, same + o.same, bad + o.bad, titles + o.titles)
    }
    /** How `add` ended: the title, whether the file is an Extra, and whether it was already there byte for byte (nothing changed then). */
    data class Added(val title: String, val extra: Boolean, val same: Boolean)

    /** Takes one PDF into the Library under `name`. Returns its title, or null when it cannot be opened (damaged, locked or not a PDF), and then nothing changes. */
    fun add(ctx: Context, name: String, input: InputStream, readable: (File) -> Boolean = ::opens): String? = put(ctx, name, input, readable = readable)?.title

    /**
     * `add` with its details. APP-65: a copy identical to the file already kept (same length and SHA-256) is dropped, so the last page read and the cover stay.
     */
    fun put(ctx: Context, name: String, input: InputStream, book: Book? = match(catalog(ctx), name), readable: (File) -> Boolean = ::opens): Added? {
        val id = book?.id ?: ("extra-" + normal(name).ifEmpty { "document" })
        val title = book?.title ?: name.substringBeforeLast('.', name)
        val tmp = File.createTempFile("$id-", ".tmp", dir(ctx))
        try {
            input.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            val to = File(dir(ctx), "$id.pdf")
            if (to.exists() && sameFile(to, tmp)) return Added(title, book == null, true)
            if (!readable(tmp)) return null
            to.delete()
            if (!tmp.renameTo(to)) return null
        } finally { tmp.delete() }
        cover(ctx, id).delete()
        val e = prefs(ctx).edit().remove("page:$id")
        if (book == null) e.putString("title:$id", title)
        val known = book?.sha256
        if (known != null) e.putBoolean("other:$id", !sha256(File(dir(ctx), "$id.pdf")).joinToString("") { "%02x".format(it) }.equals(known, ignoreCase = true)) else e.remove("other:$id")
        e.apply()
        return Added(title, book == null, false)
    }
    private fun sameFile(a: File, b: File): Boolean = a.length() == b.length() && sha256(a).contentEquals(sha256(b))
    private fun sha256(f: File): ByteArray {
        val d = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(64 * 1024)
        f.inputStream().use { i -> while (true) { val n = i.read(buf); if (n < 0) break; d.update(buf, 0, n) } }
        return d.digest()
    }

    private fun tally(r: ImportResult, name: String, a: Added?): ImportResult = when {
        a == null -> r.copy(bad = r.bad + name)
        a.extra -> r.copy(extra = r.extra + 1, same = r.same + (if (a.same) 1 else 0), titles = r.titles + a.title)
        else -> r.copy(books = r.books + 1, same = r.same + (if (a.same) 1 else 0), titles = r.titles + a.title)
    }

    /** Imports the picked files. Call off the main thread. */
    fun import(ctx: Context, uris: List<Uri>): ImportResult {
        var r = ImportResult()
        for (u in uris) {
            val name = displayName(ctx, u)
            r = tally(r, name, runCatching { ctx.contentResolver.openInputStream(u)?.let { put(ctx, name, it) } }.getOrNull())
        }
        return r
    }

    /** One child of a picked folder. */
    data class TreeEntry(val name: String, val mime: String?, val uri: Uri)
    /** The PDFs among a folder's direct children: MIME `application/pdf` or a name ending `.pdf` in any case; sub-folders are never entered. */
    fun pdfsIn(entries: List<TreeEntry>): List<TreeEntry> = entries.filter { it.mime != DocumentsContract.Document.MIME_TYPE_DIR && isPdf(it.name, it.mime) }
    fun isPdf(name: String, mime: String?): Boolean = mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)

    /** APP-65: imports every PDF directly inside a folder picked with `OpenDocumentTree` (no sub-folders, no permission kept). Call off the main thread. */
    fun importTree(ctx: Context, tree: Uri): ImportResult {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        val entries = runCatching {
            ctx.contentResolver.query(kids, cols, null, null, null)?.use { c ->
                generateSequence { if (c.moveToNext()) c else null }.map { TreeEntry(c.getString(1) ?: "", c.getString(2), DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))) }.toList()
            }
        }.getOrNull().orEmpty()
        return import(ctx, pdfsIn(entries).map { it.uri })
    }

    /**
     * Takes in the PDFs a private build packs under `assets/library/` (git ignores them, so a CI build has none): once each, never over a file already there, and not
     * again after the player removes one. Call off the main thread.
     */
    fun seedBundled(
        ctx: Context, readable: (File) -> Boolean = ::opens, names: List<String> = ctx.assets.list("library").orEmpty().toList(),
        open: (String) -> InputStream = { ctx.assets.open("library/$it") },
    ): ImportResult {
        var r = ImportResult()
        val all = catalog(ctx)
        for (name in names.filter { it.endsWith(".pdf") }.sorted()) {
            val book = match(all, name)
            if (prefs(ctx).getBoolean("bundled:$name", false) || book != null && File(dir(ctx), "${book.id}.pdf").exists()) continue
            val a = runCatching { put(ctx, name, open(name), readable = readable) }.getOrNull()
            r = tally(r, name, a)
            if (a != null) prefs(ctx).edit().putBoolean("bundled:$name", true).apply()
        }
        return r
    }

    /** APP-65: where `tools/push_library.py` leaves PDFs: `/sdcard/Android/data/<applicationId>/files/library-inbox/` (needs no permission). */
    fun inbox(ctx: Context): File? = ctx.getExternalFilesDir("library-inbox")
    /** Takes every PDF left in the inbox into the Library and deletes it from there. Call off the main thread. */
    fun drainInbox(ctx: Context, readable: (File) -> Boolean = ::opens): ImportResult {
        var r = ImportResult()
        for (f in inbox(ctx)?.listFiles { f -> f.isFile && isPdf(f.name, null) }.orEmpty().sortedBy { it.name }) {
            val a = runCatching { f.inputStream().let { put(ctx, f.name, it, readable = readable) } }.getOrNull()
            r = tally(r, f.name, a)
            if (a != null) f.delete()
        }
        return r
    }
    private fun displayName(ctx: Context, u: Uri): String = runCatching {
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"

    /** Android's reader can open it and it has a page. */
    internal fun opens(f: File): Boolean = runCatching { withPdf(f) { it.pageCount > 0 } }.getOrDefault(false)
    private fun <T> withPdf(f: File, use: (PdfRenderer) -> T): T {
        val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
        try { val r = PdfRenderer(fd); try { return use(r) } finally { r.close() } } finally { runCatching { fd.close() } }
    }

    fun delete(ctx: Context, b: Book) {
        b.file?.delete(); cover(ctx, b.id).delete()
        prefs(ctx).edit().remove("page:${b.id}").remove("title:${b.id}").remove("other:${b.id}").apply()
    }
    fun copyTo(b: Book, out: OutputStream) { b.file!!.inputStream().use { i -> out.use { i.copyTo(it) } } }
    fun fileName(b: Book): String = (b.title + if (b.version.isEmpty()) "" else " ${b.version}").replace(Regex("[\\\\/:*?\"<>|]"), " ").trim() + ".pdf"

    fun lastPage(ctx: Context, id: String): Int = prefs(ctx).getInt("page:$id", 0)
    fun setLastPage(ctx: Context, id: String, page: Int) { prefs(ctx).edit().putInt("page:$id", page).apply() }

    private fun cover(ctx: Context, id: String) = File(covers(ctx), "$id.png")
    /** The first page as a small picture, drawn once and kept in the cache. Call off the main thread; null when it cannot be drawn. */
    fun coverOf(ctx: Context, b: Book, width: Int = 360): Bitmap? = runCatching {
        val c = cover(ctx, b.id)
        val old = if (c.exists()) android.graphics.BitmapFactory.decodeFile(c.path) else null
        old ?: withPdf(b.file!!) { drawPage(it, 0, width) }.also { bmp -> c.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }.getOrNull()

    /** Page `i` drawn `width` pixels wide on white paper. */
    fun drawPage(r: PdfRenderer, i: Int, width: Int): Bitmap {
        val p = r.openPage(i)
        try {
            val bmp = Bitmap.createBitmap(width, maxOf(1, Math.round(width.toFloat() * p.height / p.width)), Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bmp
        } finally { p.close() }
    }
}
