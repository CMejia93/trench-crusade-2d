package tc.engine.sim

import tc.engine.data.ModelDef
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import tc.engine.platform.HashMap
import tc.engine.platform.Math

/**
 * A point on the table in hundredths of an inch (fixed point, so positions compare and hash exactly; docs/tabletop-movement-v1.1.md, decision 1).
 * `x` runs along the columns and `y` along the rows, like [Pos]; the cell `Pos(x, y)` spans x..x+1 inches, so its centre is `Pt(100x + 50, 100y + 50)`.
 */
@kotlinx.serialization.Serializable(with = PtText::class)
data class Pt(val x: Int, val y: Int, val up: Int = 0) {
    /** The terrain cell under this point (MOVE-17: on the point's level, `up`, see [Pos]). */
    val cell: Pos get() = Pos(Math.floorDiv(x, Geometry.UNIT), Math.floorDiv(y, Geometry.UNIT), up)
    /** "x,y", or "x,y,1" on a deck. */
    val text: String get() = if (up == 0) "$x,$y" else "$x,$y,$up"
    override fun hashCode(): Int = 31 * x + y + up * 1_000_003
    override fun toString(): String = if (up == 0) "Pt(x=$x, y=$y)" else "Pt(x=$x, y=$y, up=$up)"

    /** Straight-line distance in inches. */
    fun distTo(o: Pt): Double { val dx = (x - o.x).toDouble(); val dy = (y - o.y).toDouble(); return sqrt(dx * dx + dy * dy) / Geometry.UNIT }

    companion object {
        fun centreOf(c: Pos) = Pt(c.x * Geometry.UNIT + Geometry.UNIT / 2, c.y * Geometry.UNIT + Geometry.UNIT / 2, c.up)
        fun inches(x: Double, y: Double) = Pt((x * Geometry.UNIT).roundToInt(), (y * Geometry.UNIT).roundToInt())
    }
}

/**
 * Tabletop measuring (V1.1 Digital Rulebook pp.15-26): bases are discs of radius mm/50.8 inches, every distance between models is measured between the
 * nearest points of their bases, and a base may not overlap Impassable terrain, a sheer surface above it, another base or the table edge.
 * Pure functions: nothing here reads a [GameState]. Lengths given as `Int` are hundredths of an inch; as `Double`, inches.
 */
object Geometry {
    /** Fixed-point units per inch. */
    const val UNIT = 100
    /** Tolerance in inches for "in contact" and "within": one hundredth of an inch, the resolution of a [Pt]. */
    const val EPS = 0.01
    /** Spacing of the [ClearanceMap] lattice, in hundredths: a quarter inch (it includes every cell centre). */
    const val LATTICE = 25
    /** Bases this close (inches) count as in base contact when placed on the [LATTICE]: the spot nearest the other base may be up to a lattice step off. */
    const val CONTACT = 0.3

    fun inches(n: Int): Int = n * UNIT
    fun toInches(units: Int): Double = units.toDouble() / UNIT
    /** Rulebook p.15, Fractions: a distance halved keeps its fraction (9" becomes 4.5"); rounded down to the hundredth. */
    fun halve(units: Int): Int = units / 2

    /** Radius of a base in inches. */
    fun radius(mm: Int): Double = mm / 50.8

    /**
     * Height of a model's body in inches: the HD-2D picture's height (decision 4), so what the player sees is what Line of Sight uses. RULES-14: the
     * miniature's own height [heightMm] ([ModelDef.heightMm], Christian's `docs/model-heights-v1.1.md`) when known; otherwise, from its base [mm].
     */
    fun bodyHeight(mm: Int, heightMm: Int = 0): Double {
        if (heightMm > 0) return heightMm / 25.4
        val w = 0.9 * max(25, mm) / 25.0
        return w * if (mm >= 50) 1.25 else 1.6
    }
    /** [bodyHeight] of a model with profile [d]. */
    fun bodyHeight(d: ModelDef): Double = bodyHeight(d.baseMm, d.heightMm)
    /** Where a model's eyes are, above the surface it stands on. */
    fun eyeHeight(mm: Int, heightMm: Int = 0): Double = 0.9 * bodyHeight(mm, heightMm)

