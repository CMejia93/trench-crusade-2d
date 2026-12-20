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
    class Idle(val row: Bitmap, val anim: SpriteAnim, val frame: Int)
    private var sheets: SheetSprites? = null
    private val kept = HashMap<String, Idle?>()

    /** APP-135: the sheets (and the folder of each), read once. */
    @Synchronized fun sheets(context: Context): SheetSprites = sheets ?: SheetSprites(context.applicationContext).also { sheets = it }

    /** APP-135: the idle row of the sheet named [sheet] (`praetor`, `hell-knight-a`); null when there is none. Call off the main thread. */
    @Synchronized fun idleSheet(context: Context, sheet: String): Idle? {
        val s = sheets(context)
        if (sheet !in s.atlases) return null
        return kept.getOrPut(sheet) { runCatching { s.idleRow(sheet) }.getOrNull() }
    }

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
        // the figures stand in the lower middle of their 96-pixel frame: cut the empty margin away
        val cut = f.frame * 3 / 4
        drawImage(img, IntOffset(frame * f.frame + f.frame / 8 - f.frame / 24, f.frame / 4 - f.frame / 24), IntSize(cut, cut), dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None)
    }
}
