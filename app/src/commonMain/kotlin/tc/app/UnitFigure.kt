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

/** APP-146: the square of an idle frame [UnitFigure] draws. */
internal data class FigureCut(val x: Int, val y: Int, val size: Int) {
    companion object {
        /** Three quarters of the frame's side, as before APP-146, grown upwards when the figure of the first idle frame reaches above it. */
        fun of(row: ImageBitmap, frame: Int): FigureCut {
            val h = row.height.coerceAtMost(frame)
            val px = IntArray(frame * h)
            row.readPixels(px, 0, 0, frame, h, 0, frame)
            val first = px.indexOfFirst { it ushr 24 > FIGURE_ALPHA_MIN }
            return of(frame, if (first < 0) frame else first / frame)
        }

        /** The same for a figure whose first row is [top]. */
        fun of(frame: Int, top: Int): FigureCut {
            val bottom = frame / 4 - frame / 24 + frame * 3 / 4
            val size = maxOf(frame * 3 / 4, bottom - top + 1).coerceAtMost(frame)
            val x = (frame / 8 - frame / 24 + (frame * 3 / 4 - size) / 2).coerceIn(0, frame - size)
            return FigureCut(x, (bottom - size).coerceAtLeast(0), size)
        }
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
    /** APP-171: the table's surfaces (`terrain/terrain.png`), or null when there are none. */
    suspend fun terrain(): androidx.compose.ui.graphics.ImageBitmap? = null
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
    val cut = remember(f) { FigureCut.of(f.row, f.frame) }
    Canvas(modifier.size(size)) {
        // the figures stand in the lower middle of their frame: cut the empty margin away, but never the top of a tall figure (APP-146)
        drawImage(img, IntOffset(frame * f.frame + cut.x, cut.y), IntSize(cut.size, cut.size), dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None)
    }
}
