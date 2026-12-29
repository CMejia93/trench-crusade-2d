package tc.engine.sim

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt
import tc.engine.platform.HashSet
import tc.engine.platform.synchronized
import tc.engine.platform.merge

/**
 * Line of Sight and Cover from the models' bodies (Rulebook V1.1 p.15, "Line of Sight", "Partial Line of Sight", "Points on the battlefield"; p.19,
 * "Cover"). Pure functions of the table: nothing here reads a [GameState].
 *
 * A model looks from its eyes ([Geometry.eyeHeight] above the surface it stands on, over the centre of its base). The target's body is the HD-2D
 * picture (decision 4): [Geometry.bodyHeight] high and much narrower than the base, looked at in the nine points of [BODY] (three up, three across at each
 * height; the base, hands and feet are not part of it). SIM-53: all nine lie on the figure, not in the air beside it. A sight line is a straight 3D segment; it is blocked by a wall, by smoke, and by any cell whose top (ground plus
 * obstacle) rises above the segment where the segment crosses it. SIM-68: a landmark, a tower's wall and lava block only the segments that meet their shape ([LandmarkShape]).
 * Models never block Line of Sight. MOVE-17: a deck blocks the segments that cross its slab
 * (its top, with any rail on it, down to its underside, [Deck.low]), not those that pass over or under it. SIM-70: the solid parts of terrain that stand over or beside
 * the cells, such as a lintel, a chimney, a crane's arm or a deck's posts ([SolidParts]), block the segments that meet them. SIM-69: so do low cover, walls and wrecks: what is drawn of them blocks,
 * not their whole cells ([ObstacleShapes]).
 *
 * SIM-50 (Christian, 2026-12-22; the book does not say how a model looks over Cover it touches): an obstacle that a model's base touches, and whose top is
 * below its eyes, does not block that model's sight ([looksOver]); the ground under it does, like everything beyond. What a model sees only that way sees
 * it back, partly, and it is in Cover ([seenOver]). SIM-70: nobody looks over a solid part that way.
 */
object Sight {
    /** A point of a body: [up] as a fraction of its height, [across] as a fraction of its base's radius, to one side or the other of the middle. */
    class BodyPoint(val up: Double, val across: Double)
    /**
     * The points of a body that are looked at, the middle first at each height ([view] stops at the first one seen when that is enough). SIM-53: how far to
     * the side they go was measured on the sprite sheets' first idle frames (`SightPointsTest` in the app): any part of the model counts (p.15), the air beside it does not.
     */
    val BODY: List<BodyPoint> = listOf(0.55 to 0.3, 0.9 to 0.15, 0.2 to 0.1).flatMap { (up, side) -> listOf(BodyPoint(up, 0.0), BodyPoint(up, side), BodyPoint(up, -side)) }
    /** A point on the battlefield is 1mm across and 1mm high (p.15). */
    const val POINT = 0.04
    /** How high a terrain piece must rise above a model's feet to give it Cover (p.19). */
    const val COVER_HEIGHT = 0.5
    /** Height given to an impassable piece set up during the game (Altars of Torment): it gives Cover and hides the low half of a body. */
    const val PIECE_HEIGHT = 1

    /**
     * A cache key for two models on one table: both spots (13 bits a coordinate, hundredths of an inch) and both sizes (6 bits each: the table's number for
     * the base and height pair, [sizeId]). Null when something does not fit (then nothing is cached). Feet heights are not in the key: they follow from
     * the spots and the table.
     */
    private fun key(b: Board, a: Pt, mmA: Int, hmA: Int, t: Pt, mmT: Int, hmT: Int): Long? {
        if (a.x !in 0 until 8192 || a.y !in 0 until 8192 || t.x !in 0 until 8192 || t.y !in 0 until 8192) return null
        val ma = sizeId(b, mmA, hmA, a.up) ?: return null; val mt = sizeId(b, mmT, hmT, t.up) ?: return null
        return (a.x.toLong() shl 51) or (a.y.toLong() shl 38) or (t.x.toLong() shl 25) or (t.y.toLong() shl 12) or (ma.toLong() shl 6) or mt.toLong()
    }
    /** RULES-14: the table's number for a base of `mm` and a body `hm` mm tall (0: from the base), given in the order first seen; null past 64. MOVE-17: a spot on a deck (`up` = 1) has numbers of its own. */
    private fun sizeId(b: Board, mm: Int, hm: Int, up: Int): Int? {
        if (mm !in 0 until 1024 || hm !in 0 until 1024) return null
        val k = (up shl 20) or (mm shl 10) or hm
        b.sightSizes[k]?.let { return it }
        synchronized(b.sightSizes) {
            b.sightSizes[k]?.let { return it }
            if (b.sightSizes.size >= 64) return null
            return b.sightSizes.size.also { b.sightSizes[k] = it }
        }
    }
    private const val CACHE_MAX = 1_000_000
    private const val HAS_VIEW = 4; private const val HAS_COVER = 8; private const val COVER = 16