    // ---------- between bases ----------

    /** Distance between the nearest points of two bases, in inches (0 when they touch or overlap). Rulebook p.15, "Within"; p.20, range. */
    fun edgeDistance(a: Pt, ra: Double, b: Pt, rb: Double): Double = max(0.0, a.distTo(b) - ra - rb)
    /**
     * Distance between the nearest points of two bases standing at heights `ha` and `hb` (inches): the gap across the table and the difference in height
     * together, as a tape measure would take it. Two models 0.5" apart across a 3" cliff are 3.04" apart, not within 1".
     */
    fun edgeDistance(a: Pt, ra: Double, ha: Double, b: Pt, rb: Double, hb: Double): Double {
        val across = edgeDistance(a, ra, b, rb); val up = ha - hb
        return if (up == 0.0) across else sqrt(across * across + up * up)
    }
    /** Signed gap between two bases: negative when they overlap. */
    fun gap(a: Pt, ra: Double, b: Pt, rb: Double): Double = a.distTo(b) - ra - rb
    /** Rulebook p.15, "In Contact". */
    fun inContact(a: Pt, ra: Double, b: Pt, rb: Double): Boolean = gap(a, ra, b, rb) <= EPS
    /** Rulebook p.15, "Within": the nearest points are at most `n` inches apart. */
    fun within(a: Pt, ra: Double, b: Pt, rb: Double, n: Double): Boolean = edgeDistance(a, ra, b, rb) <= n + EPS
    /** Within 1": the distance that rules Charges, Retreats, free strikes and shooting into melee (pp.17-20). */
    fun engaged(a: Pt, ra: Double, b: Pt, rb: Double): Boolean = within(a, ra, b, rb, 1.0)
    /** Distance from a point (a marker, a BLAST centre) to the nearest point of a base, in inches. */
    fun pointToBase(p: Pt, b: Pt, rb: Double): Double = max(0.0, p.distTo(b) - rb)

    /** Distance from a base to the nearest point of a terrain cell, in inches (0 when it touches or overlaps it). */
    fun baseToCell(c: Pt, r: Double, cell: Pos): Double {
        val cx = toInches(c.x); val cy = toInches(c.y)
        val nx = cx.coerceIn(cell.x.toDouble(), cell.x + 1.0); val ny = cy.coerceIn(cell.y.toDouble(), cell.y + 1.0)
        return max(0.0, hypot(cx - nx, cy - ny) - r)
    }

    /**
     * Rulebook p.24, BLAST X": the radius includes height, from the centre of the target's base (or the chosen point) to the closest point of the other
     * base. The centre is at height `hc`; the other base stands at `hb`.
     */
    fun blastDistance(centre: Pt, hc: Double, b: Pt, rb: Double, hb: Double): Double {
        val across = pointToBase(centre, b, rb)
        val up = hc - hb
        return sqrt(across * across + up * up)
    }

    // ---------- bases over terrain cells ----------

    /** The cells a disc of radius `r` (inches) round `c` lies over, each with the area (square inches) of the disc inside it. Cells it only touches are left out. */
    fun coverage(c: Pt, r: Double): Map<Pos, Double> {
        val cx = toInches(c.x); val cy = toInches(c.y)
        val out = LinkedHashMap<Pos, Double>()
        for (gx in floor(cx - r).toInt()..floor(cx + r).toInt()) for (gy in floor(cy - r).toInt()..floor(cy + r).toInt()) {
            val a = discRect(cx, cy, r, gx.toDouble(), gy.toDouble(), gx + 1.0, gy + 1.0)
            if (a > 1e-9) out[Pos(gx, gy)] = a
        }
        return out
    }

    /** Area of the disc (cx, cy, r) inside the rectangle [x0, x1] x [y0, y1], by the midpoint rule over thin vertical strips. */
    private fun discRect(cx: Double, cy: Double, r: Double, x0: Double, y0: Double, x1: Double, y1: Double): Double {
        val lo = max(x0, cx - r); val hi = min(x1, cx + r)
        if (hi <= lo) return 0.0
        val n = 64
        val dx = (hi - lo) / n
        var sum = 0.0
        for (i in 0 until n) {
            val x = lo + (i + 0.5) * dx
            val h = sqrt(max(0.0, r * r - (x - cx) * (x - cx)))
            val len = min(y1, cy + h) - max(y0, cy - h)
            if (len > 0) sum += len * dx
        }
        return sum
    }

