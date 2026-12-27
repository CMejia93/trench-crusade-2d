package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Dress
import tc.engine.sim.FeatureKind
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Setting
import tc.engine.sim.Terrain
import kotlin.math.floor

/**
 * SCENARIOS-29 (Christian, 2026-12-26: "all tables have the same terrain texture ... the ruined corners look all the same"): what the kind of place a table is
 * ([Board.setting]) makes of it: two grounds with a torn border between them, the stuff its ruins were built of and what lines its trenches. Both views read
 * it. Looks only; a table without a setting is drawn as it always was.
 */
internal object TableLook {
    /** A surface and the plain colour it stands for ([TableMeshes]). */
    class Cloth(val surface: Surface, val plain: Int)
    /** How a trench is lined: its boards or sheets, and the posts that hold them. */
    class Facing(val cloth: Cloth, val post: Int)
    /** What a ruin was: its [wall], what a heap of it is ([rubble]), its [roof] if some of it is left, and the shape of what stands. */
    class Ruin(val wall: Cloth, val rubble: Cloth, val roof: Cloth? = null, val course: Double = 0.17, val jag: Double = 0.5, val chimney: Boolean = false, val piers: Boolean = false, val arches: Boolean = false, val bars: Boolean = false, val timber: Boolean = false)
    /** A place: the ground it is made of ([a]), what that is where people, guns and fire were ([b]), the picture of their torn edges, the tint of its cut earth. */
    class Place(val a: Cloth, val b: Cloth, val edges: Surface, val earth: Int, val facing: Facing, /** What patched it where the first gave out. */ val patch: Facing, val ruin: Ruin, /** How much of it is [b]. */ val worn: Double)

    private val STONES = Cloth(Surface.STONERUBBLE, 0x7C7260); private val BRICKS = Cloth(Surface.RUBBLE, 0x6A5E50)
    private val COTTAGE = Ruin(Cloth(Surface.FIELDSTONE, 0x6F6757), STONES, Cloth(Surface.SHINGLES, 0x5A4E42), course = 0.2, jag = 0.55, chimney = true, timber = true)
    private val FARMHOUSE = Ruin(Cloth(Surface.PLASTER, 0x948770), BRICKS, Cloth(Surface.ROOFTILES, 0x74432F), course = 0.15, jag = 0.5, chimney = true, timber = true)
    private val FACTORY = Ruin(Cloth(Surface.BRICK, 0x6E4A3C), BRICKS, course = 0.15, jag = 0.6, piers = true, arches = true, bars = true)
    private val CHURCH = Ruin(Cloth(Surface.LIMESTONE, 0x8E8570), STONES, course = 0.24, jag = 0.6, piers = true, arches = true)
    val FORT = Ruin(Cloth(Surface.LIMESTONE, 0x837A68), STONES, course = 0.24, jag = 0.6, arches = true)

    private val IRON = Facing(Cloth(Surface.CORRUGATED, 0x6A5C4E), 0x4E3A28); private val PANELS = Facing(Cloth(Surface.TIMBERPANEL, 0x66583E), 0x5A4229)
    private val WATTLE = Facing(Cloth(Surface.WATTLE, 0x5E4A32), 0x5A452E); private val STONE = Facing(Cloth(Surface.FIELDSTONE, 0x6F6757), 0x5F574A)