    private fun remember(b: Board, k: Long, add: Int) {
        if (b.sightCache.size > CACHE_MAX) b.sightCache.clear()
        b.sightCache.merge(k, add) { x, y -> x or y }
    }

    /** [view] remembered per table: what a model at `a` sees of one at `t` (heights are those of the cells they stand on). */
    fun viewCached(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int = 0, hmT: Int = 0): View {
        val k = key(b, a, mmA, hmA, t, mmT, hmT) ?: return view(b, a, ha, mmA, t, ht, mmT, hmA = hmA, hmT = hmT)
        val c = b.sightCache[k]
        if (c != null && c and HAS_VIEW != 0) return View.entries[c and 3]
        val v = view(b, a, ha, mmA, t, ht, mmT, hmA = hmA, hmT = hmT)
        remember(b, k, HAS_VIEW or v.ordinal)
        return v
    }

    /** [cover] remembered per table. */
    fun coverCached(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int = 0, hmT: Int = 0): Boolean {
        val k = key(b, a, mmA, hmA, t, mmT, hmT) ?: return cover(b, a, ha, mmA, t, ht, mmT, hmA, hmT)
        val c = b.sightCache[k]
        if (c != null && c and HAS_COVER != 0) return c and COVER != 0
        val v = cover(b, a, ha, mmA, t, ht, mmT, hmA, hmT)
        remember(b, k, HAS_COVER or (if (v) COVER else 0))
        return v
    }

    /** What a model sees of another. */
    enum class View { NONE, PARTIAL, FULL }

    /**
     * The first (or, with `last`, the last) cell that blocks the segment from (ax, ay, az) to (bx, by, bz), in inches, as `y * width + x`; -1 when the
     * segment is clear. MOVE-17: a deck that blocks it is `width * height` more than its cell ([cellOf]), SIM-70: a solid part over it ([SolidParts]) twice that; with `parts` false none does. Walks every cell the segment crosses (a segment through a corner visits both cells beside it).
     * SIM-50: when a model looks from (ax, ay, az), `base` is its base radius and `feet` the height it stands at, and the obstacles it [looksOver] do not
     * block; `base` is negative for a point, which looks over nothing. APP-250: nor do the obstacles on the cells of `without`.
     */
    fun blocker(b: Board, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, last: Boolean = false, base: Double = -1.0, feet: Double = 0.0,
        without: Set<Pos> = emptySet(), parts: Boolean = true): Int {
        var cx = floor(ax).toInt(); var cy = floor(ay).toInt()
        val ex = floor(bx).toInt(); val ey = floor(by).toInt()
        val dx = bx - ax; val dy = by - ay
        val sx = if (dx > 0) 1 else -1; val sy = if (dy > 0) 1 else -1
        val inf = Double.POSITIVE_INFINITY
        val tdx = if (dx == 0.0) inf else 1.0 / abs(dx)
        val tdy = if (dy == 0.0) inf else 1.0 / abs(dy)
        var tmx = if (dx > 0) (cx + 1 - ax) / dx else if (dx < 0) (ax - cx) / -dx else inf
        var tmy = if (dy > 0) (cy + 1 - ay) / dy else if (dy < 0) (ay - cy) / -dy else inf
        var t0 = 0.0
        var found = -1; val decks = b.decks.isNotEmpty(); val solids = if (parts) b.solidParts else null; val shapes = b.obstacleShapes; val n = b.width * b.height
        var guard = abs(ex - cx) + abs(ey - cy) + 2
        while (true) {
            val end = (cx == ex && cy == ey) || guard-- <= 0
            val t1 = if (end) 1.0 else minOf(tmx, tmy, 1.0)
            if (cx in 0 until b.width && cy in 0 until b.height) {
                val i = cy * b.width + cx
                val z0 = az + (bz - az) * t0; val z1 = az + (bz - az) * t1
                val low = minOf(z0, z1)
                val shape = if (b.filled(i)) null else shapes.on(i)
                var hit = -1
                if (shape != null) {
                    if (b.groundOf(i) > low + 1e-9) hit = i
                    else if (shape.top > low + 1e-9) hit = met(b, shape, ax, ay, az, bx, by, bz, t0, t1, base, feet, without)
                } else if ((b.solid(i) || b.topOf(i) > low + 1e-9 || (b.landmark(i)?.meets(ax, ay, az, bx, by, bz, t0, t1) ?: -1.0) >= 0) && !((base >= 0 || without.isNotEmpty()) && b.groundOf(i) <= low + 1e-9 && Pos(cx, cy).let { looksOver(b, it, ax, ay, az, base, feet) || it in without })) hit = i
                if (hit < 0) {
                    val d = if (decks) b.deckAt(cx, cy) else null; val on = if (d != null) shapes.deck(i) else null
                    if (d != null && low < d.h + (if (on == null) d.ob else 0) - 1e-9 && maxOf(z0, z1) > d.low + 1e-9 &&
                        !(low >= d.h - 1e-9 && Pos(cx, cy, 1).let { looksOver(b, it, ax, ay, az, base, feet) || it in without })) hit = n + i
                    else if (on != null && on.top > low + 1e-9) hit = met(b, on, ax, ay, az, bx, by, bz, t0, t1, base, feet, without).let { if (it < 0) it else n + it }
                    if (hit < 0 && solids != null && solids.near(i, low, maxOf(z0, z1)) && solids.meets(i, ax, ay, az, bx, by, bz, t0, t1) >= 0) hit = 2 * n + i
                }
                if (hit >= 0) { found = hit; if (!last) return found }
            }
            if (end) return found
            if (tmx < tmy) { cx += sx; t0 = tmx; tmx += tdx } else { cy += sy; t0 = tmy; tmy += tdy }
        }
    }