    /** Whether a disc overlaps the cell by more than the tolerance (a base may touch a wall face, not reach into it). */
    fun overlaps(c: Pt, r: Double, cell: Pos): Boolean {
        val cx = toInches(c.x); val cy = toInches(c.y)
        val nx = cx.coerceIn(cell.x.toDouble(), cell.x + 1.0); val ny = cy.coerceIn(cell.y.toDouble(), cell.y + 1.0)
        return hypot(cx - nx, cy - ny) < r - EPS
    }

    /** The cells a disc reaches into (see [overlaps]). */
    fun overlapped(c: Pt, r: Double): List<Pos> {
        val cx = toInches(c.x); val cy = toInches(c.y)
        val out = ArrayList<Pos>()
        for (gx in floor(cx - r).toInt()..floor(cx + r).toInt()) for (gy in floor(cy - r).toInt()..floor(cy + r).toInt()) {
            val p = Pos(gx, gy)
            if (overlaps(c, r, p)) out += p
        }
        return out
    }

    /** Rulebook p.19, Moving into Terrain: a model is "in" a piece of terrain when more than half of its base is inside its boundary (here: the cells). */
    fun inCells(c: Pt, r: Double, cells: Set<Pos>): Boolean = fractionIn(c, r) { it in cells } > 0.5 + 1e-3
    /** The share of the base (0..1) over cells that pass `test`. */
    fun fractionIn(c: Pt, r: Double, test: (Pos) -> Boolean): Double {
        val cov = coverage(c, r)
        val total = cov.values.sum()
        return if (total <= 0) 0.0 else cov.entries.sumOf { (p, a) -> if (test(p)) a else 0.0 } / total
    }

    /** Where and how high a base can stand: `ok` with the standing height, or the reason it cannot. */
    data class Placement(val ok: Boolean, val height: Int, val reason: String = "")

    /**
     * Rulebook p.15, Model Placement, and decision 2 of docs/tabletop-movement-v1.1.md. A base centred on `c` with radius `r`:
     * - stands at the height of the cell under its centre, which must be on the table and not Impassable;
     * - lies wholly on the table;
     * - never reaches into an Impassable cell (a `WALL` or a deployed piece);
     * - never reaches into a cell more than 1" above its standing height (a sheer surface: Rulebook p.19 treats up to 1" as Open terrain), unless that
     *   step is a trench wall of up to 3" (one of the two cells is a `TRENCH`);
     * - has more than half of its area on ground at its own height or up to 1" below it (the rest may hang "in the air" over a drop);
     * - when `standing` (finishing a move, not passing over): is not centred on an obstacle that is not stood on (sandbags, hedges, low walls, barrels,
     *   crates, pillars: [Look.standable]) and does not reach into one that rises above its standing height. Touching it is fine (contact gives
     *   Cover, p.19); crossing it is unchanged (up to 1" is Open terrain), so a model moves over a sandbag line but cannot stop on it (MOVE-3).
     * MOVE-6: a base of 60mm or more whose centre is over a lower cell may still stand on the level more than half of it is on ([raised]).
     * MOVE-17: a point with `up` = 1 is on the deck there. Under each cell of the base lies the level met from the standing height ([Board.surface]), and a body
     * `body` inches tall must fit under every deck the base reaches under ([Board.roomUnder]; 0: not looked at).
     * Other bases are not checked here (the game state knows where they are).
     */
    fun place(board: Board, c: Pt, r: Double, standing: Boolean = true, body: Double = 0.0): Placement {
        val own = placeOnCell(board, c, r, standing, body)
        return if (own.ok || !standing || c.up != 0 || r < radius(RAISED_MM) - EPS) own else raised(board, c, r, body) ?: own
    }