    private val PLACES = mapOf(
        Setting.FOREST to Place(Cloth(Surface.FOREST, 0x4A3B29), Cloth(Surface.FOREST_B, 0x3A322A), Surface.FRINGE_FOREST, 0x3E3022, WATTLE, PANELS, COTTAGE, 0.3),
        Setting.FARMYARD to Place(Cloth(Surface.FARMYARD, 0x5D4E34), Cloth(Surface.FARMYARD_B, 0x53502F), Surface.FRINGE_FARMYARD, 0x4C3E2A, PANELS, WATTLE, FARMHOUSE, 0.46),
        Setting.WET_MUD to Place(Cloth(Surface.WETMUD, 0x574E43), Cloth(Surface.WETMUD_B, 0x443C33), Surface.FRINGE_WETMUD, 0x40372D, IRON, PANELS, COTTAGE, 0.4),
        Setting.STONE_DUST to Place(Cloth(Surface.STONEDUST, 0x8E8672), Cloth(Surface.STONEDUST_B, 0x5F5B54), Surface.FRINGE_STONEDUST, 0x6B6353, STONE, IRON, FORT, 0.35),
        Setting.CLAY to Place(Cloth(Surface.CLAY, 0x74563B), Cloth(Surface.CLAY_B, 0x5F4A37), Surface.FRINGE_CLAY, 0x573F2B, IRON, WATTLE, FACTORY, 0.42),
        Setting.CHALK to Place(Cloth(Surface.CHALK, 0xA8A292), Cloth(Surface.CHALK_B, 0x4F4336), Surface.FRINGE_CHALK, 0x7D7565, PANELS, IRON, FACTORY, 0.45),
    )

    /** How the place [board] is looks; null for a plain table. */
    fun of(board: Board): Place? = PLACES[board.setting]

    fun ruin(board: Board, p: Pos): Ruin? {
        val place = of(board) ?: return null
        return when (board.featureAt(p)?.dress) { Dress.COTTAGE -> COTTAGE; Dress.FARMHOUSE -> FARMHOUSE; Dress.FACTORY -> FACTORY; Dress.CHURCH -> CHURCH; Dress.FORT -> FORT; Dress.PILLBOX -> null; else -> place.ruin }
    }

    /** What lines a trench or a dugout [along] inches down its wall [line]: the place's own lining, patched, and bare earth where it fell. */
    fun lining(place: Place, along: Int, line: Int): Cloth { val k = hash((along + (hash(line, 0, 43) * 3).toInt()) / 3, line, 44); return if (k < 0.56) place.facing.cloth else if (k < 0.8) place.patch.cloth else Cloth(Surface.EARTH_SIDE, 0x4A3E30) }

    fun inRuin(board: Board, p: Pos): Boolean = board.featureAt(p)?.kind.let { it == FeatureKind.RUINED_BUILDING || it == FeatureKind.RUINED_CORNER }

    // ---------- noise: the same for the same table ----------
    fun hash(x: Int, y: Int, salt: Int): Double {
        var h = x * 73856093 xor (y * 19349663) xor (salt * 83492791)
        h = h xor (h ushr 13); h *= 1274126177; h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535.0
    }
    /** Smooth noise from 0 to 1 that changes over about [size] inches. */
    fun noise(x: Double, z: Double, size: Double, salt: Int): Double {
        val u = x / size; val v = z / size; val i = floor(u).toInt(); val j = floor(v).toInt()
        fun ease(t: Double) = t * t * (3 - 2 * t)
        val s = ease(u - i); val t = ease(v - j)
        fun mix(a: Double, b: Double, k: Double) = a + (b - a) * k
        return mix(mix(hash(i, j, salt), hash(i + 1, j, salt), s), mix(hash(i, j + 1, salt), hash(i + 1, j + 1, salt), s), t)
    }

    // the last table worked out: the views ask for the same board again and again
    private class Known(val board: Board, val worn: BooleanArray)
    private var last: Known? = null

    /** The ground of cell [p] where nothing covers it: the place's own, or that worn by those who were there. */
    fun ground(board: Board, p: Pos): Cloth { val place = of(board)!!; return if (worn(board, p)) place.b else place.a }

