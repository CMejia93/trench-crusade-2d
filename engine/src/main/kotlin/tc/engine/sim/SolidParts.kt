package tc.engine.sim

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

/** SIM-70: the stretch of a segment, from [lo] to [hi] of its length, that is inside everything asked of it so far. */
internal class Clip {
    var lo = 0.0; var hi = 0.0
    val open: Boolean get() = hi - lo > EPS
    fun set(t0: Double, t1: Double) { lo = t0; hi = t1 }
    /** Where [at] + [by] * t is more than nothing. */
    fun above(at: Double, by: Double) {
        if (abs(by) < 1e-12) { if (at <= EPS) hi = lo; return }
        val t = -at / by
        if (by > 0) { if (t > lo) lo = t } else if (t < hi) hi = t
    }
    fun between(at: Double, by: Double, low: Double, high: Double) { above(at - low, by); above(high - at, -by) }
    /** Where the point (u + du * t, v + dv * t) is less than [r] from the middle. */
    fun round(u: Double, du: Double, v: Double, dv: Double, r: Double) {
        val k = du * du + dv * dv; val e = u * u + v * v - r * r
        if (k < 1e-12) { if (e >= 0) hi = lo; return }
        val m = (u * du + v * dv) / k; val d = m * m - e / k
        if (d <= 0) { hi = lo; return }
        val s = sqrt(d); lo = maxOf(lo, -m - s); hi = minOf(hi, -m + s)
    }
    companion object { const val EPS = 1e-9 }
}

/** SIM-70: a number from 0 to 1 for a cell, the same for the same table. */
internal fun cellHash(x: Int, y: Int, salt: Int): Double {
    var h = x * 73856093 xor (y * 19349663) xor (salt * 83492791)
    h = h xor (h ushr 13); h *= 1274126177; h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535.0
}

/** Smooth noise from 0 to 1 that changes over about [size] inches; the same for the same table. */
internal fun cellNoise(x: Double, z: Double, size: Double, salt: Int): Double {
    val u = x / size; val v = z / size; val i = floor(u).toInt(); val j = floor(v).toInt()
    fun ease(t: Double) = t * t * (3 - 2 * t)
    val s = ease(u - i); val t = ease(v - j)
    fun mix(a: Double, b: Double, k: Double) = a + (b - a) * k
    return mix(mix(cellHash(i, j, salt), cellHash(i + 1, j, salt), s), mix(cellHash(i, j + 1, salt), cellHash(i + 1, j + 1, salt), s), t)
}

/**
 * SCENARIOS-29: what a ruin was built as, on a table with a [Setting]: what spans its doors and windows, and whether some of its chimney and its roof is left. SIM-69: and the shape of its walls: how high
 * a [course] of them is, how ragged their top ([jag]), and whether they have [piers]. What it is built of is the drawing's.
 */
enum class RuinKind(val course: Double, val jag: Double, val piers: Boolean = false, val timber: Boolean = false, val arches: Boolean = false, val chimney: Boolean = false, val roof: Boolean = false) {
    COTTAGE(0.2, 0.55, timber = true, chimney = true, roof = true), FARMHOUSE(0.15, 0.5, timber = true, chimney = true, roof = true), FACTORY(0.15, 0.6, piers = true, arches = true),
    CHURCH(0.24, 0.6, piers = true, arches = true), VILLA(0.2, 0.5, piers = true, arches = true, roof = true), STATION(0.18, 0.5, piers = true, arches = true, chimney = true, roof = true),
    TOWNHOUSE(0.15, 0.5, timber = true, chimney = true, roof = true), FORT(0.24, 0.6, arches = true);

    /** How far the top of a wall [oh] inches high stands over (or under) that, [t] inches along the line [line]: ragged, in courses, never far from the height the rules give. */
    fun skyline(oh: Double, line: Int, t: Double): Double {
        val swing = cellNoise(t, line * 7.3, 1.9, 61) - 0.45; val bite = cellHash(floor(t * 4).toInt(), line, 62) - 0.5
        val d = if (oh <= 1.0) (swing * 0.25 + bite * 0.2) else (swing * 2.0 * jag + bite * jag * 0.8)
        return (floor(d / course + 0.5) * course).coerceIn(if (oh <= 1.0) -0.2 else -0.5, if (oh <= 1.0) 0.12 else 0.6)
    }

    companion object {
        /** What the ruins of a place were; SCENARIOS-34: and a corner ruin with no [Dress]. Null for a plain table. */
        fun of(s: Setting): Pair<RuinKind, RuinKind>? = when (s) {
            Setting.PLAIN -> null
            Setting.FOREST -> COTTAGE to CHURCH; Setting.FARMYARD -> FARMHOUSE to COTTAGE; Setting.WET_MUD -> COTTAGE to FARMHOUSE
            Setting.STONE_DUST -> FORT to COTTAGE; Setting.CLAY -> FACTORY to FARMHOUSE; Setting.CHALK -> FACTORY to CHURCH
            Setting.COUNTRY -> FARMHOUSE to FARMHOUSE; Setting.GARDEN -> VILLA to VILLA; Setting.TOWN -> TOWNHOUSE to TOWNHOUSE
            Setting.WORKS -> FACTORY to FACTORY; Setting.RAILYARD -> STATION to STATION; Setting.QUAYSIDE -> FACTORY to FACTORY
        }
        /** What the masonry on [p] was part of; null on a plain table and for a pillbox. */
        fun at(b: Board, p: Pos): RuinKind? {
            val (own, other) = of(b.setting) ?: return null; val f = b.featureAt(p)
            return when (f?.dress) {
                Dress.COTTAGE -> COTTAGE; Dress.FARMHOUSE -> FARMHOUSE; Dress.FACTORY -> FACTORY; Dress.CHURCH -> CHURCH; Dress.FORT -> FORT; Dress.PILLBOX -> null
                Dress.VILLA -> VILLA; Dress.STATION -> STATION; Dress.TOWNHOUSE -> TOWNHOUSE
                null -> if (f?.kind == FeatureKind.RUINED_CORNER) other else own
                else -> own
            }
        }
    }
}