    /**
     * MOVE-6: the smallest base, in mm, that can stand on a level its centre is not over. A smaller one always finds room with its centre on the level
     * (PlacementScanTest, every table).
     */
    const val RAISED_MM = 60

    /**
     * MOVE-6, Rulebook p.15 (Model Placement: "more than half of the model's base is on the battlefield or in terrain"): the level above the cell under the centre
     * that holds more than half of the base, when the whole base is on the table and clear of Impassable cells, and no cell under it rises more than 1" above that
     * level or is an obstacle above it. Null when there is none.
     */
    private fun raised(board: Board, c: Pt, r: Double, body: Double): Placement? {
        val centre = c.cell
        if (!board.inBounds(centre)) return null
        val cells = overlapped(c, r)
        if (cells.any { !board.inBounds(it) || !board.passable(it) }) return null
        val h = cells.map { board.heightAt(it) }.distinct().firstOrNull { l -> l > board.heightAt(centre) && fractionIn(c, r) { board.heightAt(it) == l && board.standableAt(it) } > 0.5 + 1e-3 } ?: return null
        if (cells.any { board.heightAt(it) > h + 1 || (board.heightAt(it) > h && !board.standableAt(it)) }) return null
        if (body > 0 && cells.any { !board.roomUnder(it, h, body) }) return null
        return Placement(true, h)
    }

    private fun placeOnCell(board: Board, c: Pt, r: Double, standing: Boolean, body: Double): Placement {
        val centre = c.cell
        if (!board.inBounds(centre)) return Placement(false, 0, "off the table")
        if (!board.passable(centre)) return Placement(false, 0, "impassable")
        val cx = toInches(c.x); val cy = toInches(c.y)
        if (cx - r < -EPS || cy - r < -EPS || cx + r > board.width + EPS || cy + r > board.height + EPS) return Placement(false, 0, "off the table edge")
        if (standing && !board.standableAt(centre)) return Placement(false, board.heightAt(centre), "on an obstacle")
        val h = board.heightAt(centre)
        val trenchHere = board.at(centre) == Terrain.TRENCH
        var lowCells = false
        for (q in overlapped(c, r)) {
            if (!board.inBounds(q)) return Placement(false, h, "off the table edge")
            val p = if (q.x == centre.x && q.y == centre.y) centre else board.surface(q.x, q.y, h)
            if (p.up == 0 && body > 0 && !board.roomUnder(p, h, body)) return Placement(false, h, "no room under a deck")
            if (!board.passable(p)) return Placement(false, h, "impassable")
            val step = board.heightAt(p) - h
            if (standing && step > 0 && !board.standableAt(p)) return Placement(false, h, "into an obstacle")
            if (step > 1 && !((trenchHere || board.at(p) == Terrain.TRENCH) && step <= 3)) return Placement(false, h, "sheer surface")
            if (step < -1) lowCells = true
        }
        if (lowCells && fractionIn(c, r) { board.inBounds(it) && board.heightAt(board.surface(it.x, it.y, h)) >= h - 1 } <= 0.5 + 1e-3) return Placement(false, h, "more than half in the air")
        return Placement(true, h)
    }

    // ---------- openings and jumps ----------

    /** Rulebook p.19, Moving through Openings: an opening at least half the base wide lets the model through. Widths in inches. */
    fun canPass(openingIn: Double, mm: Int): Boolean = openingIn + 1e-9 >= mm / 25.4 / 2
    /** Rulebook p.19: a model cannot finish a move in an opening narrower than its base. */
    fun canStop(openingIn: Double, mm: Int): Boolean = openingIn + 1e-9 >= mm / 25.4

    /**
     * Rulebook p.20, Jumping Over Gaps (hundredths of an inch): the gap is at least as wide as the base and no wider than half the Movement Characteristic
     * `move`; the far side being higher adds its height (`climb`) to the jump, and the move up to the gap plus that modified jump must fit in the distance the
     * model can be moved (`allowance`, the Movement unless a Dash or standing up changes it). Depth (at least 1") is the caller's.
     */
    fun canJump(gap: Int, move: Int, movedSoFar: Int, climb: Int, baseMm: Int, allowance: Int = move): Boolean {
        if (gap < (baseMm / 25.4 * UNIT).roundToInt()) return false
        return gap <= halve(move) && movedSoFar + gap + max(0, climb) <= allowance
    }
}

