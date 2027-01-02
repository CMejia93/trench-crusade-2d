@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.fetch.Response
import kotlin.js.Promise
import tc.engine.play.SpriteAtlas

// APP-118: the web page's side of Platform.kt, Table3d.kt and the figures in UnitFigure.kt.

private fun performanceNow(): Double = js("performance.now()")
internal actual fun uptimeMillis(): Long = performanceNow().toLong()

internal actual fun postToUi(block: () -> Unit) { window.setTimeout({ block(); null }, 0) }

internal actual fun eachRefresh(seen: () -> Unit): (() -> Unit)? {
    var on = true
    fun next() { window.requestAnimationFrame { if (on) { next(); seen() } } }
    next()
    return { on = false }
}

private fun browserLanguage(): String = js("(navigator.language || 'en')")
internal actual fun deviceLanguage(): String = browserLanguage().substringBefore('-').lowercase()

private fun localeDate(ms: Double, lang: String): String = js("Intl.DateTimeFormat(lang, { dateStyle: 'medium', timeStyle: 'short' }).format(ms)")
internal actual fun dateText(ms: Long): String = localeDate(ms.toDouble(), if (tc.engine.i18n.Tr.lang == tc.engine.i18n.Lang.ES) "es" else "en")

private fun localeCompare(a: String, b: String, lang: String): Int = js("a.localeCompare(b, lang)")
internal actual fun nameOrder(): Comparator<String> {
    val lang = if (tc.engine.i18n.Tr.lang == tc.engine.i18n.Lang.ES) "es" else "en"
    return Comparator { a, b -> localeCompare(a, b, lang) }
}

/** The page's text measurer (set by the page's root, [WebRoot]); text is laid out at 1 px to the sp, so a pen's size is its size in pixels. */
internal lateinit var measurer: TextMeasurer

private fun TextPen.layout(str: String): TextLayoutResult = measurer.measure(
    AnnotatedString(str),
    TextStyle(color = Color(color), fontSize = textSize.sp, fontWeight = if (fakeBold) FontWeight.ExtraBold else if (bold) FontWeight.Bold else FontWeight.Normal),
    density = Density(1f, 1f), layoutDirection = LayoutDirection.Ltr,
)

internal actual fun TextPen.measureText(str: String): Float = layout(str).size.width.toFloat()

internal actual fun DrawScope.drawPen(pen: TextPen, str: String, x: Float, y: Float) {
    val l = pen.layout(str)
    drawText(l, topLeft = Offset(if (pen.centred) x - l.size.width / 2f else x, y - l.firstBaseline))
}

internal actual val ONE_THREAD = true
internal actual fun ImageBitmap.finished() { asSkiaBitmap().setImmutable() }

internal actual val EdgeToEdgeDialog = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)

/** The site's font for columns once it is here ([loadFonts]); the browser's canvas has none of its own. */
internal actual val monoFont: FontFamily get() = columns
private var columns: FontFamily = FontFamily.Monospace
/** APP-178: the same for headings, regular and bold. */
internal actual val serifFont: FontFamily get() = headings
private var headings: FontFamily = FontFamily.Serif

/** Android's fonts for symbols and emoji, on the site under `fonts/`: Compose looks in them, in this order, for what its own font lacks. */
private val FALLBACK_FONTS = listOf("NotoSansSymbols-Regular-Subsetted", "NotoSansSymbols-Regular-Subsetted2", "NotoColorEmoji")

/** Fetches the site's fonts and gives them to [resolver]; one that is missing leaves boxes, as before. */
internal suspend fun loadFonts(resolver: FontFamily.Resolver) = coroutineScope {
    val mono = async { fetchBytes("fonts/DroidSansMono.ttf") }
    val serif = listOf("NotoSerif-Regular" to FontWeight.Normal, "NotoSerif-Bold" to FontWeight.Bold).map { (n, w) -> async { fetchBytes("fonts/$n.ttf")?.let { Font(n, it, w) } } }
    FALLBACK_FONTS.map { n -> n to async { fetchBytes("fonts/$n.ttf") } }.forEach { (n, b) -> b.await()?.let { resolver.preload(FontFamily(Font(n, it))) } }
    mono.await()?.let { b -> FontFamily(Font("DroidSansMono", b)).let { resolver.preload(it); columns = it } }
    serif.mapNotNull { it.await() }.takeIf { it.isNotEmpty() }?.let { fonts -> FontFamily(fonts).let { resolver.preload(it); headings = it } }
}