/** A straight solid from ([x0], [z0]) to ([x1], [z1]), [thick] across; its underside goes from [foot0] to [foot1] and its top from [top0] to [top1], in inches on the table's scale. */
open class SolidBeam internal constructor(val x0: Double, val z0: Double, val x1: Double, val z1: Double, val thick: Double, val foot0: Double, val foot1: Double, val top0: Double, val top1: Double) {
    val low = minOf(foot0, foot1); val high = maxOf(top0, top1)
    private val long = hypot(x1 - x0, z1 - z0); private val ux = (x1 - x0) / long; private val uz = (z1 - z0) / long
    private val under = (foot1 - foot0) / long; private val over = (top1 - top0) / long
    internal val minX get() = minOf(x0, x1) - abs(uz) * thick / 2; internal val maxX get() = maxOf(x0, x1) + abs(uz) * thick / 2
    internal val minZ get() = minOf(z0, z1) - abs(ux) * thick / 2; internal val maxZ get() = maxOf(z0, z1) + abs(ux) * thick / 2
    /** Its four corners, seen from above. */
    internal inline fun corners(at: (Double, Double) -> Unit) { val ox = uz * thick / 2; val oz = -ux * thick / 2; at(x0 + ox, z0 + oz); at(x0 - ox, z0 - oz); at(x1 + ox, z1 + oz); at(x1 - ox, z1 - oz) }

    /** Leaves in [clip] the stretch of the segment that is inside it, [grow] wider and longer than it is. */
    internal fun clip(clip: Clip, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, grow: Double = 0.0): Clip {
        val px = ax - x0; val pz = ay - z0; val dx = bx - ax; val dz = by - ay
        val u = px * ux + pz * uz; val du = dx * ux + dz * uz; val v = px * uz - pz * ux; val dv = dx * uz - dz * ux; val dy = bz - az
        clip.set(0.0, 1.0); clip.between(u, du, -grow, long + grow); if (!clip.open) return clip
        clip.between(v, dv, -thick / 2 - grow, thick / 2 + grow)
        clip.above(az - foot0 - under * u, dy - under * du); clip.above(top0 + over * u - az, over * du - dy)
        return clip
    }
}

/**
 * SIM-70: a solid part of a terrain piece that stands over or beside the cells the rules give a height: a beam from ([x0], [z0]) to ([x1], [z1]), [thick] across; its underside goes from
 * [foot0] to [foot1] and its top from [top0] to [top1], in inches on the table's scale. [at] is the cell it is built on and [n] tells those of one [kind] there apart.
 */
class SolidPart internal constructor(val kind: Kind, val at: Pos, val n: Int, x0: Double, z0: Double, x1: Double, z1: Double, thick: Double,
    foot0: Double, foot1: Double, top0: Double, top1: Double, /** The terrain piece it is part of, for Cover (Rulebook p.19). */ internal val piece: Piece, internal val feature: TerrainFeature?) : SolidBeam(x0, z0, x1, z1, thick, foot0, foot1, top0, top1) {
    /** What a part is; its colour is the drawing's. */
    enum class Kind {
        /** Over a door or a window: a plain stone, a house's timber, an arch and its haunches. */ LINTEL, TIMBER, ARCH, HAUNCH,
        /** What is left of a roof, and a chimney over its wall: its stack, crown and pot. */ RAFTER, TILE, CHIMNEY, CROWN, POT,
        /** Under a deck; a post also at the corner of a strongpoint. */ POST, JOIST,
        /** Of a piece with a [Dress]: wagon, water tower, crane, barge, windmill. */ BUFFER, SPOUT, MAST, ARM, HOOK, HULL, SAIL, HUB,
        /** A pillbox: over its slits and doors, the edge of its roof and the lip of it, the cross on it. */ HEAD, ROOF, LIP, CROSS,
        /** A landship: its tracks, plates and torn plates. */ TRACK, STEEL, RUST,
        /** A spoil heap: the earth at its foot and higher up, a pit prop. */ EARTH, BANK, PROP, TAIL }
    /** Whether a base of radius [r] at [t] touches it, seen from above. */
    internal fun touches(t: Pt, r: Double): Boolean {
        val x = Geometry.toInches(t.x); val z = Geometry.toInches(t.y)
        return hypot(x - x.coerceIn(minX, maxX), z - z.coerceIn(minZ, maxZ)) - r <= Geometry.CONTACT + Geometry.EPS
    }

    /** The terrain piece a part belongs to: the cells it stands on, its highest point, and whether it is a deck (one cell of it, `up` = 1). */
    internal class Piece(val cells: Set<Pos>, val top: Double, val deck: Boolean = false) {
        /** How wide it is across the direction (nx, ny). */
        fun width(nx: Double, ny: Double): Double { var low = Double.MAX_VALUE; var high = -Double.MAX_VALUE; for (c in cells) { val k = c.x * nx + c.y * ny; low = minOf(low, k); high = maxOf(high, k) }; return high - low + abs(nx) + abs(ny) }
    }
}