/**
 * Where a base of `mm` can stand on `board`, on a quarter-inch lattice (it includes every cell centre). `canStop`: the whole base fits ([Geometry.place]).
 * `canPass`: half the base fits (Rulebook p.19, openings at least half the base wide), so a moving model squeezes through gaps it cannot stop in.
 * Built once per board and base size; other models are not in it.
 */
/** MOVE-17: with decks on the table it answers for both levels (a point or cell with `up` = 1 is on the deck), for a body `body` inches tall. */
class ClearanceMap(val board: Board, val mm: Int, val body: Double = Geometry.bodyHeight(mm)) {
    private val step = Geometry.LATTICE
    val cols = board.width * Geometry.UNIT / step + 1
    val rows = board.height * Geometry.UNIT / step + 1
    private val levels = if (board.decks.isEmpty()) 1 else 2
    private val area = board.width * board.height
    private val stop = BooleanArray(cols * rows * levels)
    private val pass = BooleanArray(cols * rows * levels)
    // half the base clear of Impassable cells and the table edge, whatever the heights: the width test along a step ([lineClear])
    private val wide = BooleanArray(cols * rows * levels)

    init {
        val r = Geometry.radius(mm)
        for (up in 0 until levels) for (j in 0 until rows) for (i in 0 until cols) {
            val p = Pt(i * step, j * step, up)
            if (up != 0 && !board.inBounds(p.cell)) continue
            val k = (up * rows + j) * cols + i
            stop[k] = Geometry.place(board, p, r, body = body).let { it.ok && it.height == board.heightAt(p.cell) }
            pass[k] = stop[k] || Geometry.place(board, p, r / 2, standing = false, body = body).ok
            wide[k] = pass[k] || (if (levels == 1) Geometry.overlapped(p, r / 2).all { board.inBounds(it) && board.passable(it) } else clearAt(p, r / 2))
        }
    }

    /** Half the base clear at `p` on a table with decks: no Impassable cell on the level it is on, and room for the body under every deck above that. */
    private fun clearAt(p: Pt, r: Double): Boolean {
        val c = p.cell
        if (!board.inBounds(c)) return false
        val h = board.heightAt(c)
        return Geometry.overlapped(p, r).all { q ->
            board.inBounds(q) && (if (q.x == c.x && q.y == c.y) c else board.surface(q.x, q.y, h)).let { board.passable(it) && (it.up != 0 || board.roomUnder(it, h, body)) }
        }
    }

    /** The lattice point nearest to `p`. */
    fun snap(p: Pt): Pt = Pt(Math.floorDiv(p.x + step / 2, step) * step, Math.floorDiv(p.y + step / 2, step) * step, p.up)
    private fun idx(p: Pt): Int { val s = snap(p); val i = s.x / step; val j = s.y / step; return if (s.x < 0 || s.y < 0 || i >= cols || j >= rows || s.up >= levels) -1 else (s.up * rows + j) * cols + i }
    private fun cellIdx(c: Pos): Int = c.up * area + c.y * board.width + c.x
    /**
     * The whole base fits at `p` ([Geometry.place]). Lattice points are read from the map; any other point (the [EDGE_SPOTS]) is worked out once
     * and kept.
     */
    fun canStop(p: Pt): Boolean {
        if (p.x % step == 0 && p.y % step == 0) return idx(p).let { it >= 0 && stop[it] }
        return offLattice.getOrPut(p) { Geometry.place(board, p, Geometry.radius(mm), body = body).let { it.ok && it.height == height(p.cell) } }
    }
    private val offLattice = HashMap<Pt, Boolean>()
    fun canPass(p: Pt): Boolean = idx(p).let { it >= 0 && pass[it] }

