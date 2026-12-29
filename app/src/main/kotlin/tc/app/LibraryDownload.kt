package tc.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * APP-55b: fetches a book from the link its catalog entry carries, only when the player asks. Nothing is bundled or committed: the file goes into the Library as an
 * imported one does. A download goes on while the player is on another screen; `running` holds how far each is (0 to 1, or -1 when the site gives no length).
 */
object LibraryDownload {
    sealed interface Result {
        data class Done(val otherPrinting: Boolean) : Result
        /** The site answered, but not with the file. */
        data class Refused(val code: Int) : Result
        /** What came is not a PDF the phone can open. */
        data object NotPdf : Result
        /** No connection, or it broke part way. */
        data object Failed : Result
    }
    /** One open answer: `length` is -1 when unknown, `body` is null on any status but 200. */
    class Answer(val code: Int, val length: Long, val body: InputStream?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val running = mutableStateMapOf<String, Float>()
    /** The last download that ended, until the screen has told the player. */
    var ended by mutableStateOf<Pair<Book, Result>?>(null)

    fun start(ctx: Context, book: Book) {
        if (book.id in running) return
        running[book.id] = -1f
        val app = ctx.applicationContext
        scope.launch {
            val r = fetch(app, book, progress = { running[book.id] = it })
            running.remove(book.id); ended = book to r
        }
    }

    /** The download itself. Call off the main thread. On anything but `Done` the Library is as it was. */
    fun fetch(ctx: Context, book: Book, open: (String) -> Answer = ::http, readable: (File) -> Boolean = LibraryStore::opens, progress: (Float) -> Unit = {}): Result {
        val url = book.url?.takeIf { it.startsWith("https://") } ?: return Result.Failed
        return try {
            val a = open(url)
            val body = a.body ?: return Result.Refused(a.code)
            val added = LibraryStore.put(ctx, book.id + ".pdf", Counted(body, a.length, progress), book, readable)
            if (added == null) Result.NotPdf else Result.Done(LibraryStore.books(ctx).any { it.id == book.id && it.otherPrinting })
        } catch (e: IOException) { Result.Failed } catch (e: SecurityException) { Result.Failed }
    }

    /** Tells how far the read is, once per percent, and fails a body that ends before its stated length. */
    private class Counted(input: InputStream, private val length: Long, private val progress: (Float) -> Unit) : FilterInputStream(input) {
        private var read = 0L
        private var told = -1L
        override fun read(): Int = super.read().also { count(if (it < 0) -1 else 1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { count(it) }
        private fun count(n: Int) {
            if (n < 0) { if (length > 0 && read < length) throw IOException(); return }
            read += n
            if (length > 0) { val p = read * 100 / length; if (p != told) { told = p; progress(p / 100f) } }
        }
    }

    private fun http(url: String): Answer {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        val code = c.responseCode
        if (code != 200) { c.disconnect(); return Answer(code, -1, null) }
        return Answer(code, c.contentLengthLong, c.inputStream)
    }
}
