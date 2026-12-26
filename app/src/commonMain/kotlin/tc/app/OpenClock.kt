package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tc.engine.i18n.Tr

/**
 * APP-240: times opening the 3D table where the page has one thread (the web), with Options > Show timings on: from the tap to the first frame with the table,
 * to the last piece put up, the longest gap between two frames meanwhile, and each part of the work ([timedPart]). All times in ms of [uptimeMillis].
 */
internal object OpenClock {
    /** The last opening: a line for the whole, then one for each part. */
    var lines by mutableStateOf(emptyList<String>()); private set
    var running = false; private set
    private class Part(var n: Int = 0, var ms: Long = 0, var most: Long = 0)
    private val parts = LinkedHashMap<String, Part>()
    private var tapped = 0L
    private var from = 0L
    private var table: Long? = null
    private var piece = 0L
    private var last = 0L
    private var gap = 0L

    fun tap(now: Long) { tapped = now }
    /** The 3D table starts to open; from the tap that asked for it, if there was one just now. */
    fun begin(now: Long) {
        from = if (now - tapped < TAP_MS) tapped else now
        running = true; table = null; piece = from; last = from; gap = 0; parts.clear(); lines = emptyList()
    }
    /** [part] took [ms] and is done at [now]. */
    fun part(part: String, ms: Long, now: Long) {
        if (!running) return
        parts.getOrPut(part) { Part() }.let { it.n++; it.ms += ms; it.most = maxOf(it.most, ms) }
        if (part != FRAME && part != PACK) piece = now
    }
    /** The first frame with the table is drawn. */
    fun shown(now: Long) { if (running && table == null) table = now }
    /** The page draws a frame. */
    fun frame(now: Long) {
        if (!running) return
        gap = maxOf(gap, now - last); last = now
        val t = table ?: return
        if (now - maxOf(t, piece) < QUIET_MS) return
        running = false
        lines = listOf(Tr.t("ui.timings.open", "table" to t - from, "all" to maxOf(t, piece) - from, "gap" to gap)) +
            parts.entries.sortedByDescending { it.value.most }.map { (k, p) -> Tr.t("ui.timings.part", "part" to Tr.t("ui.timings.part.$k"), "ms" to p.ms, "n" to p.n, "most" to p.most) }
    }
    /** The table was closed before it was all there. */
    fun drop() { running = false }

    /** The part that is the drawing of a frame. */
    const val FRAME = "frame"
    /** Numbers packed for the graphics card: the idling figures send some all the time, so they are no new piece. */
    const val PACK = "pack"
    private const val TAP_MS = 1500L
    /** With no new piece for this long the table is all there. */
    private const val QUIET_MS = 1500L
}

/** Runs [work], a part of opening the 3D table: `ui.timings.part.<part>` is its name in the catalog. */
internal inline fun <T> timedPart(part: String, work: () -> T): T {
    if (!OpenClock.running) return work()
    val at = uptimeMillis()
    return work().also { val now = uptimeMillis(); OpenClock.part(part, now - at, now); markPart(part, at) }
}
