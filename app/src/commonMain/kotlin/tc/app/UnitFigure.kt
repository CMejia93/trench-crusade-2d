package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tc.engine.play.SpriteAnim
import tc.engine.play.SpriteRows

/**
 * APP-36 S6: the models' sprite figures outside the 3D table: the idle row of each sheet, read once and kept (about 0.3 MB each). APP-118: the sheets come
 * from a [FigureSource] (the app's assets on Android, the site on the web).
 */
internal object Figures {
    class Idle(val row: ImageBitmap, val anim: SpriteAnim, val frame: Int)
    private val kept = HashMap<String, Idle?>()
    private val lock = Mutex()

    /** APP-135: the idle row of the sheet named [sheet] (`praetor`, `hell-knight-a`); null when there is none. */
    suspend fun idleSheet(src: FigureSource, sheet: String): Idle? = lock.withLock {
        if (sheet !in src.folders()) return null
        kept.getOrPut(sheet) { runCatching { src.idleRow(sheet) }.getOrNull() }
    }

    /** The idle row for [modelId], its [look]-th variation; null when no sheet draws it. */
    suspend fun idle(src: FigureSource, modelId: String, look: Int = 0): Idle? = lock.withLock {
        val name = SpriteRows.sheetFor(modelId, look, src.folders().keys) ?: return null
        kept.getOrPut(name) { runCatching { src.idleRow(name) }.getOrNull() }
    }
}

/** RULES-14: a pixel with more alpha than this is part of the figure (soft shadows and glows are fainter). */
internal const val FIGURE_ALPHA_MIN = 96

/** Where the figures' sprite sheets are read from. */
internal interface FigureSource {
    /** Every sheet by name, with its faction folder (`praetor` to `sultanate`). */
    suspend fun folders(): Map<String, String>
    /** The same when it can be told without waiting, else null. */
    fun foldersNow(): Map<String, String>?
    /** The idle row of [sheet] as one picture. */
    suspend fun idleRow(sheet: String): Figures.Idle?
}

/** This platform's [FigureSource]. */
@Composable
internal expect fun rememberFigureSource(): FigureSource

/** Where sheets are read: off the main thread on Android, on the page's one thread in a browser. */
internal expect val LoadDispatcher: kotlinx.coroutines.CoroutineDispatcher

/** The figure of [modelId] in a square of [size], sharp pixels, breathing when [moving]. Draws nothing (and takes no room) for a model with no sheet. */
@Composable
internal fun UnitFigure(modelId: String, size: Dp, modifier: Modifier = Modifier, look: Int = 0, moving: Boolean = false) {
    val src = rememberFigureSource()
    val idle by produceState<Figures.Idle?>(null, modelId, look) { value = withContext(LoadDispatcher) { Figures.idle(src, modelId, look) } }
    val f = idle ?: return
    var frame by remember(f) { mutableIntStateOf(0) }
    if (moving) LaunchedEffect(f) { while (true) { delay((1000f / f.anim.fps).toLong().coerceAtLeast(50)); frame = (frame + 1) % f.anim.frames } }
    val img = f.row
    Canvas(modifier.size(size)) {
        // the figures stand in the lower middle of their 96-pixel frame: cut the empty margin away
        val cut = f.frame * 3 / 4
        drawImage(img, IntOffset(frame * f.frame + f.frame / 8 - f.frame / 24, f.frame / 4 - f.frame / 24), IntSize(cut, cut), dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None)
    }
}
