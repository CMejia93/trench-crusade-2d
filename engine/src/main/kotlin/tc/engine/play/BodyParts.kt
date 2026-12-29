package tc.engine.play

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tc.engine.sim.Board
import tc.engine.sim.Sight
import kotlin.math.floor
import kotlin.math.hypot

/**
 * APP-272: a part of a drawn figure that Line of Sight may be drawn to (Rulebook V1.1 p.15: any part of the model but its base, its hands and feet, and what it
 * carries). [body]: the part the rules' points are on; wings and a tail have none.
 */
enum class FigurePart(val key: String, val body: BodyPart?) {
    HEAD("head", BodyPart.HEAD), TORSO("torso", BodyPart.TORSO), LEGS("legs", BodyPart.LEGS), WINGS("wings", null), TAIL("tail", null)
}

/**
 * APP-272: where the parts of one sheet's figure are (`sprites/body-parts.json`, made by `tools/sprites/body_parts.py`): for each, polygons `[x, y, x, y ..]` in pixels
 * of the idle row's first frame. A solid pixel is of the part when an odd number of its polygons hold the pixel's middle; one of no part does not count.
 */
class PartShapes(val polygons: Map<FigurePart, List<IntArray>>) {
    fun at(x: Int, y: Int): FigurePart? {
        for ((part, list) in polygons) {
            var odd = false
            for (q in list) if (holds(q, x + 0.5, y + 0.5)) odd = !odd
            if (odd) return part
        }
        return null
    }

    private fun holds(q: IntArray, x: Double, y: Double): Boolean {
        var odd = false; var j = q.size - 2
        for (i in q.indices step 2) {
            if ((q[i + 1] > y) != (q[j + 1] > y) && x < (q[j] - q[i]) * (y - q[i + 1]) / (q[j + 1] - q[i + 1]).toDouble() + q[i]) odd = !odd
            j = i
        }
        return odd
    }

    companion object {
        /** The whole file, by sheet. */
        fun parse(text: String): Map<String, PartShapes> = Json.parseToJsonElement(text).jsonObject.mapValues { (_, e) -> of(e.jsonObject) }

        private fun of(e: JsonObject): PartShapes {
            val other = e["other"]?.jsonObject
            return PartShapes(FigurePart.entries.mapNotNull { p -> (if (p.body != null) e[p.key] else other?.get(p.key))?.let { p to polygons(it) } }.toMap())
        }
        private fun polygons(e: JsonElement) = e.jsonArray.map { q -> (q as JsonArray).let { a -> IntArray(a.size) { a[it].jsonPrimitive.int } } }
    }
}

/** APP-272: the idle frame of a sheet, pixel by pixel: [width] x [height], its feet at ([anchorX], [anchorY]); [solid] says which pixels are painted. */
class FigureMap(val width: Int, val height: Int, val anchorX: Int, val anchorY: Int, shapes: PartShapes, solid: (Int, Int) -> Boolean) {
    /** -1: empty; else the part's place in [FigurePart], or [NO_PART]. */
    private val px = ByteArray(width * height) { i -> val x = i % width; val y = i / width; if (!solid(x, y)) -1 else (shapes.at(x, y)?.ordinal ?: NO_PART).toByte() }
    val parts: Set<FigurePart> = shapes.polygons.keys

    fun solid(x: Int, y: Int) = x in 0 until width && y in 0 until height && px[y * width + x] >= 0
    fun part(x: Int, y: Int): FigurePart? = if (!solid(x, y)) null else FigurePart.entries.getOrNull(px[y * width + x].toInt())

    /** A square of [CELL] pixels with something of the figure that counts in it: the middle of that ([x], [y]), and its [parts]. */
    class Cell(val x: Double, val y: Double, val parts: Set<FigurePart>)
    /** The cells across, and each of them, null where nothing counts. */
    val across = (width + CELL - 1) / CELL
    val cells: List<Cell?> = List(across * ((height + CELL - 1) / CELL)) { i ->
        var n = 0; var sx = 0.0; var sy = 0.0; val on = LinkedHashSet<FigurePart>()
        for (y in i / across * CELL until (i / across + 1) * CELL) for (x in i % across * CELL until (i % across + 1) * CELL) part(x, y)?.let { on += it; n++; sx += x + 0.5; sy += y + 0.5 }
        if (n == 0) null else Cell(sx / n, sy / n, on)
    }

    companion object {
        const val CELL = 4
        private const val NO_PART = 100
    }
}