    private fun worn(board: Board, p: Pos): Boolean {
        val k = last?.takeIf { it.board === board } ?: Known(board, wear(board)).also { last = it }
        return k.worn.getOrElse(p.y * board.width + p.x) { false }
    }
    private fun wear(board: Board): BooleanArray {
        val place = of(board)!!; val grass = board.setting == Setting.FARMYARD; val w = board.width
        // how busy a spot was: walls, trenches, guns and roads near it. Grass grows where nobody was, burnt, ashy or trodden ground is where they were
        val busy = BooleanArray(w * board.height) { i -> Pos(i % w, i / w).let { p -> board.obstacleAt(p) > 0 || board.at(p) == Terrain.TRENCH && !Maps.isZoneTrench(board.featureAt(p)) || p in board.paving } }
        return BooleanArray(w * board.height) { i ->
            val x = i % w; val y = i / w; var n = 0
            for (dy in -2..2) for (dx in -2..2) if (x + dx in 0 until w && y + dy in 0 until board.height && busy[(y + dy) * w + x + dx]) n++
            val at = noise(x + 0.5, y + 0.5, 4.6, 31) * 0.7 + noise(x + 0.5, y + 0.5, 1.9, 32) * 0.3
            at + minOf(n, 8) * 0.03 * (if (grass) -1.6 else 1.0) > 1 - place.worn - (if (grass) 0.1 else 0.0)
        }
    }

    /** What cell [p]'s floor is in a trench: boards down the middle of a wide one and along stretches of a narrow one, trodden earth elsewhere. */
    fun boarded(board: Board, p: Pos): Boolean {
        fun run(dx: Int, dy: Int): Int { var n = 0; var q = p.step(dx, dy); while (n < 9 && board.inBounds(q) && board.at(q) == Terrain.TRENCH) { n++; q = q.step(dx, dy) }; return n }
        val e = run(1, 0); val w = run(-1, 0); val s = run(0, 1); val n = run(0, -1)
        val ns = n + s >= e + w; val wide = (if (ns) e + w else n + s) + 1; val at = if (ns) w else n; val along = if (ns) p.y else p.x; val line = if (ns) p.x - at else p.y - at
        if (wide <= 3) return hash(along / 3, line, 41) > 0.35
        return at in (wide - 1) / 2..wide / 2 && hash(along / 3, line, 42) > 0.22
    }

    // ---------- the torn borders ----------

    /** The picture of the torn edge of [s] and its row there, or null when it has none; along [line] neighbouring borders do not repeat each other. */
    fun edge(place: Place, s: Surface, line: Int): Pair<Surface, Int>? = when (s) {
        place.a.surface -> place.edges to (if (line % 2 == 0) 0 else 2)
        place.b.surface -> place.edges to (if (line % 2 == 0) 1 else 3)
        Surface.CHURNED -> Surface.FRINGE_SHARED to 0; Surface.RUBBLE -> Surface.FRINGE_SHARED to 1; Surface.STONERUBBLE -> Surface.FRINGE_SHARED to 2; Surface.SCRUB -> Surface.FRINGE_SHARED to 3
        else -> null
    }
    private fun rank(place: Place, s: Surface) = when (s) { Surface.RUBBLE, Surface.STONERUBBLE -> 6; place.b.surface -> 5; place.a.surface -> 4; Surface.SCRUB -> 3; Surface.CHURNED -> 2; else -> 0 }
    /** How far a spill reaches onto [s]: less onto ground the rules name, so what is Difficult, Dangerous or water keeps its size. */
    private fun reach(s: Surface) = when (s) { Surface.WIRE -> 0.3; Surface.MUD, Surface.WATER, Surface.SWAMP -> 0.5; Surface.DUCKBOARDS -> 0.4; Surface.FLAGSTONES, Surface.FLOORBOARDS, Surface.COBBLES, Surface.CONCRETE -> 0.6; else -> 0.75 }