    /** SIM-69: the cell number of the first obstacle in [c] that the segment meets between [t0] and [t1] and that is not looked over ([blocker]); -1 for none. */
    private fun met(b: Board, c: ObstacleShapes.Cell, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, t0: Double, t1: Double, base: Double, feet: Double, without: Set<Pos>): Int {
        val clip = Clip(); val z0 = az + (bz - az) * t0; val z1 = az + (bz - az) * t1; val low = minOf(z0, z1); val high = maxOf(z0, z1)
        for (k in c.blocks) {
            if (low >= k.high || high <= k.low && high != low || k.meets(clip, ax, ay, az, bx, by, bz, t0, t1) < 0) continue
            if (!k.firm && (base >= 0 || without.isNotEmpty()) && (looksOver(b, k.at, ax, ay, az, base, feet) || k.at in without)) continue
            return k.at.y * b.width + k.at.x
        }
        return -1
    }

    /**
     * SIM-50: whether a model with its eyes at (ax, ay, az), a base of radius `base` and its feet at `feet` looks over the obstacle on `p`: its base touches
     * that cell ([Geometry.CONTACT]) and the obstacle's top is above its feet (what it stands on is ground to it) and below its eyes. Walls, smoke and the
     * pieces set up during the game are not obstacles.
     */
    fun looksOver(b: Board, p: Pos, ax: Double, ay: Double, az: Double, base: Double, feet: Double): Boolean {
        if (base < 0 || b.obstacleAt(p) == 0 || b.at(p) == Terrain.WALL || b.hasPiece(p)) return false
        val top = b.heightAt(p)
        if (top <= feet + 1e-9 || top >= az - 1e-9 || (p.up == 0 && b.hasSmoke && b.isSmoke(p))) return false
        val dx = ax - ax.coerceIn(p.x.toDouble(), p.x + 1.0); val dy = ay - ay.coerceIn(p.y.toDouble(), p.y + 1.0)
        return sqrt(dx * dx + dy * dy) - base <= Geometry.CONTACT + Geometry.EPS
    }

    /** APP-204: the cells, on both levels, whose obstacle a model with its eyes at (x, y, eye) [looksOver]: the Eye view does not draw them. */
    fun lookedOver(b: Board, x: Double, y: Double, eye: Double, base: Double, feet: Double): Set<Pos> {
        if (base < 0) return emptySet()
        val reach = base + Geometry.CONTACT + Geometry.EPS
        val found = HashSet<Pos>()
        for (cy in maxOf(0, floor(y - reach).toInt())..minOf(b.height - 1, floor(y + reach).toInt()))
            for (cx in maxOf(0, floor(x - reach).toInt())..minOf(b.width - 1, floor(x + reach).toInt())) {
                val p = Pos(cx, cy); val up = Pos(cx, cy, 1)
                if (looksOver(b, p, x, y, eye, base, feet)) found += p
                if (b.deckOver(p) != null && looksOver(b, up, x, y, eye, base, feet)) found += up
            }
        return found
    }

    /**
     * SIM-50: whether the model at `t` sees some part of the one at `a` only by looking over an obstacle ([looksOver]): then the one at `a` sees it too, partly,
     * and it is in Cover. Parameters as in [view].
     */
    private fun seenOver(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int, hmT: Int): Boolean {
        val tx = Geometry.toInches(t.x); val ty = Geometry.toInches(t.y); val tz = ht + Geometry.eyeHeight(mmT, hmT); val base = Geometry.radius(mmT)
        val reach = base + Geometry.CONTACT + Geometry.EPS
        val near = (floor(tx - reach).toInt()..floor(tx + reach).toInt()).any { x -> (floor(ty - reach).toInt()..floor(ty + reach).toInt()).any { y ->
            x in 0 until b.width && y in 0 until b.height &&
                (looksOver(b, Pos(x, y), tx, ty, tz, base, ht) || (b.deckOver(Pos(x, y)) != null && looksOver(b, Pos(x, y, 1), tx, ty, tz, base, ht)))
        } }
        if (!near) return false
        val ax = Geometry.toInches(a.x); val ay = Geometry.toInches(a.y)
        val len = sqrt((ax - tx) * (ax - tx) + (ay - ty) * (ay - ty))
        val nx = if (len < 1e-9) 1.0 else -(ay - ty) / len; val ny = if (len < 1e-9) 0.0 else (ax - tx) / len
        val r = Geometry.radius(mmA); val body = Geometry.bodyHeight(mmA, hmA)
        for (q in BODY) {
            val x = ax + nx * q.across * r; val y = ay + ny * q.across * r; val z = ha + body * q.up
            if (blocker(b, tx, ty, tz, x, y, z, base = base, feet = ht) < 0 && blocker(b, tx, ty, tz, x, y, z) >= 0) return true
        }
        return false
    }

