package tc.engine.sim

import tc.engine.platform.HashMap

/** One cell of a terrain piece: its kind, the ground height in inches, and the obstacle on it (height in inches and what it looks like). */
/**
 * MOVE-17: a cell keyed with `up` = 1 in a [Piece] is a [Deck]: `h` is its top above the table (never relative to the piece it stands on), `post` a post or wall holding it up.
 */
/** `ladder` (MOVE-5): a ladder, rungs or a rugged face on the sides of this cell that drop more than 1" (Rulebook p.19: climbed as Open terrain). */
data class Cell(val t: Terrain, val h: Int = 0, val ob: Int = 0, val look: Look = Look.NONE, val smoke: Boolean = false, val ladder: Boolean = false, val post: Boolean = false,
                /** SCENARIOS-25: of a deck cell, its solid body ([Deck.solid]). */
                val solid: Int = 0)

/**
 * A reusable terrain piece, built from the Terrain Guide of the rulebook (hills, ruined buildings, corner ruins, linear terrain, trenches,
 * rivers and streams, areas of Difficult / Dangerous / Impassable ground, landmarks). Cells that are not part of the piece are left out, so the
 * ground underneath stays as it was. One cell is one inch.
 *
 * Height rules the pieces follow: a step of up to 1" is Open ground (stairs, ramps, ladders), a step of 2" or more is a sheer surface that has to be
 * climbed with a Risky Success Roll and costs its height in movement, and a drop of 3" or more is a Fall. Level ground is at 0" or at 3" and above:
 * the second level of a table starts at 3", and 1" and 2" cells are only steps (ramps, stairs, hill slopes, ladders).
 *
 * Obstacles: COVER ones (barrels, crates, rocks, debris, hedges, sandbags) are 1"-2" high, give Cover and never block sight; BLOCKER ones
 * (wall fragments, pillars, crate stacks, wrecks) are up to 3" high, give Cover and block the sight of anyone whose eyes are lower.
 */
/** `sectionRow` / `sectionCol`: the row (east-west trench) or column (north-south trench, SCENARIOS-10) that counts as a Trench section (Trench Raider, Rulebook p.93). */
class Piece(val name: String, val w: Int, val h: Int, val cells: Map<Pos, Cell>, val about: String = "", val sectionRow: Int? = null, val kind: FeatureKind? = null,
            val sectionCol: Int? = null,
            /** SCENARIOS-16: the entry of [PieceCatalog] the piece was made from, with its size and turn; null for a piece made any other way. */
            val ref: PieceRef? = null,
            /** APP-201: how many quarter turns clockwise the piece was given since it was made (0-3): which way it faces, where its cells do not say. */
            val turn: Int = 0,
            /** SCENARIOS-20: what its open cells at ground level are laid with, drawing only: a building's floor. */
            val floor: Pavement? = null,
            /** SCENARIOS-20: what it is drawn as, where its cells do not say. */
            val dress: Dress? = null) {
    val maxHeight: Int get() = cells.values.maxOf { it.h }
    fun rotated180(): Piece = Piece(name, w, h, cells.mapKeys { (p, _) -> Pos(w - 1 - p.x, h - 1 - p.y, p.up) }, about, sectionRow?.let { h - 1 - it }, kind, sectionCol?.let { w - 1 - it }, ref?.turned(2), (turn + 2) % 4, floor, dress)
    /** SCENARIOS-16: the piece turned a quarter, clockwise seen from above: a trench's section row becomes its section column. */
    fun rotated90(): Piece = Piece(name, h, w, cells.mapKeys { (p, _) -> p.turned(h) }, about, sectionCol, kind, sectionRow?.let { h - 1 - it }, ref?.turned(1), (turn + 1) % 4, floor, dress)
    /** The piece turned [quarters] quarters clockwise. */
    fun turned(quarters: Int): Piece = (1..((quarters % 4) + 4) % 4).fold(this) { p, _ -> p.rotated90() }
    /** The same piece under another name or catalogue entry, or drawn as something else. */
    fun with(name: String = this.name, ref: PieceRef? = this.ref, dress: Dress? = this.dress, about: String = this.about) = Piece(name, w, h, cells, about, sectionRow, kind, sectionCol, ref, turn, floor, dress)
    val featureKind: FeatureKind get() = FeatureKind.of(this)
    /** APP-201: the piece looks different turned half way round though its cells may not: a wrecked vehicle or gun, a cart, a statue. */
    val front: Boolean get() = cells.values.any { it.look in FACING } || TerrainPieces.StatueFigure.of(featureKind, name) != null

    /** True if turning the piece half way round gives the same piece (needed to place it across the middle of a table). */
    val isPointSymmetric: Boolean get() = cells.all { (p, c) -> cells[Pos(w - 1 - p.x, h - 1 - p.y, p.up)] == c }

    private companion object { val FACING = setOf(Look.TANK, Look.TRUCK, Look.GUN, Look.CART, Look.WAGON, Look.BOILER) }
}

/** SCENARIOS-16: which piece of [PieceCatalog] a piece is: its entry, one of the entry's sizes, and how many quarter turns clockwise it was given. */
@kotlinx.serialization.Serializable
data class PieceRef(val id: String, val size: String, val turn: Int = 0) {
    fun turned(quarters: Int) = PieceRef(id, size, (turn + quarters) % 4)
}

/** This cell of a piece [h] cells deep once the piece is turned a quarter clockwise. */
internal fun Pos.turned(h: Int) = Pos(h - 1 - y, x, up)

class Canvas(val w: Int, val h: Int) {
    val m = HashMap<Pos, Cell>()
    fun put(x: Int, y: Int, t: Terrain = Terrain.OPEN, ht: Int = 0, ob: Int = 0, look: Look = Look.NONE) { if (x in 0 until w && y in 0 until h) m[Pos(x, y)] = Cell(t, ht, ob, look) }
    fun cover(x: Int, y: Int, ob: Int, look: Look) = put(x, y, Terrain.COVER, 0, ob, look)
    fun blocker(x: Int, y: Int, ob: Int, look: Look) = put(x, y, Terrain.BLOCKER, 0, ob, look)
    /** SCENARIOS-6: a cell of masonry wall (a ruined building's, Rulebook p.30: climbed as a sheer surface, never stood on), `ob` inches high. */
    fun masonry(x: Int, y: Int, ob: Int = 4) = blocker(x, y, ob, Look.MASONRY)
    /**
     * SCENARIOS-6 (Christian, 2026-12-21: broken tops, windows and gaps to shoot from): a run of masonry along [cells], one character per cell. A digit is the
     * wall's height there: 4" whole, 2"-3" broken down, 1" a window's sill or a gap a model sees and shoots over and crosses as Open (p.20, p.30); `r` is a
     * breach full of rubble (Difficult), `.` an opening (a door, Open).
     */
    fun wallRun(cells: List<Pair<Int, Int>>, plan: String) {
        require(cells.size == plan.length) { "a wall plan needs one character per cell" }
        for ((i, ch) in plan.withIndex()) {
            val (x, y) = cells[i]
            when (ch) { 'r' -> put(x, y, Terrain.DIFFICULT); '.' -> put(x, y, Terrain.OPEN); else -> masonry(x, y, ch.digitToInt()) }
        }
    }
    /** The cells of a row from x0 to x1 (either way round) at y, and of a column. */
    fun row(x0: Int, x1: Int, y: Int) = (if (x0 <= x1) x0..x1 else x0 downTo x1).map { it to y }
    fun col(x: Int, y0: Int, y1: Int) = (if (y0 <= y1) y0..y1 else y0 downTo y1).map { x to it }
    /** The outline of a rectangle in masonry, `ob` inches high. */
    fun masonryRing(x: Int, y: Int, rw: Int, rh: Int, ob: Int = 4) {
        for (i in x until x + rw) { masonry(i, y, ob); masonry(i, y + rh - 1, ob) }
        for (j in y until y + rh) { masonry(x, j, ob); masonry(x + rw - 1, j, ob) }
    }
    fun rect(x: Int, y: Int, rw: Int, rh: Int, t: Terrain = Terrain.OPEN, ht: Int = 0) { for (i in x until x + rw) for (j in y until y + rh) put(i, j, t, ht) }
    fun ring(x: Int, y: Int, rw: Int, rh: Int, t: Terrain) {
        for (i in x until x + rw) { put(i, y, t); put(i, y + rh - 1, t) }
        for (j in y until y + rh) { put(x, j, t); put(x + rw - 1, j, t) }
    }
    /** MOVE-5: a ladder (or rugged face) on the sheer sides of the cell already put at (x, y). */
    fun ladder(x: Int, y: Int) { m[Pos(x, y)]?.let { m[Pos(x, y)] = it.copy(ladder = true) } }
    /** MOVE-17: a deck cell over (x, y), its top `ht` inches above the table; the cell under it is left as it is. */
    fun deck(x: Int, y: Int, ht: Int, post: Boolean = false, t: Terrain = Terrain.OPEN, ob: Int = 0, look: Look = Look.NONE, ladder: Boolean = false, solid: Int = 0) {
        if (x in 0 until w && y in 0 until h) m[Pos(x, y, 1)] = Cell(t, ht, ob, look, ladder = ladder, post = post, solid = solid)
    }
    fun build(name: String, about: String = "", sectionRow: Int? = null, kind: FeatureKind? = null, sectionCol: Int? = null, floor: Pavement? = null, dress: Dress? = null) =
        Piece(name, w, h, m.toMap(), about, sectionRow, kind, sectionCol, floor = floor, dress = dress)
    fun smoke(x: Int, y: Int) { if (x in 0 until w && y in 0 until h) m[Pos(x, y)] = Cell(Terrain.OPEN, smoke = true) }
}