/**
 * SIM-70 (Rulebook p.15, "Line of Sight"): the solid parts of a table's terrain that its cells' heights do not say: lintels and arches, rafters and tiles, chimneys, the posts and beams
 * of decks, and what stands out of a crane, a windmill, a water tower, a barge, a wagon, a landship, a spoil heap, a strongpoint and a pillbox. Two read them: [Sight], with all that asks it, and the drawing of the table
 * (`TableMeshes`, `WholePiece`), so what is drawn and what blocks sight are one thing. They stop no model: moving and climbing read the cells.
 *
 * Drawn only, since nothing hides behind it: trim under about 0.1" (the bands, bolts, straps and rails of a dress, wheels, a landship's links, a crane's cable and braces, a mill's slats, ladders,
 * wire, the posts of a trench's lining, level with it), and scatter (`Trim`, Rulebook p.31), a window's bars among it.
 */
class SolidParts private constructor(private val b: Board) {
    private val list = ArrayList<SolidPart>()
    val all: List<SolidPart> get() = list
    private val cells = arrayOfNulls<ArrayList<SolidPart>>(b.width * b.height)
    private val pieces = arrayOfNulls<ArrayList<SolidPart.Piece>>(b.width * b.height)
    private val under: Map<Pos, List<SolidPart>>

    /** The posts and the beam under the deck on [p]. */
    fun under(p: Pos): List<SolidPart> = under[p].orEmpty()
    /** The parts of the piece [f], in the order they were made; [SolidPart.at] says nothing for these. */
    fun of(f: TerrainFeature): List<SolidPart> = list.filter { it.feature === f }
    /** The pieces with a solid part that cell number [i] belongs to; decks are not among them. */
    internal fun pieces(i: Int): List<SolidPart.Piece> = pieces[i].orEmpty()
    /** Whether a part reaches over cell number [i] between the heights [low] and [high]: most cells have none, so sight asks this first. */
    internal fun near(i: Int, low: Double, high: Double): Boolean = foot[i] < high && head[i] > low
    private val foot = DoubleArray(b.width * b.height) { Double.MAX_VALUE }; private val head = DoubleArray(b.width * b.height) { -Double.MAX_VALUE }
    /** The parts that reach over cell number [i]. */
    internal fun over(i: Int): List<SolidPart> = cells[i].orEmpty()

    /**
     * How far along the segment (0 to 1) it first is inside a part over cell number [i], between [t0] and [t1], the part of it over that cell; negative when it meets none. A model may stand where a
     * part is, so one that the segment begins in does not count, nor, with [ends], one it ends in.
     */
    internal fun meets(i: Int, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, t0: Double, t1: Double, ends: Boolean = true): Double {
        val here = cells[i] ?: return -1.0
        val z0 = az + (bz - az) * t0; val z1 = az + (bz - az) * t1; val low = minOf(z0, z1); val high = maxOf(z0, z1)
        var first = Double.MAX_VALUE; var clip: Clip? = null
        for (k in here.indices) {
            val p = here[k]; if (low >= p.high || high <= p.low) continue
            val c = p.clip(clip ?: Clip().also { clip = it }, ax, ay, az, bx, by, bz)
            if (counts(c, ends) && minOf(c.hi, t1) - maxOf(c.lo, t0) > Clip.EPS) first = minOf(first, maxOf(c.lo, t0))
        }
        return if (first == Double.MAX_VALUE) -1.0 else first
    }
    private fun counts(c: Clip, ends: Boolean) = c.open && c.lo > Clip.EPS && (!ends || c.hi < 1 - Clip.EPS)

    /** Of the parts over cell number [i], the one the segment leaves last. */
    internal fun last(i: Int, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double): SolidPart? {
        val c = Clip()
        return over(i).mapNotNull { p -> p.clip(c, ax, ay, az, bx, by, bz).let { if (counts(it, true)) p to it.hi else null } }.maxByOrNull { it.second }?.first
    }

    // ---------- what there is ----------

