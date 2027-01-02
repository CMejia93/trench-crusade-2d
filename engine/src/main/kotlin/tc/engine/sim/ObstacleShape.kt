package tc.engine.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import tc.engine.sim.WreckShapes.brokenCart
import tc.engine.sim.WreckShapes.engine
import tc.engine.sim.WreckShapes.furnace
import tc.engine.sim.WreckShapes.greatGun
import tc.engine.sim.WreckShapes.heavyTank
import tc.engine.sim.WreckShapes.landship
import tc.engine.sim.WreckShapes.lightTank
import tc.engine.sim.WreckShapes.lorry
import tc.engine.sim.WreckShapes.machineGun
import tc.engine.sim.WreckShapes.mortar
import tc.engine.sim.WreckShapes.pedestalGun
import tc.engine.sim.WreckShapes.pipes
import tc.engine.sim.WreckShapes.tankHunter
import tc.engine.sim.WreckShapes.tankLitter
import tc.engine.sim.WreckShapes.tractor
import tc.engine.sim.WreckShapes.wagon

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
    /** APP-299: a solid with flat faces and no hollow: two outlines of as many corners each, [near] and [far], joined corner to corner. A cut of a sloped hull, a round bar, a bent plate. */
    class Prism(val near: List<Corner>, val far: List<Corner>, override val n: Int, /** [near] lies against something and is not drawn. */ val bare: Boolean = false) : ObstaclePart {
        /** Its faces, each corner after corner: both outlines, then the sides. */
        val faces: List<List<Corner>> get() = listOf(near, far) + near.indices.map { i -> val j = (i + 1) % near.size; listOf(near[i], near[j], far[j], far[i]) }
    }
    /**
     * APP-299: a wheel, [r] in radius about ([x], [y], [z]) and [wide] across, its axle along the unit vector ([ax], [ay], [az]), which points to the side that is looked at. [spoked]: a wooden wheel one sees through,
     * though for sight it is whole, as a fence is. [hub]: the colour of what is inside its tyre. [near] to [far]: its outline, [SIDES] corners from face to face.
     */
    class Wheel(val x: Double, val y: Double, val z: Double, val ax: Double, val ay: Double, val az: Double, val r: Double, val wide: Double, override val n: Int, val hub: Int, val spoked: Boolean) : ObstaclePart {
        private fun ring(k: Double) = ring(Corner(x + ax * k, y + ay * k, z + az * k), Corner(ax, ay, az), r, SIDES)
        val near: List<Corner> get() = ring(-wide / 2); val far: List<Corner> get() = ring(wide / 2)
        companion object {
            const val SIDES = 12
            /** [sides] corners [r] from [at], square to the unit vector [u]; the first one is the highest. */
            fun ring(at: Corner, u: Corner, r: Double, sides: Int, turn: Double = 0.0): List<Corner> {
                val flat = sqrt(u.x * u.x + u.z * u.z)
                val e = if (flat < 1e-6) Corner(1.0, 0.0, 0.0) else Corner(-u.x * u.y / flat, flat, -u.z * u.y / flat)
                val f = Corner(u.y * e.z - u.z * e.y, u.z * e.x - u.x * e.z, u.x * e.y - u.y * e.x)
                return List(sides) { i -> val t = 2 * PI * i / sides + turn; val c = r * cos(t); val s = r * sin(t); Corner(at.x + e.x * c + f.x * s, at.y + e.y * c + f.y * s, at.z + e.z * c + f.z * s) }
            }
        }
    }
    /** A ruin's wall along z when [ns], else along x, from [from] to [to]: equal stretches of it with the level tops [tops]. */
    class Wall(val ns: Boolean, val mid: Double, val from: Double, val to: Double, val y0: Double, val tops: List<Double>, override val n: Int = 0) : ObstaclePart
    /** The trunk of a shattered tree over ([x], [z]), [tall] high: it leans toward [lean], its sides are turned by [turn], and each ends in a splinter as high as [tips] (of [tall]). */
    class Trunk(val x: Double, val z: Double, val y0: Double, val tall: Double, val lean: Double, val turn: Double, val tips: List<Double>, override val n: Int = 0) : ObstaclePart {
        companion object { /** How far its top leans out. */ const val LEAN = 0.13; /** Height, of the whole, and radius of its rings. */ val RINGS = listOf(0.0 to 0.34, 0.16 to 0.24, 0.76 to 0.18) }
    }
}

/** APP-299: a corner of a [ObstaclePart.Prism], in table inches: [x] along the columns, [y] up, [z] along the rows. */
class Corner(val x: Double, val y: Double, val z: Double)