/** APP-272: a model's picture on the table: its [map], the inches a pixel takes ([perPx]), its [foot] and whether it is mirrored (it faces left). */
data class FigureAt(val map: FigureMap, val perPx: Double, val foot: V3, val mirrored: Boolean) {
    /** Where the frame's point ([x], [y]) is when the picture is turned with [right] to its right. */
    fun point(x: Double, y: Double, right: V3): V3 = foot + right * ((x - map.anchorX) * perPx * (if (mirrored) -1 else 1)) + TableCamera.UP * ((map.anchorY - y) * perPx)

    /** The pixel the middle of [eye]'s view is on; null when the picture is behind it. */
    fun middle(eye: EyeCamera): Pair<Int, Int>? {
        val f = eye.forward; val flat = hypot(f.x, f.z); if (flat < 1e-9) return null
        val n = V3(f.x / flat, 0.0, f.z / flat); val s = ((foot - eye.eye) dot n) / flat; if (s <= 0) return null
        val d = eye.eye + f * s - foot
        return floor(map.anchorX + (d dot eye.right) / perPx * (if (mirrored) -1 else 1)).toInt() to floor(map.anchorY - d.y / perPx).toInt()
    }

    /** What the middle of the view is on. */
    fun under(eye: EyeCamera): Under? = middle(eye)?.let { (x, y) -> if (map.solid(x, y)) Under(map.part(x, y)) else null }

    /**
     * The places in [FigureMap.cells] that [eye] sees of what counts: nothing stands in the way of the line to the middle of it. The rules decide whether the model is
     * seen at all: [view] is what they say. [over]: the cells whose obstacle the target looks over ([Sight.Showing.over]). The picture is taken as facing the eye, so
     * turning the view changes nothing.
     */
    fun seen(board: Board, eye: EyeCamera, view: Sight.View, over: Set<tc.engine.sim.Pos>): Set<Int> {
        if (view == Sight.View.NONE) return emptySet()
        val e = eye.eye; val d = foot - e; val len = hypot(d.x, d.z); val right = if (len < 1e-9) eye.right else V3(-d.z / len, 0.0, d.x / len)
        return map.cells.indices.filterTo(HashSet()) { i ->
            val c = map.cells[i] ?: return@filterTo false
            val p = point(c.x, c.y, right)
            Sight.blocker(board, e.x, e.z, e.y, p.x, p.z, p.y, base = eye.base, feet = eye.feet, without = over) < 0
        }
    }

    /** What is under the crosshair on a figure: its [part], or null for what does not count. */
    data class Under(val part: FigurePart?)
}

/** APP-272: which parts of a model's picture an eye sees: the [seen] cells of [at]. */
class SeenParts(val at: FigureAt, val seen: Set<Int>) {
    val parts: Set<FigurePart> = seen.flatMapTo(LinkedHashSet()) { at.map.cells[it]!!.parts }
    /** For each part seen, the outlines of what is seen of it, along the edges of the pixels: `[x, y, x, y ..]`; a hole has one of its own. */
    val outlines: Map<FigurePart, List<IntArray>> by lazy { FigurePart.entries.filter { it in parts }.associateWith { p -> outline { x, y -> at.map.part(x, y) == p && y / FigureMap.CELL * at.map.across + x / FigureMap.CELL in seen } } }

    private fun outline(on: (Int, Int) -> Boolean): List<IntArray> {
        val w = at.map.width + 1; val ways = HashMap<Int, ArrayDeque<Int>>()
        fun edge(x0: Int, y0: Int, x1: Int, y1: Int) { ways.getOrPut(y0 * w + x0) { ArrayDeque() } += y1 * w + x1 }
        for (y in 0 until at.map.height) for (x in 0 until at.map.width) if (on(x, y)) {
            if (!on(x, y - 1)) edge(x, y, x + 1, y)
            if (!on(x + 1, y)) edge(x + 1, y, x + 1, y + 1)
            if (!on(x, y + 1)) edge(x + 1, y + 1, x, y + 1)
            if (!on(x - 1, y)) edge(x, y + 1, x, y)
        }
        val out = ArrayList<IntArray>()
        while (ways.isNotEmpty()) {
            val start = ways.keys.first(); val ring = ArrayList<Int>(); var p = start
            do { ring += p; val next = ways.getValue(p); val q = next.removeLast(); if (next.isEmpty()) ways.remove(p); p = q } while (p != start)
            // the corners only
            val n = ring.size
            val corners = ring.filterIndexed { i, c -> val a = ring[(i + n - 1) % n]; val b = ring[(i + 1) % n]; b - c != c - a }
            out += IntArray(corners.size * 2) { i -> corners[i / 2].let { if (i % 2 == 0) it % w else it / w } }
        }
        return out
    }
}