    /** Parts on their way: a piece is known when all its parts are. */
    private inner class Making(val at: Pos, val on: Set<Pos>, val feature: TerrainFeature? = null, val deck: Boolean = false) {
        private val made = ArrayList<(SolidPart.Piece) -> SolidPart>(); private var top = on.maxOf { b.heightAt(it) }.toDouble()
        fun beam(kind: SolidPart.Kind, x0: Double, z0: Double, x1: Double, z1: Double, thick: Double, foot0: Double, foot1: Double, top0: Double, top1: Double, n: Int = 0) {
            top = maxOf(top, top0, top1); made += { SolidPart(kind, at, n, x0, z0, x1, z1, thick, foot0, foot1, top0, top1, it, feature) }
        }
        /** An upright box. */
        fun box(kind: SolidPart.Kind, x0: Double, x1: Double, y0: Double, y1: Double, z0: Double, z1: Double, n: Int = 0) = beam(kind, x0, (z0 + z1) / 2, x1, (z0 + z1) / 2, z1 - z0, y0, y0, y1, y1, n)
        fun done() {
            if (made.isEmpty()) return
            val piece = SolidPart.Piece(on, top, deck); made.mapTo(list) { it(piece) }
            if (!deck) for (c in on) { val i = c.y * b.width + c.x; (pieces[i] ?: ArrayList<SolidPart.Piece>(1).also { pieces[i] = it }) += piece }
        }
    }

    init {
        for (y in 0 until b.height) for (x in 0 until b.width) for ((dx, dy) in listOf(1 to 0, 0 to 1)) lintel(Pos(x, y), dx, dy)
        for (f in b.features) for (p in f.cells) if (p.up == 0 && b.inBounds(p) && b.lookAt(p) == Look.MASONRY) roof(p)
        if (RuinKind.of(b.setting) != null) for (f in b.features) chimney(f)
        for ((p, d) in b.decks) deck(p, d)
        for (f in b.features) dress(f)
        under = list.filter { it.piece.deck }.groupBy { it.at }
        for (p in list) for (z in maxOf(0, floor(p.minZ + 1e-9).toInt())..minOf(b.height - 1, floor(p.maxZ - 1e-9).toInt())) for (x in maxOf(0, floor(p.minX + 1e-9).toInt())..minOf(b.width - 1, floor(p.maxX - 1e-9).toInt())) {
            val i = z * b.width + x; if (p.high <= b.topOf(i)) continue          // the cell hides all of it
            (cells[i] ?: ArrayList<SolidPart>(2).also { cells[i] = it }) += p; foot[i] = minOf(foot[i], p.low); head[i] = maxOf(head[i], p.high)
        }
    }

    // SIM-48: a table made of twins is the same turned half way round, so what blocks sight on it must be too: a cell and its twin are given one number, and what leans one way here leans the other way there
    private fun twin(p: Pos) = Pos(b.width - 1 - p.x, b.height - 1 - p.y)
    private fun far(p: Pos): Boolean = twin(p).let { t -> p.y > t.y || p.y == t.y && p.x > t.x }
    private fun hash(p: Pos, salt: Int): Double = (if (far(p)) twin(p) else p).let { cellHash(it.x, it.y, salt) }

    /** The cells of the wall through [p] that runs along `dx`, `dy`, [p] among them. */
    private fun wall(p: Pos, dx: Int, dy: Int): List<Pos> {
        val out = arrayListOf(p)
        for (s in listOf(-1, 1)) { var q = p; while (b.lineGoesOn(q, dx * s, dy * s)) { q = q.step(dx * s, dy * s); out += q } }
        return out
    }
    private fun goesOn(p: Pos, dx: Int, dy: Int) = b.lineGoesOn(p, dx, dy)

    /** SCENARIOS-18: the stone over the [Board.opening] beside [p], level with the lower of its two ends, SCENARIOS-29: or what a ruin has there. None where a ladder goes up (MOVE-26). */
    private fun lintel(p: Pos, dx: Int, dy: Int) {
        val open = b.opening(p, dx, dy); if (open.isEmpty() || b.laddered(open)) return
        val end = open.last().step(dx, dy); val g = b.groundAt(p).toDouble(); val top = g + minOf(b.obstacleAt(p), b.obstacleAt(end)) + 0.03
        val ruin = if (b.featureAt(p)?.kind.let { it == FeatureKind.RUINED_BUILDING || it == FeatureKind.RUINED_CORNER }) RuinKind.at(b, p) else null
        // it lies 0.2" into the wall at both ends and stands a little proud of its faces
        val x0 = if (dx != 0) p.x + 0.8 else p.x + 0.5; val z0 = if (dy != 0) p.y + 0.8 else p.y + 0.5; val long = open.size + 0.4
        val m = Making(p, (wall(p, dx, dy) + open + wall(end, dx, dy)).toSet())
        fun at(kind: SolidPart.Kind, k0: Double, k1: Double, thick: Double, t0: Double, t1: Double, deep: Double) = m.beam(kind, x0 + dx * k0, z0 + dy * k0, x0 + dx * k1, z0 + dy * k1, thick, t0 - deep, t1 - deep, t0, t1)
        if (ruin == null) at(SolidPart.Kind.LINTEL, 0.0, long, MASONRY_THICK + 0.08, top, top, LINTEL)
        else if (ruin.timber) { val q = twin(end); val sag = if (q == p) 0.0 else 0.05; val far = p.y > q.y || p.y == q.y && p.x > q.x; at(SolidPart.Kind.TIMBER, -0.1, long + 0.1, MASONRY_THICK + 0.1, if (far) top - sag else top, if (far) top else top - sag, 0.26) }
        else at(SolidPart.Kind.ARCH, 0.0, long, MASONRY_THICK + 0.06, top, top, LINTEL)
        if (ruin?.arches == true && top - g > 2.9) for (k in listOf(0.0, 1.0)) {
            // the haunches of the arch, in the upper corners of the opening; nothing lower than a head, over an opening in a 3" wall too
            val wide = open.size.toDouble(); val under = top - LINTEL + 0.02; val room = under - g - 2.52
            fun haunch(w: Double, down: Double) { val a = 0.2 + (if (k == 0.0) 0.0 else wide - w); at(SolidPart.Kind.HAUNCH, a, a + w, MASONRY_THICK - 0.04, under, under, down) }
            haunch(0.14 * wide, minOf(0.5, room)); haunch(0.26 * wide, minOf(0.26, room * 0.6))
        }
        m.done()
    }