    /**
     * APP-250: what a model sees of another, for the Eye view: the [points] of its body with a clear sight line, and the cells whose obstacle must not be drawn
     * for them to show ([over]): those the target looks over, when it is seen only that way ([seenOver]).
     */
    class Showing(val points: List<BodyPoint>, val over: Set<Pos>)

    /** APP-250: what shows of the body at `t`, parameters as in [view]: no points when it is not seen. */
    fun showing(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int = 0, hmT: Int = 0): Showing {
        val ax = Geometry.toInches(a.x); val ay = Geometry.toInches(a.y); val az = ha + Geometry.eyeHeight(mmA, hmA)
        val tx = Geometry.toInches(t.x); val ty = Geometry.toInches(t.y)
        val len = sqrt((tx - ax) * (tx - ax) + (ty - ay) * (ty - ay))
        val nx = if (len < 1e-9) 1.0 else -(ty - ay) / len; val ny = if (len < 1e-9) 0.0 else (tx - ax) / len
        val r = Geometry.radius(mmT); val body = Geometry.bodyHeight(mmT, hmT); val base = Geometry.radius(mmA)
        fun clear(without: Set<Pos>) = BODY.filter { q ->
            blocker(b, ax, ay, az, tx + nx * q.across * r, ty + ny * q.across * r, ht + body * q.up, base = base, feet = ha, without = without) < 0
        }
        val seen = clear(emptySet())
        if (seen.isNotEmpty() || !seenOver(b, a, ha, mmA, t, ht, mmT, hmA, hmT)) return Showing(seen, emptySet())
        val over = lookedOver(b, tx, ty, ht + Geometry.eyeHeight(mmT, hmT), Geometry.radius(mmT), ht)
        return Showing(clear(over), over)
    }

    /** The cell a [blocker] number stands for, on the ground for a solid part ([isPart]). */
    private fun cellOf(b: Board, hit: Int): Pos { val n = b.width * b.height; return Pos(hit % n % b.width, hit % n / b.width, if (hit / n == 1) 1 else 0) }
    /** SIM-70: whether a [blocker] number stands for one of the [SolidParts]. */
    private fun isPart(b: Board, hit: Int) = hit >= 2 * b.width * b.height

    /**
     * APP-168: how far along the segment (0 to 1) the first thing that blocks it stands, null when it is clear: where the segment enters the column of the
     * cell [blocker] finds (a wall and smoke have no top) or meets the landmark or the obstacle on it, or the slab of the deck or the solid part (SIM-70) over it when that comes first.
     */
    fun stop(b: Board, ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double): Double? {
        val hit = blocker(b, ax, ay, az, bx, by, bz)
        if (hit < 0) return null
        val p = cellOf(b, hit)
        fun enter(lo: Double, hi: Double): Double? {
            var t0 = 0.0; var t1 = 1.0
            fun side(a: Double, d: Double, l: Double, h: Double) {
                if (d == 0.0) { if (a < l - 1e-9 || a > h + 1e-9) t1 = -1.0; return }
                val u = (l - a) / d; val v = (h - a) / d
                t0 = maxOf(t0, minOf(u, v)); t1 = minOf(t1, maxOf(u, v))
            }
            side(ax, bx - ax, p.x.toDouble(), p.x + 1.0); side(ay, by - ay, p.y.toDouble(), p.y + 1.0); side(az, bz - az, lo, hi)
            return t0.takeIf { t0 <= t1 + 1e-6 }?.coerceAtMost(1.0)
        }
        val open = 1e6
        val i = p.y * b.width + p.x
        fun first(c: ObstacleShapes.Cell) = c.first(ax, ay, az, bx, by, bz).takeIf { it >= 0 }
        val shape = if (b.filled(i)) null else b.obstacleShapes.on(i); val on = b.obstacleShapes.deck(i)
        val ground = if (p.up != 0 || isPart(b, hit)) null else if (shape != null) listOfNotNull(enter(-open, b.groundOf(i).toDouble()), first(shape)).minOrNull() else enter(-open, if (b.solid(i)) open else top(b, p).toDouble())
        val deck = b.deckOver(p.flat)?.let { d -> if (on != null) listOfNotNull(enter(d.low, d.h.toDouble()), if (p.up != 0) first(on) else null).minOrNull() else enter(d.low, (d.h + d.ob).toDouble()) }
        // the stretch over this cell
        var s0 = 0.0; var s1 = 1.0
        fun side(a: Double, d: Double, l: Double) { if (d != 0.0) { val u = (l - a) / d; val v = (l + 1 - a) / d; s0 = maxOf(s0, minOf(u, v)); s1 = minOf(s1, maxOf(u, v)) } }
        side(ax, bx - ax, p.x.toDouble()); side(ay, by - ay, p.y.toDouble())
        val landmark = if (p.up != 0) null else b.landmark(i)?.meets(ax, ay, az, bx, by, bz, s0, s1)?.takeIf { it >= 0 }
        val part = b.solidParts?.meets(i, ax, ay, az, bx, by, bz, s0, s1)?.takeIf { it >= 0 }
        return listOfNotNull(ground, landmark, deck, part).minOrNull() ?: 1.0
    }