    /** The lattice points of cell `c` (a quarter inch apart, the cell centre included), nearest the centre first, then its [EDGE_SPOTS]. */
    fun spots(c: Pos): List<Pt> = ALL_SPOTS.map { Pt(c.x * Geometry.UNIT + it.x, c.y * Geometry.UNIT + it.y, c.up) }
    private val anyStop = BooleanArray(area * levels) { k -> cellOf(k).let { c -> board.inBounds(c) && spots(c).any { canStop(it) } } }
    private val anyPass = BooleanArray(area * levels) { k -> cellOf(k).let { c -> board.inBounds(c) && spots(c).any { canPass(it) } } }
    private fun cellOf(k: Int): Pos = Pos(k % area % board.width, k % area / board.width, k / area)
    /**
     * MOVE-6: the cells this base can only stand in on a level above them ([Geometry.raised]), with that level; null when there are none. A cell that also has room
     * at its own height keeps it, so a base stands at one height in each cell.
     */
    private val raised: Map<Pos, Int>? = if (mm < Geometry.RAISED_MM) null else HashMap<Pos, Int>().also { out ->
        val r = Geometry.radius(mm)
        for (y in 0 until board.height) for (x in 0 until board.width) {
            val c = Pos(x, y); val k = y * board.width + x
            if (anyStop[k]) continue
            for (p in spots(c)) {
                val pl = Geometry.place(board, p, r, body = body)
                if (!pl.ok || out.getOrPut(c) { pl.height } != pl.height) continue
                anyStop[k] = true; anyPass[k] = true
                if (p.x % step == 0 && p.y % step == 0) { val i = idx(p); stop[i] = true; pass[i] = true; wide[i] = true }
            }
        }
        offLattice.clear()
    }.takeIf { it.isNotEmpty() }
    /** The height this base stands at in cell `c`: the cell's own, or the level it reaches onto from there (MOVE-6). */
    fun height(c: Pos): Int = (if (c.up == 0) raised?.get(c) else null) ?: board.heightAt(c)
    /** The base can stand somewhere in cell `c` (on one of its [spots]). */
    fun stopsIn(c: Pos): Boolean = board.inBounds(c) && anyStop[cellIdx(c)]
    /** The base can pass over cell `c` somewhere (half of it fits, Rulebook p.19). */
    fun passesIn(c: Pos): Boolean = board.inBounds(c) && anyPass[cellIdx(c)]

    /**
     * Rulebook p.19, Moving through Openings, along the way and not only at the cells (MOVE-3): half the base stays clear of Impassable terrain and the
     * table edge on every lattice point of the straight segment from `a` to `b`. A diagonal step between two walls meeting at a corner fails here, as a
     * zero-width gap. Heights are left to the step rules (climbs, drops, jumps), which the cells already answer.
     */
    fun lineClear(a: Pt, b: Pt): Boolean {
        val dx = b.x - a.x; val dy = b.y - a.y
        val n = maxOf(1, Math.ceil(hypot(dx.toDouble(), dy.toDouble()) / step).toInt())
        if (levels == 1) { for (i in 0..n) { val k = idx(Pt(a.x + dx * i / n, a.y + dy * i / n)); if (k < 0 || !wide[k]) return false }; return true }
        // MOVE-17: between the ends, the level met from the height of the point before
        var h = if (board.inBounds(a.cell)) board.heightAt(a.cell) else return false
        for (i in 0..n) {
            val q = snap(Pt(a.x + dx * i / n, a.y + dy * i / n))
            val c = if (i == 0) a.cell else if (i == n) b.cell else q.cell.let { if (it.x == b.cell.x && it.y == b.cell.y) b.cell else if (it.x == a.cell.x && it.y == a.cell.y) a.cell else if (board.inBounds(it.flat)) board.surface(it.x, it.y, h) else return false }
            if (!board.inBounds(c)) return false
            // the lattice point beside an end may belong to the next cell, where that level may not be
            val at = q.copy(up = c.up).let { if (board.inBounds(it.cell)) it else q.cell.flat.let { g -> if (!board.inBounds(g)) return false else q.copy(up = board.surface(g.x, g.y, board.heightAt(c)).up) } }
            val k = idx(at)
            if (k < 0 || !wide[k]) return false
            h = board.heightAt(at.cell)
        }
        return true
    }

