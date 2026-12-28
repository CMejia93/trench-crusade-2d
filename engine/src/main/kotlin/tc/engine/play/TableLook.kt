package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Dress
import tc.engine.sim.FeatureKind
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pavement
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
    class Ruin(val wall: Cloth, val rubble: Cloth, val roof: Cloth? = null, val course: Double = 0.17, val jag: Double = 0.5, val chimney: Boolean = false, val piers: Boolean = false, val arches: Boolean = false, val bars: Boolean = false, val timber: Boolean = false,
        /** SCENARIOS-33: the colour its wall is painted, if it is; whether it had a shop below, and the colour of that front. */ val paint: Int? = null, val shop: Boolean = false, val front: Int = 0x46483A) {
        val hue get() = paint ?: wall.plain
    }
    /** A place: the ground it is made of ([a]), what that is where people, guns and fire were ([b]), the picture of their torn edges, the tint of its cut earth. */
    class Place(val a: Cloth, val b: Cloth, val edges: Surface, val earth: Int, val facing: Facing, /** What patched it where the first gave out. */ val patch: Facing, val ruin: Ruin, /** How much of it is [b]. */ val worn: Double,
        /** SCENARIOS-33: what each kind of [Pavement] is here (none: as on every table), and how much of it is gone. */ val paving: Map<Pavement, Cloth> = emptyMap(), val gone: Double = 0.0,
        /** The place's stone, from above and from the side: platforms, quays, a belvedere, a canal's walls. */ val stone: Pair<Cloth, Cloth>? = null, /** Where its two grounds are in [edges], if that layer holds two places' edges. */ val row: Int? = null,
        /** SCENARIOS-34: what a corner ruin with no [Dress] was: on a random table every ruin is one of those, and they were not all one house. */ val other: Ruin = ruin)

    private val STONES = Cloth(Surface.STONERUBBLE, 0x7C7260); private val BRICKS = Cloth(Surface.RUBBLE, 0x6A5E50)
    private val COTTAGE = Ruin(Cloth(Surface.FIELDSTONE, 0x6F6757), STONES, Cloth(Surface.SHINGLES, 0x5A4E42), course = 0.2, jag = 0.55, chimney = true, timber = true)
    private val FARMHOUSE = Ruin(Cloth(Surface.PLASTER, 0x948770), BRICKS, Cloth(Surface.ROOFTILES, 0x74432F), course = 0.15, jag = 0.5, chimney = true, timber = true)
    private val FACTORY = Ruin(Cloth(Surface.BRICK, 0x6E4A3C), BRICKS, course = 0.15, jag = 0.6, piers = true, arches = true, bars = true)
    private val CHURCH = Ruin(Cloth(Surface.LIMESTONE, 0x8E8570), STONES, course = 0.24, jag = 0.6, piers = true, arches = true)
    private val SLATE = Cloth(Surface.SLATE, 0x484A4F)
    private val VILLA = Ruin(Cloth(Surface.STUCCO, 0xA89B84), STONES, SLATE, course = 0.2, jag = 0.5, piers = true, arches = true)
    private val STATION = Ruin(Cloth(Surface.STATIONBRICK, 0x7B6444), BRICKS, SLATE, course = 0.18, jag = 0.5, chimney = true, piers = true, arches = true)
    // ochre, sage, rose and slate blue, each with a shop front of its own
    private val TOWNHOUSES = listOf(0xA8946C to 0x3A4A3C, 0x868C74 to 0x5A3428, 0xA4857A to 0x46483A, 0x848C90 to 0x5E5236).map { (paint, front) -> Ruin(Cloth(Surface.PAINTED, 0xA3998A), BRICKS, Cloth(Surface.ROOFTILES, 0x74432F), course = 0.15, jag = 0.5, chimney = true, timber = true, paint = paint, shop = true, front = front) }
    val FORT = Ruin(Cloth(Surface.LIMESTONE, 0x837A68), STONES, course = 0.24, jag = 0.6, arches = true)

    private val IRON = Facing(Cloth(Surface.CORRUGATED, 0x6A5C4E), 0x4E3A28); private val PANELS = Facing(Cloth(Surface.TIMBERPANEL, 0x66583E), 0x5A4229)
    private val WATTLE = Facing(Cloth(Surface.WATTLE, 0x5E4A32), 0x5A452E); private val STONE = Facing(Cloth(Surface.FIELDSTONE, 0x6F6757), 0x5F574A)

    private val PLATES = Facing(Cloth(Surface.METAL, 0x4A4A3A), 0x4A3A30); private val DOORS = Facing(Cloth(Surface.DOORS, 0x5D503E), 0x5A4229)
    private val SLEEPERS = Facing(Cloth(Surface.SLEEPERS, 0x493B2F), 0x3E3026); private val PILING = Facing(Cloth(Surface.SHEETPILING, 0x4C3E33), 0x46382E)
    private val GRANITE = Cloth(Surface.GRANITE, 0x6C6E6A)

    private val PLACES = mapOf(
        Setting.FOREST to Place(Cloth(Surface.FOREST, 0x4A3B29), Cloth(Surface.FOREST_B, 0x3A322A), Surface.FRINGE_FOREST, 0x3E3022, WATTLE, PANELS, COTTAGE, 0.3, other = CHURCH),
        Setting.FARMYARD to Place(Cloth(Surface.FARMYARD, 0x5D4E34), Cloth(Surface.FARMYARD_B, 0x53502F), Surface.FRINGE_FARMYARD, 0x4C3E2A, PANELS, WATTLE, FARMHOUSE, 0.46, other = COTTAGE),
        Setting.WET_MUD to Place(Cloth(Surface.WETMUD, 0x574E43), Cloth(Surface.WETMUD_B, 0x443C33), Surface.FRINGE_WETMUD, 0x40372D, IRON, PANELS, COTTAGE, 0.4, other = FARMHOUSE),
        Setting.STONE_DUST to Place(Cloth(Surface.STONEDUST, 0x8E8672), Cloth(Surface.STONEDUST_B, 0x5F5B54), Surface.FRINGE_STONEDUST, 0x6B6353, STONE, IRON, FORT, 0.35, other = COTTAGE),
        Setting.CLAY to Place(Cloth(Surface.CLAY, 0x74563B), Cloth(Surface.CLAY_B, 0x5F4A37), Surface.FRINGE_CLAY, 0x573F2B, IRON, WATTLE, FACTORY, 0.42, other = FARMHOUSE),
        Setting.CHALK to Place(Cloth(Surface.CHALK, 0xA8A292), Cloth(Surface.CHALK_B, 0x4F4336), Surface.FRINGE_CHALK, 0x7D7565, PANELS, IRON, FACTORY, 0.45, other = CHURCH),
        // SCENARIOS-33: the six real places
        Setting.COUNTRY to Place(Cloth(Surface.COUNTRY, 0x685A43), Cloth(Surface.COUNTRY_B, 0x50402E), Surface.FRINGE_COUNTRY_GARDEN, 0x4C3C2A, WATTLE, PANELS, FARMHOUSE, 0.42, mapOf(Pavement.COBBLES to Cloth(Surface.ROUNDSETTS, 0x574A38)), 0.3,
            Cloth(Surface.FIELDSTONE, 0x686151).let { it to it }, row = 0),
        Setting.GARDEN to Place(Cloth(Surface.GARDEN, 0x495130), Cloth(Surface.GARDEN_B, 0x8C816C), Surface.FRINGE_COUNTRY_GARDEN, 0x4A3E2C, PANELS, STONE, VILLA, 0.36, mapOf(Pavement.LAWN to Cloth(Surface.GARDEN, 0x495130), Pavement.COBBLES to Cloth(Surface.GARDEN_B, 0x8C816C)), 0.28,
            Cloth(Surface.FLAGSTONES, 0x6E685D) to Cloth(Surface.LIMESTONE, 0x8E8570), row = 2),
        Setting.TOWN to Place(Cloth(Surface.TOWN, 0x736B60), Cloth(Surface.TOWN_B, 0x4C4843), Surface.FRINGE_TOWN_WORKS, 0x5A5046, DOORS, PANELS, TOWNHOUSES[0], 0.42, mapOf(Pavement.COBBLES to Cloth(Surface.FANSETTS, 0x56514C), Pavement.FLAGSTONES to Cloth(Surface.SQUAREFLAGS, 0x7C7467)), 0.24,
            Cloth(Surface.SQUAREFLAGS, 0x7C7467) to Cloth(Surface.LIMESTONE, 0x8E8570), row = 0),
        Setting.WORKS to Place(Cloth(Surface.WORKS, 0x3E3A36), Cloth(Surface.WORKS_B, 0x322B28), Surface.FRINGE_TOWN_WORKS, 0x38302A, IRON, PLATES, FACTORY, 0.42, mapOf(Pavement.COBBLES to Cloth(Surface.BLUEBRICK, 0x403F44), Pavement.FLAGSTONES to Cloth(Surface.IRONPLATE, 0x554C43)), 0.27,
            Cloth(Surface.IRONPLATE, 0x554C43) to Cloth(Surface.BLUEBRICK, 0x403F44), row = 2),
        Setting.RAILYARD to Place(Cloth(Surface.RAILYARD, 0x57544E), Cloth(Surface.RAILYARD_B, 0x463D34), Surface.FRINGE_RAILYARD_QUAYSIDE, 0x463C32, SLEEPERS, IRON, STATION, 0.44, mapOf(Pavement.COBBLES to Cloth(Surface.PLATFORM, 0x8B8373), Pavement.FLAGSTONES to Cloth(Surface.PLATFORM, 0x8B8373)), 0.36,
            Cloth(Surface.PLATFORM, 0x8B8373) to Cloth(Surface.STATIONBRICK, 0x7B6444), row = 0),
        Setting.QUAYSIDE to Place(Cloth(Surface.QUAYSIDE, 0x525643), Cloth(Surface.QUAYSIDE_B, 0x474234), Surface.FRINGE_RAILYARD_QUAYSIDE, 0x443F32, PILING, PANELS, FACTORY, 0.4, mapOf(Pavement.COBBLES to GRANITE, Pavement.FLAGSTONES to GRANITE), 0.25,
            GRANITE to GRANITE, row = 2),
    )

    /** How the place [board] is looks; null for a plain table. */
    fun of(board: Board): Place? = PLACES[board.setting]

    fun ruin(board: Board, p: Pos): Ruin? {
        val place = of(board) ?: return null
        return when (board.featureAt(p)?.dress) { Dress.COTTAGE -> COTTAGE; Dress.FARMHOUSE -> FARMHOUSE; Dress.FACTORY -> FACTORY; Dress.CHURCH -> CHURCH; Dress.FORT -> FORT; Dress.PILLBOX -> null; Dress.VILLA -> VILLA; Dress.STATION -> STATION
            Dress.TOWNHOUSE -> board.featureAt(p)!!.let { f -> TOWNHOUSES[(f.y / 6 + f.x / 12) % TOWNHOUSES.size] }      // two neighbours are never the same colour
            null -> if (board.featureAt(p)?.kind == FeatureKind.RUINED_CORNER) place.other else place.ruin
            else -> place.ruin }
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
    private class Known(val board: Board, val worn: BooleanArray, val broken: BooleanArray)
    private var last: Known? = null

    /** The ground of cell [p] where nothing covers it: the place's own, or that worn by those who were there. */
    fun ground(board: Board, p: Pos): Cloth { val place = of(board)!!; return if (worn(board, p)) place.b else place.a }

    private fun known(board: Board) = last?.takeIf { it.board === board } ?: Known(board, wear(board), gaps(board)).also { last = it }
    private fun worn(board: Board, p: Pos): Boolean = known(board).worn.getOrElse(p.y * board.width + p.x) { false }

    /** SCENARIOS-33: whether the paving of cell [p] is gone and the place's ground shows. */
    fun broken(board: Board, p: Pos): Boolean = known(board).broken.getOrElse(p.y * board.width + p.x) { false }
    /** The paving is gone in patches, more of it by shell holes and walls and along the edges of what was laid, so no edge of it is a ruled line. */
    private fun gaps(board: Board): BooleanArray {
        val place = of(board)!!; val w = board.width
        return BooleanArray(w * board.height) { i ->
            val x = i % w; val y = i / w; val p = Pos(x, y); val v = board.paving[p]
            if (v == null || v.surface == Pavement.ROAD || v.surface == Pavement.RAILS) return@BooleanArray false
            var more = 0.0
            for (dy in -1..1) for (dx in -1..1) p.step(dx, dy).let { q -> if (board.inBounds(q)) { if (board.featureAt(q)?.kind == FeatureKind.CRATER_FIELD) more += 0.05; if (board.obstacleAt(q) > 1) more += 0.015 } }
            for ((dx, dy) in SIDES) { val q = board.paving[p.step(dx, dy)]; if (q == null) more += 0.2 else if (q.surface != v.surface) more += 0.05 }
            noise(x + 0.5, y + 0.5, 3.3, 71) * 0.62 + noise(x + 0.5, y + 0.5, 1.5, 72) * 0.38 + minOf(more, 0.3) > 1 - place.gone
        }
    }
    private fun wear(board: Board): BooleanArray {
        val place = of(board)!!; val grass = board.setting == Setting.FARMYARD; val w = board.width
        // how busy a spot was: walls, trenches, guns and roads near it. Grass grows where nobody was, burnt, ashy or trodden ground is where they were
        val busy = BooleanArray(w * board.height) { i -> Pos(i % w, i / w).let { p -> board.obstacleAt(p) > 0 || board.at(p) == Terrain.TRENCH && !Maps.isZoneTrench(board.featureAt(p)) || trodden(place, board.paving[p]?.surface) } }
        return BooleanArray(w * board.height) { i ->
            val x = i % w; val y = i / w; var n = 0
            for (dy in -2..2) for (dx in -2..2) if (x + dx in 0 until w && y + dy in 0 until board.height && busy[(y + dy) * w + x + dx]) n++
            val at = noise(x + 0.5, y + 0.5, 4.6, 31) * 0.7 + noise(x + 0.5, y + 0.5, 1.9, 32) * 0.3
            at + minOf(n, 8) * 0.03 * (if (grass) -1.6 else 1.0) > 1 - place.worn - (if (grass) 0.1 else 0.0)
        }
    }

    /** Whether a paving is a way people kept to: on a place that is paved all over only its road and its track are. */
    fun trodden(place: Place, v: Pavement?): Boolean = v != null && (place.paving.isEmpty() || v == Pavement.ROAD || v == Pavement.RAILS)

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
        place.a.surface -> place.edges to (place.row ?: if (line % 2 == 0) 0 else 2)
        place.b.surface -> place.edges to (place.row?.plus(1) ?: if (line % 2 == 0) 1 else 3)
        Surface.CHURNED -> Surface.FRINGE_SHARED to 0; Surface.RUBBLE -> Surface.FRINGE_SHARED to 1; Surface.STONERUBBLE -> Surface.FRINGE_SHARED to 2; Surface.SCRUB -> Surface.FRINGE_SHARED to 3
        Surface.RAILYARD -> Surface.FRINGE_RAILYARD_QUAYSIDE to 0          // SCENARIOS-34: an embankment's ballast, on any table
        else -> null
    }
    private fun rank(place: Place, s: Surface) = when (s) { Surface.RUBBLE, Surface.STONERUBBLE -> 6; place.b.surface -> 5; place.a.surface -> 4; Surface.SCRUB -> 3; Surface.CHURNED -> 2; else -> 0 }
    /** How far a spill reaches onto [s]: less onto ground the rules name, so what is Difficult, Dangerous or water keeps its size. */
    private fun reach(s: Surface) = when (s) { Surface.WIRE -> 0.3; Surface.MUD, Surface.WATER, Surface.SWAMP -> 0.5; Surface.DUCKBOARDS -> 0.4; Surface.FLAGSTONES, Surface.FLOORBOARDS, Surface.COBBLES, Surface.CONCRETE -> 0.6; else -> 0.75 }

    /** SCENARIOS-34: whether torn ground on [p] is a hole one square wide: a spill from all four sides would close it, so they reach less far in and it is drawn darker. */
    fun lone(board: Board, p: Pos): Boolean = SIDES.none { (dx, dy) -> p.step(dx, dy).let { board.inBounds(it) && TableMeshes.groundCloth(board, it).first == Surface.MUD } }

    fun fringes(board: Board): List<TableGround.Fringe> {
        val place = of(board) ?: return emptyList()
        val out = ArrayList<TableGround.Fringe>(); val known = arrayOfNulls<Surface>(board.width * board.height)
        fun ground(p: Pos): Surface = (p.y * board.width + p.x).let { i -> known[i] ?: TableMeshes.groundCloth(board, p).first.also { known[i] = it } }
        for (y in 0 until board.height) for (x in 0 until board.width) {
            val q = Pos(x, y); if (TableMeshes.columned(board, q)) continue
            val s = ground(q)
            if (s == Surface.LAVA) continue
            val lone = s == Surface.MUD && lone(board, q)
            for ((dx, dy) in SIDES) {
                val p = q.step(dx, dy); if (!board.inBounds(p) || board.groundAt(p) != board.groundAt(q) || TableMeshes.columned(board, p)) continue
                val t = ground(p)
                if (t == s || rank(place, t) <= rank(place, s)) continue
                val (layer, row) = edge(place, t, if (dx != 0) x + (dx + 1) / 2 else y + (dy + 1) / 2) ?: continue
                out += TableGround.Fringe(q, dx, dy, layer, row, if (rank(place, t) == 6) 0.55 else if (place.paving.isNotEmpty() && (s == Surface.ROAD || s == Surface.RAILS)) 0.4 else if (lone) 0.3 else reach(s))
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
    /** A picture of [Surface.BITS] or [Surface.BITS2] lying flat at ([x], [z]) on ground [y] high, turned [turn] quarters. */
    class Flat(val rect: TrenchDecor.Rect, val x: Double, val y: Double, val z: Double, val turn: Int, val lift: Double = 0.0, /** The layer it is in. */ val layer: Surface = Surface.BITS)
    /** All of it: the torn borders, what lies flat and what stands about. */
    class Shown(val fringes: List<Fringe>, val flat: List<Flat>, val things: List<WholePiece>)

    private var last: Pair<Board, Shown>? = null
    fun of(board: Board): Shown {
        last?.let { (b, s) -> if (b === board) return s }
        return TableScatter.of(board).let { Shown(borders(board).fringes, it.flat, it.things) }.also { last = board to it }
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