    /** The height of the top of cell `p`: its ground plus any obstacle (an impassable piece set up during the game counts [PIECE_HEIGHT] high). */
    fun top(b: Board, p: Pos): Int = b.heightAt(p) + if (b.hasPiece(p)) PIECE_HEIGHT else 0

    /**
     * How much of a body standing at `t` (base `mmT`, feet at `ht`) the eyes of a model at `a` (base `mmA`, feet at `ha`) see: all of it, part of it or
     * nothing. With `whole` false it stops at the first point seen and answers FULL (enough for "has Line of Sight"). `hmA` and `hmT` are the models'
     * heights in mm (RULES-14, [Geometry.bodyHeight]; 0: from the base).
     */
    fun view(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, whole: Boolean = true, hmA: Int = 0, hmT: Int = 0): View {
        val ax = Geometry.toInches(a.x); val ay = Geometry.toInches(a.y); val az = ha + Geometry.eyeHeight(mmA, hmA)
        val tx = Geometry.toInches(t.x); val ty = Geometry.toInches(t.y)
        val len = sqrt((tx - ax) * (tx - ax) + (ty - ay) * (ty - ay))
        if (len < 1e-9 && (b.decks.isEmpty() || a.up == t.up)) return View.FULL
        // MOVE-17: one straight above the other, on the two levels of a deck
        val nx = if (len < 1e-9) 1.0 else -(ty - ay) / len; val ny = if (len < 1e-9) 0.0 else (tx - ax) / len
        val r = Geometry.radius(mmT); val body = Geometry.bodyHeight(mmT, hmT)
        val base = Geometry.radius(mmA)
        var seen = 0; var hidden = 0
        for (q in BODY) {
            val clear = blocker(b, ax, ay, az, tx + nx * q.across * r, ty + ny * q.across * r, ht + body * q.up, base = base, feet = ha) < 0
            if (clear) { if (!whole) return View.FULL; seen++ } else hidden++
        }
        return when { seen == 0 -> if (seenOver(b, a, ha, mmA, t, ht, mmT, hmA, hmT)) View.PARTIAL else View.NONE; hidden == 0 -> View.FULL; else -> View.PARTIAL }
    }

    /** APP-228: whether one of the sight lines [view] looks along is stopped by smoke before anything else. */
    internal fun meetsSmoke(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int, hmT: Int): Boolean {
        val ax = Geometry.toInches(a.x); val ay = Geometry.toInches(a.y); val az = ha + Geometry.eyeHeight(mmA, hmA)
        val tx = Geometry.toInches(t.x); val ty = Geometry.toInches(t.y)
        val len = sqrt((tx - ax) * (tx - ax) + (ty - ay) * (ty - ay))
        if (len < 1e-9) return false
        val r = Geometry.radius(mmT); val body = Geometry.bodyHeight(mmT, hmT); val base = Geometry.radius(mmA)
        return BODY.any { q ->
            val hit = blocker(b, ax, ay, az, tx - (ty - ay) / len * q.across * r, ty + (tx - ax) / len * q.across * r, ht + body * q.up, base = base, feet = ha)
            hit in 0 until b.width * b.height && b.isSmoke(cellOf(b, hit))   // past the ground cells come the decks'
        }
    }

    /** SIM-70: whether a sight line [view] looks along would be clear if the [SolidParts] were not there. */
    internal fun seenWithoutParts(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int, hmT: Int): Boolean {
        val ax = Geometry.toInches(a.x); val ay = Geometry.toInches(a.y); val az = ha + Geometry.eyeHeight(mmA, hmA)
        val tx = Geometry.toInches(t.x); val ty = Geometry.toInches(t.y)
        val len = sqrt((tx - ax) * (tx - ax) + (ty - ay) * (ty - ay))
        if (len < 1e-9) return false
        val r = Geometry.radius(mmT); val body = Geometry.bodyHeight(mmT, hmT); val base = Geometry.radius(mmA)
        return BODY.any { q -> blocker(b, ax, ay, az, tx - (ty - ay) / len * q.across * r, ty + (tx - ax) / len * q.across * r, ht + body * q.up, base = base, feet = ha, parts = false) < 0 }
    }

    /** Whether eyes at (a, az) see the 1mm point `p` (its feet at `hp`), never one inside a landmark or on lava; `base` and `feet` are the looking model's ([blocker]), a negative `base` a point's. */
    fun seesPoint(b: Board, a: Pt, az: Double, p: Pt, hp: Double, base: Double = -1.0, feet: Double = 0.0): Boolean =
        b.landmarkAt(p.cell) == null && blocker(b, Geometry.toInches(a.x), Geometry.toInches(a.y), az, Geometry.toInches(p.x), Geometry.toInches(p.y), hp + POINT, base = base, feet = feet) < 0