    fun fringes(board: Board): List<TableGround.Fringe> {
        val place = of(board) ?: return emptyList()
        val out = ArrayList<TableGround.Fringe>()
        for (y in 0 until board.height) for (x in 0 until board.width) {
            val q = Pos(x, y); if (TableMeshes.columned(board, q)) continue
            val (s, _) = TableMeshes.groundCloth(board, q)
            if (s == Surface.LAVA) continue
            for ((dx, dy) in SIDES) {
                val p = q.step(dx, dy); if (!board.inBounds(p) || board.groundAt(p) != board.groundAt(q) || TableMeshes.columned(board, p)) continue
                val (t, _) = TableMeshes.groundCloth(board, p)
                if (t == s || rank(place, t) <= rank(place, s)) continue
                val (layer, row) = edge(place, t, if (dx != 0) x + (dx + 1) / 2 else y + (dy + 1) / 2) ?: continue
                out += TableGround.Fringe(q, dx, dy, layer, row, if (rank(place, t) == 6) 0.55 else reach(s))
            }
        }
        return out
    }
    val SIDES = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

    /** How light the ground is at a spot, so it does not lie flat: slow changes over the table, not a pattern of cells. */
    fun light(x: Double, z: Double): Double = 0.84 + 0.2 * noise(x, z, 6.5, 51) + 0.12 * noise(x, z, 2.1, 52)

    // ---------- broken walls ----------
    /** How far the top of a wall [oh] inches high stands over (or under) that, [t] inches along the line [line]: ragged, in courses, never far from the height the rules give. */
    fun skyline(ruin: Ruin, oh: Double, line: Int, t: Double): Double {
        val swing = noise(t, line * 7.3, 1.9, 61) - 0.45; val bite = hash(floor(t * 4).toInt(), line, 62) - 0.5
        val d = if (oh <= 1.0) (swing * 0.25 + bite * 0.2) else (swing * 2.0 * ruin.jag + bite * ruin.jag * 0.8)
        return (floor(d / ruin.course + 0.5) * ruin.course).coerceIn(if (oh <= 1.0) -0.2 else -0.5, if (oh <= 1.0) 0.12 else 0.6)
    }

    /** The surface of the wall on [p] and of the core that shows where it is broken, for the 2D map. */
    fun wallFromAbove(board: Board, p: Pos): Pair<Surface, Surface>? = if (board.lookAt(p) != Look.MASONRY) null else ruin(board, p)?.let { it.wall.surface to it.rubble.surface }
}

/** SCENARIOS-29: what both views draw over the ground of a table with a setting ([tc.engine.sim.Setting]); nothing for any other. Looks only. */
object TableGround {
    /** Ground that spills over a border onto the cell [on] from its side [dx], [dy]: row [row] of the picture [layer] ([ROWS] to one), reaching [deep] inches in. */
    class Fringe(val on: Pos, val dx: Int, val dy: Int, val layer: Surface, val row: Int, val deep: Double)
    const val ROWS = 4
    /** A picture of [Surface.BITS] lying flat at ([x], [z]) on ground [y] high, turned [turn] quarters. */
    class Flat(val rect: TrenchDecor.Rect, val x: Double, val y: Double, val z: Double, val turn: Int, val lift: Double = 0.0)
    /** All of it: the torn borders, what lies flat and what stands about. */
    class Shown(val fringes: List<Fringe>, val flat: List<Flat>, val things: List<WholePiece>)

    private var last: Pair<Board, Shown>? = null
    fun of(board: Board): Shown {
        last?.let { (b, s) -> if (b === board) return s }
        return TableScatter.of(board).let { Shown(TableLook.fringes(board), it.flat, it.things) }.also { last = board to it }
    }
    private var bordersOf: Pair<Board, Shown>? = null
    /** SCENARIOS-35: the torn borders alone, with no scatter made: for the map builder, where loose things would jump at every change. */
    fun borders(board: Board): Shown {
        bordersOf?.let { (b, s) -> if (b === board) return s }
        return Shown(TableLook.fringes(board), emptyList(), emptyList()).also { bordersOf = board to it }
    }
    /** What the wall on [p] is built of and what its broken core is; null where the map draws brick. */
    fun wall(board: Board, p: Pos): Pair<Surface, Surface>? = TableLook.wallFromAbove(board, p)
}
