package tc.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tc.engine.i18n.Tr

/** An open PDF (APP-55). Android's renderer opens one page at a time, so drawing goes through a lock; the last six pages drawn are kept. */
private class PdfPages(file: java.io.File) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val pdf = try { PdfRenderer(fd) } catch (e: Throwable) { fd.close(); throw e }
    private val lock = Mutex()
    private var closed = false
    private val kept = LruCache<String, Bitmap>(6)
    val count = pdf.pageCount
    suspend fun page(i: Int, width: Int): Bitmap? = kept.get("$i@$width") ?: withContext(Dispatchers.IO) {
        lock.withLock { if (closed) null else runCatching { LibraryStore.drawPage(pdf, i, width) }.getOrNull()?.also { kept.put("$i@$width", it) } }
    }
    suspend fun close() = lock.withLock { if (!closed) { closed = true; pdf.close(); runCatching { fd.close() }; kept.evictAll() } }
}

/** APP-55: reads a book: its pages one under the other, pinch to zoom, the page number (tap it to jump), and it opens where it was left. [startPage] (APP-66, from 1): opens there instead, and the page read is not kept. */
@Composable
fun PdfReaderScreen(b: Book, startPage: Int? = null, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val pages = remember(b.id) { runCatching { PdfPages(b.file!!) }.getOrNull() }
    DisposableEffect(pages) { onDispose { if (pages != null) CoroutineScope(Dispatchers.IO).launch { pages.close() } } }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(if (pages == null) 0 else (startPage?.minus(1) ?: LibraryStore.lastPage(ctx, b.id)).coerceIn(0, pages.count - 1))
    var jump by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val at by remember { derivedStateOf { list.firstVisibleItemIndex } }
    LaunchedEffect(at) { if (pages != null && startPage == null) LibraryStore.setLastPage(ctx, b.id, at) }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(if (startPage == null) Tr.t("ui.library.back") else Tr.t("ui.source.back")) }
            Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            if (pages != null) TextButton({ jump = true }) { Text("${at + 1} / ${pages.count}") }
            TextButton({ if (!sendBook(ctx, b, Intent.ACTION_VIEW)) note = Tr.t("ui.library.noOpen") }) { Text(Tr.t("ui.library.openIn")) }
        }
        if (note.isNotEmpty()) Text(note, color = P.ash, modifier = Modifier.padding(horizontal = 16.dp))
        if (pages == null) Text(Tr.t("ui.library.broken"), color = P.ash, modifier = Modifier.padding(16.dp))
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(P.bg).clipToBounds()) {
            val wide = with(LocalDensity.current) { maxWidth.roundToPx() }; val tall = with(LocalDensity.current) { maxHeight.toPx() }
            var zoom by remember { mutableFloatStateOf(1f) }
            var off by remember { mutableStateOf(Offset.Zero) }
            // sharper pages once zoomed in, capped so a page stays a moderate picture on a small phone
            val drawn = minOf(if (zoom > 1.6f) wide * 2 else wide, maxOf(wide, 2000))
            fun inside(o: Offset, z: Float) = Offset(o.x.coerceIn(wide * (1 - z), 0f), o.y.coerceIn(tall * (1 - z), 0f))
            LazyColumn(
                Modifier.fillMaxSize()
                    .pointerInput(wide, tall) {
                        // two fingers zoom round their middle; one finger scrolls the list, and while zoomed in it first moves the view inside the zoomed picture
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            do {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val pan = ev.calculatePan()
                                if (ev.changes.count { it.pressed } >= 2) {
                                    val z = (zoom * ev.calculateZoom()).coerceIn(1f, 4f)
                                    val c = ev.calculateCentroid(useCurrent = false)
                                    if (c != Offset.Unspecified) off = inside(c - (c - off) * (z / zoom) + pan, z)
                                    zoom = z
                                    ev.changes.forEach { it.consume() }
                                } else if (zoom > 1f) {
                                    val to = inside(off + pan, zoom)
                                    val tookY = to.y != off.y
                                    off = to
                                    if (tookY) ev.changes.forEach { it.consume() }
                                }
                            } while (ev.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = zoom; scaleY = zoom; translationX = off.x; translationY = off.y },
                state = list, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(pages.count) { i ->
                    val bmp by produceState<Bitmap?>(null, i, drawn) { value = pages.page(i, drawn) ?: value }
                    val p = bmp
                    if (p != null) Image(p.asImageBitmap(), Tr.t("ui.library.page", "n" to (i + 1)), Modifier.fillMaxWidth().aspectRatio(p.width.toFloat() / p.height), contentScale = ContentScale.FillWidth)
                    else Box(Modifier.fillMaxWidth().aspectRatio(0.7071f).background(Color(0xFFE9E4D8)))
                }
            }
        }
    }
    if (jump && pages != null) {
        var text by remember { mutableStateOf("") }
        val to = text.toIntOrNull()?.takeIf { it in 1..pages.count }
        fun go() { if (to != null) { scope.launch { list.scrollToItem(to - 1) }; jump = false } }
        AlertDialog(
            onDismissRequest = { jump = false },
            title = { Text(Tr.t("ui.library.goTo")) },
            text = {
                OutlinedTextField(text, { text = it.filter(Char::isDigit).take(4) }, singleLine = true, placeholder = { Text(Tr.t("ui.library.goRange", "n" to pages.count)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }))
            },
            confirmButton = { TextButton({ go() }, enabled = to != null) { Text(Tr.t("ui.library.go")) } },
            dismissButton = { TextButton({ jump = false }) { Text(Tr.t("ui.cancel")) } },
        )
    }
}