    /**
     * Cover (p.19): the target at `t` (feet at `ht`) is on or in contact with a terrain piece at least 1/2" high and at least as wide as its base, and that
     * piece lies between it and the attacker so that it partially blocks the Line of Sight. Read here as: the attacker has a partial Line of Sight, and
     * among the sight lines that are blocked, one is blocked last (nearest the target) by a cell rising 1/2" or more above the target's feet that its
     * base touches ([Geometry.CONTACT], the stand spots' resolution), whose connected run of such cells of the same piece (or one line, [Board.lineGoesOn])
     * measures, across the line of fire, at least the base's width. Smoke hides but is no terrain piece. SIM-71 (Christian, 2026-12-29): standing on a
     * piece is contact, not Cover: a model on it has Cover only from something that rises above its feet and hides part of it.
     * MOVE-17 (Christian, 2026-12-21): a deck gives Cover to a model with more than half its base under it, when it partly blocks the view and is as wide as the
     * base across the line of fire; it gives none to a model standing on it, but the rail or sandbags on it do, like any other piece.
     * SIM-50: a piece both models touch still gives the target Cover, though the attacker looks over it.
     * SIM-70 (Christian, 2026-12-28): a solid part of a piece ([SolidParts]) gives the Cover of the whole piece it belongs to: a line stopped last by it counts when the target
     * touches that piece ([partCovers]).
     * SIM-69 (Christian, 2026-12-29): a line that passes beside what is drawn of a piece is not blocked by it, so its flank gives none; the width of a wall, a hedge, sandbags, a barricade or a
     * fence is that of what is drawn, any other piece's that of its cells ([runWidth]).
     */
    fun cover(b: Board, a: Pt, ha: Double, mmA: Int, t: Pt, ht: Double, mmT: Int, hmA: Int = 0, hmT: Int = 0): Boolean {
        if (!touchesPiece(b, t, ht, Geometry.radius(mmT))) return false
        val ax = Geometry.toInches(a.x); val ay = Geometry.toInches(a.y); val az = ha + Geometry.eyeHeight(mmA, hmA)
        val tx = Geometry.toInches(t.x); val ty = Geometry.toInches(t.y)
        val len = sqrt((tx - ax) * (tx - ax) + (ty - ay) * (ty - ay))
        if (len < 1e-9) return false
        val nx = -(ty - ay) / len; val ny = (tx - ax) / len
        val r = Geometry.radius(mmT); val body = Geometry.bodyHeight(mmT, hmT)
        val base = Geometry.radius(mmA)
        var seen = false
        var pieces: HashSet<Int>? = null; var part = false
        for (q in BODY) {
            val hit = blocker(b, ax, ay, az, tx + nx * q.across * r, ty + ny * q.across * r, ht + body * q.up, last = true)
            if (hit < 0) { seen = true; continue }
            if (!seen) seen = blocker(b, ax, ay, az, tx + nx * q.across * r, ty + ny * q.across * r, ht + body * q.up, base = base, feet = ha) < 0
            val p = cellOf(b, hit)
            if (isPart(b, hit)) { if (!part) part = b.solidParts?.last(p.y * b.width + p.x, ax, ay, az, tx + nx * q.across * r, ty + ny * q.across * r, ht + body * q.up)?.let { partCovers(b, it, t, r, ht, mmT, nx, ny) } == true; continue }
            if (p.up != 0 && b.groundAt(p) > ht + 1 && overhead(b, p, ht)) { if (under(b, t, r, ht)) (pieces ?: HashSet<Int>().also { pieces = it }) += hit; continue }
            if (rises(b, p, ht) && (touches(b, t, r, p) || alongLine(b, t, r, p, ht, ax, ay, tx + nx * q.across * r, ty + ny * q.across * r))) (pieces ?: HashSet<Int>().also { pieces = it }) += hit
        }
        if (!seen && !seenOver(b, a, ha, mmA, t, ht, mmT, hmA, hmT)) return false
        if (part) return true
        val found = pieces ?: return false
        val width = mmT / 25.4
        for (hit in found) if (runWidth(b, cellOf(b, hit), ht, nx, ny) + 1e-9 >= width) return true
        return false
    }