/** The engine's data files by their path from the resource root, all fetched before the engine asks for the first ([main]). */
internal suspend fun loadResources(root: String): Map<String, String> = coroutineScope {
    val names = Json.decodeFromString(ListSerializer(String.serializer()), checkNotNull(fetchText(root + "index.json")) { "404: ${root}index.json" })
    names.map { n -> n to async { checkNotNull(fetchText(root + n)) { "404: $root$n" } } }.associate { (n, t) -> n to t.await() }
}

internal actual val NoFontPadding: androidx.compose.ui.text.PlatformTextStyle? = null

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal actual fun visibleWindowHeight(): androidx.compose.ui.unit.Dp =
    with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() }


/** The saved values called [name] in the browser's local storage, each kept with its type ("s:", "i:", "f:", "b:"), under keys starting "tc.<name>.". */
class LocalPrefs(name: String) : Prefs {
    private val PREFIX = "tc.$name."
    private fun raw(key: String): String? = localStorage.getItem(PREFIX + key)
    private fun typed(key: String, tag: Char): String? = raw(key)?.takeIf { it.length >= 2 && it[0] == tag && it[1] == ':' }?.substring(2)
    override fun string(key: String): String? = typed(key, 's')
    override fun int(key: String): Int? = typed(key, 'i')?.toIntOrNull()
    override fun float(key: String): Float? = typed(key, 'f')?.toFloatOrNull()
    override fun bool(key: String): Boolean? = typed(key, 'b')?.toBooleanStrictOrNull()
    private fun keys(): List<String> = (0 until localStorage.length).mapNotNull { localStorage.key(it) }.filter { it.startsWith(PREFIX) }
    override fun all(): Map<String, Any?> = keys().associate { k ->
        val key = k.removePrefix(PREFIX); val v = raw(key).orEmpty()
        key to when (v.firstOrNull()) { 's' -> v.drop(2); 'i' -> v.drop(2).toIntOrNull(); 'f' -> v.drop(2).toFloatOrNull(); 'b' -> v.drop(2).toBooleanStrictOrNull(); else -> null }
    }
    override fun put(values: Map<String, Any?>) {
        for ((k, v) in values) when (v) {
            null -> localStorage.removeItem(PREFIX + k)
            is String -> localStorage.setItem(PREFIX + k, "s:$v")
            is Int -> localStorage.setItem(PREFIX + k, "i:$v")
            is Float -> localStorage.setItem(PREFIX + k, "f:$v")
            is Boolean -> localStorage.setItem(PREFIX + k, "b:$v")
            else -> error("option $k: ${v::class}")
        }
    }
    override fun clear() { keys().forEach { localStorage.removeItem(it) } }
}

/** The file at [path] of the site, or null. A figure's or the table's surfaces' are asked for again when they do not come (APP-248). */
private suspend fun fetchBytes(path: String): ByteArray? =
    if (path.startsWith("sprites/") || path.startsWith("terrain/")) askAgain(path) { fetchOnce(path) } else runCatching { fetchOnce(path) }.getOrNull()

private suspend fun fetchOnce(path: String): ByteArray {
    val r = window.fetch(path).await<Response>()
    if (!r.ok) throw if (r.status.toInt() == 404) NotThere() else IllegalStateException("status ${r.status}")
    val b = Int8Array(r.arrayBuffer().await<ArrayBuffer>())
    return timedPart("copy") { ByteArray(b.length) { b[it] } }
}

private suspend fun fetchText(path: String): String? = fetchBytes(path)?.decodeToString()

