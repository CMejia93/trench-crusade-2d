@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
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
internal actual fun GpuSurface(gpu: Gpu3d, modifier: Modifier) = Canvas(modifier.onGloballyPositioned {
    val at = it.localToWindow(Offset.Zero); val k = window.devicePixelRatio
    (gpu as WebGpu).at(at.x / k, at.y / k, it.size.width / k, it.size.height / k, it.size.width, it.size.height)
}) { drawRect(Color.Transparent, blendMode = BlendMode.Clear) }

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
    private val asked = HashSet<String>()
    override var arrived by mutableIntStateOf(0); private set

    /** The 3D table opens: what did not come the last time is asked for again. */
    fun opened() { opening++; asked.clear(); if (SiteFigures.foldersNow() == null) scope.launch { SiteFigures.folders(); arrived++ } }

    fun closed() { opening++; sheets.values.forEach { closePicture(it.second) }; sheets.clear() }

    override val names: Set<String> get() = SiteFigures.foldersNow()?.keys.orEmpty()
    override fun key(sheet: String, weaponIds: Collection<String>): String? {
        if (sheet in sheets && sheet in idles) return SheetCut.key(sheet, weaponIds)
        val now = opening
        if (asked.add(sheet)) scope.launch {
            if (sheet !in idles) SiteFigures.idleCut(sheet)?.let { idles[sheet] = it; arrived++ }
            turns.withPermit { if (now == opening) SiteFigures.whole(sheet) else null }?.let { if (now == opening) { sheets[sheet] = it; arrived++ } else closePicture(it.second) }
        }
        return idles[sheet]?.key
    }
    override fun cut(sheet: String, weaponIds: Collection<String>): SheetCut {
        val idle = idles.getValue(sheet); val (whole, picture) = sheets[sheet] ?: return idle
        val (keep, a) = SheetCut.rows(whole, weaponIds)
        val w = keep.maxOf { it.frames } * a.frameWidth
        return SheetCut(SheetCut.key(sheet, weaponIds), a, w, keep.size * a.frameHeight, idle.idle, 0,
            { (it as WebGpu).sheet(picture, a.frameWidth, a.frameHeight, IntArray(keep.size * 2) { i -> keep[i / 2].let { r -> if (i % 2 == 0) r.row else r.frames } }, w) })
    }
}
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
