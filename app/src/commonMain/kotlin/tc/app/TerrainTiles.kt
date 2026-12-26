package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import tc.engine.play.Surface
import tc.engine.play.TrenchDecor

/**
 * APP-171: the table's pixel-art surfaces on the 2D map, the same tiles as the 3D table's (`assets/terrain/terrain.png`: square layers one under another, in
 * the order of [Surface]). Until they are loaded the map is drawn in plain colours.
 */
internal class TerrainTiles(strip: ImageBitmap) {
    private val px = strip.width
    private val layers: List<ImageBitmap> = List(minOf(Surface.entries.size, strip.height / px)) { i ->
        ImageBitmap(px, px).also { Canvas(it).drawImageRect(strip, IntOffset(0, i * px), IntSize(px, px), IntOffset.Zero, IntSize(px, px), Paint()) }
    }
    private val shaders = layers.map { ImageShader(it, TileMode.Repeated, TileMode.Repeated) }
    /** Texture pixels to an inch (a cell). */
    private val perInch = (px / Surface.TILE_INCHES).toFloat()

    /**
     * Fills a rectangle with [surface], in the map's coordinates ([s] is a cell). The pattern is laid from the map's corner, so neighbouring cells join;
     * [turned] lays it a quarter round; [lane] (in cells) is where the middle of the pattern lies across it, a road's or a track's. Never smoothed: hard pixels, as the figures'.
     */
    fun fill(scope: DrawScope, surface: Surface, x: Float, y: Float, w: Float, h: Float, s: Float, turned: Boolean = false, alpha: Float = 1f, lane: Double? = null) {
        val shader = shaders.getOrNull(surface.ordinal) ?: return
        val k = perInch / s
        // a paint of its own each time: the map is painted off the UI thread too
        val paint = Paint().also { it.shader = shader; it.filterQuality = FilterQuality.None; it.isAntiAlias = false; it.alpha = alpha }
        scope.drawIntoCanvas { c ->
            c.save(); c.scale(1 / k, 1 / k)
            if (turned) c.rotate(90f)
            // the pattern moved across, so its middle lies on the lane
            val o = if (lane == null) 0f else ((if (turned) -lane else lane) * perInch).toFloat() - px / 2f
            c.translate(0f, o)
            if (turned) c.drawRect(Rect(y * k, -(x + w) * k - o, (y + h) * k, -x * k - o), paint)
            else c.drawRect(Rect(x * k, y * k - o, (x + w) * k, (y + h) * k - o), paint)
            c.restore()
        }
    }

    /** SCENARIOS-15: a thing in a trench seen from above, its picture's upper edge toward the wall. [s] is a cell. */
    fun decor(scope: DrawScope, i: TrenchDecor.Item, s: Float) {
        val r = i.kind.top; val image = layers.getOrNull(Surface.DECOR_TOP.ordinal) ?: return
        val k = s / perInch; val n = px / TrenchDecor.TILE
        val paint = Paint().also { it.filterQuality = FilterQuality.None; it.isAntiAlias = false }
        scope.drawIntoCanvas { c ->
            c.save(); c.translate(i.x.toFloat() * s, i.y.toFloat() * s); c.rotate(i.turn * 90f); c.scale(k, k)
            c.drawImageRect(image, IntOffset(r.x * n, r.y * n), IntSize(r.w * n, r.h * n), IntOffset(-r.w * n / 2, (TrenchDecor.GAP * perInch).toInt()), IntSize(r.w * n, r.h * n), paint)
            c.restore()
        }
    }

    companion object {
        /** The tiles once loaded; a screen that reads this is drawn again when they come. */
        var now by mutableStateOf<TerrainTiles?>(null)
        /** Whether [load] has ended, with or without them. */
        var tried by mutableStateOf(false)
            private set
        suspend fun load(from: FigureSource) { try { if (now == null) from.terrain()?.let { now = TerrainTiles(it) } } finally { tried = true } }
    }
}
