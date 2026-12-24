package tc.app

import androidx.compose.ui.graphics.ImageBitmap
import tc.engine.play.SpriteAtlas

/** APP-120: where the 3D table's figures come from: the baked unit sheets, a cut of one for each model on the table. */
internal interface SheetSource {
    /** Every sheet by name (`praetor`, `hell-knight-a` ..). */
    val names: Set<String>
    /** Goes up when a sheet that was not there yet has come: what [key] says may have changed. */
    val arrived: Int
    /** The name of the cut of [sheet] for a model carrying weapons [weaponIds], the same for models that can share it; null while there is none yet. */
    fun key(sheet: String, weaponIds: Collection<String>): String?
    /** That cut; asked for only when [key] named one. */
    fun cut(sheet: String, weaponIds: Collection<String>): SheetCut
}

/**
 * A cut of a sheet: [atlas] with only the kept rows, renumbered from 0, and its [image] (rows stacked, each as wide as its frames).
 * [release] frees the picture's memory once it is no longer needed.
 */
internal class SheetCut(val key: String, val atlas: SpriteAtlas, val image: ImageBitmap, val release: () -> Unit = {}) {
    /** The memory [image] takes. */
    val bytes: Long get() = 4L * image.width * image.height

    /**
     * RULES-14: how many pixels tall the figure stands in its idle row's first frame, from the top of its art down to the [SpriteAtlas.anchor]
     * (feet on the base); 0 when the row has no opaque pixel above the anchor. Read from the art, so any frame size (96 or 128 px, APP-146) works.
     */
    val figurePx: Int by lazy {
        if (atlas.figurePx > 0) return@lazy atlas.figurePx // the art says how tall the body is under a floating crown or candles (APP-146)
        val idle = atlas.animations["idle"] ?: return@lazy 0
        val fw = atlas.frameWidth; val fh = atlas.frameHeight
        val ay = atlas.anchor.y.coerceIn(0, fh)
        val px = IntArray(fw * ay)
        image.readPixels(px, 0, idle.row * fh, fw, ay, 0, fw)
        val top = (0 until ay).firstOrNull { y -> (0 until fw).any { x -> px[y * fw + x] ushr 24 > FIGURE_ALPHA_MIN } } ?: return@lazy 0
        ay - top
    }

    /** RULES-14: the frame's width and height in inches for a figure [heightIn] inches tall (its [figurePx] scaled to it; [FRAME_INCHES] per frame height without art). */
    fun frameInches(heightIn: Double): Pair<Float, Float> {
        val perPx = if (figurePx >= MIN_FIGURE_PX) (heightIn / figurePx).toFloat() else FRAME_INCHES / atlas.frameHeight
        return atlas.frameWidth * perPx to atlas.frameHeight * perPx
    }

    companion object {
        /** How many inches of table one frame covers when its figure cannot be measured ([frameInches]); before RULES-14, every frame. */
        const val FRAME_INCHES = 2.9f
        /** RULES-14: a figure shorter than this in its frame is no measure (an empty or broken idle row): the frame then covers [FRAME_INCHES]. */
        const val MIN_FIGURE_PX = 12
    }
}