    /**
     * Non Pavebo (Court p.17): a terrain piece would give the base at `t` (feet at `h`) Cover, whoever attacks: it touches one rising 1/2" or more that is
     * at least as wide as the base across the line to it, or more than half of it is under a deck. The same pieces [cover] counts.
     */
    fun sheltered(b: Board, t: Pt, h: Double, mm: Int): Boolean {
        val r = Geometry.radius(mm)
        if (b.decks.isNotEmpty() && under(b, t, r, h)) return true
        val cx = Geometry.toInches(t.x); val cy = Geometry.toInches(t.y); val reach = r + Geometry.CONTACT + Geometry.EPS
        // a deck's posts, like its slab, are judged by the deck; a post stands inside the deck's cell
        for (gx in floor(cx - reach).toInt()..floor(cx + reach).toInt()) for (gy in floor(cy - reach).toInt()..floor(cy + reach).toInt()) for (p in b.solidParts?.under(Pos(gx, gy, 1)).orEmpty()) {
            if (p.kind != SolidPart.Kind.POST) continue
            val dx = (p.x0 + p.x1) / 2 - cx; val dy = p.z0 - cy; val len = sqrt(dx * dx + dy * dy)
            if (partCovers(b, p, t, r, h, mm, if (len < 1e-9) 1.0 else -dy / len, if (len < 1e-9) 0.0 else dx / len)) return true
        }
        for (gx in floor(cx - reach).toInt()..floor(cx + reach).toInt()) for (gy in floor(cy - reach).toInt()..floor(cy + reach).toInt()) {
            if (gx !in 0 until b.width || gy !in 0 until b.height) continue
            val p = Pos(gx, gy).let { if (b.deckOver(it) != null && !overhead(b, it, h)) it.copy(up = 1) else it }
            val whole = b.solidParts?.pieces(gy * b.width + gx).orEmpty()
            val rises = rises(b, p, h); if (!rises && whole.isEmpty() || Geometry.baseToCell(t, r, p) > Geometry.CONTACT + Geometry.EPS) continue
            val dx = cx.coerceIn(gx.toDouble(), gx + 1.0) - cx; val dy = cy.coerceIn(gy.toDouble(), gy + 1.0) - cy
            val len = sqrt(dx * dx + dy * dy)
            val nx = if (len < 1e-9) 1.0 else -dy / len; val ny = if (len < 1e-9) 0.0 else dx / len
            if (rises && runWidth(b, p, h, nx, ny) + 1e-9 >= mm / 25.4 || whole.any { covers(it, h, mm, nx, ny) }) return true
        }
        return false
    }

    /** SIM-70: the piece [w] rises 1/2" or more above feet at `h` and is at least as wide as a base of `mm` across the direction (nx, ny). */
    private fun covers(w: SolidPart.Piece, h: Double, mm: Int, nx: Double, ny: Double): Boolean = w.top >= h + COVER_HEIGHT - 1e-9 && w.width(nx, ny) + 1e-9 >= mm / 25.4

    /**
     * SIM-70: whether the solid part [p] gives the base at `t` the Cover of its piece: it touches any cell of the wall or the dressed piece the part belongs to; for a post or a beam of a deck it touches the post or
     * has more than half its base under the deck (MOVE-17), whose own run of cells is measured.
     */
    private fun partCovers(b: Board, p: SolidPart, t: Pt, r: Double, h: Double, mm: Int, nx: Double, ny: Double): Boolean {
        if (p.piece.deck) return rises(b, p.at, h) && (p.kind == SolidPart.Kind.POST && p.touches(t, r) || under(b, t, r, h)) && runWidth(b, p.at, h, nx, ny) + 1e-9 >= mm / 25.4
        return p.piece.cells.any { Geometry.baseToCell(t, r, it) <= Geometry.CONTACT + Geometry.EPS } && covers(p.piece, h, mm, nx, ny)
    }

    /** SCENARIOS-25: the deck at `p` is over a model with its feet at `h`; false beside its [Deck.solid] body, which is a piece like any other to it, and on or above it. */
    private fun overhead(b: Board, p: Pos, h: Double): Boolean = b.deckOver(p)!!.low >= h - 1e-9

    /** MOVE-17: more than half the base at `t` (feet at `h`) lies under decks. */
    private fun under(b: Board, t: Pt, r: Double, h: Double): Boolean = Geometry.fractionIn(t, r) { c -> b.deckOver(c).let { it != null && it.h > h + 1 } } > 0.5 + 1e-3

    /** Whether the base at `t` (radius `r`, feet at `h`) touches any cell that [rises] above its feet: without one there is no Cover to look for. */
    private fun touchesPiece(b: Board, t: Pt, h: Double, r: Double): Boolean {
        val cx = Geometry.toInches(t.x); val cy = Geometry.toInches(t.y); val reach = r + Geometry.CONTACT + Geometry.EPS
        for (gx in floor(cx - reach).toInt()..floor(cx + reach).toInt()) for (gy in floor(cy - reach).toInt()..floor(cy + reach).toInt()) {
            if (gx !in 0 until b.width || gy !in 0 until b.height) continue
            val p = Pos(gx, gy)
            if (rises(b, p, h) && Geometry.baseToCell(t, r, p) <= Geometry.CONTACT + Geometry.EPS) return true
            if (b.solidParts?.pieces(gy * b.width + gx)?.any { it.top >= h + COVER_HEIGHT - 1e-9 } == true && Geometry.baseToCell(t, r, p) <= Geometry.CONTACT + Geometry.EPS) return true
            if (b.decks.isNotEmpty() && b.deckOver(p).let { it != null && it.h + it.ob >= h + COVER_HEIGHT - 1e-9 }) return true
        }
        return false
    }

