package tc.app

import androidx.compose.ui.graphics.ImageBitmap
import tc.engine.play.FigureMap
import tc.engine.play.PartShapes
import tc.engine.play.SpriteAnim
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
    /** APP-272: which parts of each sheet's figure count for Line of Sight; none while they are not there yet. */
    val parts: Map<String, PartShapes> get() = emptyMap()
}

/**
 * A cut of a sheet: [atlas] with only the kept rows, renumbered from 0, and its picture (rows stacked, each as wide as its frames), [width] x [height],
 * which [texture] puts on the graphics card. [idle]: a picture with the idle row's first frame, at [idleTop]. [release] frees the picture's memory once it
 * is no longer needed.
 */
internal class SheetCut(
    val key: String, val atlas: SpriteAtlas, val width: Int, val height: Int, val idle: ImageBitmap, private val idleTop: Int,
    val texture: (Gpu3d) -> GpuTexture, val release: () -> Unit = {},
) {
    constructor(key: String, atlas: SpriteAtlas, image: ImageBitmap, release: () -> Unit = {}) : this(
        key, atlas, image.width, image.height, image, (atlas.animations["idle"]?.row ?: 0) * atlas.frameHeight, { it.texture(image, mipmaps = false) }, release)

    /** The memory the picture takes. */
    val bytes: Long get() = 4L * width * height

    /**
     * RULES-14: how many pixels tall the figure stands in its idle row's first frame, from the top of its art down to the [SpriteAtlas.anchor]
     * (feet on the base); 0 when the row has no opaque pixel above the anchor. Read from the art, so any frame size (96 or 128 px, APP-146) works.
     */
    val figurePx: Int by lazy {
        if (atlas.figurePx > 0) return@lazy atlas.figurePx // the art says how tall the body is under a floating crown or candles (APP-146)
        if ("idle" !in atlas.animations) return@lazy 0
        val fw = atlas.frameWidth; val fh = atlas.frameHeight
        val ay = atlas.anchor.y.coerceIn(0, fh)
        val px = IntArray(fw * ay)
        idle.readPixels(px, 0, idleTop, fw, ay, 0, fw)
        val top = (0 until ay).firstOrNull { y -> (0 until fw).any { x -> px[y * fw + x] ushr 24 > FIGURE_ALPHA_MIN } } ?: return@lazy 0
        ay - top
    }

    /** APP-272: the idle row's first frame with its [parts]. */
    fun figure(parts: PartShapes): FigureMap {
        val fw = atlas.frameWidth; val fh = atlas.frameHeight; val px = IntArray(fw * fh)
        idle.readPixels(px, 0, idleTop, fw, fh, 0, fw)
        return FigureMap(fw, fh, atlas.anchor.x, atlas.anchor.y, parts) { x, y -> px[y * fw + x] ushr 24 > FIGURE_ALPHA_MIN }
    }

    /** RULES-14: the frame's width and height in inches for a figure [heightIn] inches tall (its [figurePx] scaled to it; [FRAME_INCHES] per frame height without art). */
    fun frameInches(heightIn: Double): Pair<Float, Float> {
        val perPx = if (figurePx >= MIN_FIGURE_PX) (heightIn / figurePx).toFloat() else FRAME_INCHES / atlas.frameHeight
        return atlas.frameWidth * perPx to atlas.frameHeight * perPx
    }

    companion object {
        /** The name of the cut of [sheet] for weapons [weaponIds]: models with the same sheet and kit share one. */
        fun key(sheet: String, weaponIds: Collection<String>): String = sheet + "|" + weaponIds.sorted().joinToString(",")

        /**
         * The rows of sheet [a] that a model carrying weapons [weaponIds] can play: every row that is not an attack (idle, move, charge, hit, down, death,
         * fly, cast, teleport, devour ..) plus the attack rows of those weapons. In the order they are packed, with the atlas of the packed picture.
         */
        fun rows(a: SpriteAtlas, weaponIds: Collection<String>): Pair<List<SpriteAnim>, SpriteAtlas> {
            val attackRows = weaponIds.flatMap { a.attacks[it].orEmpty() }.toSet()
            val keep = a.animations.filter { (n, _) -> ':' !in n || n in attackRows }.entries.sortedBy { it.value.row }
            val packed = keep.mapIndexed { i, (n, an) -> n to an.copy(row = i) }.toMap()
            return keep.map { it.value } to
                a.copy(animations = packed, attacks = a.attacks.mapValues { (_, r) -> r.filter { it in packed } }.filterValues { it.isNotEmpty() })
        }

        /** How many inches of table one frame covers when its figure cannot be measured ([frameInches]); before RULES-14, every frame. */
        const val FRAME_INCHES = 2.9f
        /** RULES-14: a figure shorter than this in its frame is no measure (an empty or broken idle row): the frame then covers [FRAME_INCHES]. */
        const val MIN_FIGURE_PX = 12
    }
}
