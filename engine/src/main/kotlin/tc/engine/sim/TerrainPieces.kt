package tc.engine.sim

import tc.engine.platform.HashMap

/** One cell of a terrain piece: its kind, the ground height in inches, and the obstacle on it (height in inches and what it looks like). */
/** `ladder` (MOVE-5): a ladder, rungs or a rugged face on the sides of this cell that drop more than 1" (Rulebook p.19: climbed as Open terrain). */
data class Cell(val t: Terrain, val h: Int = 0, val ob: Int = 0, val look: Look = Look.NONE, val smoke: Boolean = false, val ladder: Boolean = false)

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
class Piece(val name: String, val w: Int, val h: Int, val cells: Map<Pos, Cell>, val about: String = "", val sectionRow: Int? = null, val kind: FeatureKind? = null) {
    val maxHeight: Int get() = cells.values.maxOf { it.h }
    fun rotated180(): Piece = Piece(name, w, h, cells.mapKeys { (p, _) -> Pos(w - 1 - p.x, h - 1 - p.y) }, about, sectionRow?.let { h - 1 - it }, kind)
    val featureKind: FeatureKind get() = FeatureKind.of(this)
    
    /** True if turning the piece half way round gives the same piece (needed to place it across the middle of a table). */
    val isPointSymmetric: Boolean get() = cells.all { (p, c) -> cells[Pos(w - 1 - p.x, h - 1 - p.y)] == c }
}

class Canvas(val w: Int, val h: Int) {
    val m = HashMap<Pos, Cell>()
    fun put(x: Int, y: Int, t: Terrain = Terrain.OPEN, ht: Int = 0, ob: Int = 0, look: Look = Look.NONE) { if (x in 0 until w && y in 0 until h) m[Pos(x, y)] = Cell(t, ht, ob, look) }
    fun cover(x: Int, y: Int, ob: Int, look: Look) = put(x, y, Terrain.COVER, 0, ob, look)
    fun blocker(x: Int, y: Int, ob: Int, look: Look) = put(x, y, Terrain.BLOCKER, 0, ob, look)
    /** SCENARIOS-6: a cell of masonry wall (a ruined building's, Rulebook p.30: climbed as a sheer surface, never stood on), `ob` inches high. */
    fun masonry(x: Int, y: Int, ob: Int = 4) = blocker(x, y, ob, Look.MASONRY)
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
    fun build(name: String, about: String = "", sectionRow: Int? = null, kind: FeatureKind? = null) = Piece(name, w, h, m.toMap(), about, sectionRow, kind)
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
     * block sight; the stair is the only way up. Odd size, at least 5.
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
    fun ruinedBuilding(name: String = "Ruined building"): Piece {
        val c = Canvas(9, 7)
        c.rect(0, 0, 9, 7, Terrain.OPEN, 0)
        c.masonryRing(0, 0, 9, 7)                                   // 4" masonry, climbed (Rulebook p.30, SCENARIOS-6)
        c.put(4, 0, Terrain.OPEN); c.put(4, 6, Terrain.OPEN)      // doors
        c.put(0, 3, Terrain.DIFFICULT); c.put(8, 3, Terrain.DIFFICULT)   // breaches (rubble)
        c.rect(1, 1, 3, 2, Terrain.OPEN, 3)                         // first floor remnant
        c.put(1, 3, Terrain.OPEN, 2); c.put(1, 4, Terrain.OPEN, 1)   // ladder
        c.put(5, 4, Terrain.DIFFICULT); c.put(6, 4, Terrain.DIFFICULT); c.put(6, 5, Terrain.DIFFICULT)
        c.masonry(5, 2, 3); c.masonry(5, 1, 3)                     // inner wall, broken down to 3"
        return c.build(name, "Masonry walls (climbed), rubble and a 3\" floor", kind = FeatureKind.RUINED_BUILDING)
    }

