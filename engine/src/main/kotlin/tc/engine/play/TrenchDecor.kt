package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Dress
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * SCENARIOS-15: what lies about in the trenches: lanterns, ammunition boxes, shovels, ladders, sign boards, wire spools, sacks, puddles and pipes along the
 * walls of the zone trenches and the dug ones. Scatter terrain is decorative and ignored (Rulebook p.31): only the two views read this, never the rules,
 * sight, movement, deployment, the AI or the map files, and nothing of it is kept on the [Board].
 */
object TrenchDecor {
    /** A picture's place in its layer of the terrain atlas, in texels (`tools/terrain/decor.py`). */
    data class Rect(val x: Int, val y: Int, val w: Int, val h: Int)

    /** How a thing is drawn in 3D: flat against the wall, leaning on it with its foot [Kind.foot] inches out, flat on the floor, or a low box or drum. */
    enum class Form { HUNG, LEANING, FLAT, BOX, DRUM }

    /**
     * [face] is its picture from the side ([Surface.DECOR_FACE]), [top] from above, the wall at the upper edge ([Surface.DECOR_TOP]). [foot]: how far a
     * leaning thing's foot stands from the wall; [low]: how high the lower edge of one on the wall hangs over the floor.
     */
    enum class Kind(val form: Form, val face: Rect?, val top: Rect, val foot: Double = 0.0, val low: Double = 0.0) {
        LANTERN(Form.HUNG, Rect(56, 78, 14, 28), Rect(110, 56, 14, 14), low = 1.3),
        AMMO(Form.BOX, Rect(80, 22, 36, 18), Rect(62, 28, 36, 22)),
        SHOVEL(Form.LEANING, Rect(36, 78, 16, 50), Rect(90, 56, 16, 24), foot = 0.35),
        LADDER(Form.LEANING, Rect(2, 2, 30, 120), Rect(94, 2, 30, 22), foot = 0.45),
        SIGN(Form.HUNG, Rect(36, 22, 40, 28), Rect(46, 56, 40, 12), low = 1.2),
        SPOOL(Form.DRUM, Rect(36, 58, 77, 18), Rect(100, 28, 24, 24)),
        SACKS(Form.BOX, Rect(80, 43, 40, 13), Rect(2, 56, 40, 24)),
        PUDDLE(Form.FLAT, null, Rect(2, 18, 56, 34)),
        PIPES(Form.HUNG, Rect(36, 2, 88, 16), Rect(2, 2, 88, 12), low = 0.35);

        /** Its length along the wall and its reach out from it, in inches. */
        val along: Double get() = inches(top.w)
        val out: Double get() = maxOf(inches(top.h), foot) + GAP
        /** How high it stands or hangs over the floor. */
        val height: Double get() = when (form) {
            Form.HUNG -> low + inches(face!!.h)
            Form.LEANING -> inches(face!!.h).let { sqrt(it * it - (foot - PROUD) * (foot - PROUD)) }
            Form.FLAT -> 0.0
            Form.BOX, Form.DRUM -> inches(face!!.h)
        }
    }

    /**
     * One thing: [kind], the spot on the wall's foot it stands at ([x], [y], in inches on the table, in the middle of [cell]'s side) and the way the wall lies
     * from the corridor ([wx], [wy]: one of them -1 or 1). [floor] is the corridor's height there.
     */
    data class Item(val kind: Kind, val x: Double, val y: Double, val wx: Int, val wy: Int, val cell: Pos, val floor: Int) {
        /** Quarter turns clockwise of the picture from above, whose upper edge is at the wall: 0 the wall to the north, 1 east, 2 south, 3 west. */
        val turn: Int get() = if (wy < 0) 0 else if (wx > 0) 1 else if (wy > 0) 2 else 3
        /** The cells of the corridor it lies on. */
        val cells: List<Pos> get() = if (kind.along <= 1.0) listOf(cell) else (-1..1).map { Pos(cell.x + it * abs(wy), cell.y + it * abs(wx)) }
    }

    /** The picture's size on the table: the atlas has the same texels to the inch as the surfaces. */
    fun inches(px: Int): Double = px * Surface.TILE_INCHES / TILE
    /** The atlas's tile, in texels, that [Rect]s are measured in. */
    const val TILE = 128
    /** The gap between the wall and what stands on the floor. */
    const val GAP = 0.05
    /** How far in front of the wall a picture on it is drawn, and over the floor one that lies flat, so neither flickers. */
    const val PROUD = 0.02
    /** Inches of corridor to one thing, and the least room between two. */
    const val EVERY = 5.0
    const val APART = 2.5

    // the last table worked out: the views ask again for the same board each time they are drawn
    private var last: Pair<Board, List<Item>>? = null

    /** The things in the trenches of [board]: the same for the same table, and half-turn symmetric where its zone trenches are. What an Altar or a gun stands on, or fire burns, is left out. */
    fun of(board: Board): List<Item> {
        last?.let { (b, l) -> if (b === board) return l }
        return place(board).filter { i -> i.cells.none { it in board.pieces || board.ablaze(it) || it in board.elements } }.also { last = board to it }
    }

    private class Slot(val p: Pos, val wx: Int, val wy: Int, val rise: Int) { val x get() = p.x + 0.5 + wx * 0.5; val y get() = p.y + 0.5 + wy * 0.5 }

    private fun corridor(b: Board, p: Pos) = b.inBounds(p) && b.at(p) == Terrain.TRENCH && (b.groundAt(p) < 0 || Maps.isZoneTrench(b.featureAt(p))) && b.featureAt(p)?.dress != Dress.CANAL