    /** What is left of a roof over the corner [p] of a house: rafters rising inward from the top of the wall, some of its tiles still on them. All of it is over a model's head. */
    private fun roof(p: Pos) {
        val oh = b.obstacleAt(p); if (oh < 3 || RuinKind.at(b, p)?.roof != true) return
        val n = goesOn(p, 0, -1); val s = goesOn(p, 0, 1); val w = goesOn(p, -1, 0); val e = goesOn(p, 1, 0)
        if (!((n || s) && (w || e))) return
        val side = if (far(p)) 1 else -1; val dx = if (w && e) side else if (w) -1 else 1; val dy = if (n && s) side else if (n) -1 else 1
        if (hash(p, 76) < 0.3 || (0..2).any { i -> (0..2).any { k -> b.deckOver(Pos(p.x + dx * i, p.y + dy * k)) != null } }) return
        val m = Making(p, (wall(p, 1, 0) + wall(p, 0, 1)).toSet())
        // the rafters lie on the wall that runs along x and rise away from it
        val y = b.groundAt(p) + oh.toDouble(); val x = p.x + 0.5; val z = p.y + 0.5; val rise = 0.55; val back = 0.45
        fun slope(kind: SolidPart.Kind, x0: Double, wide: Double, from: Double, to: Double, up: Double, deep: Double, k: Int) { val t0 = y + up - from * rise; val t1 = y + up + to * rise; m.beam(kind, x0, z - dy * from, x0, z + dy * to, wide, t0 - deep, t1 - deep, t0, t1, k) }
        for (k in 0..3) slope(SolidPart.Kind.RAFTER, x + dx * (0.05 + k * 0.5), 0.09, back, 1.0 + 0.7 * hash(p, 77 + k), 0.12, 0.1, k)
        m.beam(SolidPart.Kind.RAFTER, x - dx * 0.2, z + dy * 0.55, x + dx * 1.7, z + dy * 0.55, 0.08, y + 0.42, y + 0.38, y + 0.5, y + 0.46, 4)
        for (k in 0..3) { val far = listOf(1.05, 0.8, 0.45, 0.1)[k] * (0.7 + 0.5 * hash(p, 85 + k)); if (far > 0.12) slope(SolidPart.Kind.TILE, x + dx * (0.02 + k * 0.36), 0.36, back + 0.08, far, 0.2, 0.05, k) }
        m.done()
    }

    /** The chimney of the house [f]: in a tall stretch of its wall, away from corners and openings; one that is its own twin, in the middle of the table, has two. */
    private fun chimney(f: TerrainFeature) {
        fun line(p: Pos, ns: Boolean) = if (ns) goesOn(p, 0, -1) && goesOn(p, 0, 1) else goesOn(p, -1, 0) && goesOn(p, 1, 0)
        val fit = f.cells.filter { p -> p.up == 0 && b.inBounds(p) && b.lookAt(p) == Look.MASONRY && b.obstacleAt(p) >= 3 && RuinKind.at(b, p)?.chimney == true && b.featureAt(p) === f &&
            SIDES.none { (dx, dy) -> b.opening(p, dx, dy).isNotEmpty() } && line(p, true) != line(p, false) }
        val p = fit.maxWithOrNull(compareBy({ b.obstacleAt(it) }, { hash(it, 75) })) ?: return
        stack(p, line(p, true)); twin(p).let { if (it != p && it in fit && b.obstacleAt(it) == b.obstacleAt(p)) stack(it, line(it, true)) }
    }
    private fun stack(p: Pos, ns: Boolean) {
        if (if (ns) goesOn(p, -1, 0) || goesOn(p, 1, 0) else goesOn(p, 0, -1) || goesOn(p, 0, 1)) return          // where two walls meet
        val m = Making(p, (if (ns) wall(p, 0, 1) else wall(p, 1, 0)).toSet()); val x = p.x + 0.5; val z = p.y + 0.5; val y = b.heightAt(p).toDouble(); val high = y + 0.75
        m.box(SolidPart.Kind.CHIMNEY, x - 0.36, x + 0.36, y, high, z - 0.36, z + 0.36); m.box(SolidPart.Kind.CROWN, x - 0.42, x + 0.42, high - 0.22, high - 0.08, z - 0.42, z + 0.42)
        if (far(p)) m.box(SolidPart.Kind.POT, x + 0.02, x + 0.2, high, high + 0.16, z - 0.1, z + 0.12) else m.box(SolidPart.Kind.POT, x - 0.2, x - 0.02, high, high + 0.16, z - 0.12, z + 0.1)
        m.done()
    }

