package tc.engine.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * SIM-69: one solid of an obstacle as it is drawn, in table inches (x along the columns, z along the rows, heights on the table's scale). [n] tells the parts of one [Look] apart;
 * their colours are the drawing's.
 */
sealed interface ObstaclePart {
    val n: Int
    /**
     * An upright slab from ([x0], [z0]) to ([x1], [z1]), [thick] across, with the heights [tops] at equal steps along its upper edge, standing on [y0]; a [deep] one is a beam that thick from
     * top to bottom, not below [y0]. [box]: drawn as a box, level on all sides.
     */
    class Slab(val x0: Double, val z0: Double, val x1: Double, val z1: Double, val thick: Double, val y0: Double, val tops: List<Double>, override val n: Int, val deep: Double? = null, val box: Boolean = false) : ObstaclePart
    /** An upright drum with a domed lid ([LandmarkShape.Round.DOME]). */
    class Drum(val x: Double, val z: Double, val r: Double, val y0: Double, val y1: Double, override val n: Int) : ObstaclePart
    /** A barrel [len] long from the middle of its foot at ([x], [y], [z]): upright, or lying in the direction ([ax], [az]). */
    class Barrel(val x: Double, val y: Double, val z: Double, val ax: Double, val az: Double, val len: Double, val r: Double, override val n: Int) : ObstaclePart { val upright get() = ax == 0.0 && az == 0.0 }
    /** A ruin's wall along z when [ns], else along x, from [from] to [to]: equal stretches of it with the level tops [tops]. */
    class Wall(val ns: Boolean, val mid: Double, val from: Double, val to: Double, val y0: Double, val tops: List<Double>, override val n: Int = 0) : ObstaclePart
    /** The trunk of a shattered tree over ([x], [z]), [tall] high: it leans toward [lean], its sides are turned by [turn], and each ends in a splinter as high as [tips] (of [tall]). */
    class Trunk(val x: Double, val z: Double, val y0: Double, val tall: Double, val lean: Double, val turn: Double, val tips: List<Double>, override val n: Int = 0) : ObstaclePart {
        companion object { /** How far its top leans out. */ const val LEAN = 0.13; /** Height, of the whole, and radius of its rings. */ val RINGS = listOf(0.0 to 0.34, 0.16 to 0.24, 0.76 to 0.18) }
    }
}

/** SIM-69: a piece that is one thing on several cells, such as a wrecked tank ([ObstacleShapes.wholes]); [quarter] quarters clockwise turn it onto the table. */
class WholeObstacle internal constructor(val feature: TerrainFeature, val look: Look, val cells: List<Pos>, val quarter: Int, val parts: List<ObstaclePart>)

/**
 * SIM-69 (Rulebook p.15, "Line of Sight"; Christian, 2026-12-28: one shape for the drawing and the rules): what the obstacles of a table look like, cell by cell. Two read it: [Sight], with all that asks
 * it, and the drawing (`TableMeshes`, `WholePiece`), so what is drawn and what blocks sight are one thing. Moving, climbing, contact (p.15) and the height of a piece (p.19) go by the cell as before.
 *
 * Whole cells still: what a model stands on ([Look.standable]: rubble, rocks, crate stacks, wrecks, ledges), whose top is ground to it, and the walls of a pillbox, as thick as their cells.
 * No peepholes: a barricade of planks or a fence is one slab for sight, its gaps closed. Drawn only: scatter (`Trim`, p.31) and a wheel that lies flat outside its piece's cells.
 */
class ObstacleShapes private constructor(private val b: Board) {
    /** The pieces drawn once over all their cells. */
    val wholes: List<WholeObstacle> = b.features.filter { TerrainPieces.StatueFigure.of(it.kind, it.name) == null }.flatMap { f ->
        f.cells.filter { it.up == 0 && b.obstacleAt(it) > 0 && b.lookAt(it) in WHOLE }.groupBy { b.lookAt(it) }.mapNotNull { (look, cells) -> whole(f, look, cells) }
    }
    private val size = b.width * b.height
    private val drawn = HashMap<Pos, List<ObstaclePart>>()
    private val on = arrayOfNulls<Cell>(size); private val decks = arrayOfNulls<Cell>(if (b.decks.isEmpty()) 0 else size)
    private val tops = DoubleArray(size) { -1.0 }

    /** What stands on the cell [p]; empty for what a model stands on. For a cell of a [wholes] piece a fragment of it, drawn where the whole one is not. */
    fun of(p: Pos): List<ObstaclePart> = drawn[p] ?: if (b.obstacleAt(p) == 0) emptyList() else Drawer(p, far(p)).draw(b.lookAt(p), b.obstacleAt(p).toDouble())

    /** What blocks sight in ground cell number [i], null where the cell is all there is; [deck] the same on the deck over it. */
    internal fun on(i: Int): Cell? = on[i]
    internal fun deck(i: Int): Cell? = if (decks.isEmpty()) null else decks[i]
    /** How high the shapes over ground cell number [i] reach; -1 for none. */
    internal fun top(i: Int): Double = tops[i]
    /** What blocks sight on [p] itself. */
    internal fun at(p: Pos): Cell? = (p.y * b.width + p.x).let { if (p.up == 0) on(it) else deck(it) }

    /** One solid that blocks sight; [at] is the obstacle's cell, and one that is [firm] is never looked over (a floor's edge). */
    internal class Block(val at: Pos, private val beam: SolidBeam?, private val round: Round?, val firm: Boolean = false) {
        val low = beam?.low ?: round!!.y0; val high = beam?.high ?: round!!.y1
        /** The first place of the segment inside it between [t0] and [t1], as a fraction of it; negative when there is none. */
        fun meets(clip: Clip, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, t0: Double, t1: Double): Double {
            if (beam != null) beam.clip(clip, ax, ay, az, bx, by, bz, GROW)
            else round!!.clip(clip, ax, ay, az, bx, by, bz)
            val lo = maxOf(clip.lo, t0)
            return if (clip.open && minOf(clip.hi, t1) - lo > Clip.EPS) lo else -1.0
        }
        /** How far its corners lie along (nx, ny), each to [seen]; nothing for a round one. */
        fun across(nx: Double, ny: Double, seen: (Double) -> Unit) { beam?.corners { x, z -> seen(x * nx + z * ny) } }
        /** Whether it stands over a part of the cell [p]. */
        fun over(p: Pos): Boolean = if (beam != null) reaches(p, beam.minX, beam.maxX, beam.minZ, beam.maxZ) else round!!.let { reaches(p, it.x - it.r, it.x + it.r, it.z - it.r, it.z + it.r) }
        private fun reaches(p: Pos, x0: Double, x1: Double, z0: Double, z1: Double) = x1 > p.x + 1e-9 && x0 < p.x + 1 - 1e-9 && z1 > p.y + 1e-9 && z0 < p.y + 1 - 1e-9
        companion object { /** Two blocks that touch leave no line between them. */ private const val GROW = 1e-6 }
    }
    /** An upright round solid; with [sides] a cut of a trunk instead, that many flat sides turned by [turn] and [r1] in radius at its top over ([x1], [z1]). */
    internal class Round(val x: Double, val z: Double, val r: Double, val y0: Double, val y1: Double, val x1: Double = x, val z1: Double = z, val r1: Double = r, private val sides: Int = 0, turn: Double = 0.0) {
        private val nx = DoubleArray(sides) { cos(2 * PI * (it + 0.5) / sides + turn) }; private val nz = DoubleArray(sides) { sin(2 * PI * (it + 0.5) / sides + turn) }; private val flat = if (sides > 0) cos(PI / sides) else 1.0
        fun clip(clip: Clip, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double) {
            clip.set(0.0, 1.0); clip.between(az, bz - az, y0, y1)
            if (sides == 0) { clip.round(ax - x, bx - ax, ay - z, by - ay, r); return }
            val k = 1 / (y1 - y0); val up = (az - y0) * k; val du = (bz - az) * k
            for (i in 0 until sides) clip.above((r + (r1 - r) * up) * flat - nx[i] * (ax - x - (x1 - x) * up) - nz[i] * (ay - z - (z1 - z) * up), (r1 - r) * du * flat - nx[i] * (bx - ax - (x1 - x) * du) - nz[i] * (by - ay - (z1 - z) * du))
        }
    }

    /** The blocks that reach over a cell; [line]: it is part of a line such as a wall or sandbags, whose width (p.19) is what is drawn of it. */
    internal class Cell(val blocks: List<Block>, val line: Boolean) {
        val top = blocks.maxOf { it.high }
        fun first(ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, t0: Double = 0.0, t1: Double = 1.0, counts: (Block) -> Boolean = { true }): Double {
            val clip = Clip(); var first = -1.0
            for (k in blocks) { if (!counts(k)) continue; val t = k.meets(clip, ax, ay, az, bx, by, bz, t0, t1); if (t >= 0 && (first < 0 || t < first)) first = t }
            return first
        }
        /** Whether some of it stands over or under ([x], [z]). */
        fun under(x: Double, z: Double): Boolean = first(x, z, 1e3, x + 1e-7, z, -1e3) >= 0
    }

    // SIM-48, SIM-70: a table made of twins is the same turned half way round, so what blocks sight on it must be too: what the numbers of a cell pick there they pick for its twin, turned
    private fun twin(p: Pos) = Pos(b.width - 1 - p.x, b.height - 1 - p.y, p.up)
    private val mirrored: Boolean = (0 until size).all { i -> val p = Pos(i % b.width, i / b.width); val q = twin(p); b.obstacleAt(p) == b.obstacleAt(q) && b.lookAt(p) == b.lookAt(q) && b.groundAt(p) == b.groundAt(q) } &&
        b.decks.all { (p, d) -> b.decks[twin(p)]?.let { it.h == d.h && it.ob == d.ob && it.look == d.look } == true }
    private fun far(p: Pos): Boolean = mirrored && twin(p).let { t -> p.y > t.y || p.y == t.y && p.x > t.x }

    init {
        val blocks = HashMap<Pos, ArrayList<Block>>()
        fun add(p: Pos, k: Block) { blocks.getOrPut(p) { ArrayList() } += k }
        val taken = wholes.flatMapTo(HashSet()) { it.cells }
        for (y in 0 until b.height) for (x in 0 until b.width) for (up in 0..(if (b.deckAt(x, y) == null) 0 else 1)) {
            val p = Pos(x, y, up); val ob = b.obstacleAt(p); val look = b.lookAt(p)
            if (ob == 0 || p in taken || look.standable) continue
            val parts = Drawer(p, far(p)).draw(look, ob.toDouble()); drawn[p] = parts
            if (cast(p)) continue
            for (k in if (look == Look.PLANKS || look == Look.FENCE) listOf(closed(p, look, ob.toDouble())) else parts) for (s in solids(p, k)) {
                add(p, s)
                // a slanting stretch of a curve reaches a little over the cells beside it
                if (k is ObstaclePart.Slab && k.x0 != k.x1 && k.z0 != k.z1 && look in CURVED) for (dy in -1..1) for (dx in -1..1) {
                    val q = p.step(dx, dy); if (q == p || !b.inBounds(q) || b.obstacleAt(q) > 0 || b.at(q) == Terrain.WALL) continue
                    if (s.over(q)) add(q, s)
                }
            }
        }
        for (w in wholes) if (!w.look.standable) for (k in w.parts) for (p in w.cells) for (s in solids(p, k)) if (s.over(p)) add(p, s)
        // the boards of a floor that rests on a wall run on to the wall's face (SCENARIOS-18)
        val deep = (1 - SolidParts.MASONRY_THICK) / 2
        for ((p, d) in b.decks) for ((dx, dy) in SIDES) if (b.decks[p.step(dx, dy)]?.h != d.h && SolidParts.rests(b, p, dx, dy)) {
            val w = p.flat.step(dx, dy); if (w !in drawn || cast(w)) continue
            val x = if (dx > 0) w.x.toDouble() else w.x + 1.0; val z = if (dy > 0) w.y.toDouble() else w.y + 1.0
            add(w, Block(w, if (dx != 0) SolidBeam(x, p.y + 0.5, x + dx * deep, p.y + 0.5, 1.0, d.low, d.low, d.h.toDouble(), d.h.toDouble()) else SolidBeam(p.x + 0.5, z, p.x + 0.5, z + dy * deep, 1.0, d.low, d.low, d.h.toDouble(), d.h.toDouble()), null, firm = true))
        }
        for ((p, l) in blocks) {
            val i = p.y * b.width + p.x; val c = Cell(l, p in drawn && lined(p))
            if (p.up == 0) { on[i] = c; tops[i] = c.top } else if (b.deckAt(p.x, p.y) != null) decks[i] = c
        }
    }
    private fun lined(p: Pos) = b.lookAt(p) in LINES && !(b.lookAt(p) == Look.STONE_WALL && graves(p))
    private fun graves(p: Pos) = b.featureAt(p)?.dress == Dress.GRAVES
    /** SCENARIOS-29: whether [p] is part of a pillbox, cast in one piece. */
    private fun cast(p: Pos) = b.featureAt(p)?.dress == Dress.PILLBOX

    /** A barricade or a fence for sight: as long as its cell, as thick as it is drawn, no gaps. */
    private fun closed(p: Pos, look: Look, oh: Double): ObstaclePart {
        val ns = b.runsNorthSouth(p); val g = b.groundAt(p).toDouble(); val turn = if (far(p)) -1 else 1; val x = p.x + 0.5; val z = p.y + 0.5
        val (k0, k1) = if (look == Look.PLANKS) -0.05 to 0.14 else -0.07 to 0.12; val mid = turn * (k0 + k1) / 2
        return if (ns) ObstaclePart.Slab(x + mid, z - 0.5, x + mid, z + 0.5, k1 - k0, g, listOf(g + oh, g + oh), 0) else ObstaclePart.Slab(x - 0.5, z + mid, x + 0.5, z + mid, k1 - k0, g, listOf(g + oh, g + oh), 0)
    }

    /** The solids of [k] for sight; round things a little thinner than the circle through their corners. */
    private fun solids(p: Pos, k: ObstaclePart): List<Block> {
        val out = ArrayList<Block>()
        fun beam(x0: Double, z0: Double, x1: Double, z1: Double, t: Double, f0: Double, f1: Double, t0: Double, t1: Double) { out += Block(p, SolidBeam(x0, z0, x1, z1, t, f0, f1, t0, t1), null) }
        fun round(x: Double, z: Double, r: Double, y0: Double, y1: Double) { out += Block(p, null, Round(x, z, r, y0, y1)) }
        when (k) {
            is ObstaclePart.Slab -> for (i in 0 until k.tops.size - 1) {
                val m = k.tops.size - 1
                fun x(j: Int) = k.x0 + (k.x1 - k.x0) * j / m
                fun z(j: Int) = k.z0 + (k.z1 - k.z0) * j / m
                fun foot(j: Int) = if (k.deep == null) k.y0 else maxOf(k.y0, k.tops[j] - k.deep)
                beam(x(i), z(i), x(i + 1), z(i + 1), k.thick, foot(i), foot(i + 1), k.tops[i], k.tops[i + 1])
            }
            is ObstaclePart.Drum -> { round(k.x, k.z, k.r * 0.95, k.y0, k.y1); round(k.x, k.z, k.r / 2, k.y1, k.y1 + k.r * LandmarkShape.Round.DOME / 2) }
            is ObstaclePart.Barrel -> if (k.upright) { round(k.x, k.z, k.r * 0.88, k.y, k.y + k.len); round(k.x, k.z, k.r * 0.97, k.y + k.len * 0.2, k.y + k.len * 0.8) }
                else (k.r * 0.8).let { r -> beam(k.x, k.z, k.x + k.ax * k.len, k.z + k.az * k.len, 2 * r, k.y - r, k.y - r, k.y + r, k.y + r) }
            is ObstaclePart.Wall -> {
                val each = (k.to - k.from) / k.tops.size; var i = 0
                while (i < k.tops.size) {
                    var j = i + 1; while (j < k.tops.size && k.tops[j] == k.tops[i]) j++
                    val s0 = k.from + i * each; val s1 = k.from + j * each; val top = k.tops[i]
                    if (k.ns) beam(k.mid, s0, k.mid, s1, SolidParts.MASONRY_THICK, k.y0, k.y0, top, top) else beam(s0, k.mid, s1, k.mid, SolidParts.MASONRY_THICK, k.y0, k.y0, top, top)
                    i = j
                }
            }
            is ObstaclePart.Trunk -> {
                val rings = ObstaclePart.Trunk.RINGS; val lean = ObstaclePart.Trunk.LEAN
                fun x(y: Double) = k.x + lean * y * cos(k.lean)
                fun z(y: Double) = k.z + lean * y * sin(k.lean)
                fun cut(y0: Double, r0: Double, y1: Double, r1: Double) { out += Block(p, null, Round(x(y0), z(y0), r0, k.y0 + k.tall * y0, k.y0 + k.tall * y1, x(y1), z(y1), r1, k.tips.size, k.turn)) }
                for (i in 0 until rings.size - 1) cut(rings[i].first, rings[i].second, rings[i + 1].first, rings[i + 1].second)
                // its splinters: as wide as the trunk half way up to their tips
                rings.last().let { (y, r) -> cut(y, r, y + (k.tips.average() - y) * 0.6, r * 0.8) }
            }
        }
        return out
    }

    // ---------- the walls ----------

    private fun mate(p: Pos, dx: Int, dy: Int): Boolean = b.lineGoesOn(p, dx, dy)
    /** SCENARIOS-18: whether the wall cell [p] holds a lintel on some side: it then stands whole, with no steps down toward the opening. */
    fun holdsLintel(p: Pos): Boolean = SIDES.any { (dx, dy) -> b.opening(p, dx, dy).isNotEmpty() }

    /**
     * APP-234: whether the wall on cell [p] has a broken top; every other cell of a wall has a level one. Broken cells come in stretches of one to
     * three along the wall, only where it [mayBreak]. At a loose end the wall is broken as far as its steps down.
     */
    fun brokenTop(p: Pos): Boolean {
        if (!mayBreak(p)) return false
        val ns = mate(p, 0, -1) || mate(p, 0, 1); val far = far(p)
        // where the halves of a mirrored table meet a stretch would run into its twin
        if ((if (ns) listOf(p.step(0, -1), p.step(0, 1)) else listOf(p.step(-1, 0), p.step(1, 0))).any { b.inBounds(it) && far(it) != far }) return false
        val q = if (far) twin(p) else p
        fun hash(a: Pos, salt: Int) = cellHash(a.x, a.y, salt)
        // the line is cut into lengths of four cells, the first of each always whole, so no stretch runs into the next
        val line = if (ns) Pos(q.x, 0) else Pos(0, q.y); val at = (if (ns) q.y else q.x) + (hash(line, if (ns) 21 else 22) * 3.99).toInt()
        val cut = if (ns) Pos(q.x, at / 4) else Pos(at / 4, q.y); val salt = if (ns) 23 else 26
        if (hash(cut, salt) > BROKEN) return false
        val long = 1 + (hash(cut, salt + 1) * 2.99).toInt(); val from = 1 + (hash(cut, salt + 2) * (3.99 - long)).toInt()
        return at % 4 in from until from + long
    }

    /** APP-234: a cell of a wall that can have a [brokenTop]: not a corner, a wall of one cell, the sill of a window or the end that holds a lintel. */
    fun mayBreak(p: Pos): Boolean {
        if (!b.inBounds(p) || b.obstacleAt(p) == 0 || b.lookAt(p).let { it != Look.MASONRY && it != Look.STONE_WALL } || cast(p)) return false
        val ns = mate(p, 0, -1) || mate(p, 0, 1); val ew = mate(p, -1, 0) || mate(p, 1, 0)
        if (ns == ew || holdsLintel(p)) return false
        // the sill of a window: the cells beyond both ends of its row are higher
        val h = b.heightAt(p)
        fun higherBeyond(side: Int): Boolean {
            val dx = if (ns) 0 else side; val dy = if (ns) side else 0; var q = p
            while (mate(q, dx, dy)) { q = q.step(dx, dy); if (b.heightAt(q) != h) return b.heightAt(q) > h }
            return false
        }
        return !(higherBeyond(-1) && higherBeyond(1))
    }

    /** Draws what stands on the cell [p]: `a` runs along x and `c` along z, both from the middle of the cell; on the [far] half of a mirrored table all of it is turned half way round. */
    private inner class Drawer(val p: Pos, val far: Boolean) {
        private val s = if (far) -1 else 1; private val from = if (far) twin(p) else p
        private val x = p.x + 0.5; private val z = p.y + 0.5; private val g = b.groundAt(p).toDouble()
        private val out = ArrayList<ObstaclePart>()
        private fun hash(salt: Int) = cellHash(from.x, from.y, salt)
        private fun on(dx: Int, dy: Int) = mate(p, s * dx, s * dy)
        private val n = on(0, -1); private val south = on(0, 1); private val w = on(-1, 0); private val e = on(1, 0)
        private val ns = b.runsNorthSouth(p); private val j = hash(2)

        private fun bar(a0: Double, c0: Double, a1: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, n: Int = 0, deep: Double? = null) { out += ObstaclePart.Slab(x + s * a0, z + s * c0, x + s * a1, z + s * c1, t, y0, tops, n, deep) }
        /** A slab along z when [north], else along x, [mid] beside the middle of the cell. */
        private fun slab(north: Boolean, s0: Double, s1: Double, mid: Double, t: Double, y0: Double, tops: List<Double>, n: Int = 0) = if (north) bar(mid, s0, mid, s1, t, y0, tops, n) else bar(s0, mid, s1, mid, t, y0, tops, n)
        /** A box whose top slopes down to [k] of its height. */
        private fun tilted(a0: Double, a1: Double, c0: Double, c1: Double, y0: Double, y1: Double, k: Double, n: Int = 0) = slab(false, a0, a1, (c0 + c1) / 2, c1 - c0, y0, listOf(y1, y0 + (y1 - y0) * k), n)
        private fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, n: Int) { val c = z + s * (c0 + c1) / 2; out += ObstaclePart.Slab(minOf(x + s * a0, x + s * a1), c, maxOf(x + s * a0, x + s * a1), c, c1 - c0, y0, listOf(y1, y1), n, box = true) }
        private fun drum(a: Double, c: Double, r: Double, y0: Double, y1: Double, n: Int) { out += ObstaclePart.Drum(x + s * a, z + s * c, r, y0, y1, n) }
        private fun barrel(a: Double, y: Double, c: Double, da: Double, dc: Double, len: Double, r: Double, n: Int) { out += ObstaclePart.Barrel(x + s * a, y, z + s * c, s * da, s * dc, len, r, n) }

        fun draw(look: Look, oh: Double): List<ObstaclePart> {
            when (look) {
                Look.BARREL -> {
                    // one barrel to an inch of height, each one on another a little askew; beside some a small one, or one on its side
                    val count = maxOf(1, oh.toInt()); val each = oh / count
                    for (i in 0 until count) (0.035 * (i % 2)).let { barrel(-0.12 + it, g + i * each, -0.12 - it, 0.0, 0.0, each, 0.33, i % 2) }
                    if (j > 0.83) barrel(0.25, g, 0.25, 0.0, 0.0, 0.5, 0.18, 2)
                    else if (j > 0.66) sqrt(0.5).let { d -> barrel(0.25 - 0.17 * d, g + 0.16, 0.25 + 0.17 * d, d, -d, 0.34, 0.16, 3) }
                }
                Look.CRATES -> { tilted(-0.44, 0.12, -0.4, 0.16, g, g + oh * 0.55, 0.8, 0); tilted(-0.1, 0.44, -0.08, 0.44, g, g + oh, 0.88, 1) }          // lids askew: crossed, not stood on
                Look.HEDGE -> run(THIN, 0.18, oh)
                Look.SANDBAGS -> squared(THIN, oh, oh.coerceAtMost(1.0) * 0.33, 0.3, 1)
                Look.STONE_WALL -> if (graves(p)) headstone(oh, hash(3)) else squared(THIN, oh, oh * 0.1, 0.22, if (j > 0.5) 2 else 1, 0.1)
                Look.MASONRY -> RuinKind.at(b, p).let { if (it != null) ruined(oh, it) else masonry(oh) }
                Look.BUNKS -> {
                    // a wooden bunk frame: two posts at each end and a sagging, tilted board, so nothing on it reads as a floor
                    for (k in listOf(0.12, 0.78)) slab(ns, k - 0.5, k - 0.4, -0.3, 0.1, g, listOf(g + oh, g + oh * 0.9), 0)
                    tilted(-0.45, 0.45, -0.1, 0.4, g + oh * 0.3, g + oh * 0.8, 0.45, 1)
                }
                // charred timbers lying across each other at a slant
                Look.BEAMS -> { slab(ns, -0.5, 0.5, -0.15, 0.22, g, listOf(g + oh * 0.55, g + oh), 0); slab(!ns, -0.4, 0.4, 0.2, 0.2, g, listOf(g + oh * 0.7, g + oh * 0.45), 1) }
                Look.CART -> {
                    // a cart on its side: the bed as an upright slab with a broken top, a wheel lying flat in front of it (tilted)
                    slab(ns, -0.5, 0.5, 0.15, 0.25, g, listOf(g + oh * 0.8, g + oh, g + oh * 0.85), 0)
                    if (j > 0.4) drum(-0.18, -0.18, 0.28, g, g + 0.1, 1) else tilted(-0.4, -0.05, -0.4, -0.1, g, g + oh * 0.5, 0.6, 2)
                }
                // olive ammunition boxes, one on another, their lids askew
                Look.AMMO -> { tilted(-0.4, 0.3, -0.3, 0.05, g, g + oh * 0.55, 0.75, 0); tilted(-0.3, 0.38, 0.08, 0.4, g, g + oh, 0.8, 1) }
                // brass shell cases, two upright (domed noses up to the full height), one on its side
                Look.SHELLS -> { drum(-0.2, -0.15, 0.12, g, g + oh - 0.048, 0); drum(0.05, -0.22, 0.1, g, g + oh * 0.8, 1); slab(ns, -0.2, 0.3, 0.25, 0.18, g, listOf(g + 0.22, g + 0.16), 2) }
                // a fragment of a wreck on a bare cell (a placed piece is one thing, [wholes]): torn plates leaning on each other
                Look.TANK, Look.TRUCK, Look.GUN, Look.WAGON, Look.BOILER -> { tilted(-0.4, 0.1, -0.35, 0.3, g, g + oh, 0.6, 0); tilted(-0.05, 0.42, -0.1, 0.4, g, g + oh * 0.6, 0.5, 1) }
                Look.PILLAR -> tilted(-0.28, 0.28, -0.28, 0.28, g, g + oh, 0.85)      // snapped off at a slant
                Look.TRUNK -> if (b.setting != Setting.PLAIN) shattered(oh) else {
                    // the trunk, split at the top into splinters of uneven length, on the stubs of its roots
                    drum(0.0, 0.0, 0.3, g, g + oh * 0.55, 0); drum(0.02, -0.02, 0.24, g + oh * 0.5, g + oh * 0.74, 1)
                    slab(ns, -0.2, 0.12, -0.06, 0.14, g + oh * 0.6, listOf(g + oh, g + oh * 0.8), 2)
                    slab(!ns, -0.18, 0.2, 0.08, 0.1, g + oh * 0.6, listOf(g + oh * 0.76, g + oh * (0.84 + 0.1 * j)), 3)
                    for ((da, dc) in listOf(-1 to -1, 1 to 1, if (j > 0.5) 1 to -1 else -1 to 1)) bar(da * 0.12, dc * 0.12, da * 0.4, dc * 0.4, 0.14, g, listOf(g + 0.42, g + 0.06), 4)
                    if (j > 0.35) bar(0.0, 0.0, if (hash(5) > 0.5) 0.46 else -0.46, 0.2, 0.1, g + oh * 0.4, listOf(g + oh * 0.5, g + oh * 0.66), 0, 0.12)
                }
                Look.TANK_TRAP -> {
                    // three girders bolted across each other, each with one end on the ground
                    bar(-0.38, -0.38, 0.38, 0.38, 0.13, g, listOf(g + 0.13, g + oh), 0, 0.13)
                    bar(-0.38, 0.38, 0.38, -0.38, 0.13, g, listOf(g + oh * 0.94, g + 0.13), 1, 0.13)
                    bar(-0.42, 0.04, 0.42, -0.04, 0.12, g, listOf(g + oh * 0.72, g + oh * 0.36), 2, 0.12)
                }
                Look.PLANKS -> {
                    // four upright boards of uneven length, sawn at a slant, on a cross rail
                    for (i in 0 until 4) {
                        val h = if (i == (j * 4).toInt().coerceAtMost(3)) oh else oh * (0.78 + 0.18 * hash(10 + i))
                        slab(ns, i * 0.25 - 0.48, i * 0.25 - 0.27, 0.0, 0.1, g, listOf(g + h, g + h * 0.92), i % 2)
                    }
                    slab(ns, -0.5, 0.5, 0.1, 0.08, g + oh * 0.38, listOf(g + oh * 0.45, g + oh * 0.65), 2)
                }
                Look.FENCE -> {
                    // two posts and two rails; a rail of some cells has dropped at one end
                    for (k in listOf(0.1, 0.6)) slab(ns, k - 0.5, k - 0.36, 0.0, 0.14, g, listOf(g + oh, g + oh * 0.86), 0)
                    // sloping all along, and deeper than it drops, so its underside stays below its top
                    fun rail(y: Double, drop: Double) = slab(ns, -0.5, 0.5, 0.09, 0.06, g + oh * (y - drop - 0.1), listOf(g + oh * y, g + oh * (y - drop)), 1)
                    rail(0.82, if (j > 0.6) 0.35 else 0.15); rail(0.42, 0.15)
                }
                Look.NONE, Look.ROCKS, Look.DEBRIS, Look.CRATE_STACK, Look.WRECK, Look.LEDGE -> {}          // stood on: the whole cell
            }
            return out
        }

        /**
         * SCENARIOS-3: a hedge, as a slab [t] thick (thinner than its cell) with a broken top: it dips by about [dip] of its height and
         * falls away at a loose end. Where the line turns, an arm goes from the middle of the cell to each side it goes on to.
         * APP-201: and a slanting one to each corner where it goes on in the cell beyond that corner only (a curve).
         */
        private fun run(t: Double, dip: Double, oh: Double) {
            val low = g + oh * (1 - dip); val end = g + oh * (1 - 2 * dip); val mid = g + oh * (1 - dip * (1.1 + 0.3 * j)); val rest = g + oh * (1 - dip * 0.3 * j); val corners = corners()
            fun arm(north: Boolean, from: Double, to: Double, loose0: Boolean, loose1: Boolean) = slab(north, from, to, 0.0, t, g, listOf(if (loose0) end else low, g + oh, mid, rest, if (loose1) end else low))
            if ((n || south) && (w || e)) {
                if (n) arm(true, -0.5, t / 2, false, false)
                if (south) arm(true, -t / 2, 0.5, false, false)
                if (w) arm(false, -0.5, t / 2, false, false)
                if (e) arm(false, -t / 2, 0.5, false, false)
            } else if (corners.isEmpty() || n || south || w || e) { if (ns) arm(true, -0.5, 0.5, !n, !south) else arm(false, -0.5, 0.5, !w, !e) }
            // the end of a curve reaches back across its cell, any other arm just past the middle
            val alone = corners.size == 1 && !(n || south || w || e); val back = if (alone) 0.3 else t / 4
            for ((dx, dy) in corners) bar(-dx * back, -dy * back, dx * 0.5, dy * 0.5, t, g, listOf(if (alone) end else rest, g + oh, mid, low))
        }
        private fun corners() = b.cornersJoined(p).map { (dx, dy) -> s * dx to s * dy }.let { if (far) it.reversed() else it }

        /**
         * APP-234: a wall or sandbags, [t] thick, squared: its top is level from edge to edge, so a line of one height has one straight top and cells of
         * different heights meet in an upright step. A loose end comes down in [steps] steps [step] high and [wide] long. A [brokenTop] cell dips, by about
         * [dip] of its height at most, between edges level with its whole neighbours'. Turns and curves as in [run].
         */
        private fun squared(t: Double, oh: Double, step: Double, wide: Double, steps: Int, dip: Double = 0.0) {
            val top = g + oh; val corners = corners()
            fun level(north: Boolean, from: Double, to: Double, h: Double) = slab(north, from, to, 0.0, t, g, listOf(h, h))
            // `count` steps down at the loose end `at`, whose wall lies toward `into` (1 or -1)
            fun stairs(north: Boolean, at: Double, into: Int, count: Int) {
                for (k in 0 until count) (at + into * k * wide).let { level(north, minOf(it, it + into * wide), maxOf(it, it + into * wide), top - (count - k) * step) }
            }
            fun slope(from: Double, to: Double, tops: List<Double>) = slab(ns, from, to, 0.0, t, g, tops)
            // from `from` to `to` along the line; `steps0` and `steps1` steps down at its ends
            fun arm(north: Boolean, from: Double, to: Double, steps0: Int = 0, steps1: Int = 0) {
                stairs(north, from, 1, steps0); stairs(north, to, -1, steps1); level(north, from + steps0 * wide, to - steps1 * wide, top)
            }
            if ((n || south) && (w || e)) {
                arm(true, if (n) -0.5 else -t / 2, if (south) 0.5 else t / 2)
                if (w) arm(false, -0.5, -t / 2)
                if (e) arm(false, t / 2, 0.5)
            } else if (brokenTop(p)) {
                val (q0, q1) = if (ns) p.step(0, -s) to p.step(0, s) else p.step(-s, 0) to p.step(s, 0)
                val loose0 = !(if (ns) n else w); val loose1 = !(if (ns) south else e); val ends = steps * wide
                fun edge(q: Pos) = if (brokenTop(q) && b.heightAt(q) == b.heightAt(p)) top - oh * dip * 0.6 else top
                val deep = top - oh * dip * (0.7 + 0.3 * j)
                if (loose0) { stairs(ns, -0.5, 1, steps); slope(-0.5 + ends, 0.5, listOf(top, deep, edge(q1))) }
                else if (loose1) { stairs(ns, 0.5, -1, steps); slope(-0.5, 0.5 - ends, listOf(edge(q0), deep, top)) }
                else slope(-0.5, 0.5, listOf(edge(q0)) + listOf(top, deep, top - oh * dip * 0.3 * j).let { if (hash(9) > 0.5) it else it.reversed() } + edge(q1))
            } else if (corners.isEmpty() || n || south || w || e) {
                // toward a curve the arm ends just past the middle, where the slanting one takes over
                fun curve(side: Int) = corners.any { (dx, dy) -> (if (ns) dy else dx) == side }
                fun end(joined: Boolean, side: Int) = if (joined || curve(side) || b.opening(p, if (ns) 0 else s * side, if (ns) s * side else 0).isNotEmpty()) 0 else steps
                val before = if (ns) n else w; val after = if (ns) south else e
                val lo = if (!before && curve(-1)) -t / 2 else -0.5; val hi = if (!after && curve(1)) t / 2 else 0.5
                arm(ns, lo, hi, end(before, -1), end(after, 1))
            }
            val alone = corners.size == 1 && !(n || south || w || e)
            for ((dx, dy) in corners) {
                fun part(k0: Double, k1: Double, h: Double) = bar(dx * k0, dy * k0, dx * k1, dy * k1, t, g, listOf(h, h))
                if (alone) { part(-0.3, -0.05, top - step); part(-0.05, 0.5, top) } else part(-t / 4, 0.5, top)
            }
        }

        /** SCENARIOS-6: a masonry wall: stones fallen from its broken top (1) and a buttress (2) on some cells. */
        private fun masonry(oh: Double) {
            val t = SolidParts.MASONRY_THICK; squared(t, oh, oh * 0.09, 0.22, if (j > 0.5) 2 else 1, 0.12)
            if (cast(p) || (n || south) && (w || e)) return                     // a corner: the two arms are enough
            if (j < 0.55) (if (hash(8) > 0.5) 1.0 else -1.0).let { slab(ns, 0.4 * j - 0.38, 0.4 * j - 0.08, it * (t / 2 + 0.1), 0.18, g, listOf(g + 0.24, g + 0.08), 1) }
            if (j > 0.72) (if (hash(7) > 0.5) 1.0 else -1.0).let { slab(ns, -0.16, 0.16, it * (t / 2 + 0.09), 0.18, g, listOf(g + oh * 0.75, g + oh * 0.55), 2) }
        }

        /** SCENARIOS-29: a wall of a ruin as its builders made it and the shells left it: a skyline in courses, tallest at its corners; piers (1, 2) up some of them. */
        private fun ruined(oh: Double, r: RuinKind) {
            val half = SolidParts.MASONRY_THICK / 2; val corner = (n || south) && (w || e); val whole = holdsLintel(p); val tall = oh > 1.0; val paved = b.setting.paved
            val ns = if (n || south) true else if (w || e) false else ns
            // SCENARIOS-33, SIM-70: no wall stands over the height the rules give, so a model seen over it shows over it; on a real place's many houses a little under
            /** The wall's top [at] inches along the line. */
            fun top(ns: Boolean, at: Double): Double {
                val line = if (ns) from.x else from.y + 100; val a0 = if (ns) from.y else from.x
                var d = r.skyline(oh, line, a0 + 0.5 + at) - (if (paved && tall) r.course else 0.0)
                if (corner && tall) d = maxOf(d, 0.0) + r.course; if (whole) d = maxOf(d, 0.05)
                // it comes down in steps to a loose end, never so low that it looks like a way through
                val before = if (ns) n else w; val after = if (ns) south else e
                if (tall && !corner && !whole) { val loose = minOf(if (before) 9.0 else at + 0.5, if (after) 9.0 else 0.5 - at); if (loose < 0.75) d = minOf(d, 0.0) - oh * 0.2 * (1 - loose / 0.75) }
                return g + oh + minOf(d, if (paved) -0.03 else 0.0)
            }
            fun arm(ns: Boolean, k0: Double, k1: Double) {
                val steps = maxOf(1, ((k1 - k0) * 4 + 0.5).toInt()); val each = (k1 - k0) / steps; val h = List(steps) { top(ns, k0 + (it + 0.5) * each) }; val at = if (ns) z else x
                out += if (far) ObstaclePart.Wall(ns, if (ns) x else z, at - k1, at - k0, g, h.reversed()) else ObstaclePart.Wall(ns, if (ns) x else z, at + k0, at + k1, g, h)
            }
            if (corner) {
                arm(true, if (n) -0.5 else -half, if (south) 0.5 else half)
                if (w) arm(false, -0.5, -half); if (e) arm(false, half, 0.5)
            } else arm(ns, -0.5, 0.5)
            // piers up the wall; a church's step back toward the top
            if (tall && !corner && r.piers && (if (ns) from.y else from.x) % 3 == 0 && (if (ns) n && south else w && e)) for (o in listOf(-1.0, 1.0)) {
                slab(ns, -0.18, 0.18, o * (half + 0.06), 0.12, g, listOf(g + oh * 0.8, g + oh * 0.74), 1); slab(ns, -0.2, 0.2, o * (half + 0.09), 0.18, g, listOf(g + oh * 0.36, g + oh * 0.3), 2)
            }
        }

        /** SCENARIOS-31: a grave as high as the Cover it gives, facing west and east: a round-topped stone, a cross or a stone broken by splinters ([kind], 0 to 1), its slab and earth before it. */
        private fun headstone(oh: Double, kind: Double) {
            box(-0.44, -0.16, g, g + 0.14, -0.42, 0.42, 1)
            if (kind < 0.4) slab(true, -0.36, 0.36, -0.3, 0.16, g, listOf(oh * 0.8, oh * 0.95, oh, oh * 0.95, oh * 0.8).map { g + it }, 0)
            else if (kind < 0.75) { slab(true, -0.1, 0.1, -0.3, 0.16, g, listOf(g + oh, g + oh), 0); box(-0.375, -0.225, g + oh * 0.58, g + oh * 0.76, -0.34, 0.34, 0) }
            else slab(true, -0.36, 0.36, -0.3, 0.16, g, listOf(oh * 0.86, oh, oh * 0.6, oh * 0.68, oh * 0.42).map { g + it }, 1)
            box(-0.12, 0.44, g, g + 0.09, -0.3, 0.3, 1)
        }

        /** SCENARIOS-29: a tree the shells left: a trunk that leans and tapers, torn off in long splinters, its roots (1) in the ground and a stub or two of its boughs (2). */
        private fun shattered(oh: Double) {
            val la = 6.28 * hash(160); val turn = 6.28 * hash(161); val lean = ObstaclePart.Trunk.LEAN; val half = if (far) PI else 0.0
            out += ObstaclePart.Trunk(x, z, g, oh, la + half, turn + half, List(6) { i -> 0.8 + 0.2 * (if (i == (hash(162) * 6.9).toInt()) 1.0 else hash(163 + i) * 0.8) })
            for (i in 0..3) { val m = turn + i * 1.57 + hash(170 + i); bar(0.2 * cos(m), 0.2 * sin(m), 0.48 * cos(m), 0.48 * sin(m), 0.13, g, listOf(g + 0.3, g + 0.04), 1) }
            for (i in 0..1) if (hash(174 + i) > 0.35) {
                val m = turn + 2.0 + i * 2.6; val y = g + oh * (0.42 + 0.2 * i); val k = lean * (0.42 + 0.2 * i); val a = k * cos(la); val c = k * sin(la)
                // a bough ends over its own cell, not in what stands beside the trunk
                fun room(way: Double, off: Double) = if (abs(way) < 1e-6) 1.0 else (0.44 - off * (if (way > 0) 1 else -1)) / abs(way)
                val far = minOf(0.55, room(cos(m), a), room(sin(m), c))
                bar(a + 0.12 * cos(m), c + 0.12 * sin(m), a + far * cos(m), c + far * sin(m), 0.09, g, listOf(y, y + 0.32), 2, 0.1)
            }
        }
    }

    // ---------- the pieces that are one thing on several cells (APP-201) ----------

    private fun whole(f: TerrainFeature, look: Look, cells: List<Pos>): WholeObstacle? {
        val g = b.groundAt(cells.first()).toDouble(); val oh = cells.maxOf { b.obstacleAt(it) }.toDouble()
        // the way it was turned; a piece whose cells lie another way (one of a table saved before pieces had a turn) is turned on until it lies along them
        val m = (0..3).map { Maker(cells, (f.turn + it).mod(4), g) }.firstOrNull { it.fits(look) } ?: return null
        when (look) {
            Look.BEAMS -> m.beams(oh); Look.WAGON -> m.brokenWagon(oh); Look.BOILER -> m.boiler(oh); Look.CART -> m.cart(oh); Look.WRECK -> m.wreck(oh); Look.TANK -> m.tank(oh); Look.TRUCK -> m.transport(oh)
            else -> if (f.dress == Dress.GUN_PIT) m.fieldGun(oh) else m.gun(oh)
        }
        return WholeObstacle(f, look, cells, m.q, m.parts)
    }

    /** The drawing board of a piece: `a` runs along it from its back to its front and `c` across it, both from its middle, and [q] quarters clockwise turn that onto the table. Heights count from [y]. */
    private class Maker(cells: List<Pos>, val q: Int, val y: Double) {
        private val x0 = cells.minOf { it.x }; private val x1 = cells.maxOf { it.x } + 1; private val z0 = cells.minOf { it.y }; private val z1 = cells.maxOf { it.y } + 1
        private val cx = (x0 + x1) / 2.0; private val cz = (z0 + z1) / 2.0
        val len = (if (q % 2 == 0) x1 - x0 else z1 - z0) / 2.0; val wid = (if (q % 2 == 0) z1 - z0 else x1 - x0) / 2.0
        val parts = ArrayList<ObstaclePart>()
        private val own: List<Pair<Double, Double>> = cells.map { p -> val x = p.x + 0.5 - cx; val z = p.y + 0.5 - cz; when (q) { 0 -> x to z; 1 -> z to -x; 2 -> -x to -z; else -> -z to x } }
        private fun x(a: Double, c: Double) = cx + when (q) { 0 -> a; 1 -> -c; 2 -> -a; else -> c }
        private fun z(a: Double, c: Double) = cz + when (q) { 0 -> c; 1 -> a; 2 -> -c; else -> -a }

        private fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, n: Int) {
            val xa = x(a0, c0); val xb = x(a1, c1); val za = z(a0, c0); val zb = z(a1, c1)
            parts += ObstaclePart.Slab(minOf(xa, xb), (za + zb) / 2, maxOf(xa, xb), (za + zb) / 2, abs(zb - za), y + y0, listOf(y + y1, y + y1), n, box = true)
        }
        private fun beam(a0: Double, c0: Double, a1: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, n: Int, deep: Double? = null) { parts += ObstaclePart.Slab(x(a0, c0), z(a0, c0), x(a1, c1), z(a1, c1), t, y + y0, tops.map { y + it }, n, deep) }
        private fun slope(a0: Double, a1: Double, c: Double, t: Double, y0: Double, tops: List<Double>, n: Int, deep: Double? = null) = beam(a0, c, a1, c, t, y0, tops, n, deep)
        private fun across(a: Double, c0: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, n: Int) = beam(a, c0, a, c1, t, y0, tops, n)
        private fun drum(a: Double, c: Double, r: Double, y0: Double, y1: Double, n: Int) { parts += ObstaclePart.Drum(x(a, c), z(a, c), r, y + y0, y + y1, n) }
        /** A wheel on edge, [r] in radius about ([a], [y]), its faces at [c0] and [c1] across the piece. */
        private fun wheel(a: Double, y: Double, r: Double, c0: Double, c1: Double, n: Int) {
            box(a - r, a + r, y - r * 0.45, y + r * 0.45, c0, c1, n); box(a - r * 0.45, a + r * 0.45, y - r, y + r, c0, c1, n); box(a - r * 0.75, a + r * 0.75, y - r * 0.75, y + r * 0.75, c0, c1, n)
        }

        /** Whether the cells lie as the drawing of [look] does. */
        fun fits(look: Look): Boolean = when (look) {
            Look.TANK, Look.TRUCK, Look.GUN, Look.BOILER -> len >= wid
            Look.WAGON -> len > wid && wid == 2.0
            Look.CART -> wid == 0.5 && len >= 1 && own.size == (2 * len).toInt()
            // four cells in a row and two beside its middle
            Look.BEAMS -> len == 2.0 && wid == 1.0 && own.size == 6 && own.count { it.second > 0 } == 4 && own.all { (a, c) -> c > 0 || abs(a) < 1 }
            // a whole row, and one beside it that stops short of the front
            else -> wid == 1.0 && len > wid && own.count { it.second < 0 } == (2 * len).toInt() &&
                own.filter { it.second > 0 }.map { it.first }.let { r -> r.isNotEmpty() && r.min() == 0.5 - len && r.size < 2 * len && r.max() - r.min() == r.size - 1.0 }
        }

        /** SCENARIOS-20: a wagon on its side, broken in two: its roof to one side, the frame and the wheels to the other. */
        fun brokenWagon(oh: Double) {
            val red = 0; val dark = 1; val rust = 2
            for (s in listOf(-1.0, 1.0)) {
                val k = if (s < 0) 0.0 else 0.12                                                                 // one half lies a little askew
                box(s * 1.1, s * (len - 0.05), 0.0, oh, -1.25 + k, wid - 0.15 - k, red)
                box(s * 1.02, s * 1.1, 0.25, oh - 0.3, -1.0 + k, wid - 0.4 - k, 3)                       // the dark inside
                slope(s * 1.1, s * 1.9, wid - 0.1 - k, 0.12, 0.0, listOf(oh * 0.35, oh * 0.9), 4)        // the roof, torn at the break
                box(s * 1.8, s * (len - 0.05), 0.0, oh * 0.97, wid - 0.15 - k, wid - 0.03 - k, 4)
                box(s * 1.2, s * (len - 0.1), 0.35, oh - 0.35, -1.5 + k, -1.25 + k, dark)                       // the frame
                for (y in listOf(0.6, oh - 0.6)) wheel(s * (len - 1.0), y, 0.42, -1.85 + k, -1.5 + k, rust)
                for (a in listOf(1.7, 2.6, 3.5)) box(s * (a - 0.05), s * (a + 0.05), 0.0, oh + 0.0, -1.29 + k, wid - 0.02 - k, dark)
            }
        }

        /** SCENARIOS-20: a boiler torn from its bed: the barrel in hoops, the firebox at its back, a stub of pipe. */
        fun boiler(oh: Double) {
            val iron = 0; val rust = 1
            box(-len + 0.7, len - 0.2, oh * 0.08, oh * 0.92, -0.5, 0.5, iron); box(-len + 0.7, len - 0.2, oh * 0.24, oh * 0.76, -0.85, 0.85, iron); box(-len + 0.7, len - 0.2, oh * 0.15, oh * 0.85, -0.7, 0.7, iron)
            for (a in listOf(-len + 1.1, 0.35, len - 0.45)) { box(a - 0.07, a + 0.07, oh * 0.06, oh * 0.95, -0.54, 0.54, rust); box(a - 0.07, a + 0.07, oh * 0.22, oh * 0.78, -0.9, 0.9, rust) }
            box(-len + 0.06, -len + 0.8, 0.0, oh, -0.9, 0.9, 2)                                         // the firebox
            box(-len + 0.02, -len + 0.06, oh * 0.2, oh * 0.55, -0.35, 0.35, 3)
            box(len - 0.2, len - 0.12, oh * 0.35, oh * 0.65, -0.35, 0.35, 4)
            for (a in listOf(-0.1, len - 0.8)) box(a, a + 0.25, 0.0, oh * 0.3, -0.75, 0.75, 5)           // its cradles
        }

        /** SCENARIOS-6: a wrecked tank: tracks, a hull with its glacis, the turret knocked askew and its barrel drooping. */
        fun tank(oh: Double) {
            val steel = 0; val rust = 1; val track = 2
            box(-len + 0.05, len - 0.05, 0.0, 1.0, -wid + 0.05, -wid + 0.45, track)
            box(-len + 0.05, len - 0.05, 0.0, 1.0, wid - 0.45, wid - 0.05, track)
            box(-len + 0.35, len - 0.6, 0.5, 1.7, -wid + 0.45, wid - 0.45, steel)
            slope(len - 0.6, len - 0.1, 0.0, wid * 2 - 0.9, 0.5, listOf(1.7, 0.9), rust)             // the glacis
            box(-len + 0.6, 0.4, 1.7, oh * 0.82, -0.7, 0.75, rust)                                     // the turret, knocked off-centre
            slope(0.4, len - 0.05, 0.1, 0.18, oh * 0.62, listOf(oh * 0.74, oh * 0.5), steel)            // the barrel, drooping
            slope(-len + 0.8, -len + 1.4, 0.4, 0.1, oh * 0.82, listOf(oh, oh * 0.86), 3)        // a blown hatch, standing up
        }

        /** SCENARIOS-6: a burnt-out transport: chassis, a scorched cab, the bed's sides and bare hoops, a wheel off. */
        fun transport(oh: Double) {
            val burnt = 0; val rust = 1; val tyre = 2
            box(-len + 0.1, len - 0.1, 0.25, 0.5, -wid + 0.25, wid - 0.25, 3)                  // the chassis
            box(len - 1.3, len - 0.15, 0.5, oh * 0.9, -wid + 0.2, wid - 0.2, burnt)                   // the scorched cab
            for (side in listOf(-1.0, 1.0)) slope(-len + 0.15, len - 1.4, side * (wid - 0.25), 0.08, 0.5, listOf(1.2, 1.0, 0.75), rust)   // the bed's sides, buckled
            for (k in 0..2) { val a = -len + 0.5 + k * 1.0; slope(a, a + 0.08, 0.0, wid * 2 - 0.4, 1.0, listOf(oh, oh * 0.92), 3) }   // bare hoops
            for (a in listOf(-len + 0.7, len - 0.8)) {
                box(a - 0.3, a + 0.3, 0.0, 0.6, -wid + 0.02, -wid + 0.22, tyre)
                if (a < 0) box(a - 0.3, a + 0.3, 0.0, 0.6, wid - 0.22, wid - 0.02, tyre)
            }
            drum(len - 0.8, wid + 0.3, 0.3, 0.0, 0.12, tyre)                                           // a wheel off, lying flat
        }

        /** SCENARIOS-6: a wrecked field gun: a split trail, the shield, the barrel nosed into the ground, a wheel lying flat. */
        fun gun(oh: Double) {
            val iron = 0; val wood = 1
            slope(-len + 0.1, 0.2, -0.25, 0.14, 0.0, listOf(0.1, 0.7), wood)                            // the split trail, one leg
            slope(-len + 0.4, 0.2, 0.3, 0.14, 0.0, listOf(0.15, 0.6), wood)                             // and the other
            slope(0.1, 0.25, 0.0, wid * 2 - 0.5, 0.2, listOf(oh, oh * 0.8), iron)                       // the shield, its top torn
            slope(0.25, len - 0.1, 0.0, 0.16, 0.0, listOf(0.9, 0.25), 2)                       // the barrel, nosed into the ground
            box(-0.2, 0.2, 0.0, 1.0, -wid + 0.05, -wid + 0.2, 3)                                  // a wheel on its axle
            drum(0.6, wid - 0.4, 0.38, 0.0, 0.1, 3)                                               // the other, lying flat
        }

        /** SCENARIOS-29: a field gun in its pit, whole: two wheels, a split trail, the shield and the barrel over it. */
        fun fieldGun(oh: Double) {
            val iron = 0; val wood = 1
            for (s in listOf(-1.0, 1.0)) wheel(0.15, 0.62, 0.6, s * 0.68, s * 0.84, 2)
            box(0.05, 0.25, 0.52, 0.72, -0.7, 0.7, 3)                                              // the axle
            slope(-len + 0.05, 0.15, -0.28, 0.16, 0.0, listOf(0.16, 0.85), wood); slope(-len + 0.05, 0.15, 0.28, 0.16, 0.0, listOf(0.16, 0.85), wood)     // the trail
            across(0.42, -0.62, -0.12, 0.08, 0.45, listOf(oh * 0.9, oh), iron); across(0.42, 0.12, 0.62, 0.08, 0.45, listOf(oh, oh * 0.9), iron)          // the shield
            slope(-0.55, len - 0.04, 0.0, 0.22, 0.6, listOf(1.05, 1.5), 4, 0.26)                     // the barrel
            box(-0.7, -0.4, 0.75, 1.2, -0.17, 0.17, 3)                                             // its breech
        }

        /** Three charred timbers across each other, one end of each on the ground. */
        fun beams(oh: Double) {
            val deep = oh * 0.36
            beam(-1.9, 0.75, 1.9, 0.3, 0.3, 0.0, listOf(deep, oh * 0.6), 0, deep)
            beam(1.6, 0.78, -0.7, -0.78, 0.26, 0.0, listOf(deep, oh * 0.8), 1, deep)
            beam(-1.5, 0.8, 0.6, -0.78, 0.28, 0.0, listOf(oh, deep), 2, deep)
        }

        /** A cart on its side: the bed standing on its edge, its shafts to the front, a wheel still on the axle over it and one lying on the ground. */
        fun cart(oh: Double) {
            val wood = 0; val dark = 1
            slope(-len + 0.06, len - 0.55, 0.28, 0.2, 0.0, listOf(oh * 0.82, oh, oh * 0.9, oh * 0.96), wood)
            for ((y, drop) in listOf(0.32 to 0.12, 0.84 to 0.1)) slope(len - 0.55, len - 0.04, 0.28, 0.1, 0.0, listOf(oh * y, oh * (y - drop)), 2, oh * 0.08)
            box(-len + 0.62, -len + 0.74, 0.0, oh * 0.68, -0.02, 0.18, dark)                            // the axle, upright now
            drum(-len + 0.68, -0.08, 0.38, oh * 0.68, oh * 0.68 + 0.1, dark)
            drum(len - 0.5, -0.1, 0.36, 0.0, 0.1, dark)
        }

        /** A burnt hulk over its five cells, its flat top at full height (models stand on it, MOVE-7), and a broken wheel in the corner it leaves free. */
        fun wreck(oh: Double) {
            val end = own.filter { it.second > 0 }.maxOf { it.first } + 0.5             // where the shorter side stops
            fun hull(inset: Double, y0: Double, y1: Double, n: Int) {
                box(-len + inset, len - inset, y0, y1, -wid + inset, -inset, n)
                box(-len + inset, end - inset, y0, y1, -inset, wid - inset, n)
            }
            hull(0.03, 0.0, oh * 0.45, 0)
            hull(0.0, oh * 0.45, oh * 0.52, 1)            // a torn seam of plates
            hull(0.07, oh * 0.52, oh, 2)
            drum(end + 0.45, 0.45, 0.36, 0.0, 0.12, 3)
        }
    }

    companion object {
        /** How thick a line piece nobody can stand on (wall, hedge, sandbags) is, in inches: thinner than its cell (SCENARIOS-3). */
        const val THIN = 0.35
        /** How many of the four-cell lengths of a wall have a broken stretch in them. */
        private const val BROKEN = 0.9
        private val WHOLE = setOf(Look.TANK, Look.TRUCK, Look.GUN, Look.BEAMS, Look.CART, Look.WRECK, Look.WAGON, Look.BOILER)
        private val LINES = setOf(Look.SANDBAGS, Look.HEDGE, Look.STONE_WALL, Look.MASONRY, Look.PLANKS, Look.FENCE)
        private val CURVED = setOf(Look.SANDBAGS, Look.HEDGE, Look.STONE_WALL, Look.MASONRY)
        private val SIDES = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

        internal fun of(b: Board) = ObstacleShapes(b)
    }
}