    /** The wall on one side of a corridor cell, or null: no wall 2" high, scatter or a deck in the way, an objective, a ladder that is climbed. */
    private fun slot(b: Board, p: Pos, wx: Int, wy: Int): Slot? {
        val n = Pos(p.x + wx, p.y + wy)
        if (!corridor(b, p) || !b.inBounds(n) || b.at(n) == Terrain.TRENCH || b.at(n) == Terrain.WALL && !b.isRim(n)) return null
        if (b.obstacleAt(p) > 0 || b.lookAt(p) != Look.NONE || b.deckOver(p) != null || b.deckOver(n) != null || p in b.ladders || n in b.ladders) return null
        if (b.featureAt(p)?.objectiveMarker?.flat == p) return null
        val rise = b.groundAt(n) - b.groundAt(p)
        return if (rise < 2) null else Slot(p, wx, wy, rise)
    }

    private val SIDES = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

    private fun place(b: Board): List<Item> {
        val slots = LinkedHashMap<Triple<Pos, Int, Int>, Slot>()
        for (y in 0 until b.height) for (x in 0 until b.width) for ((wx, wy) in SIDES) slot(b, Pos(x, y), wx, wy)?.let { slots[Triple(it.p, wx, wy)] = it }
        if (slots.isEmpty()) return emptyList()
        fun turned(p: Pos) = Pos(b.width - 1 - p.x, b.height - 1 - p.y)
        fun twin(s: Slot): Slot? = slots[Triple(turned(s.p), -s.wx, -s.wy)]?.takeIf { it.rise == s.rise && b.groundAt(it.p) == b.groundAt(s.p) }
        // SCENARIOS-34: a defender's trenches have no twin across the table (Rulebook p.82, p.94): theirs are set down one by one, clear of the ends models walk in by
        val alone = b.features.filter(Maps::isZoneTrench).let { z -> z.isNotEmpty() && z.none { f -> f.cells.any { Maps.isZoneTrench(b.featureAt(turned(it.flat))) } } }
        fun atEnd(s: Slot) = listOf(-1, 1).any { k -> !corridor(b, Pos(s.p.x + k * abs(s.wy), s.p.y + k * abs(s.wx))) }
        // a thing longer than a cell needs the same wall and a level floor beside it on both sides, and so does its twin: a table's halves can differ (SCENARIOS-29)
        fun long(s: Slot) = listOf(-1, 1).all { k -> slots[Triple(Pos(s.p.x + k * abs(s.wy), s.p.y + k * abs(s.wx)), s.wx, s.wy)]?.let { it.rise == s.rise && b.groundAt(it.p) == b.groundAt(s.p) } == true }

        // the corridors: cells joined side to side
        val left = LinkedHashSet<Pos>(); for (y in 0 until b.height) for (x in 0 until b.width) if (corridor(b, Pos(x, y))) left += Pos(x, y)
        var seed = 7; for (p in left) seed = (seed * 31 + p.x * 64 + p.y + b.groundAt(p)) and 0xFFFFFF
        fun roll(s: Slot): Int { var h = seed xor (s.p.x * 73856093) xor (s.p.y * 19349663) xor ((s.wx + 2 * s.wy) * 83492791); h = h xor (h ushr 13); h *= 1274126177; return (h xor (h ushr 16)) and 0xFFFF }

        val out = ArrayList<Item>()
        val pack = Kind.entries.sortedBy { k -> ((seed ushr 3) + 1) * (k.ordinal * 7 + 3) % 101 }
        val due = ArrayList(pack)          // each kind comes once before any comes again
        while (left.isNotEmpty()) {
            val run = LinkedHashSet<Pos>(); val todo = ArrayList<Pos>(); todo += left.first(); left -= todo.first()
            while (todo.isNotEmpty()) { val p = todo.removeAt(todo.size - 1); run += p; for ((dx, dy) in SIDES) Pos(p.x + dx, p.y + dy).let { if (left.remove(it)) todo += it } }
            val own = turned(run.first()) in run
            val walls = run.flatMap { p -> SIDES.mapNotNull { (wx, wy) -> slots[Triple(p, wx, wy)] } }.filter { if (alone) !atEnd(it) else twin(it) != null }
            if (!alone) left -= run.map(::turned).toSet()                    // the twin corridor is filled with this one
            var want = (walls.size / 2.0 / EVERY).let { if (own && !alone) it / 2 else it }.let { (it + 0.5).toInt() }
            val free = walls.toMutableList()
            while (want-- > 0) {
                fun room(s: Slot) = out.minOfOrNull { hypot(it.x - s.x, it.y - s.y) } ?: 99.0
                free.removeAll { s -> room(s) < APART || own && !alone && twin(s)!!.let { hypot(it.x - s.x, it.y - s.y) } < APART }
                // the widest gap first, a little shuffled so they do not stand in rank
                val s = free.maxByOrNull { minOf(room(it), 9.0) + roll(it) / 65536.0 * 3 } ?: break
                if (due.isEmpty()) due += pack
                fun fits(k: Kind) = k.height <= s.rise && (k.along <= 1.0 || long(s) && (alone || long(twin(s)!!))) &&
                    !(k == Kind.LADDER && b.isRim(Pos(s.p.x + s.wx, s.p.y + s.wy)))         // nobody climbs out over the table's rim
                val k = due.firstOrNull(::fits) ?: pack.first(::fits)
                due -= k
                for (t in if (alone) listOf(s) else listOf(s, twin(s)!!)) out += Item(k, t.x, t.y, t.wx, t.wy, t.p, b.groundAt(t.p))
            }
        }
        return out
    }
}
