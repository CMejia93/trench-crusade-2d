package tc.engine.sim

/**
 * SCENARIOS-29 (Christian, 2026-12-25: "more battlefield/ war themed maps too"): what a battlefield is made of: concrete, guns in their pits, shattered trees, tank
 * traps, a mine's crater, a landship and the heaps thrown up beside it all (Rulebook p.28-32). [PieceCatalog] offers every one.
 */
object BattlefieldPieces {
    /**
     * A concrete pillbox (a ruined building, p.30), 6" x 5" or 5" x 5": walls 3" high, firing slits with a 1" sill, a door in its back and one in its side, and its roof a
     * deck 3" up, with room under it, reached by a ladder inside the back door. It faces north as made.
     */
    fun pillbox(w: Int = 6, name: String = "Pillbox"): Piece {
        require(w in 5..6) { "a pillbox is 5\" or 6\" wide" }
        val plan = if (w == 6) listOf("331133", "3....3", "1.....", "3....3", "33..33") else listOf("33133", "3...3", "1....", "3....", "3..33")
        val roof = if (w == 6) listOf("......", ".dddd.", ".dddd.", ".dLdd.", "......") else listOf(".....", ".ddd.", ".ddd.", ".Ldd.", ".....")
        return TerrainPieces.building(name, plan, roof, floor = Pavement.CONCRETE).with(dress = Dress.PILLBOX, about = "Pillbox: 3\" concrete walls (climbed) with 1\" firing slits, two doors, a roof 3\" up with a ladder")
    }

    /**
     * A field gun in its pit, [w]" x 5": sandbags 1" high round it, open at the back (the west, 3" wide) and by 2" at one side, where the shells came in. The gun, up to
     * 2" high, points east; the cell behind its breech is clear.
     */
    fun fieldGunPit(w: Int = 5, name: String = "Field gun pit"): Piece {
        require(w in 5..6) { "a gun pit is 5\" or 6\" wide" }
        val c = Canvas(w, 5)
        c.rect(0, 0, w, 5)
        for (x in 0 until w) { c.cover(x, 0, 1, Look.SANDBAGS); if (x !in 2..3) c.cover(x, 4, 1, Look.SANDBAGS) }
        for (y in 1..3) c.cover(w - 1, y, 1, Look.SANDBAGS)
        for (x in 0..2) for (y in 1..2) c.cover(w - 4 + x, y, if (x == 1) 2 else 1, Look.GUN)
        return c.build(name, "Gun pit: a field gun 2\" high in a ring of 1\" sandbags, open at the back: Cover, does not block sight", kind = FeatureKind.LINEAR_COVER, floor = Pavement.CHURNED, dress = Dress.GUN_PIT)
    }

    /** APP-299: a heavy machine gun in its pit, 4" x 5", firing through a 1" gap in the sandbags before it, and a trench mortar in its own, 5" x 5": as [fieldGunPit], sandbags on three sides and open at the back. */
    fun machineGunPit(name: String = "Machine gun pit"): Piece {
        val c = Canvas(4, 5)
        c.rect(0, 0, 4, 5)
        for (x in 0..3) { c.cover(x, 0, 1, Look.SANDBAGS); c.cover(x, 4, 1, Look.SANDBAGS) }
        for (y in listOf(1, 3)) c.cover(3, y, 1, Look.SANDBAGS)
        for (x in 1..2) c.cover(x, 2, 1, Look.GUN)
        return c.build(name, "Machine gun pit: a machine gun in 1\" sandbags with a gap to fire through, open at the back: Cover, does not block sight", kind = FeatureKind.LINEAR_COVER, floor = Pavement.CHURNED, dress = Dress.MACHINE_GUN_PIT)
    }
    fun mortarPit(name: String = "Mortar pit"): Piece {
        val c = Canvas(5, 5)
        c.rect(0, 0, 5, 5)
        for (i in 0..4) { c.cover(i, 0, 1, Look.SANDBAGS); c.cover(i, 4, 1, Look.SANDBAGS); c.cover(4, i, 1, Look.SANDBAGS) }
        for (x in 2..3) for (y in 1..2) c.cover(x, y, 2, Look.GUN)
        return c.build(name, "Mortar pit: a trench mortar 2\" high in 1\" sandbags, open at the back: Cover, does not block sight", kind = FeatureKind.LINEAR_COVER, floor = Pavement.CHURNED, dress = Dress.MORTAR_PIT)
    }
    /** APP-299: a siege gun in a round pit, 10" across: a ring of 1" sandbags, 4" of it open at the back (the west). */
    fun greatGunPit(name: String = "Siege gun pit"): Piece {
        val c = Canvas(10, 10)
        fun within(x: Int, y: Int) = (x - 4.5) * (x - 4.5) + (y - 4.5) * (y - 4.5) < 24
        for (x in 0..9) for (y in 0..9) if (within(x, y)) {
            val rim = (-1..1).any { i -> (-1..1).any { j -> !within(x + i, y + j) } }          // whole corners: the ring holds together
            if (rim && !(x < 2 && y in 3..6)) c.cover(x, y, 1, Look.SANDBAGS) else c.put(x, y)
        }
        TerrainPieces.greatGun(c, 2, 3)
        return c.build(name, "Siege gun pit: a siege gun 3\" high in a ring of 1\" sandbags, open at the back: Cover, its shield blocks sight", kind = FeatureKind.LINEAR_COVER, floor = Pavement.CHURNED, dress = Dress.GREAT_GUN_PIT)
    }

