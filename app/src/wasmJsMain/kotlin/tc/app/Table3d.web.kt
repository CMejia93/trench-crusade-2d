@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.w3c.dom.events.Event
import tc.engine.play.SpriteAtlas

// APP-120: the web page's side of Table3d.kt; the drawing itself is in WebGpu.kt.

internal actual val TABLE_3D: Boolean = true
/** A match opens on the 2D map: nothing of the 3D table is fetched before its button is pressed. */
internal actual val START_3D: Boolean = false

@Composable
internal actual fun rememberGpu(): Result<Gpu3d>? {
    var gpu by remember { mutableStateOf<Result<Gpu3d>?>(null) }
    DisposableEffect(Unit) {
        var open: WebGpu? = null; var gone = false
        if (Settings.showTimings) OpenClock.begin(uptimeMillis())
        MainScope().launch {
            val r = runCatching { WebGpu(openPageTable { gpu = Result.failure(IllegalStateException("WebGL context lost")) }.await()) }
            if (gone) r.onSuccess { it.stop(); it.close() } else { open = r.getOrNull(); gpu = r }
        }
        onDispose { gone = true; OpenClock.drop(); open?.let { runCatching { it.stop(); it.close() } } }
    }
    return gpu
}

/** The page's canvas lies under Compose's; here is the hole it shows through. */
@Composable
internal actual fun GpuSurface(gpu: Gpu3d, modifier: Modifier) {
    // read so that a new size of the window or of its pixels tells the place again: the layout does not always say so
    val size = LocalWindowInfo.current.containerSize; val density = LocalDensity.current.density
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun tell(c: LayoutCoordinates) {
        // APP-266: the pixels of the whole layout over the page's width, so that the table always lies under Compose's canvas: when the browser enlarges the
        // page the layout gets more pixels, while the window's devicePixelRatio, Compose's density and its window size can all stay as they were
        val k = c.findRootCoordinates().size.width.toDouble() / document.documentElement!!.clientWidth
        val at = c.localToWindow(Offset.Zero)
        (gpu as WebGpu).at(at.x / k, at.y / k, c.size.width / k, c.size.height / k, c.size.width, c.size.height)
    }
    LaunchedEffect(gpu, size, density) { placed[0]?.takeIf { it.isAttached }?.let(::tell) }
    Canvas(modifier.onGloballyPositioned { placed[0] = it; tell(it) }) { drawRect(Color.Transparent, blendMode = BlendMode.Clear) }
}

@Composable
internal actual fun rememberSheets(): SheetSource {
    remember { WebSheets.opened() }
    DisposableEffect(Unit) { onDispose { WebSheets.closed() } }
    return WebSheets
}

/**
 * The figures' sheets from the site ([SiteFigures]), each asked for when the first model that needs it is put up, four at a time. Until it is there the
 * figure stands on its idle row, which comes for a whole faction at once; until that is there, a stand-in figure is drawn.
 */
private object WebSheets : SheetSource {
    private val scope = MainScope()
    private val turns = Semaphore(4)
    private val idles = HashMap<String, SheetCut>()
    /** Unpacked, 10 MB or so each, so only while the table is open; the browser keeps the files. */
    private val sheets = HashMap<String, Pair<SpriteAtlas, JsAny>>()
    private var opening = 0
    private var tables = 0
    private var listing = false
    /** The sheets a round of asking runs for, and those that are here. */
    private val asked = HashSet<String>()
    override var arrived by mutableIntStateOf(0); private set
    override var parts: Map<String, tc.engine.play.PartShapes> by mutableStateOf(emptyMap()); private set

    /** The 3D table opens. */
    fun opened() {
        opening++; tables++
        if (parts.isEmpty()) scope.launch { SiteFigures.parts()?.let { parts = it } }
        if (listing || SiteFigures.foldersNow() != null) return
        listing = true
        // APP-248: the list of sheets is asked for until it comes or no table is open
        scope.launch {
            while (tables > 0) {
                SiteFigures.folders()
                if (SiteFigures.foldersNow() != null) { arrived++; break }
                delay(AGAIN_MS)
            }
            listing = false
        }
    }

    fun closed() { opening++; tables--; asked.removeAll(sheets.keys); sheets.values.forEach { closePicture(it.second) }; sheets.clear() }

    override val names: Set<String> get() = SiteFigures.foldersNow()?.keys.orEmpty()
    override fun key(sheet: String, weaponIds: Collection<String>): String? {
        if (sheet in sheets && sheet in idles) return SheetCut.key(sheet, weaponIds)
        if (asked.add(sheet)) scope.launch { ask(sheet) }
        return idles[sheet]?.key
    }
    /**
     * One round of asking for [sheet]: its idle row, then the whole of it. APP-248: when either did not come the sheet leaves [asked] after a while and
     * [arrived] goes up, so that an open table asks again.
     */
    private suspend fun ask(sheet: String) {
        val now = opening
        if (sheet !in idles) runCatching { SiteFigures.idleCut(sheet) }.getOrNull()?.let { idles[sheet] = it; arrived++ }
        turns.withPermit { if (now == opening) runCatching { SiteFigures.whole(sheet) }.getOrNull() else null }
            ?.let { if (now == opening) { sheets[sheet] = it; arrived++ } else closePicture(it.second) }
        if (sheet in idles && sheet in sheets) return
        if (now == opening) delay(AGAIN_MS)
        asked.remove(sheet); arrived++
    }
    override fun cut(sheet: String, weaponIds: Collection<String>): SheetCut {
        val idle = idles.getValue(sheet); val (whole, picture) = sheets[sheet] ?: return idle
        val (keep, a) = SheetCut.rows(whole, weaponIds)
        val w = keep.maxOf { it.frames } * a.frameWidth
        return SheetCut(SheetCut.key(sheet, weaponIds), a, w, keep.size * a.frameHeight, idle.idle, 0,
            { (it as WebGpu).sheet(picture, a.frameWidth, a.frameHeight, IntArray(keep.size * 2) { i -> keep[i / 2].let { r -> if (i % 2 == 0) r.row else r.frames } }, w) })
    }
}
private const val AGAIN_MS = 10_000L
private fun closePicture(bitmap: JsAny) { js("bitmap.close()") }

private fun measure(name: String, start: Double) { js("performance.measure(name, { start })") }
internal actual fun markPart(part: String, from: Long) = measure("3D $part", from.toDouble())

@Composable
internal actual fun WhileShown(shown: (Boolean) -> Unit) = DisposableEffect(shown) {
    val watch: (Event) -> Unit = { shown(pageShown()) }
    document.addEventListener("visibilitychange", watch)
    onDispose { document.removeEventListener("visibilitychange", watch) }
}
private fun pageShown(): Boolean = js("!document.hidden")

/** No browser tells. */
@Composable
internal actual fun rememberHeat(): State<Int?> = remember { mutableStateOf(null) }

internal actual fun log3d(what: String, e: Throwable?) { println("TC3D " + what + (e?.let { ": " + it.message } ?: "")) }