/** The collection of terrain pieces maps are made from. */
object TerrainPieces {
    /** A hill: slopes rising 1" a step (one cell wide each) up to the crest at `peak` (3" or more, the second level), so it is Open ground for movement but blocks Line of Sight behind its crest. */
    fun hill(w: Int, h: Int, peak: Int, name: String = "Hill"): Piece {
        require(peak >= 3) { "a hill's crest is the second level and starts at 3\"" }
        require(minOf(w, h) >= 2 * peak + 1 && maxOf(w, h) <= 12) { "hill $w x $h cannot reach $peak\" (needs at least ${2 * peak + 1} across, and rulebook hills are 12\" across at most)" }
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) {
            val d = minOf(x + 1, y + 1, w - x, h - y) - 1
            if (d > 0) c.put(x, y, Terrain.OPEN, minOf(peak, d))
        }
        return c.build(name, "Hill up to $peak\" high, 1\" slopes, crest at $peak\"")
    }

    /** A rock shelf or ruined platform: sheer on three sides, with a stair or ramp up its south side. `top` inches high. */
    fun mesa(w: Int, d: Int, top: Int, name: String = "Mesa"): Piece {
        val stairs = top - 1
        val c = Canvas(w, d + stairs)
        c.rect(0, 0, w, d, Terrain.OPEN, top)
        val sx = w / 2 - 1
        for (s in 1..stairs) { c.put(sx, d + stairs - s, Terrain.OPEN, s); c.put(sx + 1, d + stairs - s, Terrain.OPEN, s) }
        c.ladder(0, d / 2); c.ladder(w - 1, d / 2)          // MOVE-5: rugged faces up the two short sides
        return c.build(name, "Plateau $top\" high, sheer on three sides with a ladder on two of them, ramp on the fourth")
    }

    /** Three tiers (3", 6" and 9") of ruined temple platform, sheer on every side; ramps and stairs at opposite corners. Point-symmetric. */
    fun ziggurat(name: String = "Ziggurat"): Piece {
        val c = Canvas(13, 11)
        c.rect(0, 2, 13, 7, Terrain.OPEN, 3)
        c.rect(3, 3, 7, 5, Terrain.OPEN, 6)
        c.rect(5, 4, 3, 3, Terrain.OPEN, 9)
        fun both(x: Int, y: Int, ht: Int) { c.put(x, y, Terrain.OPEN, ht); c.put(12 - x, 10 - y, Terrain.OPEN, ht) }
        both(1, 10, 1); both(1, 9, 2)      // ground -> tier 1 (3")
        both(3, 8, 4); both(4, 8, 5)       // tier 1 -> tier 2 (6")
        both(5, 7, 7); both(6, 7, 8)       // tier 2 -> tier 3 (9")
        fun ladder2(x: Int, y: Int) { c.ladder(x, y); c.ladder(12 - x, 10 - y) }
        ladder2(0, 5); ladder2(3, 5); ladder2(5, 5)    // MOVE-5: a ladder up each tier on the west and east faces
        return c.build(name, "Three-tier platform: 3\", 6\" and 9\", ladders up each tier")
    }

    /** The temple platform at 12 x 10, so it can be centred on a 24 x 14 table: tiers of 3", 6" and 9", ramps and stairs at opposite corners. */
    fun ziggurat12x10(name: String = "Ziggurat"): Piece {
        val c = Canvas(12, 10)
        c.rect(0, 2, 12, 6, Terrain.OPEN, 3)
        c.rect(3, 3, 6, 4, Terrain.OPEN, 6)
        c.rect(5, 4, 2, 2, Terrain.OPEN, 9)
        fun both(x: Int, y: Int, ht: Int) { c.put(x, y, Terrain.OPEN, ht); c.put(11 - x, 9 - y, Terrain.OPEN, ht) }
        both(1, 9, 1); both(1, 8, 2)      // ground -> tier 1 (3")
        both(3, 7, 4); both(4, 7, 5)      // tier 1 -> tier 2 (6")
        both(5, 6, 7); both(6, 6, 8)      // tier 2 -> tier 3 (9")
        fun ladder2(x: Int, y: Int) { c.ladder(x, y); c.ladder(11 - x, 9 - y) }
        ladder2(0, 4); ladder2(3, 4); ladder2(5, 4)    // MOVE-5: a ladder up each tier on the west and east faces
        return c.build(name, "Three-tier platform: 3\", 6\" and 9\", ladders up each tier")
    }

    /**
     * A ruined tower with a spiral stair that climbs one inch per step round the inside, 12" to the top landing. The walls are impassable and
     * block sight up to 7"; the stair is the only way up. Odd size, at least 5.
     */
    fun tower(n: Int = 7, top: Int = 12, name: String = "Ruined tower"): Piece {
        val c = Canvas(n, n)
        c.ring(0, 0, n, n, Terrain.WALL)
        c.put(1, n - 1, Terrain.OPEN, 0)                      // door at the foot of the stair
        c.rect(2, 2, n - 4, n - 4, Terrain.DIFFICULT, 0)      // fallen floor in the middle
        val ring = ArrayList<Pos>()
        for (y in n - 2 downTo 1) ring += Pos(1, y)
        for (x in 2..n - 2) ring += Pos(x, 1)
        for (y in 2..n - 2) ring += Pos(n - 2, y)
        for (x in n - 3 downTo 2) ring += Pos(x, n - 2)
        ring.forEachIndexed { i, p -> c.put(p.x, p.y, Terrain.OPEN, minOf(i + 1, top)) }
        return c.build(name, "Tower with a spiral stair, up to $top\"")
    }

    /** A ruined building: walls (impassable, block sight) with two doors and a breach, rubble inside and a broken first floor reached by a ladder (3"). */
    fun ruinedBuilding(name: String = "Ruined building", deck: Boolean = true): Piece {
        val c = Canvas(9, 7)
        c.rect(0, 0, 9, 7, Terrain.OPEN, 0)
        // masonry, climbed (Rulebook p.30, SCENARIOS-6): broken tops, windows (1"), a door in each long side, breaches full of rubble
        c.wallRun(c.row(0, 8, 0), "4343.4424")
        c.wallRun(c.row(0, 8, 6), "4211.3434")
        c.wallRun(c.col(0, 1, 5), "34r24")
        c.wallRun(c.col(8, 1, 5), "311r4")
        if (deck) c.floorOnWalls(3, 2)                               // what is left of the first floor (SCENARIOS-18), room under it
        else {
            c.rect(1, 1, 3, 2, Terrain.OPEN, 3)                      // the same as raised ground, on maps saved before
            c.put(1, 3, Terrain.OPEN, 2); c.put(1, 4, Terrain.OPEN, 1)
        }
        c.put(5, 4, Terrain.DIFFICULT); c.put(6, 4, Terrain.DIFFICULT); c.put(6, 5, Terrain.DIFFICULT)
        c.masonry(5, 1, 3); c.masonry(5, 2, 2)                     // inner wall, broken down
        return c.build(name, "Broken masonry walls (climbed) with windows, rubble and a 3\" floor", kind = FeatureKind.RUINED_BUILDING)
    }

    /**
     * SCENARIOS-20: a ruined building from its floor plan (Rulebook p.30). [plan] is one string a row from the north, one character a cell, read as [Canvas.wallRun]
     * reads a wall: `1`-`4` masonry that high (1 is a window's sill), `.` floor or a doorway, `r` rubble (Difficult), and `x` no part of the building, so it can be an L
     * or a U. [floors], when given, has the same shape: `d` a cell of the upper floor, a deck 3" up, and `L` one with a ladder on its open sides; anything else is
     * no deck. The floor rests on the walls beside it as [floorOnWalls]' does. [floor] is what the ground floor is laid with, drawing only.
     *
     * Refused: more than 12" either way; an upper floor joined to no wall 3" or higher, or with no ladder a model can reach from the ground; fewer than two ways
     * in at ground level (doors and breaches, counted as the map validator counts them); a room no 32 mm base can enter.
     */
    fun building(name: String, plan: List<String>, floors: List<String> = emptyList(), kind: FeatureKind = FeatureKind.RUINED_BUILDING, floor: Pavement? = Pavement.FLAGSTONES): Piece {
        val w = plan.firstOrNull()?.length ?: 0; val h = plan.size
        fun check(ok: Boolean, why: () -> String) = require(ok) { "$name: ${why()}" }
        check(w > 0 && plan.all { it.length == w }) { "a floor plan's rows are all as long" }
        check(w <= 12 && h <= 12) { "$w x $h is more than 12\" either way (Rulebook p.30)" }
        check(floors.isEmpty() || floors.size == h && floors.all { it.length == w }) { "the upper floor's plan is as large as the ground's" }
        val c = Canvas(w, h)
        for (y in 0 until h) for (x in 0 until w) when (val ch = plan[y][x]) {
            'x' -> {}
            '.', 'r', in '1'..'4' -> c.wallRun(listOf(x to y), "$ch")
            else -> throw IllegalArgumentException("$name: '$ch' at $x,$y is no part of a floor plan")
        }
        fun Pos.sides() = listOf(Pos(x, y - 1), Pos(x + 1, y), Pos(x, y + 1), Pos(x - 1, y))
        val ground = c.m.filterValues { it.ob == 0 }.keys.toSet()
        // the upper floors
        val up = HashSet<Pos>()
        for ((y, row) in floors.withIndex()) for ((x, ch) in row.withIndex()) if (ch == 'd' || ch == 'L') {
            check(Pos(x, y) in ground) { "the upper floor at $x,$y is over a wall or outside" }
            up += Pos(x, y)
        }
        fun holds(q: Pos) = c.m[q]?.let { it.look == Look.MASONRY && it.ob >= 3 } == true
        for (q in up) c.deck(q.x, q.y, 3, post = q.sides().any(::holds), ladder = floors[q.y][q.x] == 'L')
        for (part in groups(up) { it.sides() }) {
            check(part.any { q -> q.sides().any(::holds) }) { "the upper floor at ${part.first().x},${part.first().y} rests on no wall 3\" or higher" }
            check(part.any { q -> floors[q.y][q.x] == 'L' && q.sides().any { it in ground && it !in up } }) { "no ladder goes up to the upper floor at ${part.first().x},${part.first().y}" }
        }
        // the ways in, and the rooms: a 32 mm base walks in from outside, over sills too (Open, p.30)
        val edge = ground.filter { q -> q.sides().any { it !in c.m } }.toSet()
        val ways = groups(edge) { q -> (-1..1).flatMap { dx -> (-1..1).map { dy -> Pos(q.x + dx, q.y + dy) } } }.size
        check(ways >= 2) { "$ways way in, a building has at least two" }
        val m = 2                                                          // open ground round it, so the walk can go all the way round
        val bw = w + 2 * m; val bh = h + 2 * m
        fun at(i: Int): Cell = c.m[Pos(i % bw - m, i / bw - m)] ?: Cell(Terrain.OPEN)
        val room = Board(bw, bh, List(bw * bh) { at(it).t }, obstacles = List(bw * bh) { at(it).ob }, looks = List(bw * bh) { at(it).look }).clearanceFor(32)
        fun inside(q: Pos) = Pos(q.x + m, q.y + m)
        val seen = hashSetOf(Pos(1, 1)); val todo = ArrayDeque(seen)
        while (todo.isNotEmpty()) {
            val a = todo.removeFirst()
            for (b in a.sides()) if (b !in seen && room.board.inBounds(b) && room.board.obstacleAt(b) <= 1 && room.passesBetween(a, b) && (room.board.obstacleAt(b) == 1 || room.passesIn(b))) { seen += b; todo += b }
        }
        for (part in groups(ground) { it.sides() }) check(part.any { inside(it).let { q -> q in seen && room.stopsIn(q) } } && part.none { inside(it).let { q -> q !in seen && room.stopsIn(q) } }) {
            "no 32 mm base can enter the room at ${part.first().x},${part.first().y}"
        }
        return c.build(name, "Broken masonry walls (climbed) round rooms with doors, windows and rubble" + if (up.isNotEmpty()) ", and a 3\" floor on them" else "", kind = kind, floor = floor)
    }

    /** [cells] parted into groups whose cells are [beside] one another, in the order they are met. */
    private fun groups(cells: Set<Pos>, beside: (Pos) -> List<Pos>): List<Set<Pos>> {
        val left = cells.toHashSet(); val out = ArrayList<Set<Pos>>()
        for (first in cells.sortedWith(compareBy({ it.y }, { it.x }))) {
            if (!left.remove(first)) continue
            val part = linkedSetOf(first); val todo = ArrayDeque(part)
            while (todo.isNotEmpty()) for (q in beside(todo.removeFirst())) if (left.remove(q)) { part += q; todo += q }
            out += part
        }
        return out
    }

    /**
     * SCENARIOS-18: what is left of an upper floor in the north-west corner of a ruin: a deck 3" up, [fw]" by [fh]" from (1, 1), resting on the walls along row 0 and
     * column 0, with bare ground under it and before its ladder, which is on the cell farthest from both walls. It is climbed only at the cells beside a wall.
     */
    private fun Canvas.floorOnWalls(fw: Int, fh: Int) {
        rect(1, 1, fw, fh, Terrain.OPEN, 0)
        put(fw + 1, fh, Terrain.OPEN); put(fw, fh + 1, Terrain.OPEN)
        for (x in 1..fw) for (y in 1..fh) deck(x, y, 3, post = x == 1 && y < h && m[Pos(0, y)]?.look == Look.MASONRY || y == 1 && m[Pos(x, 0)]?.look == Look.MASONRY, ladder = x == fw && y == fh)
    }

    /**
     * SCENARIOS-18: a corner ruin of any shape: [row] is its wall along the north and [col] the one down the west from the second cell, both as [Canvas.wallRun] reads
     * them (a digit is the height, `1` a window's sill, `.` a door, `r` a breach); [floor] is how wide and deep the floor left on the walls is ([floorOnWalls]), or null.
     * Rubble and a crate lie inside, never in a doorway.
     */
    fun cornerRuin(row: String, col: String, floor: Pair<Int, Int>?, name: String = "Corner ruin"): Piece {
        val c = Canvas(row.length, col.length + 1)
        c.wallRun(c.row(0, c.w - 1, 0), row); c.wallRun(c.col(0, 1, c.h - 1), col)
        if (floor != null) c.floorOnWalls(floor.first, floor.second)
        val (rx, ry) = floor?.let { (fw, fh) -> fw + 1 to fh + 1 } ?: (2 to 2)
        c.put(rx, ry, Terrain.DIFFICULT); if (c.w > 4 && c.h > 3) c.put(rx + 1, ry, Terrain.DIFFICULT)
        if (c.w > 5) (c.w - 2 downTo 2).firstOrNull { row[it] != '.' && Pos(it, 2) !in c.m }?.let { c.cover(it, 2, 2, Look.CRATES) }
        return c.build(name, "Two broken masonry walls in an L (climbed) with windows and rubble" + if (floor != null) ", and a 3\" floor on them" else "", kind = FeatureKind.RUINED_CORNER)
    }

    /**
     * Two ruined masonry walls in an L, with broken tops and windows (SCENARIOS-6), as the random tables use them. `variant` (Christian, 2026-12-21: more variety):
     * 0 two 6" walls round the remains of an upper floor (3"), rubble below; 1 a long 7" wall and a short one with a breach, a floor remnant, crates; 2 two
     * shattered stubs with a doorway and a gap, rubble, fallen beams and debris inside, no floor. [deck] false: the floor is raised ground with stairs of
     * earth, as on maps saved before SCENARIOS-18.
     */
    fun cornerRuin(name: String = "Corner ruin", variant: Int = 0, deck: Boolean = true): Piece {
        val c: Canvas
        when (((variant % 3) + 3) % 3) {
            0 -> {
                c = Canvas(6, 6)
                c.wallRun(c.row(0, 5, 0), "443113"); c.wallRun(c.col(0, 1, 5), "43112")
                if (deck) { c.floorOnWalls(2, 2); c.put(3, 1, Terrain.OPEN); c.put(4, 1, Terrain.DIFFICULT); c.put(3, 3, Terrain.DIFFICULT) }
                else {
                    c.put(1, 1, Terrain.OPEN, 3); c.put(2, 1, Terrain.OPEN, 3); c.put(1, 2, Terrain.OPEN, 3)
                    c.put(3, 1, Terrain.OPEN, 2); c.put(4, 1, Terrain.OPEN, 1)
                    c.put(2, 3, Terrain.DIFFICULT); c.put(3, 2, Terrain.DIFFICULT); c.put(3, 3, Terrain.DIFFICULT)
                }
            }
            1 -> {
                c = Canvas(7, 5)
                c.wallRun(c.row(0, 6, 0), "4431123"); c.wallRun(c.col(0, 1, 4), "3r21")
                if (deck) { c.floorOnWalls(2, 2); c.put(3, 1, Terrain.OPEN); c.put(4, 1, Terrain.DIFFICULT); c.put(1, 3, Terrain.DIFFICULT) }
                else {
                    c.put(1, 1, Terrain.OPEN, 3); c.put(2, 1, Terrain.OPEN, 3); c.put(3, 1, Terrain.OPEN, 2); c.put(4, 1, Terrain.OPEN, 1)
                    c.put(1, 2, Terrain.DIFFICULT); c.put(2, 2, Terrain.DIFFICULT); c.put(1, 3, Terrain.DIFFICULT)
                }
                c.cover(4, 3, 2, Look.CRATES); c.cover(5, 3, 1, Look.AMMO)
            }
            else -> {
                c = Canvas(6, 6)
                c.wallRun(c.row(0, 5, 0), "44.r21"); c.wallRun(c.col(0, 1, 5), "34112")
                c.put(2, 2, Terrain.DIFFICULT); c.put(3, 3, Terrain.DIFFICULT); c.put(2, 3, Terrain.DIFFICULT)
                c.cover(1, 4, 1, Look.BEAMS); c.cover(2, 4, 1, Look.BEAMS); c.cover(3, 1, 1, Look.DEBRIS)
            }
        }
        return c.build(name, "Two broken masonry walls in an L (climbed) with windows and rubble", kind = FeatureKind.RUINED_CORNER)
    }

    /** Linear terrain 1" high (a hedge or low wall): it can be crossed like open ground and gives Cover. */
    fun lowWall(len: Int, name: String = "Hedge", gaps: Set<Int> = emptySet()): Piece {
        val c = Canvas(len, 1)
        for (i in 0 until len) if (i !in gaps) c.cover(i, 0, 1, Look.HEDGE)
        return c.build(name, "Hedge or low wall, 1\" high: Cover, does not block sight")
    }

    /** A hedge or low wall running along the table (north-south): the same piece as [lowWall] turned a quarter. */
    fun lowWallV(len: Int, name: String = "Hedge row", gaps: Set<Int> = emptySet()): Piece {
        val c = Canvas(1, len)
        for (i in 0 until len) if (i !in gaps) c.cover(0, i, 1, Look.HEDGE)
        return c.build(name, "Hedge or low wall, 1\" high: Cover, does not block sight")
    }

    /** Sandbags in a line along the table (north-south). */
    fun sandbagsV(len: Int = 4, name: String = "Sandbags"): Piece {
        val c = Canvas(1, len)
        for (y in 0 until len) c.cover(0, y, 1, Look.SANDBAGS)
        return c.build(name, "Sandbags, 1\" high: Cover, does not block sight")
    }

    /** A ruined wall running along the table (north-south), 3" high, with optional gaps. */
    fun ruinWallV(len: Int, name: String = "Wall fragment", gaps: Set<Int> = emptySet()): Piece {
        val c = Canvas(1, len)
        for (y in 0 until len) if (y !in gaps) c.blocker(0, y, 3, Look.STONE_WALL)
        return c.build(name, "Ruined wall, 3\" high: Cover, blocks sight")
    }

    /**
     * A gun pit: a horseshoe of sandbags round a stack of shell crates, 3 x 5. Matches are played from the left and right edges, so the long wall of
     * sandbags runs north-south and faces the enemy (east), and the open side is to the west, towards its own deployment zone; the twin on the other
     * half of the table, turned half way round, faces the other way.
     */
    fun gunPit(name: String = "Gun pit"): Piece {
        val c = Canvas(3, 5)
        for (y in 0..4) c.cover(2, y, 1, Look.SANDBAGS)
        for (x in 0..1) { c.cover(x, 0, 1, Look.SANDBAGS); c.cover(x, 4, 1, Look.SANDBAGS) }
        c.cover(1, 2, 2, Look.CRATES)
        return c.build(name, "Sandbag horseshoe round a gun, open to the west: Cover, does not block sight")
    }

    /** A colonnade: two rows of stone pillars, 3" high, with a broken wall at each end. Point-symmetric, so it can sit across the middle of a table. */
    fun colonnade(len: Int = 11, name: String = "Colonnade", depth: Int = 5): Piece {
        val c = Canvas(len, depth)
        for (x in 1 until len - 1 step 2) { c.blocker(x, 0, 3, Look.PILLAR); c.blocker(len - 1 - x, depth - 1, 3, Look.PILLAR) }
        // the end walls: in the middle row, or (an even depth, SCENARIOS-5) the two middle rows turned half way round onto each other
        c.blocker(0, depth / 2, 3, Look.STONE_WALL); c.blocker(len - 1, (depth - 1) / 2, 3, Look.STONE_WALL)
        return c.build(name, "Two rows of pillars: Cover, blocks sight")
    }

    // ------------------------------------------------------------ cover obstacles: up to 2" high, Cover, never block Line of Sight

    /** A cluster of three barrels, 2" high. */
    fun barrels(name: String = "Barrels", high: Int = 1): Piece {
        val c = Canvas(2, 2)
        listOf(0 to 0, 1 to 0, 0 to 1).forEach { (x, y) -> c.cover(x, y, high, Look.BARREL) }
        return c.build(name, "Barrels, $high\" high: Cover, does not block sight")
    }

    /** Wooden crates in a row, 2" high. */
    fun crates(len: Int = 2, name: String = "Crates"): Piece {
        val c = Canvas(len, 1)
        for (x in 0 until len) c.cover(x, 0, 2, Look.CRATES)
        return c.build(name, "Crates, 2\" high: Cover, does not block sight")
    }

    /** APP-299: one crate of a kind, 1" high. */
    fun crate(dress: Dress = Dress.CRATE, name: String = "Crate"): Piece = Canvas(1, 1).also { it.cover(0, 0, 1, Look.CRATES) }
        .build(name, "Crate, 1\" high: Cover, does not block sight", dress = dress)
    /** APP-299: crates of all kinds stacked round a corner, 1"-2" high, and a pile of them, its back higher than its front. */
    fun crateCorner(name: String = "Crates in a corner"): Piece = Canvas(2, 2).also { it.cover(0, 0, 2, Look.CRATES); it.cover(1, 0, 1, Look.CRATES); it.cover(0, 1, 1, Look.CRATES) }
        .build(name, "Crates, 1\"-2\" high: Cover, does not block sight")
    fun cratePile(name: String = "Pile of crates"): Piece = Canvas(3, 2).also { c -> for (x in 0..2) c.cover(x, 0, if (x == 1) 2 else 1, Look.CRATES); for (x in 0..1) c.cover(x, 1, 1, Look.CRATES) }
        .build(name, "Crates, 1\"-2\" high: Cover, does not block sight")

    /** A boulder with scree round it: 2" in the middle, 1" at the edge. */
    fun rocks(name: String = "Rocks"): Piece {
        val c = Canvas(3, 2)
        c.cover(0, 0, 1, Look.ROCKS); c.cover(1, 0, 2, Look.ROCKS); c.cover(2, 0, 1, Look.ROCKS)
        c.cover(0, 1, 2, Look.ROCKS); c.cover(1, 1, 2, Look.ROCKS)
        return c.build(name, "Boulders, up to 2\" high: Cover, does not block sight")
    }

    /** Scattered debris, 1" high. */
    fun debris(name: String = "Debris"): Piece {
        val c = Canvas(4, 3)
        listOf(0 to 0, 2 to 0, 3 to 1, 1 to 1, 0 to 2, 2 to 2).forEach { (x, y) -> c.cover(x, y, 1, Look.DEBRIS) }
        return c.build(name, "Debris, 1\" high: Cover, does not block sight")
    }

    /** A line of sandbags, 1" high. */
    fun sandbags(len: Int = 4, name: String = "Sandbags"): Piece {
        val c = Canvas(len, 1)
        for (x in 0 until len) c.cover(x, 0, 1, Look.SANDBAGS)
        return c.build(name, "Sandbags, 1\" high: Cover, does not block sight")
    }

    // ------------------------------------------------------------ sight blockers: up to 3" high, Cover, block Line of Sight

    /** A fragment of ruined stone wall, 3" high, with optional gaps. It blocks sight between models on the ground but not for a model on a platform above it. */
    fun ruinWall(len: Int, name: String = "Wall fragment", gaps: Set<Int> = emptySet()): Piece {
        val c = Canvas(len, 1)
        for (x in 0 until len) if (x !in gaps) c.blocker(x, 0, 3, Look.STONE_WALL)
        return c.build(name, "Ruined wall, 3\" high: Cover, blocks sight")
    }

    // ------------------------------------------------------------ thin pieces of more varied shapes (SCENARIOS-3), running north-south to face the zones

    /** Two arms of ruined wall, 3" high: the long one (`len`) runs north-south on the east side, the short one (`arm`) turns west from its south end. */
    fun wallL(len: Int = 4, arm: Int = 3, name: String = "L-shaped wall"): Piece {
        require(len >= 2 && arm >= 2)
        val c = Canvas(arm, len)
        for (y in 0 until len) c.blocker(arm - 1, y, 3, Look.STONE_WALL)
        for (x in 0 until arm - 1) c.blocker(x, len - 1, 3, Look.STONE_WALL)
        return c.build(name, "Ruined wall in an L, 3\" high: Cover, blocks sight")
    }

    /** A ruined wall, 3" high, whose south end has crumbled down to 2" and 1". From 5" long it also has a gap. */
    fun brokenWallV(len: Int, name: String = "Broken wall"): Piece {
        require(len >= 3)
        val c = Canvas(1, len)
        for (y in 0 until len) if (len < 5 || y != 1) c.blocker(0, y, minOf(3, len - y), Look.STONE_WALL)
        return c.build(name, "Ruined wall, 3\" high with a crumbled end: Cover, blocks sight where it still stands")
    }

    /** A ruined wall, 3" high, with a broad flat ledge 2" high at its south end: two cells a model can climb up to and stand on. */
    fun ledgeWallV(len: Int, name: String = "Wall with a ledge"): Piece {
        require(len >= 4)
        val c = Canvas(1, len)
        for (y in 0 until len) if (y < len - 2) c.blocker(0, y, 3, Look.STONE_WALL) else c.blocker(0, y, 2, Look.LEDGE)
        return c.build(name, "Ruined wall, 3\" high, with a 2\" ledge to stand on at one end: Cover, blocks sight")
    }

    /** A barricade of upright planks, 2" high. */
    fun barricadeV(len: Int = 3, name: String = "Plank barricade"): Piece {
        val c = Canvas(1, len)
        for (y in 0 until len) c.cover(0, y, 2, Look.PLANKS)
        return c.build(name, "Plank barricade, 2\" high: Cover, does not block sight")
    }

    /** A broken post-and-rail fence, 1" high. */
    fun fenceV(len: Int = 6, name: String = "Broken fence", gaps: Set<Int> = emptySet()): Piece {
        val c = Canvas(1, len)
        for (y in 0 until len) if (y !in gaps) c.cover(0, y, 1, Look.FENCE)
        return c.build(name, "Broken fence, 1\" high: Cover, does not block sight")
    }

    /** `n` columns in a row, 1" apart: 3" high, the last one snapped off at 1". */
    fun columnRowV(n: Int = 3, /** APP-299: which kind; null: by its place. */ dress: Dress? = null, name: String = "Column row"): Piece {
        require(n >= 2)
        val c = Canvas(1, 2 * n - 1)
        for (i in 0 until n) c.blocker(0, 2 * i, if (i == n - 1) 1 else 3, Look.PILLAR)
        return c.build(name, "Row of columns, 3\" high and one snapped off: Cover, blocks sight where they still stand", dress = dress)
    }

    fun pillar(dress: Dress? = null, name: String = "Pillar"): Piece {
        val c = Canvas(1, 1)
        c.blocker(0, 0, 3, Look.PILLAR)
        return c.build(name, "Stone pillar, 3\" high: Cover, blocks sight", dress = dress)
    }

    /** Crates stacked up to 3". */
    fun crateStack(name: String = "Crate stack"): Piece {
        val c = Canvas(2, 2)
        for (x in 0..1) for (y in 0..1) c.blocker(x, y, 3, Look.CRATE_STACK)
        return c.build(name, "Stacked crates, 3\" high: Cover, blocks sight")
    }

    /** A wrecked gun tractor under its flat awning, 3" high, stood on (MOVE-7). [whole]: all six cells (APP-299); the wreck of maps saved before has five. */
    fun wreck(name: String = "Wreck", whole: Boolean = true): Piece {
        val c = Canvas(3, 2)
        for (x in 0..2) for (y in 0..1) if (whole || y == 0 || x < 2) c.blocker(x, y, 3, Look.WRECK)
        return c.build(name, "Wrecked tractor, 3\" high: Cover, blocks sight")
    }

    /** A trench line, 2" wide, with a bend: sections 4"-12" long. Trench walls up to 3" are Open ground. */
    fun trenchBend(a: Int = 7, b: Int = 5, name: String = "Trench bend"): Piece {
        val c = Canvas(a, b + 1)
        for (x in 0 until a) { c.put(x, 0, Terrain.TRENCH); c.put(x, 1, Terrain.TRENCH) }
        for (y in 0..b) { c.put(a - 1, y, Terrain.TRENCH); c.put(a - 2, y, Terrain.TRENCH) }
        return c.build(name, "Trench line with a bend")
    }

    /** A straight trench section: 2" wide and `len` long (4"-12"). `sectionRow` is the row that counts as the section for the Trench Raider deed. */
    fun trenchSection(len: Int = 6, name: String = "Trench section"): Piece {
        val c = Canvas(len, 2)
        c.rect(0, 0, len, 2, Terrain.TRENCH)
        return c.build(name, "Trench section, 2\" wide", sectionRow = 0)
    }

    fun craterField(w: Int = 6, h: Int = 4, name: String = "Crater field"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) if ((x * 7 + y * 5) % 11 < 4) c.put(x, y, Terrain.DIFFICULT)
        return c.build(name, "Shell craters: Difficult ground")
    }

    fun wireField(w: Int = 7, h: Int = 2, name: String = "Barbed wire"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) if ((x + y) % 4 != 3) c.put(x, y, Terrain.DANGEROUS)
        return c.build(name, "Barbed wire: Dangerous ground")
    }

    /** A swamp or lake of Dangerous ground with a Difficult shore. */
    fun swamp(w: Int = 7, h: Int = 5, name: String = "Swamp"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) {
            val edge = x == 0 || y == 0 || x == w - 1 || y == h - 1
            val corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1)
            if (!corner) c.put(x, y, if (edge) Terrain.DIFFICULT else Terrain.DANGEROUS)
        }
        return c.build(name, "Swamp: Dangerous middle, Difficult shore", kind = FeatureKind.SWAMP)
    }

    /** Hellfire, lava or a chasm: Impassable ground (only FLYING models cross it). Irregular outline. */
    fun lavaPool(w: Int = 6, h: Int = 4, name: String = "Lava pool"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) {
            val corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1)
            if (!corner) c.put(x, y, Terrain.WALL)
        }
        return c.build(name, "Impassable lava, seen across")
    }

    /** A stream the full length of the table edge-to-edge (Difficult) with a bridge and a ford (both Open). Vertical, `len` cells tall. */
    fun stream(len: Int, bridgeAt: Int, fordAt: Int, river: Boolean = false, width: Int = 2, name: String = if (river) "River" else "Stream"): Piece {
        val c = Canvas(width, len)
        val t = if (river) Terrain.DANGEROUS else Terrain.DIFFICULT
        for (y in 0 until len) for (x in 0 until width) c.put(x, y, t)
        for (y in listOf(bridgeAt, bridgeAt + 1, fordAt, fordAt + 1)) if (y < len) for (x in 0 until width) c.put(x, y, Terrain.OPEN)
        return c.build(name, (if (river) "River (Dangerous)" else "Stream (Difficult)") + " with a bridge and a ford")
    }

    /** A statue or shrine: a Landmark, Impassable. `size` x `size` cells, with a Difficult plinth of broken stone around it. */
    fun landmark(size: Int = 2, name: String = "Shrine"): Piece {
        val c = Canvas(size + 2, size + 2)
        for (x in 0 until size + 2) for (y in 0 until size + 2) c.put(x, y, Terrain.DIFFICULT)
        c.rect(1, 1, size, size, Terrain.WALL)
        return c.build(name, "Landmark: Impassable, 3\" high, hides what is behind it")
    }

    /** A cliff ridge: 4" high with a sheer face on the north side, ramped at both ends, with scree (Difficult) at its foot. */
    fun ridge(len: Int = 9, name: String = "Ridge"): Piece {
        val c = Canvas(len, 3)
        for (x in 0 until len) { c.put(x, 0, Terrain.OPEN, 4); c.put(x, 1, Terrain.DIFFICULT, 0) }
        for (x in listOf(0, len - 1)) { c.put(x, 0, Terrain.OPEN, 3); c.put(x, 1, Terrain.OPEN, 2); c.put(x, 2, Terrain.OPEN, 1) }
        c.ladder(len / 2, 0)                                 // MOVE-5: a rugged face in the middle of the front
        return c.build(name, "4\" ridge with ramps at the ends and a rugged face in the middle")
    }


    // ------------------------------------------------------------ pieces made for generated tables

    /**
     * A ruined hall for an objective: a ring of 4" masonry walls (climbed, they block sight; SCENARIOS-6) with doors and breaches, rubble and cover inside. The marker cell,
     * `(w / 2, h / 2)`, is bare floor. The design is point-symmetric, so it can stand across the middle of a table. `variant` picks the doors:
     * 0 doors in the short sides, 1 doors in the long sides, 2 doors both ways with rubble breaches and wall stubs inside.
     */
    fun objectiveRuin(w: Int = 8, h: Int = 6, variant: Int = 0, name: String = "Ruined hall"): Piece {
        require(w in 6..10 && h in 6..8) { "a ruined hall is 6-10 x 6-8" }
        val c = Canvas(w, h)
        fun put2(x: Int, y: Int, t: Terrain, ht: Int = 0, ob: Int = 0, look: Look = Look.NONE) { c.put(x, y, t, ht, ob, look); c.put(w - 1 - x, h - 1 - y, t, ht, ob, look) }
        c.rect(0, 0, w, h, Terrain.OPEN, 0)
        c.masonryRing(0, 0, w, h)                    // 4" masonry, climbed (Rulebook p.30, SCENARIOS-6)
        // broken tops (Christian, 2026-12-21), the same on a cell and its half-turn twin so the hall stays point-symmetric
        val tops = "4434243"
        for (x in 0 until w) for (y in 0 until h) if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
            val k = minOf(x * 3 + y * 5, (w - 1 - x) * 3 + (h - 1 - y) * 5)
            if ((x == 0 || x == w - 1) && (y == 0 || y == h - 1)) continue          // the corners stand whole
            put2(x, y, Terrain.BLOCKER, 0, tops[k % tops.length].digitToInt(), Look.MASONRY)
        }
        for (x in 1..2) put2(x, 0, Terrain.BLOCKER, 0, 1, Look.MASONRY)              // a window in each long side (1" sills, shot over)
        val cx = w / 2; val cy = h / 2
        val v = ((variant % 3) + 3) % 3
        // door widths are 2 or 3 inches: a model of up to 80mm needs at least half its base width
        fun doorsEW() { for (y in cy - 1..cy) { put2(0, y, Terrain.OPEN); put2(0, h - 1 - y, Terrain.OPEN) } }
        fun doorsNS() { for (x in cx - 1..cx) { put2(x, 0, Terrain.OPEN); put2(w - 1 - x, 0, Terrain.OPEN) } }
        when (v) {
            0 -> { doorsEW(); put2(2, 1, Terrain.COVER, 0, 2, Look.CRATES); put2(1, 1, Terrain.DIFFICULT); put2(3, h - 2, Terrain.DIFFICULT) }
            1 -> { doorsNS(); put2(1, 2, Terrain.BLOCKER, 0, 3, Look.PILLAR); put2(1, 1, Terrain.DIFFICULT); put2(w - 3, 1, Terrain.COVER, 0, 2, Look.BARREL) }
            else -> {
                doorsEW(); put2(cx, 0, Terrain.DIFFICULT); put2(0, 1, Terrain.DIFFICULT)
                put2(1, 1, Terrain.BLOCKER, 0, 3, Look.STONE_WALL); put2(2, 1, Terrain.BLOCKER, 0, 3, Look.STONE_WALL)
                put2(w - 3, 2, Terrain.COVER, 0, 1, Look.DEBRIS)
            }
        }
        return c.build(name, "Ruined hall: walls with doors and breaches, rubble and cover inside", kind = FeatureKind.RUINED_BUILDING)
    }

    /**
     * A v1.1 trench: a corridor of `corridor` inches (2-4) between two banks of raised ground (3", sheer on both sides of the corridor, ramped at the ends).
     * Open ground at the ends lets models in and out; the banks are climbed from the ends or over the sheer wall.
     */
    fun trenchCorridor(len: Int = 10, corridor: Int = 3, bank: Int = 2, name: String = "Trench"): Piece {
        require(corridor in 2..4) { "a trench is 2\"-4\" wide" }
        require(len >= 6 && bank >= 2)
        val c = Canvas(len, corridor + 2 * bank)
        for (x in 0 until len) {
            val ht = when { x == 0 || x == len - 1 -> 1; x == 1 || x == len - 2 -> 2; else -> 3 }
            for (r in 0 until bank) { c.put(x, r, Terrain.OPEN, ht); c.put(x, bank + corridor + r, Terrain.OPEN, ht) }
            for (r in 0 until corridor) c.put(x, bank + r, Terrain.TRENCH)
        }
        return c.build(name, "Trench: a ${corridor}\" corridor between two 3\" banks of raised ground", sectionRow = bank, kind = FeatureKind.TRENCH_CORRIDOR)
    }

    /**
     * SCENARIOS-10 (Christian, 2026-12-21): the floor of a trench of the combat strip, [depth]" below the table (a negative ground height), at [i] cells
     * from the nearer end of a run: the two end cells are stepped 1" and 2" up toward the table, so models walk out where the trench ends.
     */
    private fun dugFloor(i: Int, depth: Int): Int = -minOf(depth, i + 1)

    /**
     * SCENARIOS-10: a trench dug [depth]" into the table, running east-west: a [corridor]"-wide floor of TRENCH cells [len]" long with no banks, since
     * the table beside it is the ground level of the battlefield (Rulebook p.31). Its walls, up to 3", are Open terrain (p.19); inside, a model is hidden
     * and steps up to the lip to shoot. Its middle row is the section for Trench Raider (p.93).
     */
    fun dugTrench(len: Int = 10, corridor: Int = 2, depth: Int = 3, name: String = "Trench"): Piece {
        require(corridor in 2..4) { "a trench is 2\"-4\" wide" }
        require(len >= 6 && depth in 2..3) { "a dug trench is at least 6\" long and 2\"-3\" deep" }
        val c = Canvas(len, corridor)
        for (x in 0 until len) for (r in 0 until corridor) c.put(x, r, Terrain.TRENCH, dugFloor(minOf(x, len - 1 - x), depth))
        return c.build(name, "Trench: a ${corridor}\" corridor dug ${depth}\" below the table", sectionRow = corridor / 2, kind = FeatureKind.TRENCH_CORRIDOR)
    }

    /**
     * SCENARIOS-10: [dugTrench] running north-south; its middle column is the Trench section (p.93). SCENARIOS-7: an end that joins another length of
     * trench is not stepped up ([stepNorth], [stepSouth] false), so the floor runs on at full depth through the join.
     */
    fun dugTrenchV(len: Int = 10, corridor: Int = 2, depth: Int = 3, name: String = "Trench", stepNorth: Boolean = true, stepSouth: Boolean = true): Piece {
        require(corridor in 2..4) { "a trench is 2\"-4\" wide" }
        require(len >= 6 && depth in 2..3) { "a dug trench is at least 6\" long and 2\"-3\" deep" }
        val c = Canvas(corridor, len)
        for (y in 0 until len) for (r in 0 until corridor) c.put(r, y, Terrain.TRENCH, dugFloor(minOf(if (stepNorth) y else len, if (stepSouth) len - 1 - y else len), depth))
        return c.build(name, "Trench: a ${corridor}\" corridor dug ${depth}\" below the table", kind = FeatureKind.TRENCH_CORRIDOR, sectionCol = corridor / 2)
    }

    /**
     * SCENARIOS-10: a dug trench with a bend, as [trenchBend] lays it out: an east-west arm [a]" long along the top and a north-south arm down the east side
     * to row [b], [corridor]" wide, the floor [depth]" down and stepped up at both open ends (west and south). The east-west arm's row is the Trench section.
     */
    fun dugBend(a: Int = 7, b: Int = 5, corridor: Int = 2, depth: Int = 3, name: String = "Trench bend"): Piece {
        require(corridor in 2..4 && depth in 2..3) { "a dug trench is 2\"-4\" wide and 2\"-3\" deep" }
        require(a >= corridor + 3 && b >= corridor + 2) { "each arm of a bend needs room for its stepped end" }
        val c = Canvas(a, b + 1)
        for (x in 0 until a) for (r in 0 until corridor) c.put(x, r, Terrain.TRENCH, dugFloor(x, depth))
        for (y in 0..b) for (r in 0 until corridor) c.put(a - 1 - r, y, Terrain.TRENCH, dugFloor(b - y, depth))
        return c.build(name, "Trench line with a bend, dug ${depth}\" below the table", sectionRow = 0, kind = FeatureKind.TRENCH_CORRIDOR)
    }

    /**
     * SCENARIOS-5 P3, SCENARIOS-11 P2, SCENARIOS-12 P1: the trench along a Deployment Zone (Rulebook p.31, p.77), for the left zone (turn it half way round
     * for the right): a [len]"-long corridor as deep as the zone, its floor at table level, so a model of any base is set up anywhere in it. Its banks are
     * not part of it: the board's [Board.rim] is the outer one, the [zoneParapet] between the zone and No Man's Land the inner one. [holes] (cells of the
     * piece) are left out: small scatter standing in the corridor ([Maps.isCorridorScatter]).
     */
    fun zoneTrench(len: Int, zone: Int = Maps.ZONE, name: String = "Deployment trench", holes: Set<Pos> = emptySet()): Piece {
        require(zone >= 6 && len >= 6) { "a zone trench needs a zone at least 6\" deep and 6\" long" }
        val c = Canvas(zone, len)
        for (y in 0 until len) for (x in 0 until zone) if (Pos(x, y) !in holes) c.put(x, y, Terrain.TRENCH)
        return c.build(name, "Trench: a corridor as deep as the Deployment Zone, between the table's rim and the parapet", kind = FeatureKind.TRENCH_CORRIDOR)
    }

    /**
     * SCENARIOS-12 P1: the parapet in front of a zone trench, [len]" long and [thick]" wide (2"-4", SCENARIOS-14): a plain rectangle of raised ground 3" high
     * (the zone trench's inner bank), sloping 2" and 1" toward each end, where the trench breaks, so models climb out there (Rulebook p.31). It stands
     * between the zone (its west side, for the left zone) and No Man's Land. A section 3" or thicker carries a sandbag nest in its middle (p.31: flat tops
     * with other terrain on them), [nest] long: a line of 1" sandbags on the front column, closed at its ends, open toward the trench; the column along the
     * trench stays free, so the wall's top is walked past it.
     */
    fun zoneParapet(len: Int, thick: Int = Maps.PARAPET, name: String = "Parapet"): Piece {
        require(len >= 6 && thick in 1..Maps.MAX_WALL) { "a parapet runs along a zone trench at least 6\" long, at most ${Maps.MAX_WALL}\" thick" }
        val c = Canvas(thick, len)
        for (x in 0 until thick) for (y in 0 until len) c.put(x, y, Terrain.OPEN, when { y == 0 || y == len - 1 -> 1; y == 1 || y == len - 2 -> 2; else -> Maps.PARAPET_HEIGHT })
        val n = if (thick < 3) 0 else nest(len)
        for (i in 0 until n) for (x in 1 until thick) if (x == thick - 1 || i == 0 || i == n - 1) c.put(x, (len - n) / 2 + i, Terrain.COVER, Maps.PARAPET_HEIGHT, 1, Look.SANDBAGS)
        return c.build(name, "Parapet: the zone trench's 3\" bank, between the Deployment Zone and No Man's Land", kind = FeatureKind.RAISED_GROUND)
    }

    /**
     * SCENARIOS-24, IV (Rulebook p.82): a Trench section of the defender's Deployment Zone, for the right zone: a corridor of Open ground 4" wide and 8" long at table
     * level, with raised ground all round it (p.31). The two long banks rise 1", 2", 3" from each end; the short ones are 1" high, so a base of any size walks in and out there.
     */
    fun trenchWork(name: String = "Trench section"): Piece {
        val c = Canvas(6, 10)
        for (y in 0 until 10) for (x in 0 until 6) when {
            x == 0 || x == 5 -> c.put(x, y, Terrain.OPEN, minOf(3, y + 1, 10 - y))
            y == 0 || y == 9 -> c.put(x, y, Terrain.OPEN, 1)
            else -> c.put(x, y, Terrain.TRENCH)
        }
        return c.build(name, "Trench: a 4\" corridor 8\" long with raised ground all round it, walked in and out at both ends", kind = FeatureKind.TRENCH_CORRIDOR, sectionCol = 2)
    }

    /** SCENARIOS-14: how long the sandbag nest on a parapet [len]" long is: 5"-7" on its flat top, in the middle; 0 where there is no room. */
    fun nest(len: Int): Int = minOf(7, len - 4).let { if ((len - it) % 2 != 0) it - 1 else it }.let { if (it < 5) 0 else it }

    /** A cloud of smoke: a Line-of-Sight overlay that blocks sight at any height and never affects movement. Its cells keep the ground below as it is. */
    fun smokeCloud(w: Int = 4, h: Int = 3, name: String = "Smoke"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) {
            val corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1) && w > 2 && h > 2
            if (!corner) c.smoke(x, y)
        }
        return c.build(name, "Smoke: blocks Line of Sight at any height, no effect on movement", kind = FeatureKind.SMOKE)
    }

    // ------------------------------------------------------------ SCENARIOS-6: masonry, the barracks, statues, more sandbags and debris, the redoubt

    /**
     * A straight masonry wall, [len]" long (4-8) and [high]" high (3-4), running north-south (`vertical`) or east-west. Brick or stone, thick: it blocks sight,
     * gives Cover, and is climbed over as a sheer surface (Rulebook p.30, Linear Terrain and Ruined Buildings; p.19).
     */
    fun masonryWall(len: Int = 6, high: Int = 4, vertical: Boolean = true, name: String = "Masonry wall"): Piece {
        require(len in 4..8 && high in 3..4) { "a masonry wall is 4\"-8\" long and 3\"-4\" high" }
        val c = if (vertical) Canvas(1, len) else Canvas(len, 1)
        // a broken top (Christian, 2026-12-21): whole at `high`, slumped 1"-2" in places, and a 1" gap to shoot through in a wall of 6" or more
        val drop = "0010200"
        for (i in 0 until len) {
            val ob = if (len >= 6 && i == len / 2) 1 else maxOf(1, high - drop[i % drop.length].digitToInt())
            if (vertical) c.masonry(0, i, ob) else c.masonry(i, 0, ob)
        }
        return c.build(name, "Broken masonry wall, up to $high\" high, with a gap: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /** A masonry wall running north-south with a buttress against its east face every third inch: 3" stubs of masonry, so the wall is two cells thick there. */
    fun buttressedWall(len: Int = 7, name: String = "Buttressed wall"): Piece {
        require(len in 4..8) { "a masonry wall is 4\"-8\" long" }
        val c = Canvas(2, len)
        for (y in 0 until len) { c.masonry(0, y, if (y % 4 == 2) 3 else 4); if (y % 3 == 1) c.masonry(1, y, 3) }
        return c.build(name, "Masonry wall, 4\" high, with 3\" buttresses: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /**
     * A masonry wall running north-south with a window: a 2" opening whose sill is 1" high. Sight crosses the sill (it is lower than a model's eyes), and the sill
     * is crossed as Open terrain (p.30: linear terrain up to 1" high; p.20, Moving Through Openings); the rest of the wall is 4" and climbed.
     */
    fun windowWall(len: Int = 6, name: String = "Wall with a window"): Piece {
        require(len in 5..8) { "a wall with a window is 5\"-8\" long" }
        val c = Canvas(1, len)
        val w0 = len / 2 - 1
        for (y in 0 until len) c.masonry(0, y, if (y == w0 || y == w0 + 1) 1 else if (y == len - 1) 3 else 4)
        return c.build(name, "Masonry wall, 4\" high, with a window: its 1\" sill is crossed and seen over", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /**
     * A 3" masonry wall running north-south with a firing step behind it (to the east): a 2" step a model stands on, so it sees and shoots over the wall
     * (eyes at 2" + 1.5"). The step has a 1" stair at each end.
     */
    fun firingStepWall(len: Int = 6, name: String = "Wall with a firing step"): Piece {
        require(len in 4..8) { "a wall with a firing step is 4\"-8\" long" }
        val c = Canvas(2, len)
        for (y in 0 until len) { c.masonry(0, y, if (y % 3 == 2) 2 else 3); c.put(1, y, Terrain.OPEN, if (y == 0 || y == len - 1) 1 else 2) }
        return c.build(name, "Masonry wall, 3\" high, with a 2\" firing step behind it", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /**
     * A rampart: a masonry wall two inches thick, running north-south, with a walk along its top at 3" that models stand on. Its faces are sheer (climbed,
     * p.19); stairs at its south end (1", 2") lead up to the walk.
     */
    fun rampart(len: Int = 8, name: String = "Rampart"): Piece {
        require(len in 5..8) { "a rampart is 5\"-8\" long" }
        val c = Canvas(2, len + 2)
        for (y in 0 until len) { c.put(0, y, Terrain.OPEN, 3); c.put(1, y, Terrain.OPEN, 3) }
        for (x in 0..1) { c.put(x, len, Terrain.OPEN, 2); c.put(x, len + 1, Terrain.OPEN, 1) }
        return c.build(name, "Rampart: a 3\" walk along a thick wall, stairs at one end", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /**
     * MOVE-17: with [deck] the upper floor is a deck resting on the walls, with room under it, as on the tables; without, solid ground.
     *
     * A ruined barracks, 10" x 6", sized for the 24" strip between the zones on a 36" table: 4" masonry walls with two doors (the long sides), two windows
     * (1" sills), a breach full of rubble, rubble inside, bunks and crates as Cover, and an upper floor over the west end at 3" reached by stairs.
     */
    fun barracks(name: String = "Ruined barracks", deck: Boolean = false): Piece {
        val w = 10; val h = 6
        val c = Canvas(w, h)
        c.rect(0, 0, w, h, Terrain.OPEN, 0)
        // broken masonry: doors (.), windows (1"), a breach of rubble (r) in the south side
        c.wallRun(c.row(0, 9, 0), "434113..44")
        c.wallRun(c.row(0, 9, h - 1), "43rr4..314")
        c.wallRun(c.col(0, 1, 4), "3442")
        c.wallRun(c.col(w - 1, 1, 4), "4113")
        if (deck) for (x in 1..3) for (y in 1..4) c.deck(x, y, 3, post = x == 1 || y == 1 || y == 4, t = if (x == 2 && y == 4) Terrain.DIFFICULT else Terrain.OPEN)
        else c.rect(1, 1, 3, 4, Terrain.OPEN, 3)                                  // the upper floor over the west end, 3"
        c.put(4, 1, Terrain.OPEN, 2); c.put(5, 1, Terrain.OPEN, 1)               // stairs up to it
        if (!deck) c.put(2, 4, Terrain.DIFFICULT, 3)                                         // a fallen part of the floor: rubble up there
        c.cover(7, 2, 1, Look.BUNKS); c.cover(7, 3, 1, Look.BUNKS)               // bunks along the east end
        c.cover(5, 3, 2, Look.CRATES)                                             // crates
        c.put(8, 4, Terrain.DIFFICULT); c.put(7, 4, Terrain.DIFFICULT)           // rubble inside
        return c.build(name, "Ruined barracks: masonry walls (climbed), doors, windows, a breach, rubble, bunks, and a 3\" upper floor", kind = FeatureKind.RUINED_BUILDING)
    }

    /** What stands on a statue's plinth (movement sees only the Impassable plinth, Line of Sight the figure too: [LandmarkShape]). The piece's name says which. */
    enum class StatueFigure(val title: String) {
        SAINT("Statue of a saint"), ANGEL("Broken angel"), HORSEMAN("Equestrian statue");

        companion object {
            /** The figure on the plinth of a piece of this [kind] and [name], or null when it has none. */
            fun of(kind: FeatureKind, name: String): StatueFigure? {
                if (kind != FeatureKind.LANDMARK) return null
                val n = name.lowercase()
                return when { "angel" in n -> ANGEL; "equestrian" in n || "horse" in n -> HORSEMAN; "statue" in n -> SAINT; else -> null }
            }
        }
    }

    /**
     * A statue: a Landmark (Rulebook p.30: Impassable, except to FLYING models; it hides what is behind its shape, [LandmarkShape]), a [w]" x [h]" plinth (2-3 each) with [figure] on it, and a
     * ring of broken stone round its foot (Difficult) when `rubble`.
     */
    fun statue(figure: StatueFigure = StatueFigure.SAINT, w: Int = 2, h: Int = 2, rubble: Boolean = false, name: String = figure.title): Piece {
        require(w in 2..3 && h in 2..3) { "a statue's plinth is 2\"-3\" a side" }
        val r = if (rubble) 1 else 0
        val c = Canvas(w + 2 * r, h + 2 * r)
        if (rubble) c.rect(0, 0, w + 2, h + 2, Terrain.DIFFICULT)
        c.rect(r, r, w, h, Terrain.WALL)
        return c.build(name, "Landmark: Impassable, hides what is behind its shape", kind = FeatureKind.LANDMARK)
    }

    /** A curved run of sandbags, 1" high, bowed toward the east: seven bags over a 3" x 5" arc. */
    fun sandbagCurve(name: String = "Curved sandbags"): Piece {
        val c = Canvas(3, 5)
        listOf(0 to 0, 1 to 1, 2 to 2, 1 to 3, 0 to 4).forEach { (x, y) -> c.cover(x, y, 1, Look.SANDBAGS) }
        return c.build(name, "Sandbags, 1\" high: Cover, crossed as Open", kind = FeatureKind.LINEAR_COVER)
    }

    /** SCENARIOS-18: two arms of 1" sandbags, one [w]" along the north and one [h]" down the west: with strips ([sandbagsV]) they make any line. */
    fun sandbagCorner(w: Int = 3, h: Int = 3, name: String = "Sandbag corner"): Piece {
        require(w in 2..4 && h in 2..4) { "a sandbag corner has arms of 2\"-4\"" }
        val c = Canvas(w, h)
        for (x in 0 until w) c.cover(x, 0, 1, Look.SANDBAGS)
        for (y in 1 until h) c.cover(0, y, 1, Look.SANDBAGS)
        return c.build(name, "Sandbags in an L, 1\" high: Cover, crossed as Open", kind = FeatureKind.LINEAR_COVER)
    }

    /** A U-shaped sandbag emplacement, 1" [high] (2" on maps saved before SCENARIOS-18), open to the west: 4" across and 3" deep. */
    fun sandbagEmplacement(name: String = "Sandbag emplacement", high: Int = 1): Piece {
        val c = Canvas(3, 4)
        for (y in 0..3) c.cover(2, y, high, Look.SANDBAGS)
        for (x in 0..1) { c.cover(x, 0, high, Look.SANDBAGS); c.cover(x, 3, high, Look.SANDBAGS) }
        return c.build(name, "Sandbag emplacement, $high\" high, open at the back: Cover, does not block sight", kind = FeatureKind.LINEAR_COVER)
    }

    /**
     * A ring of sandbags, 1" high, round a point (an objective's ring): a [size]" square (5 or 7) with [gaps] gaps of 2" (2 opposite each other, point-symmetric;
     * or 3). The middle cell is bare ground for the marker.
     */
    fun sandbagRing(size: Int = 7, gaps: Int = 2, name: String = "Sandbag ring"): Piece {
        require(size == 5 || size == 7) { "a sandbag ring is 5\" or 7\" across" }
        require(gaps in 2..3) { "a sandbag ring has 2 or 3 gaps" }
        val c = Canvas(size, size)
        c.rect(0, 0, size, size, Terrain.OPEN)
        for (i in 0 until size) { c.cover(i, 0, 1, Look.SANDBAGS); c.cover(i, size - 1, 1, Look.SANDBAGS); c.cover(0, i, 1, Look.SANDBAGS); c.cover(size - 1, i, 1, Look.SANDBAGS) }
        val m = size / 2
        // gaps: west and east (point-symmetric); a third in the north side
        for (y in m - 1..m) c.put(0, y, Terrain.OPEN)
        for (y in m..m + 1) c.put(size - 1, y, Terrain.OPEN)
        if (gaps == 3) for (x in m - 1..m) c.put(x, 0, Terrain.OPEN)
        return c.build(name, "Sandbag ring, 1\" high, with $gaps gaps: Cover, crossed as Open", kind = FeatureKind.LINEAR_COVER)
    }

    /** A low bank: a 1" earth bank with a line of 1" sandbags on its top, running north-south (2" in all: Cover, climbed). */
    fun sandbagBank(len: Int = 5, name: String = "Sandbag bank"): Piece {
        require(len in 3..8) { "a sandbag bank is 3\"-8\" long" }
        val c = Canvas(2, len)
        for (y in 0 until len) { c.put(0, y, Terrain.OPEN, 1); c.put(1, y, Terrain.COVER, 1, 1, Look.SANDBAGS) }
        return c.build(name, "Sandbag bank: sandbags on a 1\" bank, Cover", kind = FeatureKind.LINEAR_COVER)
    }

    /**
     * A heap of rubble in one of three shapes (0 a round heap, 1 a long spill, 2 an L): broken stone 1" high in the middle that models stand on (Cover), Difficult
     * scree round it.
     */
    fun rubbleHeap(shape: Int = 0, name: String = "Rubble heap"): Piece {
        val core: List<Pair<Int, Int>>; val w: Int; val h: Int
        when (((shape % 3) + 3) % 3) {
            0 -> { w = 4; h = 4; core = listOf(1 to 1, 2 to 1, 1 to 2, 2 to 2) }
            1 -> { w = 6; h = 3; core = listOf(1 to 1, 2 to 1, 3 to 1, 4 to 1) }
            else -> { w = 4; h = 5; core = listOf(1 to 1, 1 to 2, 1 to 3, 2 to 3) }
        }
        val c = Canvas(w, h)
        val coreSet = core.toSet()
        for (x in 0 until w) for (y in 0 until h) {
            val near = core.any { (cx, cy) -> maxOf(kotlin.math.abs(cx - x), kotlin.math.abs(cy - y)) <= 1 }
            if ((x to y) in coreSet) c.cover(x, y, 1, Look.DEBRIS) else if (near) c.put(x, y, Terrain.DIFFICULT)
        }
        return c.build(name, "Rubble: 1\" broken stone (stood on, Cover) in Difficult scree", kind = FeatureKind.COVER_CLUSTER)
    }

    /** Fallen beams: three charred timbers across each other, 1" high, running north-south: Cover, crossed, not stood on. */
    fun fallenBeams(name: String = "Fallen beams"): Piece {
        val c = Canvas(2, 4)
        for (y in 0..3) c.cover(0, y, 1, Look.BEAMS)
        c.cover(1, 1, 1, Look.BEAMS); c.cover(1, 2, 1, Look.BEAMS)
        return c.build(name, "Fallen beams, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER)
    }

    /** A cart that broke its back, 1" high, 2" x 1": Cover, does not block sight, not stood on. Its front end lies before it and is drawn only (APP-299). */
    fun wreckedCart(name: String = "Wrecked cart"): Piece {
        val c = Canvas(2, 1)
        c.cover(0, 0, 1, Look.CART); c.cover(1, 0, 1, Look.CART)
        return c.build(name, "Wrecked cart, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER)
    }

    /**
     * A redoubt for an objective: raised ground 3" high, [size]" across (7 by default; 6-8), with a 1" parapet of sandbags round its rim. Two 2" gaps in the
     * parapet, at the middle of the west and east sides (point-symmetric), have a ladder up the side (MOVE-5). Its sides are 3", Open terrain (p.30, Raised
     * Ground); the parapet on them is climbed over. The marker goes in the middle, `(size / 2, size / 2)`.
     */
    fun redoubt(size: Int = 7, name: String = "Redoubt"): Piece {
        require(size in 6..8) { "a redoubt is 6\"-8\" across" }
        val c = Canvas(size, size)
        c.rect(0, 0, size, size, Terrain.OPEN, 3)
        for (i in 0 until size) for ((x, y) in listOf(i to 0, i to size - 1, 0 to i, size - 1 to i)) c.put(x, y, Terrain.COVER, 3, 1, Look.SANDBAGS)
        val m = size / 2
        for (y in m - 1..m) { c.put(0, y, Terrain.OPEN, 3); c.ladder(0, y) }
        for (y in size - 1 - m..size - m) { c.put(size - 1, y, Terrain.OPEN, 3); c.ladder(size - 1, y) }
        return c.build(name, "Redoubt: 3\" raised ground with a 1\" sandbag parapet, ladders at two gaps", kind = FeatureKind.RAISED_GROUND)
    }

    // SCENARIOS-7: platforms to fight on (solid: MOVE-17 P7 joins them with bridges instead of opening the room under them) and the trench junction

    /**
     * SCENARIOS-7: a bastion: masonry-faced raised ground [top]" high (Rulebook p.30: up to 6"), a [w]" x [d] - 1" flat top with sheer sides, a stair of
     * 1" steps along its south side, a ladder up the west face (MOVE-5) and a 1" sandbag parapet along the east (front) edge with a 2" gap in its middle.
     */
    fun bastion(w: Int = 7, d: Int = 7, top: Int = 6, name: String = "Bastion"): Piece {
        require(top in 3..6 && w >= top && w <= 12 && d in 4..12) { "a bastion is 3\"-6\" high, at most 12\" across, as wide as it is high" }
        val c = Canvas(w, d)
        c.rect(0, 0, w, d - 1, Terrain.OPEN, top)
        for (s in 1 until top) c.put(s - 1, d - 1, Terrain.OPEN, s)
        for (x in top - 1 until w) c.put(x, d - 1, Terrain.OPEN, top)
        c.ladder(0, (d - 1) / 2)
        val gap = (d - 1) / 2
        for (y in 0 until d - 1) if (y != gap && y != gap - 1) c.put(w - 1, y, Terrain.COVER, top, 1, Look.SANDBAGS)
        return c.build(name, "Bastion: $top\" raised ground, sheer sides, a stair on one side and a ladder on another, a sandbag parapet", kind = FeatureKind.RAISED_GROUND)
    }

    /**
     * SCENARIOS-7: a gun deck: a 3" timber platform, a ramp (1", 2") up its west side. APP-299: its gun stands in the middle of the front (the east edge), firing through the gap of a 1" sandbag parapet
     * that goes on round both front corners where there is room.
     */
    fun gunDeck(w: Int = 6, d: Int = 4, name: String = "Gun deck"): Piece {
        require(w in 5..8 && d in 3..6) { "a gun deck is 5\"-8\" x 3\"-6\"" }
        val c = Canvas(w, d)
        for (y in 0 until d) { c.put(0, y, Terrain.OPEN, 1); c.put(1, y, Terrain.OPEN, 2); for (x in 2 until w) c.put(x, y, Terrain.OPEN, 3) }
        val gun = if (d == 5) 1..3 else (d - 1) / 2..d / 2          // one row on a 3" deck, else two or three: the 3" x 3" behind it stays clear for a 60mm base
        for (y in 0 until d) if (y in gun) c.put(w - 1, y, Terrain.COVER, 3, 2, Look.GUN) else c.put(w - 1, y, Terrain.COVER, 3, 1, Look.SANDBAGS)
        for (x in 5..w - 2) for (y in listOf(0, d - 1)) c.put(x, y, Terrain.COVER, 3, 1, Look.SANDBAGS)
        return c.build(name, "Gun deck: a 3\" platform with a ramp, a gun behind a sandbag parapet", kind = FeatureKind.RAISED_GROUND, dress = Dress.GUN_DECK)
    }

    /**
     * SCENARIOS-7: a scaffold tower: a solid [n]" x [n]" platform [top]" high, sheer on every side, with a ladder on
     * two opposite corners (MOVE-5), or none: a rock stack or a fallen spire, climbed only (p.19).
     */
    fun scaffoldTower(n: Int = 4, top: Int = 5, ladders: Boolean = true, name: String = if (ladders) "Scaffold tower" else "Rock stack"): Piece {
        require(n in 3..6 && top in 3..6) { "a scaffold tower is 3\"-6\" across and 3\"-6\" high" }
        val c = Canvas(n, n)
        c.rect(0, 0, n, n, Terrain.OPEN, top)
        if (ladders) { c.ladder(0, 1); c.ladder(n - 1, n - 2) }
        return c.build(name, "A $top\" platform, sheer sides" + if (ladders) ", ladders" else ", climbed", kind = FeatureKind.RAISED_GROUND)
    }

    /**
     * SCENARIOS-7: the trench junction (10" x 12", point-symmetric), dug 3" below the table (SCENARIOS-10): corridor A runs down the west (x 2-3, rows 0-8),
     * corridor B up the east (x 6-7, rows 3-11), joined by two cross-saps (rows 3-4 and 7-8); a 2" x 2" command post stands 3" high between them, its
     * ladders up from the trench floor (MOVE-5). Both corridors are open at their far ends, where the next length of trench joins at full depth (the
     * trench lengths joined to it carry the Trench sections, p.93).
     */
    fun junction(name: String = "Trench junction"): Piece {
        val c = Canvas(10, 12)
        val floor = -3
        for (y in 0..8) for (x in 2..3) c.put(x, y, Terrain.TRENCH, floor)
        for (y in 3..11) for (x in 6..7) c.put(x, y, Terrain.TRENCH, floor)
        for (y in listOf(3, 4, 7, 8)) for (x in 2..7) c.put(x, y, Terrain.TRENCH, floor)
        c.rect(4, 5, 2, 2, Terrain.OPEN, 3)
        c.ladder(4, 5); c.ladder(5, 6)
        return c.build(name, "Trench junction: two dug corridors joined by cross-saps round a 3\" command post", kind = FeatureKind.TRENCH_CORRIDOR)
    }

    // MOVE-17: decks with room under them (Rulebook p.29: levels "linked by ramshackle walkways and bridges")

    /**
     * MOVE-17: a catwalk on posts, [len]" long, [wide]" wide, its top [top]" up. Posts stand every 3" and at both ends (climbed, p.19); with [ladder] a ladder
     * hangs at the west end. The ground under it stays as it is.
     */
    fun catwalk(len: Int = 8, wide: Int = 1, top: Int = 3, ladder: Boolean = true, name: String = "Catwalk"): Piece {
        require(len in 3..12 && wide in 1..2 && top in 3..4) { "a catwalk is 3\"-12\" x 1\"-2\", 3\"-4\" up" }
        val c = Canvas(len, wide)
        for (x in 0 until len) for (y in 0 until wide) c.deck(x, y, top, post = x % 3 == 0 || x == len - 1, ladder = ladder && x == 0)
        return c.build(name, "Catwalk: a $top\" deck on posts, room under it" + if (ladder) ", a ladder" else "", kind = FeatureKind.OTHER)
    }

    /**
     * MOVE-17: a bridge between two platforms, or duckboards over a dug trench ([top] 0): [len]" long (their gap), [wide]" wide, its top at [top]"; it rests on
     * them, so it has no posts. It runs east-west, or north-south when [vertical].
     */
    fun bridge(len: Int = 4, wide: Int = 1, top: Int = 3, vertical: Boolean = false, name: String = "Bridge"): Piece {
        require(len in 1..8 && wide in 1..2 && top in 0..6) { "a bridge is 1\"-8\" x 1\"-2\"" }
        val c = if (vertical) Canvas(wide, len) else Canvas(len, wide)
        for (x in 0 until c.w) for (y in 0 until c.h) c.deck(x, y, top)
        return c.build(name, "Bridge: a deck at $top\" between two platforms, room under it", kind = FeatureKind.OTHER)
    }

    /** MOVE-17: a gantry: a 2" wide deck [top]" up along a wall, held by the wall behind and posts in front, a 1" rail of sandbags at its middle, a ladder at one end. */
    fun gantry(len: Int = 6, top: Int = 3, name: String = "Gantry"): Piece {
        require(len in 4..10 && top in 3..4) { "a gantry is 4\"-10\" long, 3\"-4\" up" }
        val c = Canvas(len, 3)
        for (x in 0 until len) {
            c.masonry(x, 0, 4)
            c.deck(x, 1, top, post = true)
            val rail = x in len / 2 - 1..len / 2
            c.deck(x, 2, top, post = x % 3 == 0 || x == len - 1, t = if (rail) Terrain.COVER else Terrain.OPEN, ob = if (rail) 1 else 0, look = if (rail) Look.SANDBAGS else Look.NONE, ladder = x == 0)
        }
        return c.build(name, "Gantry: a $top\" deck along a masonry wall, room under it, a ladder", kind = FeatureKind.RUINED_BUILDING)
    }

    /** MOVE-17: the pieces with decks. */
    val move17: List<Piece> by lazy { listOf(catwalk(), catwalk(6, 2, 4, name = "Wide catwalk"), bridge(), bridge(3, 2, vertical = true), gantry(), barracks(deck = true)) }

    // battlefield clutter (Christian, 2026-12-21: crates, ammunition boxes, spent shells, wrecked transports, tanks and guns)

    /** A supply dump: crates (2"), ammunition boxes and a pile of defective shells (1"): Cover, does not block sight, crossed, not stood on. */
    fun supplyDump(name: String = "Supply dump"): Piece {
        val c = Canvas(3, 3)
        c.cover(0, 0, 2, Look.CRATES); c.cover(1, 0, 2, Look.CRATES); c.cover(2, 0, 1, Look.SHELLS)
        c.cover(0, 1, 1, Look.AMMO); c.cover(2, 1, 1, Look.SHELLS)
        c.cover(1, 2, 1, Look.AMMO); c.cover(2, 2, 1, Look.AMMO)
        return c.build(name, "Crates, ammunition boxes and defective shells, 1\"-2\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER)
    }

    /** Ammunition boxes, 1" high, [len]" long: Cover. */
    fun ammoBoxes(len: Int = 2, /** APP-299: which kind; null: a mix. */ dress: Dress? = null, name: String = "Ammunition boxes"): Piece {
        val c = Canvas(len, 1)
        for (x in 0 until len) c.cover(x, 0, 1, Look.AMMO)
        return c.build(name, "Ammunition boxes, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER, dress = dress)
    }

    /** Heaps of shells that never went off, 1" high: Cover. */
    fun defectiveShells(name: String = "Defective shells"): Piece {
        val c = Canvas(3, 2)
        c.cover(0, 0, 1, Look.SHELLS); c.cover(1, 1, 1, Look.SHELLS); c.cover(2, 0, 1, Look.SHELLS)
        return c.build(name, "Defective shells, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER)
    }
    /** APP-299: the same in one great heap, 2" x 2", and in a row, 3" long. */
    fun shellHeap(name: String = "Defective shells"): Piece = shellsOn(2, 2, name)
    fun shellRow(name: String = "Defective shells"): Piece = shellsOn(3, 1, name)
    private fun shellsOn(w: Int, h: Int, name: String) = Canvas(w, h).also { c -> for (x in 0 until w) for (y in 0 until h) c.cover(x, y, 1, Look.SHELLS) }
        .build(name, "Defective shells, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER)

    /** A wrecked tank, 4" x 3", its hull and turret 3" high: blocks sight, gives Cover, climbed over (not stood on: it is still burning). The 3D view draws one tank over its cells. */
    fun wreckedTank(name: String = "Wrecked tank"): Piece {
        val c = Canvas(4, 3)
        for (x in 0..3) for (y in 0..2) c.blocker(x, y, 3, Look.TANK)
        return c.build(name, "Wrecked tank, 3\" high: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /** APP-299: a light tank, 3" x 2" and 2" high, a heavy one, 5" x 3" and 3" high, and a tank hunter, 4" x 3" and 2" high: as [wreckedTank]. */
    fun lightTank(name: String = "Wrecked light tank"): Piece = hull(3, 2, 2, Look.TANK, Dress.LIGHT_TANK, name)
    fun heavyTank(name: String = "Wrecked heavy tank"): Piece = hull(5, 3, 3, Look.TANK, Dress.HEAVY_TANK, name)
    fun tankHunter(name: String = "Wrecked tank hunter"): Piece = hull(4, 3, 2, Look.TANK, Dress.TANK_HUNTER, name)
    /** A lorry nose down, 5" x 2" and 2" high: as [wreckedTransport]. */
    fun wreckedLorry(name: String = "Wrecked lorry"): Piece = hull(5, 2, 2, Look.TRUCK, Dress.LORRY, name)
    private fun hull(w: Int, h: Int, high: Int, look: Look, dress: Dress, name: String): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) c.blocker(x, y, high, look)
        return c.build(name, "$name, $high\" high: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER, dress = dress)
    }

    /** A burnt-out transport on its wheels, 5" x 2", 2" high: blocks the sight of models on the ground, Cover, climbed. */
    fun wreckedTransport(name: String = "Burnt-out transport"): Piece {
        val c = Canvas(5, 2)
        for (x in 0..4) for (y in 0..1) c.blocker(x, y, 2, Look.TRUCK)
        return c.build(name, "Burnt-out transport, 2\" high: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /** A wrecked field gun, 3" x 2", its shield 2" high: Cover, does not block sight. */
    fun wreckedGun(name: String = "Wrecked field gun"): Piece {
        val c = Canvas(3, 2)
        for (x in 0..2) for (y in 0..1) c.cover(x, y, if (x == 1) 2 else 1, Look.GUN)
        return c.build(name, "Wrecked field gun, 1\"-2\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER)
    }

    /** APP-299: a wrecked heavy machine gun, 2" x 1", and a wrecked trench mortar, 2" x 2", both 1" high: Cover, neither blocks sight. */
    fun wreckedMachineGun(name: String = "Wrecked machine gun"): Piece = Canvas(2, 1).also { c -> for (x in 0..1) c.cover(x, 0, 1, Look.GUN) }
        .build(name, "Wrecked machine gun, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER, dress = Dress.MACHINE_GUN)
    fun wreckedMortar(name: String = "Wrecked mortar"): Piece = Canvas(2, 2).also { c -> for (x in 0..1) for (y in 0..1) c.cover(x, y, 1, Look.GUN) }
        .build(name, "Wrecked mortar, 1\" high: Cover, does not block sight", kind = FeatureKind.COVER_CLUSTER, dress = Dress.MORTAR)
    /** APP-299: a wrecked siege gun, 6" x 4", twice as large as [wreckedGun], its shield 3" high: blocks sight where it stands, Cover, climbed. */
    fun wreckedGreatGun(name: String = "Wrecked siege gun"): Piece = Canvas(6, 4).also { greatGun(it, 0, 0) }
        .build(name, "Wrecked siege gun, 1\"-3\" high: Cover, its shield blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER, dress = Dress.GREAT_GUN)
    internal fun greatGun(c: Canvas, x0: Int, y0: Int) { for (x in 0..5) for (y in 0..3) if (x == 3) c.blocker(x0 + x, y0 + y, 3, Look.GUN) else c.cover(x0 + x, y0 + y, if (x < 2) 1 else 2, Look.GUN) }

    /** The pieces SCENARIOS-6 adds (its contact sheet and the generator's pools, P3). */
    val scenarios6: List<Piece> by lazy {
        listOf(
            masonryWall(6, 4), buttressedWall(), windowWall(), firingStepWall(), rampart(), barracks(),
            statue(StatueFigure.SAINT), statue(StatueFigure.ANGEL, 2, 2, rubble = true), statue(StatueFigure.HORSEMAN, 2, 3),
            sandbagCurve(), sandbagCorner(), sandbagEmplacement(), sandbagRing(), sandbagBank(), rubbleHeap(0), rubbleHeap(1, "Rubble spill"), rubbleHeap(2, "Rubble corner"),
            fallenBeams(), wreckedCart(), redoubt(),
            cornerRuin("Corner ruin", 1), cornerRuin("Corner ruin", 2), supplyDump(), ammoBoxes(), defectiveShells(), wreckedTank(), wreckedTransport(), wreckedGun(),
        )
    }

    /** The pieces SCENARIOS-7 adds for its tables. */
    val scenarios7: List<Piece> by lazy { listOf(bastion(), gunDeck(), scaffoldTower(), scaffoldTower(ladders = false), junction()) }

    // SCENARIOS-20: pieces that make a table a real place: a station, a factory, a dock, a villa. Flat ground is at 0" or at 3" and above (Rulebook p.29)

    /** A railway wagon on its wheels (Scenario V, Rulebook p.84: 8" x 4", a flat Open top reached by a ladder on both sides): sheer, 3" high; the door drawn in the middle of each side is shut. */
    fun railwayWagon(name: String = "Railway wagon"): Piece {
        val c = Canvas(8, 4)
        c.rect(0, 0, 8, 4, Terrain.OPEN, 3)
        c.ladder(2, 0); c.ladder(5, 3)
        return c.build(name, "Railway wagon: a flat roof 3\" up, sheer sides, a ladder on each long side", kind = FeatureKind.RAISED_GROUND, dress = Dress.WAGON)
    }

    /** SCENARIOS-27: an Ichor Pit, 4" across (VIII, Rulebook p.91: "no more than 5" across"): Difficult Terrain; what its samples do is the scenario's ([Dress.ICHOR_PIT]). */
    fun ichorPit(name: String = "Ichor pit"): Piece {
        val c = Canvas(4, 4)
        for (x in 0..3) for (y in 0..3) if ((x != 0 && x != 3) || (y != 0 && y != 3)) c.put(x, y, Terrain.DIFFICULT)
        return c.build(name, "Ichor pit: Difficult ground", kind = FeatureKind.SWAMP, dress = Dress.ICHOR_PIT)
    }

    // SCENARIOS-25: the armoured train of Scenario V (Rulebook p.84)

    /** A raised embankment, 12" x 20" and 5" high, its long sides facing the zones: its sides are Open terrain (p.84), climbed with no Risky roll ([Dress.EMBANKMENT]). */
    fun embankment(name: String = "Embankment"): Piece {
        val c = Canvas(12, 20)
        c.rect(0, 0, 12, 20, Terrain.OPEN, EMBANKMENT)
        return c.build(name, "Embankment: a top 5\" up, sides crossed as Open terrain", kind = FeatureKind.RAISED_GROUND, dress = Dress.EMBANKMENT)
    }

    /** The bridge between the two embankments, 8" x 8" at their height, with the place of [bridgeWagon] left out of it: models walk under it from the sides and onto it from its ends (p.84). */
    fun trainBridge(name: String = "Railway bridge"): Piece {
        val c = Canvas(8, 8)
        for (x in 0..7) if (x !in 2..5) for (y in 0..7) c.deck(x, y, EMBANKMENT)
        return c.build(name, "Railway bridge: a deck 5\" up between two embankments, room under it", kind = FeatureKind.OTHER)
    }

    /** The wagon that stands on [trainBridge]: a [railwayWagon] turned a quarter, its roof a deck 8" up with 3" of [Deck.solid] body, so there is still room under the bridge. */
    fun bridgeWagon(name: String = "Railway wagon"): Piece {
        val c = Canvas(4, 8)
        for (x in 0..3) for (y in 0..7) c.deck(x, y, EMBANKMENT + 3, solid = 3, ladder = (x == 3 && y == 2) || (x == 0 && y == 5))
        return c.build(name, "Railway wagon on a bridge: a flat roof 3\" above it, sheer sides, a ladder on each long side", kind = FeatureKind.RAISED_GROUND, dress = Dress.WAGON)
            .let { p -> Piece(p.name, p.w, p.h, p.cells, p.about, null, p.kind, turn = 1, dress = p.dress) }
    }
    /** How high the embankments and the bridge are. */
    const val EMBANKMENT = 5

    /** A wagon thrown on its side and broken in two, 3" high: blocks sight, gives Cover, climbed, not stood on; a 2" gap between the halves. */
    fun wagonOnSide(name: String = "Wagon on its side"): Piece {
        val c = Canvas(8, 4)
        c.rect(0, 0, 8, 4)
        for (x in 0..7) if (x !in 3..4) for (y in 0..3) c.blocker(x, y, 3, Look.WAGON)
        return c.build(name, "Overturned wagon, 3\" high: Cover, blocks sight, climbed, a 2\" gap in its middle", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /** APP-299: two more of them: one that broke nearer its end, its stores thrown out, and one with its whole front torn off, 6" long, tools and oil in it. */
    fun wagonOfStores(name: String = "Supply wagon on its side"): Piece {
        val c = Canvas(8, 4)
        c.rect(0, 0, 8, 4)
        for (x in 0..7) if (x !in 2..3) for (y in 0..3) c.blocker(x, y, 3, Look.WAGON)
        return c.build(name, "Overturned supply wagon, 3\" high: Cover, blocks sight, climbed, a 2\" gap in it", kind = FeatureKind.SIGHT_BLOCKER, dress = Dress.STORES)
    }
    fun wagonOfTools(name: String = "Workshop wagon on its side"): Piece = hull(6, 4, 3, Look.WAGON, Dress.TOOLS, name)

    /** A station platform, 3" high, a ramp (1", 2") at each end, edged with flagstones. */
    fun stationPlatform(len: Int = 10, name: String = "Station platform"): Piece {
        require(len in 8..12) { "a platform is 8\"-12\" long" }
        val c = Canvas(len, 3)
        for (x in 0 until len) for (y in 0..2) c.put(x, y, Terrain.OPEN, minOf(3, x + 1, len - x))
        return c.build(name, "Station platform: 3\" raised ground, a ramp at each end", kind = FeatureKind.RAISED_GROUND, dress = Dress.STONEWORK)
    }

    /** A water tower's tank, 4" x 4", its lid 5" up, a ladder on two sides. */
    fun waterTower(name: String = "Water tower"): Piece = scaffoldTower(4, 5).with(name = name, dress = Dress.WATER_TOWER, about = "Water tower: a flat lid 5\" up, sheer sides, two ladders")

    /** What is left of a factory chimney on its base: a landmark, Impassable. */
    fun chimneyStump(name: String = "Chimney stump"): Piece = solid(3, name, Dress.CHIMNEY)

    /** A dry fountain, its basin and bowl: a landmark, Impassable. */
    fun fountain(name: String = "Fountain"): Piece = solid(3, name, Dress.FOUNTAIN)
    private fun solid(n: Int, name: String, dress: Dress, w: Int = n): Piece = Canvas(w, n).also { it.rect(0, 0, w, n, Terrain.WALL) }.build(name, "Landmark: Impassable, hides what is behind its shape", kind = FeatureKind.LANDMARK, dress = dress)

    /** A boiler or another machine, 2" high: blocks the sight of models on the ground, Cover, climbed. */
    fun boiler(len: Int = 3, name: String = "Boiler"): Piece {
        require(len in 3..4) { "a boiler is 3\"-4\" long" }
        val c = Canvas(len, 2)
        for (x in 0 until len) for (y in 0..1) c.blocker(x, y, 2, Look.BOILER)
        return c.build(name, "Boiler, 2\" high: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER)
    }

    // APP-299: what else stands in a factory

    /** A smelting furnace with its ladle, 3" x 2", and a steam engine with its flywheel, 4" x 2", both 2" high: as [boiler]. */
    fun furnace(name: String = "Smelting furnace"): Piece = hull(3, 2, 2, Look.BOILER, Dress.FURNACE, name)
    fun steamEngine(name: String = "Steam engine"): Piece = hull(4, 2, 2, Look.BOILER, Dress.ENGINE, name)
    /** A run of pipes over the floor, [len]" x 1" and 1" high: Cover, does not block sight, crossed as Open. */
    fun pipes(len: Int = 4, name: String = "Pipes"): Piece {
        require(len in 4..6) { "a run of pipes is 4\"-6\" long" }
        val c = Canvas(len, 1)
        for (x in 0 until len) c.cover(x, 0, 1, Look.BOILER)
        return c.build(name, "Pipes, 1\" high: Cover, does not block sight, crossed as Open", kind = FeatureKind.LINEAR_COVER, dress = Dress.PIPES)
    }
    /** A silo of riveted iron on its legs, 3" across, or [two] side by side; and a blast furnace, 4" across: landmarks, Impassable. */
    fun silo(two: Boolean = false, name: String = if (two) "Twin silos" else "Silo"): Piece = solid(3, name, Dress.SILO, if (two) 6 else 3)
    fun blastFurnace(name: String = "Blast furnace"): Piece = solid(4, name, Dress.BLAST_FURNACE)
    /** A platform of a factory, [w]" x [d]", its boards 3" up on posts with room under them, a ladder at two corners; its rails are drawn only. */
    fun factoryPlatform(w: Int = 6, d: Int = 4, name: String = "Factory platform"): Piece {
        require(w in 4..8 && d in 3..4) { "a factory platform is 4\"-8\" x 3\"-4\"" }
        val c = Canvas(w, d)
        for (x in 0 until w) for (y in 0 until d) c.deck(x, y, 3, post = (x == 0 || x == w - 1 || w > 5 && x == w / 2) && (y == 0 || y == d - 1), ladder = x == 0 && y == 0 || x == w - 1 && y == d - 1)
        return c.build(name, "Factory platform: a deck 3\" up on posts, room under it, two ladders", kind = FeatureKind.OTHER, dress = Dress.WALKWAY)
    }
    /** An elevated walkway with a corner, [w]" by [d]", 2" wide and 3" up, a ladder at each end. */
    fun factoryWalkway(w: Int = 7, d: Int = 6, name: String = "Factory walkway"): Piece {
        require(w in 5..10 && d in 5..8) { "a walkway with a corner is 5\"-10\" by 5\"-8\"" }
        val c = Canvas(w, d)
        for (x in 0 until w) for (y in 0 until d) if (y < 2 || x >= w - 2) {
            val end = x == 0 || y == d - 1; val post = x == 0 || y == d - 1 || x == w - 1 && y == 0 || y < 2 && x == (w - 2) / 2 || x >= w - 2 && y == (d + 1) / 2
            c.deck(x, y, 3, post = post, ladder = end && (x == 0 && y == 0 || y == d - 1 && x == w - 1))
        }
        return c.build(name, "Factory walkway: a 2\" wide deck 3\" up with a corner, room under it, a ladder at each end", kind = FeatureKind.OTHER, dress = Dress.WALKWAY)
    }
    /** The pieces APP-299 adds. */
    val app299: List<Piece> by lazy { listOf(lightTank(), heavyTank(), tankHunter(), wreckedLorry(), wreckedMachineGun(), wreckedMortar(), wreckedGreatGun(), wagonOfStores(), wagonOfTools(), furnace(), steamEngine(), pipes(), silo(), silo(true), blastFurnace(), factoryPlatform(), factoryWalkway(),
        BattlefieldPieces.machineGunPit(), BattlefieldPieces.mortarPit(), BattlefieldPieces.greatGunPit()) }

    /** A spread heap of coal: Difficult ground. */
    fun coalHeap(w: Int = 4, name: String = "Coal heap"): Piece {
        require(w in 4..5) { "a coal heap is 4\"-5\" wide" }
        val c = Canvas(w, 4)
        c.rect(0, 0, w, 4, Terrain.DIFFICULT)
        return c.build(name, "Loose coal: Difficult", kind = FeatureKind.CRATER_FIELD, dress = Dress.COAL)
    }

    /** A quay crane's portal, 4" x 4", its deck 5" up, one ladder; the arm over it is drawn only. */
    fun quayCrane(name: String = "Quay crane"): Piece {
        val c = Canvas(4, 4)
        c.rect(0, 0, 4, 4, Terrain.OPEN, 5); c.ladder(0, 1)
        return c.build(name, "Quay crane: a deck 5\" up, sheer sides, a ladder", kind = FeatureKind.RAISED_GROUND, dress = Dress.CRANE)
    }

    /** A canal: a dug trench faced in stone, [wide]" wide ([dugTrenchV]); it plays as one (Rulebook p.31). An end that joins another length has no steps. */
    fun canal(len: Int = 10, wide: Int = 3, stepNorth: Boolean = true, stepSouth: Boolean = true, name: String = "Canal"): Piece =
        dugTrenchV(len, wide, stepNorth = stepNorth, stepSouth = stepSouth).with(name = name, dress = Dress.CANAL, about = "Canal: a $wide\" cut 3\" deep faced in stone, played as a dug trench")

    /** A basin where a canal turns ([dugBend]). */
    fun canalBasin(a: Int = 7, b: Int = 5, wide: Int = 2, name: String = "Canal basin"): Piece =
        dugBend(a, b, wide).with(name = name, dress = Dress.CANAL, about = "Canal basin: a bend $wide\" wide cut 3\" deep, faced in stone, played as a dug trench")

    /**
     * SCENARIOS-21: 12" of canal, 3" wide, with a basin off its [east] or west side: 3" wide and [arm]" long, its first row [at], its end stepped up. One piece, since the
     * widths of a trench are measured along its own run. An end that joins another length has no steps.
     */
    fun canalSideBasin(at: Int = 4, arm: Int = 8, east: Boolean = true, stepNorth: Boolean = true, stepSouth: Boolean = true, name: String = "Canal with a basin"): Piece {
        require(arm in 3..9 && at in 0..9) { "a basin of $arm\" at $at does not fit on 12\" of canal" }
        val c = Canvas(3 + arm, 12); val x0 = if (east) 0 else arm
        for (y in 0 until 12) for (x in 0..2) c.put(x0 + x, y, Terrain.TRENCH, -minOf(3, if (stepNorth) y + 1 else 3, if (stepSouth) 12 - y else 3))
        for (i in 0 until arm) for (y in at..at + 2) c.put(if (east) 3 + i else arm - 1 - i, y, Terrain.TRENCH, -minOf(3, arm - i))
        return c.build(name, "Canal with a basin: a 3\" cut 3\" deep faced in stone, played as a dug trench", kind = FeatureKind.TRENCH_CORRIDOR, sectionCol = x0 + 1, dress = Dress.CANAL)
    }

    /** A barge moored in a canal, 8" x 3", its deck at table level: a way across, over the canal's floor. */
    fun barge(name: String = "Barge"): Piece {
        val c = Canvas(8, 3)
        for (x in 0..7) for (y in 0..2) c.deck(x, y, 0)
        return c.build(name, "Barge: a deck at table level over a canal", kind = FeatureKind.OTHER, dress = Dress.BARGE)
    }

    /** A villa's terrace, 3" high: stairs 4" wide in the middle of its front, a stone balustrade (1", Cover) on either side of them. */
    fun terrace(w: Int = 8, name: String = "Terrace"): Piece {
        require(w in 8..12) { "a terrace is 8\"-12\" wide" }
        val c = Canvas(w, 4)
        c.rect(0, 0, w, 4, Terrain.OPEN, 3)
        for (x in 0 until w) if (x in w / 2 - 2..w / 2 + 1) { c.put(x, 2, Terrain.OPEN, 2); c.put(x, 3, Terrain.OPEN, 1) } else c.put(x, 3, Terrain.COVER, 3, 1, Look.STONE_WALL)
        return c.build(name, "Terrace: 3\" raised ground, wide stairs, a 1\" balustrade", kind = FeatureKind.RAISED_GROUND, dress = Dress.STONEWORK)
    }

    /** The stump of a windmill, 5" x 5", its floor 5" up: a stair (1"-4") along its south side, a ladder on the west; the sails that hang on it are drawn only. */
    fun windmillStump(name: String = "Windmill stump"): Piece {
        val c = Canvas(5, 5)
        c.rect(0, 0, 5, 5, Terrain.OPEN, 5)
        for (x in 0..3) c.put(x, 4, Terrain.OPEN, x + 1)
        c.ladder(0, 1)
        return c.build(name, "Windmill stump: a floor 5\" up, a stair and a ladder", kind = FeatureKind.RAISED_GROUND, dress = Dress.WINDMILL)
    }

    /** The pieces SCENARIOS-20 adds; the barge lies over a canal, so it is not among the pieces that stand alone. */
    val scenarios20: List<Piece> by lazy {
        listOf(railwayWagon(), wagonOnSide(), stationPlatform(), waterTower(), chimneyStump(), boiler(), coalHeap(), quayCrane(), canal(), canalBasin(), fountain(), terrace(), windmillStump())
    }

    val all: List<Piece> by lazy {
        listOf(
            hill(9, 9, 3, "Low rise"), hill(11, 11, 5, "Tall hill"), mesa(6, 4, 6, "Rock shelf"), ziggurat(), tower(), ruinedBuilding(), cornerRuin(),
            lowWallV(8), trenchSection(), trenchBend(), craterField(), wireField(), swamp(), lavaPool(), stream(14, 3, 9), landmark(), ridge(),
            barrels(), crates(), rocks(), debris(), sandbagsV(), ruinWallV(5), pillar(), crateStack(), wreck(),
            wallL(), brokenWallV(6), ledgeWallV(5), barricadeV(), fenceV(), columnRowV(),
        ) + scenarios6 + scenarios7 + scenarios20 + BattlefieldPieces.all + app299
    }
}