    /** Two ruined masonry walls in an L, 6" long each, a rubble pile and the remains of an upper floor (3") reached by a ladder. */
    fun cornerRuin(name: String = "Corner ruin"): Piece {
        val c = Canvas(6, 6)
        for (i in 0..5) { val ob = if (i == 5) 3 else 4; c.masonry(i, 0, ob); c.masonry(0, i, ob) }   // masonry, climbed (p.30); the loose ends broken to 3"
        c.put(1, 1, Terrain.OPEN, 3); c.put(2, 1, Terrain.OPEN, 3); c.put(1, 2, Terrain.OPEN, 3)
        c.put(3, 1, Terrain.OPEN, 2); c.put(4, 1, Terrain.OPEN, 1); c.put(1, 3, Terrain.OPEN, 2); c.put(1, 4, Terrain.OPEN, 1)
        c.put(2, 3, Terrain.DIFFICULT); c.put(3, 2, Terrain.DIFFICULT); c.put(3, 3, Terrain.DIFFICULT)
        return c.build(name, "Two masonry walls in an L (climbed) with rubble and a 3\" floor", kind = FeatureKind.RUINED_CORNER)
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
    fun barrels(name: String = "Barrels"): Piece {
        val c = Canvas(2, 2)
        listOf(0 to 0, 1 to 0, 0 to 1).forEach { (x, y) -> c.cover(x, y, 2, Look.BARREL) }
        return c.build(name, "Barrels, 2\" high: Cover, does not block sight")
    }

    /** Wooden crates in a row, 2" high. */
    fun crates(len: Int = 2, name: String = "Crates"): Piece {
        val c = Canvas(len, 1)
        for (x in 0 until len) c.cover(x, 0, 2, Look.CRATES)
        return c.build(name, "Crates, 2\" high: Cover, does not block sight")
    }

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
    fun columnRowV(n: Int = 3, name: String = "Column row"): Piece {
        require(n >= 2)
        val c = Canvas(1, 2 * n - 1)
        for (i in 0 until n) c.blocker(0, 2 * i, if (i == n - 1) 1 else 3, Look.PILLAR)
        return c.build(name, "Row of columns, 3\" high and one snapped off: Cover, blocks sight where they still stand")
    }

    fun pillar(name: String = "Pillar"): Piece {
        val c = Canvas(1, 1)
        c.blocker(0, 0, 3, Look.PILLAR)
        return c.build(name, "Stone pillar, 3\" high: Cover, blocks sight")
    }

    /** Crates stacked up to 3". */
    fun crateStack(name: String = "Crate stack"): Piece {
        val c = Canvas(2, 2)
        for (x in 0..1) for (y in 0..1) c.blocker(x, y, 3, Look.CRATE_STACK)
        return c.build(name, "Stacked crates, 3\" high: Cover, blocks sight")
    }

    /** A wrecked cart or gun carriage, 3" high. */
    fun wreck(name: String = "Wreck"): Piece {
        val c = Canvas(3, 2)
        for (x in 0..2) c.blocker(x, 0, 3, Look.WRECK)
        c.blocker(0, 1, 3, Look.WRECK); c.blocker(1, 1, 3, Look.WRECK)
        return c.build(name, "Wreck, 3\" high: Cover, blocks sight")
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
        return c.build(name, "Swamp: Dangerous middle, Difficult shore")
    }

    /** Hellfire, lava or a chasm: Impassable ground (only FLYING models cross it). Irregular outline. */
    fun lavaPool(w: Int = 6, h: Int = 4, name: String = "Lava pool"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) {
            val corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1)
            if (!corner) c.put(x, y, Terrain.WALL)
        }
        return c.build(name, "Impassable lava")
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
        return c.build(name, "Landmark: Impassable")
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
     * SCENARIOS-5 P3: the trench dug along the front of a Deployment Zone (Rulebook p.31, p.77), for the left zone (turn it half way round for the right):
     * a [len]"-long strip as deep as the zone, with a 3" corridor between a bank at the table edge and a 2" bank toward No Man's Land, both 3" high,
     * sloping 1" and 2" at each end so models climb out where the trench breaks. The corridor is the zone's ground; the banks are raised ground.
     */
    fun zoneTrench(len: Int, zone: Int = Maps.ZONE, name: String = "Deployment trench"): Piece {
        require(zone >= 6 && len >= 6) { "a zone trench needs a zone at least 6\" deep and 6\" long" }
        val c = Canvas(zone, len)
        val front = zone - 2; val corridor = zone - 5
        for (y in 0 until len) {
            val ht = when { y == 0 || y == len - 1 -> 1; y == 1 || y == len - 2 -> 2; else -> 3 }
            for (x in 0 until corridor) c.put(x, y, Terrain.OPEN, ht)
            for (x in corridor until front) c.put(x, y, Terrain.TRENCH)
            for (x in front until zone) c.put(x, y, Terrain.OPEN, ht)
        }
        return c.build(name, "Trench: a 3\" corridor along the front of the Deployment Zone, between two 3\" banks", kind = FeatureKind.TRENCH_CORRIDOR)
    }

    /** A cloud of smoke: a Line-of-Sight overlay that blocks sight at any height and never affects movement. Its cells keep the ground below as it is. */
    fun smokeCloud(w: Int = 4, h: Int = 3, name: String = "Smoke"): Piece {
        val c = Canvas(w, h)
        for (x in 0 until w) for (y in 0 until h) {
            val corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1) && w > 2 && h > 2
            if (!corner) c.smoke(x, y)
        }
        return c.build(name, "Smoke: blocks Line of Sight at any height, no effect on movement", kind = FeatureKind.SMOKE)
    }

    val all: List<Piece> by lazy {
        listOf(
            hill(9, 9, 3, "Low rise"), hill(11, 11, 5, "Tall hill"), mesa(6, 4, 6, "Rock shelf"), ziggurat(), tower(), ruinedBuilding(), cornerRuin(),
            lowWallV(8), trenchSection(), trenchBend(), craterField(), wireField(), swamp(), lavaPool(), stream(14, 3, 9), landmark(), ridge(),
            barrels(), crates(), rocks(), debris(), sandbagsV(), ruinWallV(5), pillar(), crateStack(), wreck(),
            wallL(), brokenWallV(6), ledgeWallV(5), barricadeV(), fenceV(), columnRowV(),
        )
    }
}
