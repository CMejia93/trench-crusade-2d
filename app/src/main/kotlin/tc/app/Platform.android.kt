package tc.app

import kotlinx.coroutines.withContext
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

// APP-118: the Android side of Platform.kt, Table3d.kt and the figures in UnitFigure.kt.

internal actual fun uptimeMillis(): Long = android.os.SystemClock.uptimeMillis()

internal actual val monoFont: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
internal actual val serifFont: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily.Serif

internal actual val NoFontPadding: androidx.compose.ui.text.PlatformTextStyle? = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)

internal actual val EdgeToEdgeDialog = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

@Composable
internal actual fun visibleWindowHeight(): androidx.compose.ui.unit.Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val screen = androidx.compose.ui.unit.Dp(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat())
    val frame = android.graphics.Rect().also { view.getWindowVisibleDisplayFrame(it) }.height()
    return if (frame > 0) with(density) { frame.toDp() } else screen
}

private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
internal actual fun postToUi(block: () -> Unit) { mainHandler.post(block) }

/** Only the web's timings need it: a game on this device clocks itself (APP-39). */
internal actual fun eachRefresh(seen: () -> Unit): (() -> Unit)? = null

internal actual fun deviceLanguage(): String = java.util.Locale.getDefault().language

internal actual fun dateText(ms: Long): String = java.text.DateFormat.getDateTimeInstance(
    java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, java.util.Locale.forLanguageTag(if (tc.engine.i18n.Tr.lang == tc.engine.i18n.Lang.ES) "es" else "en"),
).format(java.util.Date(ms))

internal actual fun nameOrder(): Comparator<String> {
    val collator = java.text.Collator.getInstance(java.util.Locale.forLanguageTag(if (tc.engine.i18n.Tr.lang == tc.engine.i18n.Lang.ES) "es" else "en"))
    return Comparator { a, b -> collator.compare(a, b) }
}

/** The pen's Android [Paint], made once and set to its size, colour and weight each time it is used. */
private fun TextPen.paint(): Paint {
    val p = native as? Paint ?: Paint().apply { isAntiAlias = true; textAlign = if (centred) Paint.Align.CENTER else Paint.Align.LEFT; if (bold) typeface = Typeface.DEFAULT_BOLD }.also { native = it }
    p.textSize = textSize; p.color = color; p.isFakeBoldText = fakeBold
    return p
}

internal actual fun TextPen.measureText(str: String): Float = paint().measureText(str)

internal actual fun DrawScope.drawPen(pen: TextPen, str: String, x: Float, y: Float) {
    drawIntoCanvas { it.nativeCanvas.drawText(str, x, y, pen.paint()) }
}

/** Shown smaller than it is painted: mipmaps keep thin lines from shimmering. */
internal actual val ONE_THREAD = false
internal actual fun ImageBitmap.finished() { asAndroidBitmap().setHasMipMap(true) }


/** The app's private preferences called [name]; the options by default. */
class SharedPrefs(ctx: Context, name: String = "options") : Prefs {
    private val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun string(key: String): String? = runCatching { sp.getString(key, null) }.getOrNull()
    override fun int(key: String): Int? = if (sp.contains(key)) runCatching { sp.getInt(key, 0) }.getOrNull() else null
    override fun float(key: String): Float? = if (sp.contains(key)) runCatching { sp.getFloat(key, 0f) }.getOrNull() else null
    override fun bool(key: String): Boolean? = if (sp.contains(key)) runCatching { sp.getBoolean(key, false) }.getOrNull() else null
    override fun all(): Map<String, Any?> = sp.all
    override fun put(values: Map<String, Any?>) {
        val e = sp.edit()
        for ((k, v) in values) when (v) {
            null -> e.remove(k)
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Float -> e.putFloat(k, v)
            is Boolean -> e.putBoolean(k, v)
            else -> error("option $k: ${v::class}")
        }
        e.apply()
    }
    override fun clear() { sp.edit().clear().apply() }
}