/** SIM-69: a piece that is one thing on several cells, such as a wrecked tank ([ObstacleShapes.wholes]); [quarter] quarters clockwise turn it onto the table. */
class WholeObstacle internal constructor(val feature: TerrainFeature, val look: Look, val cells: List<Pos>, val quarter: Int, val parts: List<ObstaclePart>,
    /** APP-299: what is drawn on it and blocks nothing: straps, grilles, hinges, thinner than 0.1", and what lies beside it. */ val trim: List<ObstaclePart> = emptyList())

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
    /** APP-299: the stores on one cell ([StoreShapes]), turned by a quarter or more as the cell has it. */
    private fun stores(p: Pos, far: Boolean, look: Look, oh: Double): Maker {
        val from = if (far) twin(p) else p
        return maker(p, far).also { m -> with(StoreShapes) { m.stores(look, oh, from, b.featureAt(p)?.dress) } }
    }
    /** What is drawn only of the stores on [p]: handles, catches, what shows in an open box. */
    fun trimOf(p: Pos): List<ObstaclePart> = if (b.lookAt(p) == Look.PILLAR && b.obstacleAt(p) > 0) columns(p, far(p), b.obstacleAt(p).toDouble()).trim else if (b.lookAt(p) in STORES && b.obstacleAt(p) > 0) stores(p, far(p), b.lookAt(p), b.obstacleAt(p).toDouble()).trim else emptyList()
    /** The column on [p]: the kind its piece says, else one kind for the whole piece, by where its first cell (the twin's, on the far half of a mirrored table) is. */
    private fun columns(p: Pos, far: Boolean, oh: Double): Maker {
        val f = b.featureAt(p); val first = (f?.cells ?: listOf(p)).map { if (far) twin(it) else it }.minBy { it.y * b.width + it.x }
        val kind = RuinShapes.COLUMNS.indexOf(f?.dress).takeIf { it >= 0 } ?: ((first.x + 2 * first.y) % RuinShapes.COLUMNS.size)
        return maker(p, far).also { m -> with(RuinShapes) { m.column(oh, kind) } }
    }
    /** APP-299: debris on [p], drawn only: a model stands on it as on the whole cell. */
    fun debrisOn(p: Pos): List<ObstaclePart.Prism> {
        val far = far(p); val from = if (far) twin(p) else p; val g = b.groundAt(p).toDouble()
        val of = maker(p, far).also { m -> with(RuinShapes) { m.debris((from.x + 2 * from.y) % 4) } }.parts.filterIsInstance<ObstaclePart.Prism>()
        // stretched so that its highest corner is as high as the Cover it gives
        val k = b.obstacleAt(p) / (of.maxOf { q -> (q.near + q.far).maxOf { it.y } } - g); fun up(c: List<Corner>) = c.map { Corner(it.x, g + (it.y - g) * k, it.z) }
        return of.map { ObstaclePart.Prism(up(it.near), up(it.far), it.n, it.bare) }
    }
    /** A drawing board for the one cell [p], turned by its place, and half a turn more on the far half of a mirrored table. */
    private fun maker(p: Pos, far: Boolean): Maker { val from = if (far) twin(p) else p; val q = (cellHash(from.x, from.y, 8) * 4).toInt().coerceAtMost(3); return Maker(listOf(p), (if (far) q + 2 else q) % 4, b.groundAt(p).toDouble()) }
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
    internal class Block(val at: Pos, private val beam: SolidBeam?, private val round: Round?, val firm: Boolean = false, private val hull: Hull? = null) {
        val low = beam?.low ?: round?.y0 ?: hull!!.low; val high = beam?.high ?: round?.y1 ?: hull!!.high
        /** The first place of the segment inside it between [t0] and [t1], as a fraction of it; negative when there is none. */
        fun meets(clip: Clip, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, t0: Double, t1: Double): Double {
            if (beam != null) beam.clip(clip, ax, ay, az, bx, by, bz, GROW)
            else if (round != null) round.clip(clip, ax, ay, az, bx, by, bz)
            else hull!!.clip(clip, ax, ay, az, bx, by, bz, GROW)
            val lo = maxOf(clip.lo, t0)
            return if (clip.open && minOf(clip.hi, t1) - lo > Clip.EPS) lo else -1.0
        }
        /** How far its corners lie along (nx, ny), each to [seen]; nothing for a round one. */
        fun across(nx: Double, ny: Double, seen: (Double) -> Unit) { beam?.corners { x, z -> seen(x * nx + z * ny) }; hull?.corners?.forEach { seen(it.x * nx + it.z * ny) } }
        /** Whether it stands over a part of the cell [p]. */
        fun over(p: Pos): Boolean = if (beam != null) reaches(p, beam.minX, beam.maxX, beam.minZ, beam.maxZ) else if (hull != null) reaches(p, hull.minX, hull.maxX, hull.minZ, hull.maxZ) else round!!.let { reaches(p, it.x - it.r, it.x + it.r, it.z - it.r, it.z + it.r) }
        private fun reaches(p: Pos, x0: Double, x1: Double, z0: Double, z1: Double) = x1 > p.x + 1e-9 && x0 < p.x + 1 - 1e-9 && z1 > p.y + 1e-9 && z0 < p.y + 1 - 1e-9
        companion object { /** Two blocks that touch leave no line between them. */ private const val GROW = 1e-6 }
    }
    /** APP-299: a [ObstaclePart.Prism], as the planes of its faces. */
    internal class Hull(near: List<Corner>, far: List<Corner>, faces: List<List<Corner>>) {
        val corners = near + far
        val low = corners.minOf { it.y }; val high = corners.maxOf { it.y }; val minX = corners.minOf { it.x }; val maxX = corners.maxOf { it.x }; val minZ = corners.minOf { it.z }; val maxZ = corners.maxOf { it.z }
        /** Four numbers a face: the way it looks, out of the solid, and how far along that it lies. */
        private val planes: DoubleArray = faces.mapNotNull { plane(it, corners) }.flatMap { it.toList() }.toDoubleArray()
        fun clip(clip: Clip, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, grow: Double) {
            clip.set(0.0, 1.0); clip.between(az, bz - az, low - grow, high + grow); var i = 0
            while (i < planes.size && clip.open) {
                val nx = planes[i]; val ny = planes[i + 1]; val nz = planes[i + 2]
                clip.above(planes[i + 3] + grow - nx * ax - ny * az - nz * ay, -nx * (bx - ax) - ny * (bz - az) - nz * (by - ay)); i += 4
            }
        }
        companion object {
            /** The plane of [face], looking away from the middle of [all]; null for a face with no width. */
            fun plane(face: List<Corner>, all: List<Corner>): DoubleArray? {
                var nx = 0.0; var ny = 0.0; var nz = 0.0
                for (i in face.indices) { val p = face[i]; val q = face[(i + 1) % face.size]; nx += (p.y - q.y) * (p.z + q.z); ny += (p.z - q.z) * (p.x + q.x); nz += (p.x - q.x) * (p.y + q.y) }
                val l = sqrt(nx * nx + ny * ny + nz * nz); if (l < 1e-7) return null
                nx /= l; ny /= l; nz /= l
                val d = face.sumOf { it.x * nx + it.y * ny + it.z * nz } / face.size; val m = all.sumOf { it.x * nx + it.y * ny + it.z * nz } / all.size
                return if (m > d) doubleArrayOf(-nx, -ny, -nz, -d) else doubleArrayOf(nx, ny, nz, d)
            }
        }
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
        val top = blocks.maxOfOrNull { it.high } ?: 0.0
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
        // a cell of a large piece with none of it in it (beside the trail of a siege gun) hides nothing
        for (w in wholes) if (!w.look.standable) for (p in w.cells) blocks.getOrPut(p) { ArrayList() }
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
            is ObstaclePart.Prism -> out += Block(p, null, null, hull = Hull(k.near, k.far, k.faces))
            is ObstaclePart.Wheel -> ObstaclePart.Prism(k.near, k.far, k.n).let { out += Block(p, null, null, hull = Hull(it.near, it.far, it.faces)) }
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
            if (look in STORES) return out.also { it += stores(p, far, look, oh).parts }
            when (look) {
                Look.BARREL -> {
                    // one barrel to an inch of height, each one on another a little askew; beside some a small one, or one on its side
                    val count = maxOf(1, oh.toInt()); val each = oh / count
                    for (i in 0 until count) (0.035 * (i % 2)).let { barrel(-0.12 + it, g + i * each, -0.12 - it, 0.0, 0.0, each, 0.33, i % 2) }
                    if (j > 0.83) barrel(0.25, g, 0.25, 0.0, 0.0, 0.5, 0.18, 2)
                    else if (j > 0.66) sqrt(0.5).let { d -> barrel(0.25 - 0.17 * d, g + 0.16, 0.25 + 0.17 * d, d, -d, 0.34, 0.16, 3) }
                }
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
                // a fragment of a wreck on a bare cell (a placed piece is one thing, [wholes]): torn plates leaning on each other
                Look.TANK, Look.TRUCK, Look.GUN, Look.WAGON, Look.BOILER -> { tilted(-0.4, 0.1, -0.35, 0.3, g, g + oh, 0.6, 0); tilted(-0.05, 0.42, -0.1, 0.4, g, g + oh * 0.6, 0.5, 1) }
                Look.PILLAR -> out += columns(p, far, oh).parts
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
                Look.CRATES, Look.AMMO, Look.SHELLS -> {}          // [stores]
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
        val m = (0..3).map { Maker(cells, (f.turn + it).mod(4), g) }.firstOrNull { it.fits(look, f.dress == Dress.GUN_DECK || f.dress == Dress.STONEWORK) } ?: return null
        when (look) {
            Look.BEAMS -> m.beams(oh); Look.CART -> m.brokenCart()
            Look.WAGON -> m.wagon(oh, when (f.dress) { Dress.STORES -> WreckShapes.Load.STORES; Dress.TOOLS -> WreckShapes.Load.TOOLS; else -> WreckShapes.Load.SHELLS })
            Look.BOILER -> when (f.dress) { Dress.FURNACE -> m.furnace(oh); Dress.ENGINE -> m.engine(oh); Dress.PIPES -> m.pipes(oh); else -> m.boiler(oh) }
            Look.WRECK -> if (m.own.size == 6) m.tractor(oh) else m.wreck(oh)                       // five cells: the wreck of a map saved before APP-299
            Look.TANK -> when (f.dress) { Dress.LIGHT_TANK -> m.lightTank(oh); Dress.HEAVY_TANK -> m.heavyTank(oh); Dress.TANK_HUNTER -> m.tankHunter(oh); Dress.LANDSHIP_WRECK -> m.landship(oh); else -> { m.tank(oh); m.tankLitter() } }
            Look.TRUCK -> if (f.dress == Dress.LORRY) m.lorry(oh) else m.transport(oh)
            else -> when (f.dress) {
                Dress.GUN_PIT -> m.fieldGun(oh); Dress.MACHINE_GUN, Dress.MACHINE_GUN_PIT -> m.machineGun(oh, !f.dress.pit); Dress.MORTAR, Dress.MORTAR_PIT -> m.mortar(oh, !f.dress.pit)
                Dress.GREAT_GUN, Dress.GREAT_GUN_PIT -> m.greatGun(oh, !f.dress.pit)
                else -> if (m.len >= 1) m.gun(oh) else if (f.dress == null) m.deckGun(oh) else m.pedestalGun(oh)
            }
        }
        return WholeObstacle(f, look, cells, m.q, m.parts, m.trim.filter { k -> lies(k, cells) })
    }

    /** Whether what is drawn only has a place: on its piece, beside it on level, open ground with nothing on it, or high over what is beside it, as a barrel. */
    private fun lies(k: ObstaclePart, cells: List<Pos>): Boolean {
        val at = when (k) {
            is ObstaclePart.Prism -> k.near + k.far
            is ObstaclePart.Wheel -> k.near + k.far
            is ObstaclePart.Slab -> { val l = maxOf(1e-9, hypot(k.x1 - k.x0, k.z1 - k.z0)); val ox = (k.z1 - k.z0) / l * k.thick / 2; val oz = (k.x0 - k.x1) / l * k.thick / 2
                listOf(-1, 1).flatMap { listOf(Corner(k.x0 + it * ox, 0.0, k.z0 + it * oz), Corner(k.x1 + it * ox, 0.0, k.z1 + it * oz)) } }
            else -> return true
        }
        val g = b.groundAt(cells.first()); val low = at.minOf { it.y }
        if (k is ObstaclePart.Prism && low > g + 0.8) return at.all { c -> val p = Pos(floor(c.x).toInt(), floor(c.z).toInt()); b.inBounds(p) && (p in cells || b.heightAt(p) < low) }
        return at.all { c -> val p = Pos(floor(c.x).toInt(), floor(c.z).toInt())
            p in cells || b.inBounds(p) && b.groundAt(p) == g && b.obstacleAt(p) == 0 && (b.at(p) == Terrain.OPEN) && p !in b.pieces && !b.isRim(p) }
    }

    /** The drawing board of a piece: `a` runs along it from its back to its front and `c` across it, both from its middle, and [q] quarters clockwise turn that onto the table. Heights count from [y]. */
    internal class Maker(cells: List<Pos>, val q: Int, val y: Double) {
        private val x0 = cells.minOf { it.x }; private val x1 = cells.maxOf { it.x } + 1; private val z0 = cells.minOf { it.y }; private val z1 = cells.maxOf { it.y } + 1
        private val cx = (x0 + x1) / 2.0; private val cz = (z0 + z1) / 2.0
        val len = (if (q % 2 == 0) x1 - x0 else z1 - z0) / 2.0; val wid = (if (q % 2 == 0) z1 - z0 else x1 - x0) / 2.0
        val parts = ArrayList<ObstaclePart>(); val trim = ArrayList<ObstaclePart>()
        internal var into = parts
        val own: List<Pair<Double, Double>> = cells.map { p -> val x = p.x + 0.5 - cx; val z = p.y + 0.5 - cz; when (q) { 0 -> x to z; 1 -> z to -x; 2 -> -x to -z; else -> -z to x } }
        private fun x(a: Double, c: Double) = cx + when (q) { 0 -> a; 1 -> -c; 2 -> -a; else -> c }
        private fun z(a: Double, c: Double) = cz + when (q) { 0 -> c; 1 -> a; 2 -> -c; else -> -a }

        fun box(a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double, n: Int) {
            val xa = x(a0, c0); val xb = x(a1, c1); val za = z(a0, c0); val zb = z(a1, c1)
            into += ObstaclePart.Slab(minOf(xa, xb), (za + zb) / 2, maxOf(xa, xb), (za + zb) / 2, abs(zb - za), y + y0, listOf(y + y1, y + y1), n, box = true)
        }
        fun beam(a0: Double, c0: Double, a1: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, n: Int, deep: Double? = null) { into += ObstaclePart.Slab(x(a0, c0), z(a0, c0), x(a1, c1), z(a1, c1), t, y + y0, tops.map { y + it }, n, deep) }
        fun slope(a0: Double, a1: Double, c: Double, t: Double, y0: Double, tops: List<Double>, n: Int, deep: Double? = null) = beam(a0, c, a1, c, t, y0, tops, n, deep)
        fun across(a: Double, c0: Double, c1: Double, t: Double, y0: Double, tops: List<Double>, n: Int) = beam(a, c0, a, c1, t, y0, tops, n)
        fun drum(a: Double, c: Double, r: Double, y0: Double, y1: Double, n: Int) { into += ObstaclePart.Drum(x(a, c), z(a, c), r, y + y0, y + y1, n) }
        // ---- APP-299: round and sloped parts, all laid out as the piece sees them: along it, up, across it
        fun at(a: Double, h: Double, c: Double) = Corner(x(a, c), y + h, z(a, c))
        fun at(k: Corner) = at(k.x, k.y, k.z)
        fun prism(near: List<Corner>, far: List<Corner>, n: Int, bare: Boolean = false) { into += ObstaclePart.Prism(near.map(::at), far.map(::at), n, bare) }
        /** What [draw] adds is drawn only. */
        internal inline fun trim(draw: () -> Unit) { into = trim; draw(); into = parts }
        /** The outline [of] (along, up) seen from the side, from [c0] to [c1] across. */
        fun side(c0: Double, c1: Double, n: Int, vararg of: Pair<Double, Double>) = prism(of.map { (a, h) -> Corner(a, h, c0) }, of.map { (a, h) -> Corner(a, h, c1) }, n)
        /** The outline [of] (across, up) seen from the front, from [a0] to [a1] along. */
        fun front(a0: Double, a1: Double, n: Int, vararg of: Pair<Double, Double>) = prism(of.map { (c, h) -> Corner(a0, h, c) }, of.map { (c, h) -> Corner(a1, h, c) }, n)
        /** A block with sloped sides: from one rectangle (a0, a1, c0, c1) at [y0] up to another at [y1]. */
        fun sloped(y0: Double, low: List<Double>, y1: Double, high: List<Double>, n: Int) {
            fun ring(k: List<Double>, h: Double) = listOf(Corner(k[0], h, k[2]), Corner(k[1], h, k[2]), Corner(k[1], h, k[3]), Corner(k[0], h, k[3]))
            prism(ring(low, y0), ring(high, y1), n)
        }
        /** A round bar from one point to another, [r0] and [r1] in radius at its ends, with so many [sides]; [turn] turns it about itself; a [bare] one starts inside or against something. */
        fun rod(a0: Double, h0: Double, c0: Double, a1: Double, h1: Double, c1: Double, r0: Double, r1: Double, n: Int, sides: Int = 8, turn: Double = 0.0, bare: Boolean = false) {
            val l = sqrt((a1 - a0) * (a1 - a0) + (h1 - h0) * (h1 - h0) + (c1 - c0) * (c1 - c0)); val u = Corner((a1 - a0) / l, (h1 - h0) / l, (c1 - c0) / l)
            prism(ObstaclePart.Wheel.ring(Corner(a0, h0, c0), u, r0, sides, turn), ObstaclePart.Wheel.ring(Corner(a1, h1, c1), u, r1, sides, turn), n, bare)
        }
        /** A wheel about a point, [wide] across; ([ua], [uh], [uc]) is its axle, toward the face that is looked at. */
        fun wheel(a: Double, h: Double, c: Double, r: Double, wide: Double, n: Int, hub: Int, ua: Double = 0.0, uh: Double = 0.0, uc: Double = 1.0, spoked: Boolean = false) {
            val l = sqrt(ua * ua + uh * uh + uc * uc); val m = at(a, h, c)
            into += ObstaclePart.Wheel(m.x, m.y, m.z, (x(ua, uc) - cx) / l, uh / l, (z(ua, uc) - cz) / l, r, wide, n, hub, spoked)
        }
        /** A bent plate over a wheel about ([a], [h]), from [r0] to [r1] away from it, between [c0] and [c1] across; [by]: the degrees at which it bends, 90 straight up. */
        fun guard(a: Double, h: Double, r0: Double, r1: Double, c0: Double, c1: Double, n: Int, vararg by: Int) {
            fun p(r: Double, d: Int) = a + r * cos(d * PI / 180) to h + r * sin(d * PI / 180)
            for (i in 0 until by.size - 1) side(c0, c1, n, p(r0, by[i]), p(r1, by[i]), p(r1, by[i + 1]), p(r0, by[i + 1]))
        }

        /** Whether the cells lie as the drawing of [look] does. */
        fun fits(look: Look, deck: Boolean = false): Boolean = when (look) {
            Look.GUN -> len >= wid || deck && len == 0.5          // the gun of a gun deck stands across its front
            Look.TANK, Look.TRUCK, Look.BOILER -> len >= wid
            Look.WAGON -> len > wid && wid == 2.0
            Look.WRECK -> if (own.size == 6) len == 1.5 && wid == 1.0 else short()
            Look.CART -> wid == 0.5 && len >= 1 && own.size == (2 * len).toInt()
            // four cells in a row and two beside its middle
            Look.BEAMS -> len == 2.0 && wid == 1.0 && own.size == 6 && own.count { it.second > 0 } == 4 && own.all { (a, c) -> c > 0 || abs(a) < 1 }
            else -> short()
        }
        /** A whole row, and one beside it that stops short of the front. */
        private fun short() = wid == 1.0 && len > wid && own.count { it.second < 0 } == (2 * len).toInt() &&
                own.filter { it.second > 0 }.map { it.first }.let { r -> r.isNotEmpty() && r.min() == 0.5 - len && r.size < 2 * len && r.max() - r.min() == r.size - 1.0 }

        /** SCENARIOS-20: a boiler torn from its bed: a round barrel in hoops, the firebox at its back, a stub of its chimney. */
        fun boiler(oh: Double) {
            val iron = 0; val rust = 1; val box = 2; val dark = 3; val plate = 4; val cradle = 5
            val b = -len + 0.78; val e = len - 0.34; val m = oh * 0.5; val r = oh * 0.44
            rod(b, m, 0.0, e, m, 0.0, r, r, iron, 12)
            for (a in listOf(b + 0.2, (b + e) / 2, e - 0.22)) rod(a, m, 0.0, a + 0.1, m, 0.0, r + 0.04, r + 0.04, rust, 12)
            rod(e, m, 0.0, len - 0.12, m, 0.0, r - 0.03, r - 0.03, box, 12)                                                            // the smokebox
            rod(len - 0.12, m, 0.0, len - 0.06, m, 0.0, 0.52, 0.46, plate, 12); rod(len - 0.06, m, 0.0, len - 0.01, m, 0.0, 0.09, 0.06, rust, 6)      // its door
            rod(e - 0.4, m + r - 0.1, 0.0, e - 0.4, oh - 0.02, 0.0, 0.2, 0.23, box, 10)                                            // what is left of the chimney
            rod(b + 0.55, m + r - 0.1, 0.0, b + 0.55, oh - 0.05, 0.0, 0.18, 0.1, rust, 10)                                      // the steam dome
            front(-len + 0.06, b, box, -0.88 to 0.0, 0.88 to 0.0, 0.92 to 0.3, 0.92 to oh - 0.5, 0.7 to oh - 0.12, 0.35 to oh, -0.35 to oh, -0.7 to oh - 0.12, -0.92 to oh - 0.5, -0.92 to 0.3)
            for (a in listOf(b + 0.35, e - 0.55)) front(a, a + 0.2, cradle, -0.82 to 0.0, 0.82 to 0.0, 0.66 to 0.52, -0.66 to 0.52)          // its cradles
            rod(b, m + 0.3, 0.94, e - 0.1, m + 0.22, 0.93, 0.035, 0.035, rust, 6)                                                       // a pipe along its side
            trim {
                rod(-len + 0.06, oh * 0.42, 0.0, -len + 0.02, oh * 0.42, 0.0, 0.3, 0.3, dark, 10)
                for (c in listOf(-0.55, 0.0, 0.55)) box(-len + 0.03, -len + 0.06, oh - 0.5, oh - 0.38, c - 0.06, c + 0.06, rust)
                for (s in listOf(-1.0, 1.0)) for (a in listOf(-len + 0.16, b - 0.16)) box(a, a + 0.06, 0.32, oh - 0.52, minOf(s * 0.92, s * 0.945), maxOf(s * 0.92, s * 0.945), rust)
            }
        }

        /** SCENARIOS-6: a wrecked tank: tracks with sloped ends on their road wheels, a hull with sloped sides, the turret knocked askew and its barrel drooping. */
        fun tank(oh: Double) {
            val steel = 0; val rust = 1; val track = 2; val dark = 3; val pale = 4
            for (s in listOf(-1.0, 1.0)) {
                val c0 = minOf(s * 1.0, s * 1.4); val c1 = maxOf(s * 1.0, s * 1.4)
                side(c0, c1, track, -1.6 to 0.02, 1.4 to 0.02, 1.9 to 0.5, 1.94 to 0.72, 1.72 to 1.0, -1.72 to 1.0, -1.94 to 0.72, -1.9 to 0.42)
                // the links stand out of the belt, along its top and over both ends
                for (i in 0..8) { val a = -1.64 + i * 0.39; if (s < 0 || i != 3) box(a, a + 0.22, 1.0, 1.035, c0, c1, track) }
                for ((p, q) in listOf((1.4 to 0.02) to (1.9 to 0.5), (-1.6 to 0.02) to (-1.9 to 0.42))) for (i in 0..1) {
                    val dx = q.first - p.first; val dh = q.second - p.second; val l = sqrt(dx * dx + dh * dh); val f = 0.22 + i * 0.44; val g = f + 0.24; val ox = (if (dx > 0) dh else -dh) / l * 0.035; val oh0 = -abs(dx) / l * 0.035
                    fun on(t: Double) = p.first + dx * t to p.second + dh * t
                    side(c0, c1, track, on(f), on(g), on(g).let { it.first + ox to it.second + oh0 }, on(f).let { it.first + ox to it.second + oh0 })
                }
                // the plate inside the belt and the wheels on it
                side(minOf(s * 1.4, s * 1.43), maxOf(s * 1.4, s * 1.43), rust, -1.5 to 0.14, 1.34 to 0.14, 1.72 to 0.54, 1.62 to 0.86, -1.62 to 0.86, -1.74 to 0.5)
                for (a in listOf(-1.14, -0.64, -0.14, 0.36, 0.86)) { rod(a, 0.3, s * 1.43, a, 0.3, s * 1.465, 0.2, 0.19, track, 10, bare = true); trim { rod(a, 0.3, s * 1.465, a, 0.3, s * 1.485, 0.08, 0.06, pale, 6, bare = true) } }
                for (a in listOf(-1.5, 1.45)) { rod(a, 0.56, s * 1.43, a, 0.56, s * 1.465, 0.25, 0.24, track, 12, bare = true); trim { rod(a, 0.56, s * 1.465, a, 0.56, s * 1.485, 0.1, 0.07, pale, 6, bare = true) } }
                // the mudguard over it, one side torn short and bent up
                val g0 = minOf(s * 0.98, s * 1.46); val g1 = maxOf(s * 0.98, s * 1.46)
                if (s < 0) box(-1.9, 1.5, 1.1, 1.14, g0, g1, rust) else { box(-1.9, 0.55, 1.1, 1.14, g0, g1, rust); side(s * 1.24, g1, rust, 0.55 to 1.1, 0.55 to 1.14, 1.0 to 1.4, 1.02 to 1.36) }
            }
            box(-1.8, 1.2, 0.34, 1.14, -0.98, 0.98, steel)
            side(-0.98, 0.98, rust, 1.2 to 0.34, 1.5 to 0.38, 1.84 to 0.76, 1.84 to 0.9, 1.2 to 1.14)                                       // the nose
            sloped(1.14, listOf(-1.78, 1.22, -1.24, 1.24), 1.74, listOf(-1.56, 0.78, -0.98, 0.98), steel)
            // the turret lifted off its ring and dropped back askew, on the black hole it left
            rod(-0.25, 1.74, 0.0, -0.25, 1.79, 0.0, 0.8, 0.8, dark, 12)
            rod(-0.3, 1.86, 0.1, -0.34, 2.46, 0.05, 0.84, 0.66, rust, 8, 0.25)
            rod(0.28, 2.13, 0.19, 0.56, 2.08, 0.27, 0.22, 0.17, steel, 8)                                                     // the mantlet
            rod(0.56, 2.08, 0.27, 1.86, 1.72, 0.58, 0.085, 0.07, steel, 10); rod(1.78, 1.742, 0.561, 1.92, 1.703, 0.594, 0.1, 0.1, dark, 10)     // the barrel, drooping
            rod(-0.62, 2.42, -0.1, -0.62, 2.62, -0.1, 0.27, 0.25, steel, 8); rod(-0.94, oh - 0.25, -0.1, -0.89, oh - 0.25, -0.1, 0.25, 0.25, pale, 12)          // the cupola, its hatch blown open
            rod(-1.36, 1.85, -0.72, -1.36, 1.85, 0.5, 0.1, 0.1, rust, 8); rod(-1.36, 1.85, 0.5, -1.36, 1.85, 0.8, 0.045, 0.045, dark, 6)                // the exhaust
            rod(0.9, 1.44, -0.55, 1.16, 1.42, -0.58, 0.16, 0.12, steel, 8); rod(1.16, 1.42, -0.58, 1.42, 1.38, -0.62, 0.035, 0.035, dark, 6)      // a machine gun in the glacis
            trim {
                rod(-0.62, 2.62, -0.1, -0.62, 2.635, -0.1, 0.18, 0.18, dark, 8)
                for (i in 0..3) box(-1.2 + i * 0.1, -1.15 + i * 0.1, 1.74, 1.765, 0.3, 0.9, dark)
                for (c in listOf(-0.6, 0.6)) box(1.84, 1.88, 0.78, 0.88, c - 0.07, c + 0.07, pale)
                box(-1.3, -0.8, 1.14, 1.3, -1.42, -1.27, pale)                                                                             // a box on the mudguard
            }
        }

        /** SCENARIOS-6: a burnt-out transport: a bonnet and a scorched cab, the boards of its bed and bare hoops, a wheel off. */
        fun transport(oh: Double) {
            val burnt = 0; val rust = 1; val tyre = 2; val dark = 3; val wood = 4; val hub = 5; val iron = 6
            for (c in listOf(-0.38, 0.38)) box(-2.36, 2.3, 0.42, 0.56, c - 0.05, c + 0.05, dark)                               // the chassis
            val fore = 1.78; val aft = -1.45
            for (a in listOf(fore, aft)) rod(a, 0.37, -0.76, a, 0.37, 0.76, 0.05, 0.05, dark, 6)
            for (a in listOf(fore, aft)) for (s in listOf(-1.0, 1.0)) if (a < 0 || s < 0) wheel(a, 0.37, s * 0.86, 0.37, 0.18, tyre, hub, uc = s)
            rod(fore, 0.37, 0.7, fore, 0.37, 0.8, 0.13, 0.13, iron, 8)                                                                 // the bare drum where one came off
            for (s in listOf(-1.0, 1.0)) { guard(fore, 0.37, 0.43, 0.47, minOf(s * 0.66, s * 0.98), maxOf(s * 0.66, s * 0.98), rust, 20, 65, 115, 155); box(0.42, 1.3, 0.38, 0.43, minOf(s * 0.84, s * 0.97), maxOf(s * 0.84, s * 0.97), rust) }
            // the bonnet, and the radiator before it
            front(1.34, 2.3, rust, -0.4 to 0.56, 0.4 to 0.56, 0.4 to 0.96, 0.22 to 1.12, -0.22 to 1.12, -0.4 to 0.96)
            front(2.3, 2.4, iron, -0.44 to 0.5, 0.44 to 0.5, 0.44 to 1.0, 0.25 to 1.18, -0.25 to 1.18, -0.44 to 1.0)
            rod(2.26, 0.98, -0.56, 2.38, 0.98, -0.56, 0.11, 0.13, iron, 8); rod(2.35, 1.18, 0.0, 2.35, 1.24, 0.0, 0.05, 0.04, iron, 6)        // a lamp, and the cap
            // the cab: doors up to the sills, posts, a windscreen with no glass, a back wall and a roof torn down on one side
            box(0.4, 1.34, 0.56, 1.14, -0.82, 0.82, burnt)
            box(0.4, 0.46, 1.14, 1.8, -0.82, 0.08, burnt); box(0.4, 0.46, 1.14, 1.5, 0.08, 0.82, burnt)
            box(1.26, 1.34, 1.14, 1.8, -0.82, -0.74, burnt); box(1.26, 1.34, 1.14, 1.46, 0.74, 0.82, burnt); box(1.27, 1.33, 1.44, 1.49, -0.74, 0.74, burnt)
            box(0.36, 1.42, 1.8, 1.87, -0.88, 0.1, rust); beam(0.89, 0.12, 0.89, 0.86, 0.84, 1.3, listOf(1.86, 1.56), rust, 0.06)
            box(0.5, 0.66, 1.14, 1.4, -0.7, 0.7, dark)                                                                                 // the springs of the seat
            // the bed: bearers, floor, two boards a side, the tailgate hanging
            for (a in listOf(-2.2, -1.9, -0.95, -0.3, 0.15)) box(a, a + 0.1, 0.56, 0.9, -0.6, 0.6, dark)
            box(-2.42, 0.32, 0.9, 0.98, -0.94, 0.94, wood)
            for (s in listOf(-1.0, 1.0)) { val c0 = minOf(s * 0.86, s * 0.92); val c1 = maxOf(s * 0.86, s * 0.92)
                box(-2.4, 0.3, 0.98, 1.13, c0, c1, wood)
                if (s < 0) box(-2.4, 0.3, 1.16, 1.32, c0, c1, wood) else { box(-2.4, -1.1, 1.16, 1.32, c0, c1, wood); beam(-0.9, s * 0.89, 0.3, s * 0.89, 0.06, 1.14, listOf(1.22, 1.33), wood, 0.15) }
                for (a in listOf(-2.34, -1.5, -0.62, 0.2)) if (s < 0 || a != -0.62) box(a, a + 0.08, 0.98, 1.36, minOf(s * 0.92, s * 0.96), maxOf(s * 0.92, s * 0.96), iron) }
            box(0.24, 0.3, 0.98, 1.42, -0.86, 0.86, wood)
            box(-2.48, -2.42, 0.72, 0.92, -0.84, 0.84, wood); box(-2.48, -2.42, 0.5, 0.69, -0.84, 0.66, wood)
            // the hoops of its cover, standing inside the sides; one has lost its top
            for (a in listOf(-2.2, -1.4, -0.6, 0.1)) { val r = 0.032; val top = oh - r
                for (s in listOf(-1.0, 1.0)) { if (a == -1.4 && s > 0) continue
                    rod(a, 0.98, s * 0.8, a, 1.68, s * 0.8, r, r, iron, 4)
                    if (a == -1.4) rod(a, 1.68, s * 0.8, a + 0.2, 1.84, s * 0.5, r, r, iron, 4) else rod(a, 1.68, s * 0.8, a, top, s * 0.52, r, r, iron, 4) }
                if (a != -1.4) rod(a, top, -0.52, a, top, 0.52, r, r, iron, 4) }
            trim {
                wheel(len - 0.8, 0.09, wid + 0.42, 0.37, 0.18, tyre, hub, uc = 0.0, uh = 1.0)                                       // the wheel that came off, lying flat
                box(2.4, 2.415, 0.6, 0.98, -0.34, 0.34, dark); for (i in -2..2) box(2.415, 2.43, 0.6, 0.98, i * 0.13 - 0.02, i * 0.13 + 0.02, iron)
                for (s in listOf(-1.0, 1.0)) { for (i in 0..3) box(1.5 + i * 0.17, 1.58 + i * 0.17, 0.66, 0.88, minOf(s * 0.4, s * 0.415), maxOf(s * 0.4, s * 0.415), dark)
                    for (a in listOf(0.52, 1.2)) box(a, a + 0.03, 0.6, 1.14, minOf(s * 0.82, s * 0.835), maxOf(s * 0.82, s * 0.835), dark); box(0.58, 0.68, 0.94, 0.97, minOf(s * 0.82, s * 0.85), maxOf(s * 0.82, s * 0.85), iron) }
                rod(1.0, 1.36, -0.38, 1.03, 1.38, -0.38, 0.15, 0.15, dark, 10); rod(1.03, 1.38, -0.38, 1.24, 1.15, -0.38, 0.02, 0.02, iron, 4)          // the steering wheel
                for (c in listOf(-0.6, 0.5)) box(-2.5, -2.48, 0.54, 0.9, c, c + 0.08, iron)
            }
        }

        /** SCENARIOS-6: a wrecked field gun: a split trail, the shield, the barrel nosed into the ground, a wheel lying flat. */
        fun gun(oh: Double) {
            val iron = 0; val wood = 1; val steel = 2; val dark = 3; val spoke = 4
            slope(-len + 0.1, 0.05, -0.27, 0.14, 0.0, listOf(0.1, 0.72), wood, 0.2); slope(-len + 0.4, 0.05, 0.3, 0.14, 0.0, listOf(0.15, 0.6), wood, 0.2)      // the split trail
            box(-len + 0.02, -len + 0.1, 0.0, 0.3, -0.42, -0.12, iron)                                                            // its spade
            rod(0.05, 0.5, -0.8, 0.05, 0.3, 0.72, 0.055, 0.055, dark, 6)                                                       // the axle, one end down
            wheel(0.05, 0.5, -0.86, 0.5, 0.11, dark, spoke, uc = -1.0, spoked = true)
            // the shield: two plates with a slot for the barrel, one torn
            front(0.26, 0.32, iron, -0.74 to 0.62, -0.14 to 0.62, -0.14 to 1.5, -0.3 to oh, -0.66 to oh - 0.14, -0.74 to oh - 0.3); front(0.26, 0.32, iron, 0.14 to 0.45, 0.74 to 0.4, 0.7 to 1.1, 0.42 to 1.62, 0.14 to 1.4)
            box(0.26, 0.32, 1.4, 1.5, -0.14, 0.14, iron)
            rod(-0.5, 1.08, 0.0, 1.38, 0.24, 0.0, 0.11, 0.085, steel, 10); rod(1.28, 0.285, 0.0, 1.42, 0.222, 0.0, 0.115, 0.115, dark, 10)            // the barrel, nosed into the ground
            box(-0.68, -0.4, 0.86, 1.2, -0.15, 0.15, dark); slope(-0.4, 0.2, 0.0, 0.2, 0.5, listOf(0.88, 0.62), iron, 0.14)                    // its breech and cradle
            wheel(0.94, 0.06, wid - 0.46, 0.43, 0.11, dark, spoke, uc = 0.0, uh = 1.0, spoked = true)                                          // the other wheel, lying flat
            trim { for (c in listOf(-0.64, -0.24)) for (h in listOf(0.8, 1.35)) box(0.32, 0.335, h, h + 0.07, c - 0.035, c + 0.035, dark) }
        }

        /** The gun of a deck, all on one cell: on a round foot bolted to the boards, its barrel up through the slot of its shield, one plate of which is torn. */
        fun deckGun(oh: Double) {
            val iron = 0; val rust = 1; val steel = 2; val dark = 3
            rod(0.0, 0.0, 0.0, 0.0, 0.08, 0.0, 0.42, 0.42, dark, 12); rod(0.0, 0.0, 0.0, 0.0, 0.86, 0.0, 0.27, 0.13, iron, 8, bare = true)
            rod(0.0, 0.86, 0.0, 0.0, 1.0, 0.0, 0.19, 0.19, dark, 8)
            for (s in listOf(-1.0, 1.0)) box(-0.14, 0.1, 1.0, 1.3, minOf(s * 0.09, s * 0.14), maxOf(s * 0.09, s * 0.14), rust)                        // the cheeks it hangs in
            rod(-0.3, 1.06, 0.0, 0.44, 1.488, 0.0, 0.085, 0.055, steel, 10); rod(0.38, 1.454, 0.0, 0.455, 1.497, 0.0, 0.075, 0.075, dark, 10); box(-0.42, -0.22, 0.94, 1.18, -0.1, 0.1, dark)
            front(0.14, 0.19, iron, -0.44 to 1.0, -0.12 to 0.9, -0.12 to oh, -0.3 to oh, -0.44 to oh - 0.2); front(0.14, 0.19, iron, 0.12 to 0.9, 0.44 to 1.0, 0.42 to 1.4, 0.3 to 1.72, 0.12 to 1.58)
            trim { rod(-0.1, 1.15, 0.14, -0.1, 1.15, 0.24, 0.02, 0.02, dark, 4); rod(-0.1, 1.15, 0.24, -0.1, 1.15, 0.27, 0.11, 0.11, dark, 10); for (i in 0..5) (i * PI / 3).let { t -> rod(0.34 * cos(t), 0.08, 0.34 * sin(t), 0.34 * cos(t), 0.11, 0.34 * sin(t), 0.035, 0.035, rust, 5) } }
        }

        /** SCENARIOS-29: a field gun in its pit, whole: two wheels, a split trail, the shield and the barrel over it. */
        fun fieldGun(oh: Double) {
            val iron = 0; val wood = 1; val rim = 2; val dark = 3; val steel = 4; val spoke = 5
            for (s in listOf(-1.0, 1.0)) wheel(0.15, 0.6, s * 0.84, 0.6, 0.12, rim, spoke, uc = s, spoked = true)
            rod(0.15, 0.6, -0.78, 0.15, 0.6, 0.78, 0.06, 0.06, dark, 6)                                                       // the axle
            for (s in listOf(-1.0, 1.0)) { beam(-len + 0.1, s * 0.4, 0.05, s * 0.2, 0.13, 0.0, listOf(0.16, 0.78), wood, 0.18); box(-len + 0.03, -len + 0.1, 0.0, 0.24, s * 0.4 - 0.12, s * 0.4 + 0.12, iron) }     // the trail and its spades
            for (s in listOf(-1.0, 1.0)) front(0.42, 0.48, iron, s * 0.14 to 0.5, s * 0.72 to 0.44, s * 0.72 to oh - 0.3, s * 0.52 to oh, s * 0.14 to oh)          // the shield, its slot over the barrel
            slope(-0.5, 0.9, 0.0, 0.2, 0.6, listOf(0.78, 1.1), iron, 0.13)                                                          // the cradle
            rod(-0.5, 0.95, 0.0, len - 0.1, 1.41, 0.0, 0.115, 0.085, steel, 12); rod(len - 0.18, 1.39, 0.0, len - 0.05, 1.423, 0.0, 0.115, 0.115, dark, 12)       // the barrel
            box(-0.72, -0.42, 0.78, 1.14, -0.16, 0.16, dark)                                                                     // its breech
            trim {
                for (s in listOf(-1.0, 1.0)) for (h in listOf(0.7, 1.15, 1.55)) box(0.48, 0.495, h, h + 0.06, s * 0.6 - 0.03, s * 0.6 + 0.03, dark)
                rod(-0.3, 1.0, 0.1, -0.3, 1.0, 0.24, 0.02, 0.02, dark, 4); rod(-0.3, 1.0, 0.24, -0.3, 1.0, 0.27, 0.12, 0.12, dark, 10)        // the wheel that lays it
            }
        }

        /** Three charred timbers across each other, one end of each on the ground. */
        fun beams(oh: Double) {
            val deep = oh * 0.36
            beam(-1.9, 0.75, 1.9, 0.3, 0.3, 0.0, listOf(deep, oh * 0.6), 0, deep)
            beam(1.6, 0.78, -0.7, -0.78, 0.26, 0.0, listOf(deep, oh * 0.8), 1, deep)
            beam(-1.5, 0.8, 0.6, -0.78, 0.28, 0.0, listOf(oh, deep), 2, deep)
        }

        /** A burnt armoured hulk over its five cells, its flat top at full height (models stand on it, MOVE-7): its body hangs over its big wheels, and the one it lost lies in the corner it leaves free. */
        fun wreck(oh: Double) {
            val hull = 0; val rust = 1; val deck = 2; val dark = 3; val rib = 4
            val end = own.filter { it.second > 0 }.maxOf { it.first } + 0.5             // where the shorter side stops
            val skirt = oh * 0.36; val knee = oh * 0.54; val roof = oh - 0.12
            /** The body between two heights, [i0] in from the edge of its cells at the lower and [i1] at the upper. */
            fun body(y0: Double, i0: Double, y1: Double, i1: Double, n: Int) {
                fun long(i: Double) = listOf(-len + i, len - i, -wid + i, -i)
                fun short(i: Double) = listOf(-len + i, end - i, -i, wid - i)
                sloped(y0, long(i0), y1, long(i1), n); sloped(y0, short(i0), y1, short(i1), n)
            }
            body(0.34, 0.42, skirt, 0.42, dark); body(skirt, 0.3, knee, 0.1, rust); body(knee, 0.1, roof, 0.14, hull); body(roof, 0.03, oh, 0.03, deck)
            val r = skirt / 2 - 0.06
            for (a in listOf(-0.98, 0.0, 0.98)) wheel(a, r, -wid + 0.26, r, 0.24, dark, rib, uc = -1.0)
            wheel(-0.98, r, wid - 0.26, r, 0.24, dark, rib); rod(end - 0.42, r, wid - 0.44, end - 0.42, r, wid - 0.26, 0.16, 0.16, rib, 8, bare = true)
            // plates bolted on each side, no two torn alike; the ribs they were on show where one is gone. [k] is how far in from the edge of the cells
            fun plate(u0: Double, u1: Double, y0: Double, y1: Double, y2: Double, at: Double, way: Double, lengthways: Boolean, n: Int, k0: Double = 0.06, k1: Double = 0.12) {
                val p = minOf(at - way * k0, at - way * k1); val q = maxOf(at - way * k0, at - way * k1)
                if (lengthways) side(p, q, n, u0 to y0, u1 to y1, u1 to y2, u0 to y2) else front(p, q, n, u0 to y0, u1 to y1, u1 to y2, u0 to y2)
            }
            fun wall(from: Double, to: Double, at: Double, way: Double, lengthways: Boolean, salt: Int) {
                val n = maxOf(1, ((to - from) / 0.62).toInt()); val w = (to - from) / n
                for (i in 0 until n) { val h = (i * 5 + salt * 3) % 7; val u = from + i * w
                    if (h == 3) { for (v in listOf(0.1, 0.5, 0.9)) plate(u + v * w - 0.03, u + v * w + 0.03, knee + 0.04, knee + 0.04, roof, at, way, lengthways, rib, 0.09, 0.14); plate(u + 0.02, u + w - 0.02, roof - 0.22 - 0.1 * (salt % 3), roof - 0.4, roof, at, way, lengthways, deck) }
                    else plate(u + 0.02, u + w - 0.02, knee + 0.04 + 0.06 * (h % 3), knee + 0.04 + 0.05 * ((h + salt) % 4), roof, at, way, lengthways, if (h % 4 == 1) rust else deck)
                    if (h % 3 == 1) trim { plate(u + w * 0.25, u + w * 0.75, roof - 0.42, roof - 0.42, roof - 0.34, at, way, lengthways, dark, 0.045, 0.06) }          // a slit to look through
                }
            }
            wall(-len + 0.14, len - 0.14, -wid, -1.0, true, 1); wall(-len + 0.14, end - 0.14, wid, 1.0, true, 2)
            wall(-wid + 0.14, wid - 0.14, -len, -1.0, false, 3); wall(-wid + 0.14, -0.16, len, 1.0, false, 4); wall(0.0, wid - 0.14, end, 1.0, false, 2)
            trim { wheel(end + 0.5, 0.11, 0.48, r, 0.22, dark, rib, uc = 0.0, uh = 1.0) }                       // the wheel it lost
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
        internal val STORES = setOf(Look.CRATES, Look.AMMO, Look.SHELLS)

        internal fun of(b: Board) = ObstacleShapes(b)
    }
}