/** The picture at [url] as the browser unpacks it; null: there is none (404). */
private fun fetchPicture(url: String): Promise<JsAny?> =
    js("fetch(url).then(r => r.ok ? r.blob().then(createImageBitmap) : r.status === 404 ? null : Promise.reject(Error('status ' + r.status)))")

/** The strip of surfaces [picture] on a canvas of one of them, to copy each out of. */
private fun stripOf(picture: JsAny): JsAny =
    js("({ picture, pen: Object.assign(document.createElement('canvas'), { width: picture.width, height: picture.width }).getContext('2d', { willReadFrequently: true }) })")
private fun widthOf(strip: JsAny): Int = js("strip.picture.width")
private fun heightOf(strip: JsAny): Int = js("strip.picture.height")
private fun pixelsOf(strip: JsAny, i: Int, px: Int): ArrayBuffer =
    js("(strip.pen.clearRect(0, 0, px, px), strip.pen.drawImage(strip.picture, 0, i * px, px, px, 0, 0, px, px), strip.pen.getImageData(0, 0, px, px).data.buffer)")

/**
 * The sprite sheets on the site, under `sprites/`, packed by `tools/pack_web_sprites.py` (BUILD-23): `sprites/index.json` lists them as
 * `{"sheet": "faction", ..}`, and each faction has one bundle, `<faction>.json` and `<faction>.webp`, holding the idle row of each of its sheets.
 * A bundle is fetched when the first of its figures is drawn.
 */
internal object SiteFigures : FigureSource {
    private class Bundle(val image: ImageBitmap, val sheets: JsonObject)
    private var folders: Map<String, String>? = null
    private val bundles = HashMap<String, Bundle>()

    private val listing = Mutex()
    /** APP-248: the list is kept only when it came and could be read; the lock makes two callers share one request. */
    override suspend fun folders(): Map<String, String> = listing.withLock {
        folders ?: fetchText("sprites/index.json")
            ?.let { text -> runCatching { Json.parseToJsonElement(text).jsonObject }.onFailure { println("TC-load:sprites/index.json: ${it.message}") }.getOrNull() }
            ?.mapValues { (_, v) -> (v as? JsonPrimitive)?.content.orEmpty() }?.also { folders = it }
    }.orEmpty()

    override fun foldersNow(): Map<String, String>? = folders

    /** APP-272: which parts of the figures count for Line of Sight; null when the file did not come: the Eye view then marks the nine points. */
    suspend fun parts(): Map<String, tc.engine.play.PartShapes>? = fetchText("sprites/body-parts.json")
        ?.let { text -> runCatching { tc.engine.play.PartShapes.parse(text) }.onFailure { println("TC-load:sprites/body-parts.json: ${it.message}") }.getOrNull() }

    override suspend fun terrain(): ImageBitmap? = fetchBytes("terrain/terrain.png")?.let { decode(it) }

