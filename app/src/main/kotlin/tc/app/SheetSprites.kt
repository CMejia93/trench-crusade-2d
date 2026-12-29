package tc.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Rect
import androidx.compose.ui.graphics.asImageBitmap
import tc.engine.play.PartShapes
import tc.engine.play.SpriteAtlas

/**
 * APP-36: the baked unit sheets in `assets/sprites/<faction>/` (one PNG and JSON atlas each, see [SpriteAtlas]) and, for each model on the
 * table, a cut of its sheet that holds only the rows it can play (S3: a whole sheet is up to 15 MB of GPU memory, a cut about 5 MB).
 */
internal class SheetSprites(private val context: Context) : SheetSource {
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

    override val names: Set<String> get() = atlases.keys
    /** The app's own files: nothing to wait for. */
    override val arrived: Int get() = 0

    /** APP-135: the faction folder of each sheet (`sultanate` for `praetor`..), for the avatar picker. */
    val folders: Map<String, String> get() = folderOf

    override fun key(sheet: String, weaponIds: Collection<String>): String = SheetCut.key(sheet, weaponIds)

    override fun cut(sheet: String, weaponIds: Collection<String>): SheetCut {
        val a = atlases.getValue(sheet)
        val (keep, atlas) = SheetCut.rows(a, weaponIds)
        val fw = a.frameWidth; val fh = a.frameHeight
        val out = Bitmap.createBitmap(keep.maxOf { it.frames } * fw, keep.size * fh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
        context.assets.open("$ROOT/${folderOf.getValue(sheet)}/${a.image}").use { input ->
            @Suppress("DEPRECATION") val dec = BitmapRegionDecoder.newInstance(input, false)!!
            try {
                keep.forEachIndexed { i, an ->
                    val part = dec.decodeRegion(Rect(0, an.row * fh, an.frames * fw, (an.row + 1) * fh), opts)
                    canvas.drawBitmap(part, 0f, (i * fh).toFloat(), null)
                    part.recycle()
                }
            } finally { dec.recycle() }
        }
        return SheetCut(key(sheet, weaponIds), atlas, out.asImageBitmap()) { out.recycle() }
    }

    override val parts: Map<String, PartShapes> by lazy {
        runCatching { PartShapes.parse(context.assets.open("$ROOT/body-parts.json").bufferedReader().use { it.readText() }) }
            .onFailure { android.util.Log.w("TC3D", "body parts: ${it.message}") }.getOrDefault(emptyMap())
    }

    /** The idle row of [sheet] as one picture (APP-36 S6: figures in the Builder and on the unit sheet). */
    internal fun idleRow(sheet: String): Figures.Idle {
        val a = atlases.getValue(sheet); val an = a.animations.getValue("idle")
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
        return context.assets.open("$ROOT/${folderOf.getValue(sheet)}/${a.image}").use { input ->
            @Suppress("DEPRECATION") val dec = BitmapRegionDecoder.newInstance(input, false)!!
            try { Figures.Idle(dec.decodeRegion(Rect(0, an.row * a.frameHeight, an.frames * a.frameWidth, (an.row + 1) * a.frameHeight), opts).asImageBitmap(), an, a.frameWidth) } finally { dec.recycle() }
        }
    }

    companion object {
        const val ROOT = "sprites"
    }
}
