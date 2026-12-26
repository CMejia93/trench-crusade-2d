package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.round
import kotlin.math.sin
import tc.engine.i18n.Tr

/** The 3D table is drawn at no more than this many pixels to the point on the web (APP-239); the page stretches it. */
internal const val TABLE_SHARPNESS = 2.0

/** The steps of the table's bloom. */
internal const val GLOW_STEPS = 6

/** Of [px] pixels of a screen with [density] pixels to the point, those drawn when no more than [most] to the point are. */
internal fun tablePixels(px: Int, density: Double, most: Double): Int = if (density <= most) px else round(px * most / density).toInt().coerceAtLeast(1)

/** APP-239: what "Time the 3D table" can change and read besides the look; only the web has it ([Gpu3d.trial]). */
internal interface GpuTrial {
    /** The screen's pixels to the point. */
    val density: Double
    /** Draws at no more than [most] pixels to the point. */
    fun sharpness(most: Double)
    fun sunShadow(on: Boolean)
    /** Whether the page's own layer (Compose's) is shown over the table. */
    fun layer(on: Boolean)
    /** Whether a frame is left out when Filament says the one before is not finished; a match draws it all the same. */
    fun skipping(on: Boolean)
    /** Starts to note every frame. */
    fun watch()
    /** What was noted since [watch], and stops noting. */
    fun seen(): TableTimes
}

/** [at]: when each frame was drawn (ms); [late]: how often Filament found the frame before not finished yet; [drawMs]: the page's own time spent on them. */
internal class TableTimes(val at: List<Double>, val late: Int, val drawMs: Double) {
    private val gaps = at.zipWithNext { a, b -> b - a }.sorted()
    val fps: Double get() = if (gaps.isEmpty()) 0.0 else gaps.size * 1000 / (at.last() - at.first())
    /** What the slowest 5% of the frames start from (ms). */
    val slowest: Double get() = if (gaps.isEmpty()) 0.0 else gaps[(gaps.size * 95 / 100).coerceAtMost(gaps.size - 1)]
    fun line(look: String, w: Int, h: Int): String = Tr.t("ui.timings.look", "look" to look, "size" to "${w}x$h", "fps" to round(fps).toInt(), "slow" to round(slowest).toInt(),
        "late" to late, "draw" to (if (at.isEmpty()) 0.0 else round(drawMs / at.size * 10) / 10))
}

/** One way of drawing the table; the rest as a match draws it. [text]: its name in the catalog, after `ui.timings.look.`. */
internal enum class TrialLook(
    val text: String, val sharpness: Double = TABLE_SHARPNESS, val occlusion: Boolean = true, val bloom: Boolean = true, val shadow: Boolean = true,
    /** Compose draws its layer again at each step of the camera, as in play. */
    val redrawn: Boolean = true,
    /** The steps of the bloom, each a few passes on the graphics card. */
    val glowSteps: Int = GLOW_STEPS,
    val skips: Boolean = false,
    val layer: Boolean = true,
) {
    NOW("now"),
    FULL("full", sharpness = 99.0),
    LESS("less", sharpness = 1.5),
    NO_OCCLUSION("occlusion", occlusion = false),
    NO_BLOOM("bloom", bloom = false),
    LESS_BLOOM("glow", glowSteps = 3),
    NO_SHADOW("shadow", shadow = false),
    CHEAP("cheap", sharpness = 1.5, occlusion = false, bloom = false, shadow = false),
    LAYER_STILL("still", redrawn = false),
    LAYER_HIDDEN("hidden", redrawn = false, layer = false),
    /** As before the Samsung's timings (APP-239): frames left out on Filament's advice. */
    SKIPPING("skipping", skips = true),
    /** Once more: a phone that got hot, or was not yet warm at the start, shows here. */
    AGAIN("again");

    companion object {
        /** Those that differ on a screen with [density] pixels to the point. */
        fun on(density: Double) = entries.filter { !(it == FULL && density <= TABLE_SHARPNESS) && !(it == LESS && density <= it.sharpness) }
    }
}

/** APP-239: "Time the 3D table": its lines are in the timings' box until the player has copied them and answered again. */
internal object TableTrial {
    var lines by mutableStateOf(emptyList<String>())
    var copied = false
    fun answered() { if (copied) lines = emptyList() }

    /** How long each look is turned before it counts, and then counts (ms). */
    const val WARM_MS = 400L
    const val COUNT_MS = 1800L
    /** How far the view has turned after [ms] of a look: 45 degrees each way, back where it began at the end. */
    fun spin(ms: Long): Double = 45 * sin(2 * PI * ms / (WARM_MS + COUNT_MS))
}