    /** SCENARIOS-33: the browser unpacks the strip on a thread of its own, and one surface is copied out at a time. */
    override suspend fun terrainLayers(pause: suspend () -> Unit): List<ImageBitmap>? = try {
        val strip = fetchPicture("terrain/terrain.png").await<JsAny?>()?.let(::stripOf)
        strip?.let { s ->
            val px = widthOf(s); val info = org.jetbrains.skia.ImageInfo(px, px, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.UNPREMUL)
            List(heightOf(s) / px) { i ->
                pause(); val seen = Int8Array(pixelsOf(s, i, px)); val bytes = ByteArray(seen.length) { seen[it] }
                org.jetbrains.skia.Bitmap().also { it.installPixels(info, bytes, px * 4); it.setImmutable() }.asComposeImageBitmap()
            }
        }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { println("TC-load:terrain: ${e.message}"); null }

    private fun decode(bytes: ByteArray): ImageBitmap = org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()

    private val fetching = Mutex()
    private suspend fun bundle(faction: String): Bundle? = fetching.withLock {
        bundles[faction]?.let { return it }
        val meta = Json.parseToJsonElement(fetchText("sprites/$faction.json") ?: return null).jsonObject
        val bytes = fetchBytes("sprites/${meta.getValue("image").jsonPrimitive.content}") ?: return null
        return Bundle(timedPart("idle") { decode(bytes) }, meta.getValue("sheets").jsonObject).also { bundles[faction] = it }
    }

    override suspend fun idleRow(sheet: String): Figures.Idle? = idle(sheet)?.second

    /** APP-120: [sheet] with only its idle row, for the 3D table. */
    suspend fun idleCut(sheet: String): SheetCut? = idle(sheet)?.let { (a, row) ->
        SheetCut("$sheet|idle", a.copy(animations = mapOf("idle" to row.anim.copy(row = 0)), attacks = emptyMap()), row.row)
    }

    /** APP-120: the whole of [sheet] as the browser unpacks it, with its atlas. */
    suspend fun whole(sheet: String): Pair<SpriteAtlas, JsAny>? {
        val a = bundle(folders()[sheet] ?: return null)?.sheets?.get(sheet)?.jsonObject ?: return null
        val url = "sprites/sheets/$sheet.webp"
        val picture = askAgain(url) { fetchPicture(url).await<JsAny?>() ?: throw NotThere() } ?: return null
        return SpriteAtlas.parse(a.getValue("atlas").toString()) to picture
    }

    private suspend fun idle(sheet: String): Pair<SpriteAtlas, Figures.Idle>? {
        val faction = folders()[sheet] ?: return null
        val b = bundle(faction) ?: return null
        val entry = b.sheets[sheet]?.jsonObject ?: return null
        val a = SpriteAtlas.parse(entry.getValue("atlas").toString())
        val an = a.animations["idle"] ?: return null
        val top = entry.getValue("y").jsonPrimitive.int
        val w = an.frames * a.frameWidth; val h = a.frameHeight
        val row = ImageBitmap(w, h)
        Canvas(row).drawImageRect(b.image, IntOffset(0, top), IntSize(w, h), IntOffset.Zero, IntSize(w, h), Paint())
        return a to Figures.Idle(row, an, a.frameWidth)
    }
}

@Composable
internal actual fun rememberFigureSource(): FigureSource = SiteFigures

internal actual val LoadDispatcher: CoroutineDispatcher = Dispatchers.Main

@Composable
internal actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    val now by rememberUpdatedState(onBack)
    val handler = remember { BackStack.Handler(enabled) { now() } }
    SideEffect { handler.enabled = enabled }
    DisposableEffect(handler) { val remove = WebBack.add(handler); onDispose { remove() } }
}

/** APP-274: the page's handlers of Esc and of the browser's Back. */
internal val WebBack = BackStack()

/** APP-274: a key was pressed: there is a keyboard, whatever the pointer says. */
internal var keyPressed by mutableStateOf(false)

private fun finePointer(): Boolean = js("window.matchMedia('(pointer: fine)').matches")

/**
 * APP-275: a browser tells the wheel in pixels (100 a notch; far fewer at a time on a trackpad), or in lines (3 a notch: a mouse in Firefox) or pages. Compose
 * passes the number on without its unit, so the page notes the unit before Compose sees the event.
 */
internal actual fun wheelNotches(dy: Float): Float = dy / when (wheelUnit()) { 1 -> 3f; 2 -> 1f; else -> 100f }
internal fun watchWheel(): Unit = js("{ window.addEventListener('wheel', e => { globalThis.tcWheelUnit = e.deltaMode }, { capture: true, passive: true }) }")
private fun wheelUnit(): Int = js("globalThis.tcWheelUnit | 0")
internal actual val GRABBING: PointerIcon = PointerIcon("grabbing")

@androidx.compose.runtime.Composable
internal actual fun hasKeyboard(): Boolean = keyPressed || androidx.compose.runtime.remember { finePointer() }

/** APP-277: a dialog is on the same stack as the screens' handlers, over the screen that opened it. */
@Composable
internal actual fun DialogBack(onDismiss: () -> Unit) {
    val now by rememberUpdatedState(onDismiss)
    BackHandler { now() }
}
