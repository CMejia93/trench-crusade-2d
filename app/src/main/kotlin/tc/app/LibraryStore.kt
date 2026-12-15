package tc.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** One book of the Library (APP-55): a catalog entry, or a player's own PDF (`group` Extra). `file` is null while the PDF is not on this phone. */
data class Book(
    val id: String, val title: String, val group: String, val version: String, val color: Int, val hints: List<String> = emptyList(), val file: File? = null,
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
                (0 until h.length()).map { h.getString(it) })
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
        val listed = catalog(ctx).map { it.copy(file = files[it.id]) }
        val ids = listed.map { it.id }.toSet()
        val extra = files.filterKeys { it !in ids }.map { (id, f) ->
            Book(id, prefs(ctx).getString("title:$id", null) ?: id.removePrefix("extra-").replace('-', ' '), EXTRA, "", EXTRA_COLOR, file = f) }
        return listed + extra.sortedBy { it.title.lowercase() }
    }

    /** Takes one PDF into the Library under `name`. Returns its title, or null when it cannot be opened (damaged, locked or not a PDF), and then nothing changes. */
    fun add(ctx: Context, name: String, input: InputStream, readable: (File) -> Boolean = ::opens): String? {
        val book = match(catalog(ctx), name)
        val id = book?.id ?: ("extra-" + normal(name).ifEmpty { "document" })
        val tmp = File(dir(ctx), "$id.tmp")
        try {
            input.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            if (!readable(tmp)) return null
            val to = File(dir(ctx), "$id.pdf")
            to.delete()
            if (!tmp.renameTo(to)) return null
        } finally { tmp.delete() }
        cover(ctx, id).delete()
        val title = book?.title ?: name.substringBeforeLast('.', name)
        val e = prefs(ctx).edit().remove("page:$id")
        if (book == null) e.putString("title:$id", title)
        e.apply()
        return title
    }

    /** Imports the picked files: the titles taken in, and the names of the files that could not be read. Call off the main thread. */
    fun import(ctx: Context, uris: List<Uri>): Pair<List<String>, List<String>> {
        val ok = ArrayList<String>(); val bad = ArrayList<String>()
        for (u in uris) {
            val name = displayName(ctx, u)
            val title = runCatching { ctx.contentResolver.openInputStream(u)?.let { add(ctx, name, it) } }.getOrNull()
            if (title != null) ok += title else bad += name
        }
        return ok to bad
    }
    private fun displayName(ctx: Context, u: Uri): String = runCatching {
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"

    /** Android's reader can open it and it has a page. */
    private fun opens(f: File): Boolean = runCatching { withPdf(f) { it.pageCount > 0 } }.getOrDefault(false)
    private fun <T> withPdf(f: File, use: (PdfRenderer) -> T): T {
        val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
        try { val r = PdfRenderer(fd); try { return use(r) } finally { r.close() } } finally { runCatching { fd.close() } }
    }

    fun delete(ctx: Context, b: Book) {
        b.file?.delete(); cover(ctx, b.id).delete()
        prefs(ctx).edit().remove("page:${b.id}").remove("title:${b.id}").apply()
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