fun Settings.load(ctx: Context) = loadFrom(SharedPrefs(ctx))
fun Settings.resetAll(ctx: Context) = resetAllIn(SharedPrefs(ctx))
/** The language a [setting] gives on a phone set to [phone]. */
fun Settings.langOf(setting: String, phone: java.util.Locale): tc.engine.i18n.Lang = langOf(setting, phone.language)

/** The figures' sheets in the app's assets, read once. */
internal object AndroidFigures {
    private var sheets: SheetSprites? = null
    @Synchronized fun sheets(context: Context): SheetSprites = sheets ?: SheetSprites(context.applicationContext).also { sheets = it }
}

private class AssetFigures(private val ctx: Context) : FigureSource {
    override suspend fun folders(): Map<String, String> = foldersNow()
    override fun foldersNow(): Map<String, String> = AndroidFigures.sheets(ctx).folders
    override suspend fun idleRow(sheet: String): Figures.Idle? = AndroidFigures.sheets(ctx).idleRow(sheet)
    override suspend fun terrain(): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { ctx.assets.open("terrain/terrain.png").use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inScaled = false }) } }.getOrNull()?.asImageBitmap()
    }
}

@Composable
internal actual fun rememberFigureSource(): FigureSource {
    val ctx = LocalContext.current
    return remember(ctx) { AssetFigures(ctx.applicationContext) }
}

internal actual val LoadDispatcher: CoroutineDispatcher = Dispatchers.IO

/** Every avatar (APP-135); the test list when one is set. */
internal fun Avatars.all(ctx: Context): List<Avatar> = forTest ?: of(AndroidFigures.sheets(ctx).folders)

/** The head box of a picture read on the phone. */
internal fun Avatars.headBox(row: android.graphics.Bitmap, frame: Int): IntArray = headBox(row.asImageBitmap(), frame)

/** What only Android does for the shared screens: [activity] is the app's one activity. */
class AndroidPlatform(private val activity: Activity) : AppPlatform {
    override fun saveCrash(thread: String, stack: String) { CrashLog.save(activity, thread, stack) }
    override fun copyCrash(text: String) { CrashLog.copy(activity, text) }
    private val bars by lazy {
        val ctl = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        BarsHold(
            hide = { ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; ctl.hide(WindowInsetsCompat.Type.systemBars()) },
            show = { ctl.show(WindowInsetsCompat.Type.systemBars()) },
            later = { activity.window.decorView.post(it) },
        )
    }
    override fun fullScreen(): () -> Unit = bars.hold()
    override fun holdForMatch(landscape: Boolean, immersive: Boolean, keepAwake: Boolean): () -> Unit {
        // APP-207: the match opens the way the phone is held unless the options lock it to landscape; full screen unless they say otherwise.
        if (landscape) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val showBars = if (immersive) fullScreen() else null
        val root = activity.window.decorView
        root.keepScreenOn = keepAwake
        return {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            showBars?.invoke()
            root.keepScreenOn = false
        }
    }
    override val bookPage: (@Composable (tc.engine.data.BookRef, () -> Unit) -> Unit)? = { ref, onClose -> BookPageDialog(ref, onClose) }
}

@Composable
internal actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

internal actual fun wheelNotches(dy: Float): Float = dy
internal actual val GRABBING: androidx.compose.ui.input.pointer.PointerIcon = androidx.compose.ui.input.pointer.PointerIcon(android.view.PointerIcon.TYPE_GRABBING)

/** APP-119: a hardware keyboard is attached (a tablet's, or a Chromebook's). */
@androidx.compose.runtime.Composable
internal actual fun hasKeyboard(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.keyboard == android.content.res.Configuration.KEYBOARD_QWERTY

/** APP-277: nothing: a dialog closes on Back by itself, and a second handler would close two things. */
@Composable
internal actual fun DialogBack(onDismiss: () -> Unit) {}