    /** The trunk of a tree the shells left standing, 3" high, or a [group] of three: blocks sight, gives Cover, climbed, not stood on. */
    fun shatteredTrunk(group: Boolean = false, name: String = if (group) "Shattered trunks" else "Shattered trunk"): Piece {
        val c = if (group) Canvas(2, 2) else Canvas(1, 1)
        c.blocker(0, 0, 3, Look.TRUNK)
        if (group) { c.blocker(1, 0, 3, Look.TRUNK); c.blocker(1, 1, 3, Look.TRUNK) }
        return c.build(name, "Shattered trunk, 3\" high: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER)
    }

    /** A felled tree, [len]" x 2": its trunk and branches are Difficult ground (p.29). */
    fun felledTree(len: Int = 5, name: String = "Felled tree"): Piece {
        require(len in 5..7) { "a felled tree is 5\"-7\" long" }
        val c = Canvas(len, 2)
        c.rect(0, 0, len, 2, Terrain.DIFFICULT)
        return c.build(name, "Felled tree: Difficult", kind = FeatureKind.CRATER_FIELD, dress = Dress.FELLED_TREE)
    }

    /** A row of tank traps running north-south, [len]" long (3, 5 or 7), a gap at every second cell: 1" high, Cover, crossed as Open (p.30), not stood on. */
    fun tankTraps(len: Int = 5, name: String = "Tank traps"): Piece {
        require(len in 3..7 && len % 2 == 1) { "a row of tank traps is 3\", 5\" or 7\" long" }
        val c = Canvas(1, len)
        for (y in 0 until len step 2) c.cover(0, y, 1, Look.TANK_TRAP)
        return c.build(name, "Tank traps, 1\" high, with gaps: Cover, crossed as Open", kind = FeatureKind.LINEAR_COVER)
    }

    /**
     * The crater of a mine, [size]" across (12 or 9): the ground goes down 1" a cell to a flat floor 3" below the table, so it is walked into and out of (p.20), and its lip of
     * thrown earth, 1" high, gives Cover and is broken by a gap 3" wide on every side. Every step between two cells that touch, corners too, is 1" at most, so a
     * 60 mm base walks anywhere on its sides.
     */
    fun greatCrater(size: Int = 12, name: String = "Great crater"): Piece {
        require(size == 12 || size == 9) { "a great crater is 9\" or 12\" across" }
        val cut = if (size == 12) 2 else 1          // how much of each corner the hole leaves out, and every ring inside it
        val c = Canvas(size, size); val last = size - 1
        /** How many inches down a cell lies: the innermost of the rings 1 to 3 it is in, 0 outside the hole. */
        fun down(x: Int, y: Int): Int { val a = minOf(x, last - x); val b = minOf(y, last - y); return (3 downTo 1).firstOrNull { r -> a >= r && b >= r && a - r + b - r >= cut } ?: 0 }
        for (x in 0 until size) for (y in 0 until size) {
            val d = down(x, y)
            if (d > 0) c.put(x, y, Terrain.OPEN, -d)
            else if ((-1..1).any { dx -> (-1..1).any { dy -> down(x + dx, y + dy) > 0 } }) c.cover(x, y, 1, Look.DEBRIS)
        }
        // the gaps, a little to one side of the middle, the same way round on each side
        val from = if (size == 12) 5 else 3
        for (i in from..from + 2) for ((x, y) in listOf(i to 0, last to i, last - i to last, 0 to last - i)) c.put(x, y, Terrain.OPEN)
        return c.build(name, "Great crater: its floor 3\" below the table, sides that are walked, a broken 1\" lip that gives Cover", kind = FeatureKind.CRATER_FIELD, dress = Dress.CRATER)
    }

    /** APP-299 (Christian): a wrecked landship as the first ones were, 2" high, 8" x 4" and 1" more on each side where its guns stand out: blocks sight, Cover, climbed over as [TerrainPieces.wreckedTank]. It faces east as made. */
    fun landship(name: String = "Wrecked landship"): Piece {
        val c = Canvas(8, 6)
        for (x in 0..7) for (y in 1..4) c.blocker(x, y, 2, Look.TANK)
        for (x in 2..5) for (y in listOf(0, 5)) c.blocker(x, y, 2, Look.TANK)
        return c.build(name, "Wrecked landship, 2\" high: Cover, blocks sight, climbed", kind = FeatureKind.SIGHT_BLOCKER, dress = Dress.LANDSHIP_WRECK)
    }

    /** The landship of maps saved before that, 8" x 4", its roof 5" up: sheer sides, a ladder on one of them and a broken track hanging at its tail to climb by (p.19). It faces east as made. */
    fun tallLandship(name: String = "Wrecked landship"): Piece {
        val c = Canvas(8, 4)
        c.rect(0, 0, 8, 4, Terrain.OPEN, 5)
        c.ladder(3, 3); c.ladder(0, 1)
        return c.build(name, "Wrecked landship: a roof 5\" up, sheer sides, a ladder and a broken track to climb by", kind = FeatureKind.RAISED_GROUND, dress = Dress.LANDSHIP)
    }

    /** A heap of spoil, 6" x 6", its top 5" up: a slope of 1" steps up its west side, the others sheer (p.29). */
    fun spoilHeap(name: String = "Spoil heap"): Piece {
        val c = Canvas(6, 6)
        for (y in 0..5) for (x in 0..5) c.put(x, y, Terrain.OPEN, minOf(5, x + 1))
        for (y in listOf(0, 5)) { c.m.remove(Pos(0, y)); for (x in 4..5) c.put(x, y, Terrain.OPEN, 4) }
        return c.build(name, "Spoil heap: a top 5\" up, a slope on one side, the others sheer", kind = FeatureKind.RAISED_GROUND, dress = Dress.SPOIL)
    }

    /** A strongpoint of sandbags, 5" x 5", its floor 5" up: steps along its south side, a ladder on the west, a 1" parapet with gaps along the north and the east. */
    fun strongpoint(name: String = "Sandbagged strongpoint"): Piece {
        val c = Canvas(5, 5)
        c.rect(0, 0, 5, 5, Terrain.OPEN, 5)
        for (x in 0..3) c.put(x, 4, Terrain.OPEN, x + 1)
        c.ladder(0, 2)
        for ((x, y) in listOf(1 to 0, 3 to 0, 4 to 0, 4 to 1, 4 to 3)) c.put(x, y, Terrain.COVER, 5, 1, Look.SANDBAGS)
        return c.build(name, "Strongpoint: a floor 5\" up, steps and a ladder, a 1\" sandbag parapet with gaps", kind = FeatureKind.RAISED_GROUND, dress = Dress.STRONGPOINT)
    }

    val all: List<Piece> by lazy {
        listOf(pillbox(), pillbox(5), fieldGunPit(), fieldGunPit(6), shatteredTrunk(), shatteredTrunk(true), felledTree(), felledTree(7), tankTraps(3), tankTraps(5), tankTraps(7),
            greatCrater(), greatCrater(9), landship(), spoilHeap(), strongpoint())
    }
}
