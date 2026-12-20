package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.withContext
import tc.engine.play.ModelView
import tc.engine.play.ViewState

/** APP-135: one figure the player may use as an avatar: [folder] is its faction's sprite folder, [sheet] its sheet; its key is "folder/sheet". */
internal data class Avatar(val folder: String, val sheet: String) { val key: String get() = "$folder/$sheet" }

/** APP-135 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): the figures that can stand for a side on the scoreboard. */
internal object Avatars {
    /** Tests: a fixed list in place of the sheets in the assets (Robolectric cannot list asset folders). */
    internal var forTest: List<Avatar>? = null

    /** Every figure of every faction folder, by faction and then name. */
    suspend fun all(src: FigureSource): List<Avatar> = forTest ?: of(src.folders())

    /** The avatars of sheets by name with their folders ([FigureSource.folders]), by faction and then name. */
    fun of(folders: Map<String, String>): List<Avatar> = folders.map { (sheet, folder) -> Avatar(folder, sheet) }.sortedWith(compareBy({ it.folder }, { it.sheet }))

    /** The factions' folders that have figures. */
    fun factions(all: List<Avatar>): List<String> = all.map { it.folder }.distinct()

    /** "black-grail" read as a faction's name, "Black Grail". */
    fun folderName(folder: String): String = folder.split('-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    /** The square (x, y, side) of a sheet's first idle frame that shows the figure's head and shoulders: from its top down 60% of its height, as wide as it needs. */
    fun headBox(row: ImageBitmap, frame: Int): IntArray {
        val h = row.height.coerceAtMost(frame)
        val px = IntArray(frame * h)
        row.readPixels(px, 0, 0, frame, h, 0, frame)
        fun solid(x: Int, y: Int) = px[y * frame + x] ushr 24 > FIGURE_ALPHA_MIN
        val ys = (0 until h).filter { y -> (0 until frame).any { solid(it, y) } }
        if (ys.isEmpty()) return intArrayOf(frame / 8, frame / 4, frame * 3 / 4)
        val top = ys.first(); val bottom = ys.last()
        val head = ((bottom - top + 1) * 0.6f).toInt().coerceAtLeast(1)
        val xs = (top until (top + head).coerceAtMost(h)).flatMap { y -> (0 until frame).filter { solid(it, y) } }
        val lo = xs.minOrNull() ?: 0; val hi = xs.maxOrNull() ?: frame - 1
        val side = maxOf(head, hi - lo + 1).coerceAtMost(minOf(frame, h - top).coerceAtLeast(1))
        val x0 = ((lo + hi) / 2 - side / 2).coerceIn(0, frame - side)
        return intArrayOf(x0, top, side)
    }

    /** The sheet a key names; null for no key or one that does not name a sheet. */
    fun sheetOf(key: String?): String? = key?.substringAfter('/', "")?.takeIf { it.isNotEmpty() }

    /** The model that shows for a side: its LEADER, else its first model; null when the side has none. */
    fun leaderOf(view: ViewState, mine: Boolean): ModelView? {
        val side = view.models.filter { it.mine == mine }
        return side.firstOrNull { m -> m.keywords.any { it.equals("LEADER", ignoreCase = true) } } ?: side.firstOrNull()
    }
}

/**
 * APP-135: a figure's head and shoulders in a circle [size] wide, ringed in [ring], sharp pixels. The figure is the avatar [key]'s, or else the model
 * [modelId]'s ([look]); with neither (or no sheet for it) the faction badge is drawn.
 */
@Composable
internal fun AvatarImage(key: String?, modelId: String?, look: Int, faction: String?, mine: Boolean, size: Dp, ring: Color, modifier: Modifier = Modifier) {
    val src = rememberFigureSource()
    val idle by produceState<Figures.Idle?>(null, key, modelId, look) {
        value = withContext(LoadDispatcher) {
            val sheet = Avatars.sheetOf(key)
            if (sheet != null) Figures.idleSheet(src, sheet) else if (!modelId.isNullOrEmpty()) Figures.idle(src, modelId, look) else null
        }
    }
    val f = idle
    if (f == null) { Box(modifier) { FactionBadge(faction, mine, size) }; return }
    val img = f.row
    val box = remember(f) { Avatars.headBox(f.row, f.frame) }
    Canvas(modifier.size(size).clip(CircleShape).border(2.dp, ring, CircleShape)) {
        // the figure's head and shoulders: a square at the top of the first idle frame ([Avatars.headBox])
        drawImage(img, IntOffset(box[0], box[1]), IntSize(box[2], box[2]), dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None)
    }
}
