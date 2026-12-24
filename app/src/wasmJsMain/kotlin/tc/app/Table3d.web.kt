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
import org.w3c.dom.events.Event

// APP-120: the web page's side of Table3d.kt; the drawing itself is in WebGpu.kt.

/** Only with `?3d=1` in the address, until it has been timed and tried (APP-120 P2d). */
internal actual val TABLE_3D: Boolean = Regex("[?&]3d=1(&|$)").containsMatchIn(window.location.search)
internal actual val START_3D: Boolean = false

@Composable
internal actual fun rememberGpu(): Result<Gpu3d>? {
    var gpu by remember { mutableStateOf<Result<Gpu3d>?>(null) }
    DisposableEffect(Unit) {
        var open: WebGpu? = null; var gone = false
        MainScope().launch {
            val r = runCatching { WebGpu(openPageTable { gpu = Result.failure(IllegalStateException("WebGL context lost")) }.await()) }
            if (gone) r.onSuccess { it.stop(); it.close() } else { open = r.getOrNull(); gpu = r }
        }
        onDispose { gone = true; open?.let { runCatching { it.stop(); it.close() } } }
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
internal actual fun rememberSheets(): SheetSource = remember { WebSheets.apply { opened() } }

/** The figures' idle rows, from the packed sheets ([SiteFigures]): each is asked for when the first model that needs it is put up. */
private object WebSheets : SheetSource {
    private val scope = MainScope()
    private val cuts = HashMap<String, SheetCut>()
    private val asked = HashSet<String>()
    override var arrived by mutableIntStateOf(0); private set

    /** What did not come the last time is asked for again. */
    fun opened() { asked.clear(); if (SiteFigures.foldersNow() == null) scope.launch { SiteFigures.folders(); arrived++ } }

    override val names: Set<String> get() = SiteFigures.foldersNow()?.keys.orEmpty()
    override fun key(sheet: String, weaponIds: Collection<String>): String? {
        cuts[sheet]?.let { return it.key }
        if (asked.add(sheet)) scope.launch { SiteFigures.idleCut(sheet)?.let { cuts[sheet] = it; arrived++ } }
        return null
    }
    override fun cut(sheet: String, weaponIds: Collection<String>): SheetCut = cuts.getValue(sheet)
}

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
