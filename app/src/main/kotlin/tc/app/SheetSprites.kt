package tc.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Rect
import tc.engine.play.SpriteAtlas

/**
 * APP-36: the baked unit sheets in `assets/sprites/<faction>/` (one PNG and JSON atlas each, see [SpriteAtlas]) and, for each model on the
 * table, a cut of its sheet that holds only the rows it can play (S3: a whole sheet is up to 15 MB of GPU memory, a cut about 5 MB).
 */
class SheetSprites(private val context: Context) {
    private val folderOf = HashMap<String, String>()

    /** Every sheet by name (file name without `.json`): `praetor`, `hell-knight-a` .. */
    val atlases: Map<String, SpriteAtlas> = buildMap {
        for (f in context.assets.list(ROOT).orEmpty()) for (n in context.assets.list("$ROOT/$f").orEmpty()) if (n.endsWith(".json")) {
            val name = n.removeSuffix(".json")
            runCatching { SpriteAtlas.parse(context.assets.open("$ROOT/$f/$n").bufferedReader().use { it.readText() }) }
                .onSuccess { put(name, it); folderOf[name] = f }
                .onFailure { android.util.Log.w("TC3D", "sprite sheet $f/$n: ${it.message}") }
        }
    }

    /** A cut: [atlas] with only the kept rows, renumbered from 0, and its [bitmap] (rows stacked, each as wide as its frames). */
    class Cut(val key: String, val atlas: SpriteAtlas, val bitmap: Bitmap) {
        /**
         * RULES-14: how many pixels tall the figure stands in its idle row's first frame, from the top of its art down to the [SpriteAtlas.anchor]
         * (feet on the base); 0 when the row has no opaque pixel above the anchor. Read from the art, so any frame size (96 or 128 px, APP-146) works.
         */
        val figurePx: Int by lazy {
            val idle = atlas.animations["idle"] ?: return@lazy 0
            val fw = atlas.frameWidth; val fh = atlas.frameHeight
            val ay = atlas.anchor.y.coerceIn(0, fh)
            val px = IntArray(fw * ay)
            bitmap.getPixels(px, 0, fw, 0, idle.row * fh, fw, ay)
            val top = (0 until ay).firstOrNull { y -> (0 until fw).any { x -> px[y * fw + x] ushr 24 > ALPHA_MIN } } ?: return@lazy 0
            ay - top
        }

        /** RULES-14: the frame's width and height in inches for a figure [heightIn] inches tall (its [figurePx] scaled to it; [FRAME_INCHES] per frame height without art). */
        fun frameInches(heightIn: Double): Pair<Float, Float> {
            val perPx = if (figurePx >= MIN_FIGURE_PX) (heightIn / figurePx).toFloat() else FRAME_INCHES / atlas.frameHeight
            return atlas.frameWidth * perPx to atlas.frameHeight * perPx
        }
    }

    /**
     * The cut of sheet [sheet] for a model carrying weapons [weaponIds]: every row that is not an attack (idle, move, charge, hit, down, death,
     * fly, cast, teleport, devour ..) plus the attack rows of those weapons. Models with the same sheet and kit share one ([key]).
     */
    fun key(sheet: String, weaponIds: Collection<String>) = sheet + "|" + weaponIds.sorted().joinToString(",")

    fun cut(sheet: String, weaponIds: Collection<String>): Cut {
        val a = atlases.getValue(sheet)
        val attackRows = weaponIds.flatMap { a.attacks[it].orEmpty() }.toSet()
        val keep = a.animations.filter { (n, _) -> ':' !in n || n in attackRows }.entries.sortedBy { it.value.row }
        val fw = a.frameWidth; val fh = a.frameHeight
        val out = Bitmap.createBitmap(keep.maxOf { it.value.frames } * fw, keep.size * fh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
        context.assets.open("$ROOT/${folderOf.getValue(sheet)}/${a.image}").use { input ->
            @Suppress("DEPRECATION") val dec = BitmapRegionDecoder.newInstance(input, false)!!
            try {
                keep.forEachIndexed { i, (_, an) ->
                    val part = dec.decodeRegion(Rect(0, an.row * fh, an.frames * fw, (an.row + 1) * fh), opts)
                    canvas.drawBitmap(part, 0f, (i * fh).toFloat(), null)
                    part.recycle()
                }
            } finally { dec.recycle() }
        }
        val rows = keep.mapIndexed { i, (n, an) -> n to an.copy(row = i) }.toMap()
        val atlas = a.copy(animations = rows, attacks = a.attacks.mapValues { (_, r) -> r.filter { it in rows } }.filterValues { it.isNotEmpty() })
        return Cut(key(sheet, weaponIds), atlas, out)
    }

    /** The idle row of [sheet] as one picture (APP-36 S6: figures in the Builder and on the unit sheet). */
    internal fun idleRow(sheet: String): Figures.Idle {
        val a = atlases.getValue(sheet); val an = a.animations.getValue("idle")
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
        return context.assets.open("$ROOT/${folderOf.getValue(sheet)}/${a.image}").use { input ->
            @Suppress("DEPRECATION") val dec = BitmapRegionDecoder.newInstance(input, false)!!
            try {
                val bmp = dec.decodeRegion(Rect(0, an.row * a.frameHeight, an.frames * a.frameWidth, (an.row + 1) * a.frameHeight), opts)
                val px = IntArray(a.frameWidth * a.frameHeight)
                bmp.getPixels(px, 0, a.frameWidth, 0, 0, a.frameWidth, a.frameHeight)
                val top = (0 until a.frameHeight).firstOrNull { y -> (0 until a.frameWidth).any { x -> px[y * a.frameWidth + x] ushr 24 > ALPHA_MIN } } ?: (a.frameHeight / 4)
                Figures.Idle(bmp, an, a.frameWidth, a.anchor.x, a.anchor.y, top)
            } finally { dec.recycle() }
        }
    }

    companion object {
        const val ROOT = "sprites"
        /** How many inches of table one frame covers when its figure cannot be measured ([Cut.frameInches]); before RULES-14, every frame. */
        const val FRAME_INCHES = 2.9f
        /** RULES-14: a pixel with more alpha than this is part of the figure (soft shadows and glows are fainter). */
        const val ALPHA_MIN = 96
        /** RULES-14: a figure shorter than this in its frame is no measure (an empty or broken idle row): the frame then covers [FRAME_INCHES]. */
        const val MIN_FIGURE_PX = 12
    }
}