    /** MOVE-17: a post down to the ground at each outer side of a deck's cell where one holds it up; SCENARIOS-18: none where a wall does, and then a beam under the floor, let into that wall. */
    private fun deck(p: Pos, d: Deck) {
        val low = d.low; val x0 = p.x.toDouble(); val x1 = x0 + 1; val z0 = p.y.toDouble(); val z1 = z0 + 1; val m = Making(p, setOf(p), deck = true)
        fun joins(dx: Int, dy: Int) = b.decks[p.step(dx, dy)]?.h == d.h
        fun wallAlong(dx: Int, dy: Int): Boolean { var q = p; while (b.decks[q.step(dx, dy)]?.h == d.h) q = q.step(dx, dy); return rests(b, q, dx, dy) }
        val down = wallAlong(0, -1) || wallAlong(0, 1)
        if (down || wallAlong(-1, 0) || wallAlong(1, 0)) {
            // from inside the wall, or the edge of the cell
            fun into(dx: Int, dy: Int) = if (!joins(dx, dy) && rests(b, p, dx, dy)) (1 - MASONRY_THICK) / 2 + 0.1 else 0.0
            val half = BEAM / 2
            if (down) m.box(SolidPart.Kind.JOIST, x0 + 0.5 - half, x0 + 0.5 + half, low - BEAM, low, z0 - into(0, -1), z1 + into(0, 1)) else m.box(SolidPart.Kind.JOIST, x0 - into(-1, 0), x1 + into(1, 0), low - BEAM, low, z0 + 0.5 - half, z0 + 0.5 + half)
        }
        val at = p.flat; val ground = (if (b.at(at) == Terrain.BLOCKER && b.lookAt(at) == Look.NONE) b.heightAt(at) else b.groundAt(at)).toDouble()
        if (d.post && ground < low - 1e-9 && SIDES.none { (dx, dy) -> !joins(dx, dy) && rests(b, p, dx, dy) }) {
            val free = SIDES.filter { (dx, dy) -> !joins(dx, dy) }.map { (dx, dy) -> x0 + 0.5 + dx * (0.5 - POST * 1.5) to z0 + 0.5 + dy * (0.5 - POST * 1.5) }.ifEmpty { listOf(x0 + 0.5 to z0 + 0.5) }
            for ((k, c) in free.withIndex()) m.box(SolidPart.Kind.POST, c.first - POST, c.first + POST, ground, low, c.second - POST, c.second + POST, k)
        }
        m.done()
    }

    /** Where the parts of a piece with a [Dress] go: `a` runs along it from its back to its front and `c` across it, both from its middle, turned with it; heights count from [y]. */
    private inner class Frame(val f: TerrainFeature, cells: List<Pos>, val y: Double = 0.0) {
        private val q = f.turn.mod(4); private val x0 = cells.minOf { it.x }; private val x1 = cells.maxOf { it.x } + 1; private val z0 = cells.minOf { it.y }; private val z1 = cells.maxOf { it.y } + 1
        private val cx = (x0 + x1) / 2.0; private val cz = (z0 + z1) / 2.0
        val len = (if (q % 2 == 0) x1 - x0 else z1 - z0) / 2.0; val wid = (if (q % 2 == 0) z1 - z0 else x1 - x0) / 2.0
        val making = Making(cells.first(), f.cells.filter { b.inBounds(it) }.toSet(), f)
        private fun x(a: Double, c: Double) = cx + when (q) { 0 -> a; 1 -> -c; 2 -> -a; else -> c }
        private fun z(a: Double, c: Double) = cz + when (q) { 0 -> c; 1 -> a; 2 -> -c; else -> -a }
        /** The middle of the cell [p] in this frame. */
        fun at(p: Pos): Pair<Double, Double> { val x = p.x + 0.5 - cx; val z = p.y + 0.5 - cz; return when (q) { 0 -> x to z; 1 -> z to -x; 2 -> -x to -z; else -> -z to x } }
        fun box(kind: SolidPart.Kind, a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double) {
            val xa = x(a0, c0); val xb = x(a1, c1); val za = z(a0, c0); val zb = z(a1, c1)
            making.box(kind, minOf(xa, xb), maxOf(xa, xb), y + y0, y + y1, minOf(za, zb), maxOf(za, zb))
        }
        /** A piece of a side from [a0] to [a1] along and [c0] to [c1] across, its underside from [foot0] to [foot1] and its top from [top0] to [top1]. */
        fun wedge(kind: SolidPart.Kind, a0: Double, a1: Double, c0: Double, c1: Double, foot0: Double, foot1: Double, top0: Double, top1: Double) { val c = (c0 + c1) / 2
            making.beam(kind, x(a0, c), z(a0, c), x(a1, c), z(a1, c), kotlin.math.abs(c1 - c0), y + foot0, y + foot1, y + top0, y + top1) }
        /** A beam [deep] from top to bottom, not below the ground, its top through [tops] at equal steps. */
        fun beam(kind: SolidPart.Kind, a0: Double, c0: Double, a1: Double, c1: Double, thick: Double, tops: List<Double>, deep: Double) {
            val n = tops.size - 1
            fun a(i: Int) = a0 + (a1 - a0) * i / n
            fun c(i: Int) = c0 + (c1 - c0) * i / n
            fun foot(i: Int) = maxOf(0.0, tops[i] - deep)
            for (i in 0 until n) making.beam(kind, x(a(i), c(i)), z(a(i), c(i)), x(a(i + 1), c(i + 1)), z(a(i + 1), c(i + 1)), thick, y + foot(i), y + foot(i + 1), y + tops[i], y + tops[i + 1])
        }
    }