    // for each cell, the 8 neighbour steps that keep half the base clear (bit per direction), worked out on first use
    private val edges = IntArray(area * levels) { -1 }

    /**
     * A step from cell `a` to the neighbouring cell `b` keeps half the base clear the whole way ([lineClear]): centre to centre, or else between some
     * pair of spots of the two cells where half the base fits. Cells further apart are tested centre to centre.
     */
    fun passesBetween(a: Pos, b: Pos): Boolean {
        if (!board.inBounds(a) || !board.inBounds(b)) return false
        val dx = b.x - a.x; val dy = b.y - a.y
        if (dx == 0 && dy == 0) return a.up == b.up
        if (abs(dx) > 1 || abs(dy) > 1) return lineClear(Pt.centreOf(a), Pt.centreOf(b))
        val k = cellIdx(a)
        var e = edges[k]
        if (e < 0) {
            e = 0
            for (up in 0 until levels) for ((d, dir) in DIRS.withIndex()) if (edgeClear(a, Pos(a.x + dir.x, a.y + dir.y, up))) e = e or (1 shl (d + 8 * up))
            edges[k] = e
        }
        return e and (1 shl (DIRS.indexOf(Pos(dx, dy)) + 8 * b.up)) != 0
    }

    private fun edgeClear(a: Pos, b: Pos): Boolean {
        if (!board.inBounds(b)) return false
        if (lineClear(Pt.centreOf(a), Pt.centreOf(b))) return true
        val sa = spots(a).filter { idx(it).let { k -> k >= 0 && wide[k] } }; val sb = spots(b).filter { idx(it).let { k -> k >= 0 && wide[k] } }
        // MOVE-17: up onto a deck or down from it beside its edge: a tall body cannot reach under the deck on the way, and does not have to
        if ((a.up != 0 || b.up != 0) && (a.x == b.x || a.y == b.y) && abs(board.heightAt(a) - board.heightAt(b)) > 1) return sa.isNotEmpty() && sb.isNotEmpty()
        return sa.any { p -> sb.any { q -> lineClear(p, q) } }
    }

    companion object {
        private val DIRS = listOf(Pos(-1, -1), Pos(0, -1), Pos(1, -1), Pos(-1, 0), Pos(1, 0), Pos(-1, 1), Pos(0, 1), Pos(1, 1))
        /** Offsets of the lattice points inside a cell, nearest its centre first. */
        val SPOTS: List<Pt> = (0 until Geometry.UNIT step Geometry.LATTICE).flatMap { x -> (0 until Geometry.UNIT step Geometry.LATTICE).map { y -> Pt(x, y) } }
            .sortedWith(compareBy({ (it.x - Geometry.UNIT / 2) * (it.x - Geometry.UNIT / 2) + (it.y - Geometry.UNIT / 2) * (it.y - Geometry.UNIT / 2) }, { it.x }, { it.y }))
        /**
         * MOVE-4 (Rulebook p.15, Model Placement): points on the far edges of a cell (0.99" in), used only when no lattice point of the cell fits. A base
         * in the inside corner of an L-shaped floor (the Corner ruin's 3" floor) has to sit with its centre right on the corner of the cells to clear
         * both walls; on the lattice that point belongs to the cell outside the floor, so the base was read as standing on the ground below and
         * refused, although three quarters of it are on the floor. 0.99" keeps the centre, and so the standing height, on the floor's cell.
         */
        val EDGE_SPOTS: List<Pt> = run {
            val e = Geometry.UNIT - 1
            val offs = (0 until Geometry.UNIT step Geometry.LATTICE).toList() + e
            offs.flatMap { x -> offs.map { y -> Pt(x, y) } }.filter { it.x == e || it.y == e }
                .sortedWith(compareBy({ (it.x - Geometry.UNIT / 2) * (it.x - Geometry.UNIT / 2) + (it.y - Geometry.UNIT / 2) * (it.y - Geometry.UNIT / 2) }, { it.x }, { it.y }))
        }
        /** [SPOTS] then [EDGE_SPOTS]. */
        val ALL_SPOTS: List<Pt> = SPOTS + EDGE_SPOTS
    }
}
