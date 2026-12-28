package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.drawscope.DrawScope

/*
 * APP-118: what the shared screens need from the platform they run on (Android, or a web page): a clock, the device's language, saved options,
 * text drawn on a canvas, and the few screens and services only one platform has.
 */

/** Milliseconds since some fixed point, never going back (Android's `SystemClock.uptimeMillis`): for timing animations only. */
internal expect fun uptimeMillis(): Long

/** Runs [block] on the UI thread, after what runs now (a game thread's news reaches the screen this way). */
internal expect fun postToUi(block: () -> Unit)

/** APP-239: calls [seen] at every refresh of the screen until what it returns is called, and draws nothing for it; null: this platform does not tell. */
internal expect fun eachRefresh(seen: () -> Unit): (() -> Unit)?

/** The device's language code ("es", "en", ...), for the "auto" language setting. */
internal expect fun deviceLanguage(): String

/** APP-211: a moment ([ms] since 1970) as a date and time in the language in use. */
internal expect fun dateText(ms: Long): String

/** Compares names as the language in use sorts them (accents and case as a reader expects). */
internal expect fun nameOrder(): Comparator<String>

/**
 * Text drawn on a canvas with y its baseline: Android's `Paint` with anti-aliasing, as the board and its effects drew it; centred on x when [centred]
 * (else x is its left end), [bold] the default bold face, [fakeBold] thickened further.
 */
class TextPen(val bold: Boolean = true, val centred: Boolean = true) {
    var textSize = 12f
    /** ARGB. */
    var color: Int = -0x1000000
    var fakeBold = false
    /** The platform's own object for this pen, made the first time it is used. */
    internal var native: Any? = null
    fun copy() = TextPen(bold, centred).also { it.textSize = textSize; it.color = color; it.fakeBold = fakeBold }
}

/** The width [str] takes with this pen. */
internal expect fun TextPen.measureText(str: String): Float

/** Draws [str] at [x] (its centre or its left end, [TextPen.centred]), its baseline on [y]. */
internal expect fun DrawScope.drawPen(pen: TextPen, str: String, x: Float, y: Float)

/**
 * Said of a picture that is not painted on any more. Shown smaller than it was painted it keeps thin lines from shimmering (mipmaps on Android); on the web
 * the browser's graphics card then keeps its copy, where it would get a new one each time the picture is drawn (APP-239).
 */
internal expect fun androidx.compose.ui.graphics.ImageBitmap.finished()

/** APP-239: whether everything runs on the thread that draws (the web page), so long work must stop now and then. */
internal expect val ONE_THREAD: Boolean

/** Saved key-value options (Android's private preferences, a browser's local storage). */
interface Prefs {
    fun string(key: String): String?
    fun int(key: String): Int?
    fun float(key: String): Float?
    fun bool(key: String): Boolean?
    /** Every key with its value (String, Int, Float or Boolean). */
    fun all(): Map<String, Any?>
    /** Writes [values]: a String, Int, Float or Boolean, or null to remove the key. */
    fun put(values: Map<String, Any?>)
    fun put(key: String, value: Any?) = put(mapOf(key to value))
    fun clear()
}

/**
 * APP-264: who wants the system bars hidden. They come back only when nobody does, and [later], so a match that takes over from a menu (or a menu
 * from a match) never shows them in between.
 */
internal class BarsHold(private val hide: () -> Unit, private val show: () -> Unit, private val later: (() -> Unit) -> Unit) {
    private var holds = 0
    fun hold(): () -> Unit {
        holds++
        hide()
        var held = true
        return { if (held) { held = false; if (--holds == 0) later { if (holds == 0) show() } } }
    }
}

/** What only the platform can do for a screen; the web page and the Android activity each provide one ([LocalPlatform]). */
interface AppPlatform {
    /** APP-121: keeps a game stopped by an error as the last crash. */
    fun saveCrash(thread: String, stack: String) {}
    /** Puts the text of a crash on the clipboard. */
    fun copyCrash(text: String) {}
    /** A match starts: landscape, full screen and the screen kept on as the options say; returns what undoes it when the match screen goes. */
    fun holdForMatch(landscape: Boolean, immersive: Boolean, keepAwake: Boolean): () -> Unit = {}
    /** APP-264: hides the status and navigation bars until what is returned is called; they stay hidden while anyone else holds them. */
    fun fullScreen(): () -> Unit = {}
    /** APP-66: shows a page of the player's own copy of a book over the screen (the reference, what closes it); null where there is no Library. */
    val bookPage: (@Composable (tc.engine.data.BookRef, () -> Unit) -> Unit)? get() = null
}

val LocalPlatform = staticCompositionLocalOf<AppPlatform> { object : AppPlatform {} }

/** The system Back (Android's back gesture; nothing yet on the web) calls [onBack] while [enabled]. */
@Composable
internal expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** The few `java.lang.Math` functions the shared screens used, with the same results everywhere. */
internal object JMath {
    const val PI = kotlin.math.PI
    fun abs(x: Int) = kotlin.math.abs(x)
    fun abs(x: Float) = kotlin.math.abs(x)
    fun abs(x: Double) = kotlin.math.abs(x)
    fun toRadians(deg: Double) = deg / 180.0 * PI
    fun cos(x: Double) = kotlin.math.cos(x)
    fun sin(x: Double) = kotlin.math.sin(x)
    fun floor(x: Double) = kotlin.math.floor(x)
    fun floorMod(a: Int, b: Int) = a.mod(b)
    /** Half up, as Java's. */
    fun round(x: Float): Int = kotlin.math.floor(x + 0.5f).toInt()
    fun round(x: Double): Long = kotlin.math.floor(x + 0.5).toLong()
}

/** The font for text in columns. */
internal expect val monoFont: androidx.compose.ui.text.font.FontFamily

/** APP-178: the font of headings and names. */
internal expect val serifFont: androidx.compose.ui.text.font.FontFamily

/** Text with no extra font padding (Android's `includeFontPadding = false`); the web has none to take away. */
internal expect val NoFontPadding: androidx.compose.ui.text.PlatformTextStyle?

/** A dialog as large as the window, drawn behind the system bars on Android (its content keeps clear of them itself). */
internal expect val EdgeToEdgeDialog: androidx.compose.ui.window.DialogProperties

/** The height of the part of the window the app can use (less the system bars on Android). */
@Composable
internal expect fun visibleWindowHeight(): androidx.compose.ui.unit.Dp
