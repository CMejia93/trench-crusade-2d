package tc.app

import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tc.engine.play.SpriteAnim
import tc.engine.play.SpriteRows

/** APP-36 S6: the models' sprite figures outside the 3D table: the idle row of each sheet, read once and kept (about 0.3 MB each). */
internal object Figures {
    /** [top]: the first row of frame 0 with a figure pixel; [anchorX], [anchorY]: the base's centre in the frame (APP-146). */
    class Idle(val row: Bitmap, val anim: SpriteAnim, val frame: Int, val anchorX: Int = frame * 15 / 32, val anchorY: Int = frame * 7 / 8, val top: Int = frame / 4)
    private var sheets: SheetSprites? = null
    private val kept = HashMap<String, Idle?>()

    /** The idle row for [modelId], its [look]-th variation; null when no sheet draws it. Call off the main thread. */
    @Synchronized fun idle(context: Context, modelId: String, look: Int = 0): Idle? {
        val s = sheets ?: SheetSprites(context.applicationContext).also { sheets = it }
        val name = SpriteRows.sheetFor(modelId, look, s.atlases.keys) ?: return null
        return kept.getOrPut(name) { runCatching { s.idleRow(name) }.getOrNull() }
    }
}

/** The figure of [modelId] in a square of [size], sharp pixels, breathing when [moving]. Draws nothing (and takes no room) for a model with no sheet. */
@Composable
internal fun UnitFigure(modelId: String, size: Dp, modifier: Modifier = Modifier, look: Int = 0, moving: Boolean = false) {
    val ctx = LocalContext.current
    val idle by produceState<Figures.Idle?>(null, modelId, look) { value = withContext(Dispatchers.IO) { Figures.idle(ctx, modelId, look) } }
    val f = idle ?: return
    var frame by remember(f) { mutableIntStateOf(0) }
    if (moving) LaunchedEffect(f) { while (true) { delay((1000f / f.anim.fps).toLong().coerceAtLeast(50)); frame = (frame + 1) % f.anim.frames } }
    val img = remember(f) { f.row.asImageBitmap() }
    Canvas(modifier.size(size)) {
        // the figures stand in the lower middle of their frame: cut the empty margin away, but never the top of a tall figure (APP-146)
        val cut = idleCut(f)
        drawImage(img, IntOffset(frame * f.frame + cut.x, cut.y), IntSize(cut.size, cut.size), dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None)
    }
}

/** The square of an idle frame [UnitFigure] draws: three quarters of the frame around the base, grown to keep the whole figure. */
internal data class IdleCut(val x: Int, val y: Int, val size: Int)

internal fun idleCut(f: Figures.Idle): IdleCut {
    val n = f.frame
    val bottom = minOf(n, f.anchorY + n / 16)
    val size = maxOf(n * 3 / 4, bottom - f.top + 2).coerceAtMost(n)
    val y = (bottom - size).coerceIn(0, n - size)
    val x = (f.anchorX - size / 2).coerceIn(0, n - size)
    return IdleCut(x, y, size)
}