    /** SCENARIOS-20, SCENARIOS-29: what stands out of a piece with a [Dress]. */
    private fun dress(f: TerrainFeature) {
        val dress = f.dress ?: return
        val cells = f.cells.filter { it.up == 0 || dress == Dress.BARGE || dress == Dress.WAGON }.map { it.flat }.ifEmpty { return }
        val fr = Frame(f, cells, if (dress == Dress.WAGON) b.heightAt(f.cells.first()) - 3.0 else 0.0); val sides = listOf(-1.0, 1.0)
        with(fr) { when (dress) {
            Dress.WAGON -> for (e in sides) for (c in listOf(-1.1, 1.1)) { box(SolidPart.Kind.BUFFER, e * len, e * (len + 0.11), 0.82, 0.93, c - 0.06, c + 0.06); box(SolidPart.Kind.BUFFER, e * (len + 0.11), e * (len + 0.16), 0.79, 0.96, c - 0.09, c + 0.09) }
            Dress.WATER_TOWER -> { box(SolidPart.Kind.SPOUT, len, len + 0.7, 2.4, 2.62, -1.2, -0.95); box(SolidPart.Kind.SPOUT, len + 0.5, len + 0.7, 1.7, 2.4, -1.2, -0.95) }
            Dress.CRANE -> {
                box(SolidPart.Kind.MAST, len - 0.695, len - 0.355, 5.1, 7.06, -0.17, 0.17); box(SolidPart.Kind.MAST, len - 0.665, len - 0.385, 7.06, 7.28, -0.14, 0.14); box(SolidPart.Kind.MAST, len - 0.785, len - 0.265, 5.0, 5.1, -0.26, 0.26)                         // on the deck's edge
                beam(SolidPart.Kind.ARM, len - 1.67, 0.0, len + 2.97, 0.0, 0.22, listOf(6.496, 8.964), 0.22); box(SolidPart.Kind.ARM, len + 2.65, len + 2.89, 8.6, 8.84, -0.04, 0.04); box(SolidPart.Kind.ARM, len - 1.72, len - 1.2, 6.18, 6.62, -0.15, 0.15)          // over the quay
                box(SolidPart.Kind.HOOK, len + 2.66, len + 2.88, 4.36, 4.62, -0.09, 0.09)
            }
            Dress.BARGE -> box(SolidPart.Kind.HULL, -len + 0.12, len - 0.12, -1.3, -0.26, -wid + 0.12, wid - 0.12)
            Dress.WINDMILL -> {
                val a = len + 0.22
                beam(SolidPart.Kind.SAIL, a, -2.3, a, 2.3, 0.14, listOf(1.7, 6.7), 0.24); beam(SolidPart.Kind.SAIL, a, -1.9, a, 0.4, 0.14, listOf(6.3, 3.9), 0.24)      // a whole arm, and one snapped off
                box(SolidPart.Kind.HUB, len, len + 0.4, 3.95, 4.45, -0.25, 0.25)
            }
            Dress.PILLBOX -> pillbox(fr, cells)
            Dress.LANDSHIP -> {
                val out = 0.28
                for (s in sides) {
                    fun side(kind: SolidPart.Kind, a0: Double, a1: Double, y0: Double, y1: Double, c0: Double, c1: Double) = box(kind, a0, a1, y0, y1, s * c0, s * c1)
                    // the long lozenge of its sides
                    fun part(a0: Double, a1: Double, foot0: Double, foot1: Double, top0: Double, top1: Double) = wedge(SolidPart.Kind.STEEL, a0, a1, s * wid, s * (wid + out - 0.05), foot0, foot1, top0, top1)
                    part(-len + 0.05, -len + 0.7, 1.5, 0.376, 4.1, 4.9); part(-len + 0.7, -len + 0.9, 0.376, 0.03, 4.9, 4.9); part(-len + 0.9, len - 1.4, 0.03, 0.03, 4.9, 4.9); part(len - 1.4, len - 0.6, 0.03, 0.965, 4.9, 4.9); part(len - 0.6, len + 0.2, 0.965, 1.9, 4.9, 3.7)
                    side(SolidPart.Kind.TRACK, len, len + 0.3, 2.4, 3.9, wid - 0.7, wid - 0.03)                                  // the horns of its nose
                    if (s < 0) { side(SolidPart.Kind.RUST, -0.9, 1.3, 1.5, 3.4, wid + out, wid + 0.45); side(SolidPart.Kind.RUST, -0.5, 1.0, 1.5, 3.4, wid + 0.45, wid + 0.72); side(SolidPart.Kind.STEEL, 1.33, 2.7, 2.38, 2.5, wid + 0.45, wid + 0.57) }     // the sponson and its gun
                }
                box(SolidPart.Kind.TAIL, -len - 0.14, -len + 0.02, 0.2, 4.9, -0.95, -0.05)                                     // the broken track, hanging from the tail and lying out behind it
                beam(SolidPart.Kind.TAIL, -len - 1.3, -0.5, -len - 0.14, -0.5, 0.86, listOf(0.12, 0.2, 1.3), 0.16)
            }
            Dress.SPOIL -> {
                for (s in sides) { box(SolidPart.Kind.EARTH, -len + 1.1, len + 0.3, 0.0, 0.8, s * (wid - 0.02), s * (wid + 0.3)); box(SolidPart.Kind.BANK, -len + 2.3, len + 0.14, 0.8, 2.2, s * (wid - 0.02), s * (wid + 0.14)) }
                box(SolidPart.Kind.EARTH, len - 0.02, len + 0.3, 0.0, 1.0, -wid, wid); box(SolidPart.Kind.BANK, len - 0.02, len + 0.15, 1.0, 2.8, -wid + 0.6, wid - 0.9)
                beam(SolidPart.Kind.PROP, len - 1.6, wid + 0.2, len + 0.1, wid + 0.45, 0.16, listOf(1.9, 0.2), 0.16)
            }
            // the posts at its corners, one of them gone
            Dress.STRONGPOINT -> if (b.setting == Setting.PLAIN || cells.size == f.w * f.h) {
                val top = cells.maxOf { b.groundAt(it) }.toDouble()
                for ((s, e) in listOf(1.0 to -1.0, 1.0 to 1.0, -1.0 to -1.0)) box(SolidPart.Kind.POST, s * (len - 0.1), s * (len + 0.08), 0.0, top, e * (wid - 0.1), e * (wid + 0.08))
            }
            else -> {}
        } }
        fr.making.done()
    }