    /** A cell that is part of a terrain piece rising at least 1/2" above feet at `h` (bare walls always do; smoke is not terrain). SIM-68: a landmark's cells all rise as high as it does, lava's not at all. */
    internal fun rises(b: Board, p: Pos, h: Double): Boolean {
        if (p.up == 0) b.landmark(p.y * b.width + p.x)?.let { return maxOf(it.top, top(b, p).toDouble()) >= h + COVER_HEIGHT - 1e-9 }
        return b.at(p) == Terrain.WALL || top(b, p) >= h + COVER_HEIGHT - 1e-9
    }

    /** Whether the base at `t` (radius `r`) touches the cell `p`, or, SIM-68, any cell of the landmark `p` is part of: what stands in its middle hides like its edge. */
    private fun touches(b: Board, t: Pt, r: Double, p: Pos): Boolean {
        fun near(c: Pos) = Geometry.baseToCell(t, r, c) <= Geometry.CONTACT + Geometry.EPS
        return near(p) || b.landmarkAt(p)?.cells?.any(::near) == true
    }

    /**
     * SIM-69: whether the line of a wall, a hedge or sandbags that hides the target on the cell [p] goes on beside the sight line from (ax, ay) to (bx, by), within an inch and a half of it, to a cell the base at `t` touches.
     * From a flat angle the sight line leaves what is drawn of it some cells before the target, and it is still one piece the target touches; the far wall of a house is not beside it.
     */
    private fun alongLine(b: Board, t: Pt, r: Double, p: Pos, h: Double, ax: Double, ay: Double, bx: Double, by: Double): Boolean {
        if (b.obstacleShapes.at(p)?.line != true) return false
        val dx = bx - ax; val dy = by - ay; val len = sqrt(dx * dx + dy * dy); if (len < 1e-9) return false
        val seen = HashSet<Pos>(); val q = ArrayDeque<Pos>(); q += p; seen += p
        while (q.isNotEmpty()) {
            val c = q.removeFirst()
            for (y in -1..1) for (x in -1..1) {
                if (!b.lineGoesOn(c, x, y)) continue
                val n = c.step(x, y); val ox = n.x + 0.5 - ax; val oy = n.y + 0.5 - ay
                if (abs(ox * dy - oy * dx) / len > 1.5 || !rises(b, n, h) || !seen.add(n)) continue
                if (touches(b, t, r, n)) return true
                q += n
            }
        }
        return false
    }

    /** How wide, across the direction (nx, ny), the connected run of cells of one piece through `start` that [rises] above `h` is, in inches; SIM-69: a line of it as it is drawn. */
    private fun runWidth(b: Board, start: Pos, h: Double, nx: Double, ny: Double): Double {
        val seen = HashSet<Pos>(); val q = ArrayDeque<Pos>(); q += start; seen += start
        var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE
        while (q.isNotEmpty() && seen.size <= 60) {
            val c = q.removeFirst()
            // SIM-69: a line as wide as it is drawn, where it is the obstacle that rises, not the ground under it
            val line = if (b.groundAt(c) < h + COVER_HEIGHT - 1e-9) b.obstacleShapes.at(c)?.takeIf { it.line } else null; var drawn = false
            for (k in line?.blocks.orEmpty()) if (!k.firm && k.at == c && k.high >= h + COVER_HEIGHT - 1e-9) k.across(nx, ny) { drawn = true; if (it < lo) lo = it; if (it > hi) hi = it }
            if (drawn) { /* as drawn */ } else { val pr = c.x * nx + c.y * ny; lo = minOf(lo, pr + minOf(nx, 0.0) + minOf(ny, 0.0)); hi = maxOf(hi, pr + maxOf(nx, 0.0) + maxOf(ny, 0.0)) }
            // MOVE-17: a deck and what stands under it are two pieces. SIM-71: two pieces side by side do not add up, a line laid end to end is one.
            for (n in b.neighbors(c)) if (n.up == start.up && rises(b, n, h) && (b.featureAt(n) == b.featureAt(c) || b.lineGoesOn(c, n.x - c.x, n.y - c.y)) && seen.add(n)) q += n
        }
        return hi - lo
    }
}

/**
 * APP-228: `a` has no Line of Sight to `b` and smoke is why: a sight line from the eyes of `a` to the body of `b` ([Sight.BODY]) meets smoke before anything
 * else (Rulebook p.31), such as one over the sandbags the lower ones stop at. Only for telling the player; [GameState.sees] is the rule.
 */
fun GameState.smokeHides(a: ModelState, b: ModelState): Boolean = board.hasSmoke && !sees(a, b) &&
    Sight.meetsSmoke(board, a.at, standing(a.at.cell, a), baseMm(a), b.at, standing(b.at.cell, b), baseMm(b), heightMm(a), heightMm(b))

/**
 * SIM-70: `a` has no Line of Sight to `b` only because of the solid parts of terrain ([SolidParts]): without them some of `b`'s body would be seen. Only for telling the player;
 * [GameState.sees] is the rule.
 */
fun GameState.partsHide(a: ModelState, b: ModelState): Boolean = board.solidParts != null && !sees(a, b) &&
    Sight.seenWithoutParts(board, a.at, standing(a.at.cell, a), baseMm(a), b.at, standing(b.at.cell, b), baseMm(b), heightMm(a), heightMm(b))