    /** SCENARIOS-29: what a pillbox has over its slits and doors, the edge of its roof that runs over its walls, and on a table with a setting its lip and the cross its garrison cast on it. */
    private fun pillbox(fr: Frame, cells: List<Pos>) = with(fr) {
        val themed = b.setting != Setting.PLAIN
        for (p in cells) {
            val (a, c) = at(p); val ob = b.obstacleAt(p); if (ob == 0 && abs(a) <= len - 1 && abs(c) <= wid - 1) continue
            box(SolidPart.Kind.ROOF, a - 0.5, a + 0.5, PILLBOX_WALL - 0.02, PILLBOX_ROOF, c - 0.5, c + 0.5)
            if (ob >= 3) continue
            // the outer face leans in: two steps of it, each as far out as it is at its foot
            val low = pillboxHead(ob, themed); val mid = (low + PILLBOX_WALL) / 2
            for ((y0, y1) in listOf(low to mid, mid to PILLBOX_WALL)) { val k = if (themed) PILLBOX_LEAN * y0 / PILLBOX_WALL else 0.0; box(SolidPart.Kind.HEAD, maxOf(a - 0.5, -len + k), minOf(a + 0.5, len - k), y0, y1, maxOf(c - 0.5, -wid + k), minOf(c + 0.5, wid - k)) }
        }
        if (themed) {
            for (s in listOf(-1.0, 1.0)) { box(SolidPart.Kind.LIP, -len - 0.1, len + 0.1, 2.78, 3.08, s * (wid - 0.02), s * (wid + 0.1)); box(SolidPart.Kind.LIP, s * (len - 0.02), s * (len + 0.1), 2.78, 3.08, -wid, wid) }
            box(SolidPart.Kind.CROSS, len - 0.62, len - 0.36, PILLBOX_ROOF, 4.0, -0.13, 0.13); box(SolidPart.Kind.CROSS, len - 0.6, len - 0.38, 3.52, 3.74, -0.4, 0.4)
        }
    }

    companion object {
        /** SCENARIOS-18: how thick a lintel is; its underside is at least 2.6" up, over any model's head. SCENARIOS-6: how thick a masonry wall is, inside its cell. */
        const val LINTEL = 0.3
        const val MASONRY_THICK = 0.6
        /** SCENARIOS-18: how thick the beam under a floor that rests on a wall is; MOVE-17: half the width of a deck's post. */
        const val BEAM = 0.18
        const val POST = 0.08
        /** SCENARIOS-29: how far in the walls of a pillbox lean, in inches, how high they and its slits reach, and the top of the edge of its roof. */
        const val PILLBOX_LEAN = 0.4
        const val PILLBOX_SLIT = 1.75
        const val PILLBOX_WALL = 2.8
        const val PILLBOX_ROOF = 3.04
        /** Where the concrete over a pillbox's slit (with [ob] inches of sill) or door begins. */
        fun pillboxHead(ob: Int, themed: Boolean): Double = if (ob > 0) (if (themed) PILLBOX_SLIT else 2.3) else if (themed) 2.6 else 2.7

        private val SIDES = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

        /** SCENARIOS-18: whether the deck on [q] rests on a masonry wall as high as its underside that runs along its side `dx`, `dy`. */
        fun rests(b: Board, q: Pos, dx: Int, dy: Int): Boolean = q.flat.step(dx, dy).let { w -> b.inBounds(w) && b.lookAt(w) == Look.MASONRY && b.heightAt(w) >= b.decks.getValue(q).low && (b.lineGoesOn(w, dy, dx) || b.lineGoesOn(w, -dy, -dx)) }

        /** The solid parts of [b]; null when it has none. */
        internal fun of(b: Board): SolidParts? = SolidParts(b).takeIf { it.list.isNotEmpty() }
    }
}
