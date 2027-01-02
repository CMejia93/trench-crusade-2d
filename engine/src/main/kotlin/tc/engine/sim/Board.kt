package tc.engine.sim

import kotlin.math.abs
import tc.engine.platform.concurrentMap
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.computeIfAbsent
import tc.engine.platform.Math

@kotlinx.serialization.Serializable(with = PosText::class)
/**
 * A 1" cell. MOVE-17: `up` is its level, 0 the ground (or a solid platform), 1 the [Deck] over it, so a map or set of cells tells the two apart. A cell built
 * from two numbers is on the ground: to step from a cell and stay on its level use [step]. `hashCode` and `toString` of a ground cell are what they were
 * before levels (seeded games walk hash sets).
 */
data class Pos(val x: Int, val y: Int, val up: Int = 0) {
    /** The cell on the ground at the same spot. */
    val flat: Pos get() = if (up == 0) this else Pos(x, y)
    /** The cell `dx`, `dy` away on the same level (there may be no deck there: [Board.inBounds]). */
    fun step(dx: Int, dy: Int): Pos = Pos(x + dx, y + dy, up)
    /** "x,y", or "x,y,1" on a deck: how the wire and an ACTION's `cmd` write a cell ([read]). */
    val text: String get() = if (up == 0) "$x,$y" else "$x,$y,$up"
    override fun hashCode(): Int = 31 * x + y + up * 1_000_003
    override fun toString(): String = if (up == 0) "Pos(x=$x, y=$y)" else "Pos(x=$x, y=$y, up=$up)"
    companion object {
        /** The cell [text] wrote, or null. */
        fun read(s: String): Pos? = numbers(s)?.let { Pos(it[0], it[1], it.getOrElse(2) { 0 }) }
        /** Two numbers, or three with a level of 0 or 1. */
        internal fun numbers(s: String): List<Int>? {
            val n = s.split(',').map { it.toIntOrNull() ?: return null }
            return n.takeIf { it.size == 2 || (it.size == 3 && it[2] in 0..1) }
        }
    }
}

/**
 * MOVE-17: a deck over a cell: a catwalk, a bridge, an upper floor (treated as a floor of a ruined building, Open terrain: Rulebook p.30), with room under it.
 * Its top is `h` inches above the table and it is [THICKNESS] thick. `t` is OPEN, DIFFICULT (a broken floor) or COVER, with an obstacle of `ob` inches on it
 * (sandbags, a rail). `post`: a post or a wall holds it up here, so it can be climbed from beside this cell (Rulebook p.19).
 * SCENARIOS-25: `solid`: the inches of solid body under its top, down to the floor it stands on: a wagon 3" high on a bridge 5" up is a deck at 8" with 3" of body,
 * so the ground, the bridge beside it and its roof need no third level. Its sides are sheer surfaces, climbed like any other.
 */
@kotlinx.serialization.Serializable
data class Deck(val h: Int, val t: Terrain = Terrain.OPEN, val ob: Int = 0, val look: Look = Look.NONE, val post: Boolean = false, val solid: Int = 0) {
    /** The height of its underside. */
    val low: Double get() = h - solid - THICKNESS
    /** Something beside this cell can be climbed to its top: a post, a wall, or its own body. */
    val climbed: Boolean get() = post || solid > 0
    companion object { const val THICKNESS = 0.25 }
}

/**
 * OPEN and COVER are ordinary ground (cover gives the Cover modifier). DIFFICULT costs double movement,
 * DANGEROUS needs a Risky Success Roll to enter, TRENCH is open ground that counts for the Trench Raider deed
 * (trench walls up to 3 inches are treated as Open terrain by the rules).
 *
 * Obstacles stand on the ground and have a height of their own: a COVER obstacle (barrel, crates, rocks, debris, hedge) is up to 2" high,
 * gives Cover and never blocks Line of Sight; a BLOCKER (wall fragment, pillar, crate stack, wreck, the masonry walls of ruined buildings) is up to 4" high, gives Cover too and
 * blocks the Line of Sight of anyone whose eyes are lower than its top. Both can be climbed like any other step (more than 1" is a Risky climb).
 * WALL is the impassable kind: landmarks, tower walls, lava (the walls of ruined buildings are climbed, Rulebook p.30: masonry BLOCKERs, SCENARIOS-6).
 */
enum class Terrain { OPEN, COVER, WALL, DIFFICULT, DANGEROUS, TRENCH, BLOCKER }

/**
 * What an obstacle is, for drawing, and whether a model may stand on top of it (Rulebook p.19: the players decide which surfaces can be stood on).
 * Line pieces (sandbags, hedges, low walls) and solid objects (barrels, crates, pillars) are crossed, not stood on; rubble and rocks are
 * ground a model stands in (decided 2026-12-12, MOVE-3); flat-topped crate stacks and wrecks are stood on too (decided 2026-12-15, MOVE-7).
 * PLANKS (a barricade) and FENCE are line pieces, crossed; LEDGE is the flat broad end of a ruined wall, stood on (SCENARIOS-3). NONE is a bare obstacle with no look (test tables): standable, as before.
 * MASONRY is the wall of a ruined building, a corner ruin or a masonry wall piece (SCENARIOS-6): brick or stone, up to [MAX_BLOCKER_HEIGHT], climbed over as a sheer
 * surface (Rulebook p.30) and never stood on. BUNKS (a barracks' bunks), BEAMS (fallen timbers), CART (a wrecked cart), AMMO (ammunition boxes), SHELLS (shells that never went off), TANK, TRUCK and GUN
 * (a wrecked tank, transport and field gun, SCENARIOS-6), WAGON (one on its side) and BOILER (SCENARIOS-20), TRUNK (a shattered tree) and TANK_TRAP (SCENARIOS-29) are crossed or climbed, never stood on.
 */
enum class Look(val standable: Boolean) {
    NONE(true), BARREL(false), CRATES(false), ROCKS(true), DEBRIS(true), HEDGE(false), SANDBAGS(false), STONE_WALL(false), PILLAR(false),
    CRATE_STACK(true), WRECK(true), PLANKS(false), FENCE(false), LEDGE(true), MASONRY(false), BUNKS(false), BEAMS(false), CART(false),
    AMMO(false), SHELLS(false), TANK(false), TRUCK(false), GUN(false),
    // SCENARIOS-20; add new ones at the end: a saved match names them by their place
    WAGON(false), BOILER(false),
    // SCENARIOS-29
    TRUNK(false), TANK_TRAP(false)
}

/** The tallest a cover obstacle and a Line-of-Sight blocker may be, in inches (4": the masonry walls of ruined buildings, SCENARIOS-6). */
const val MAX_COVER_HEIGHT = 2
const val MAX_BLOCKER_HEIGHT = 4

/** Chebyshev distance: one cell is one inch, diagonals count as one step. */
fun cheb(a: Pos, b: Pos): Int = maxOf(abs(a.x - b.x), abs(a.y - b.y))

/** Square-grid battlefield. Walls block movement and line of sight; cover cells give the Cover modifier. */
class Board(
    val width: Int, val height: Int, cells: List<Terrain>, heights: List<Int>? = null, val trenchSections: List<List<Pos>> = emptyList(),
    obstacles: List<Int>? = null, looks: List<Look>? = null,
    /** The terrain features the cells belong to (ids, kinds, objective pieces). Empty for tables made of bare cells. */
    val features: List<TerrainFeature> = emptyList(),
    /** Cells under a Smoke overlay: they block Line of Sight whatever the height, and change nothing else. */
    smoke: Set<Pos> = emptySet(),
    /** Deployable impassable pieces set up during deployment (Altars of Torment): nobody can enter these cells, and they give Cover. */
    val pieces: Set<Pos> = emptySet(),
    /** Cells set ablaze for the rest of the game (Undo Creation, Wrath): they count as DANGEROUS TERRAIN (FIRE) on top of what the cell already is. */
    val fire: Set<Pos> = emptySet(),
    /** MOVE-5: cells with a ladder, rungs or a rugged face on their sheer sides (Rulebook p.19: climbed as Open terrain). */
    val ladders: Set<Pos> = emptySet(),
    /** SIM-12: cells of an Elemental Obstacle (Chemistry & Alchemy, House of Wisdom p.22), Difficult and DANGEROUS TERRAIN (X), with X: FIRE, GAS or SHRAPNEL. */
    val elements: Map<Pos, String> = emptyMap(),
    /** SIM-25: the [pieces] that are gun batteries (two cells by two each): the 3D table draws a cannon there, not an altar. */
    val guns: Set<Pos> = emptySet(),
    /** SCENARIOS-5: how deep each side's Deployment Zone is, in inches from its edge (Rulebook p.79, p.93, p.98: 6" on a 36" table). A bare test board keeps [Deployment.ZONE_DEPTH]. */
    val zoneDepth: Int = Deployment.ZONE_DEPTH,
    /**
     * SCENARIOS-11: how many columns along the left and the right edge lie beyond the battlefield: the zone trench's outer bank, a 2" rim (SCENARIOS-14) no model enters
     * and that is no part of the battlefield. 0 on test boards and on tables saved with 3" zones.
     */
    val rim: Int = 0,
    /**
     * SCENARIOS-12: how many columns of parapet stand between each Deployment Zone and No Man's Land: the zone trench's inner bank, 2" on a book table (SCENARIOS-14:
     * 44" board: rim, 6" zone, parapet, 24" No Man's Land, parapet, 6" zone, rim; a section up to 4" thick takes its other 1"-2" from No Man's Land). It is part of the battlefield (models cross it) and of neither zone.
     * 0 on test boards and on tables saved with 3" zones.
     */
    val parapet: Int = 0,
    /** MOVE-17: the decks, each keyed by its cell with `up` = 1. */
    val decks: Map<Pos, Deck> = emptyMap(),
    /** SCENARIOS-20: the paved cells, by ground cell. Only the drawing reads it: movement, cover and sight never do. */
    val paving: Map<Pos, Paved> = emptyMap(),
    /** SCENARIOS-29: the kind of place it is. Only the drawing reads it. */
    val setting: Setting = Setting.PLAIN,
    /** SCENARIOS-28: how deep the right Deployment Zone is where the two differ (X, Rulebook p.94: 10" and 18"); [zoneDepth] is then the left one's. */
    val zoneRight: Int = zoneDepth,
) {
    // what the board was built from, so [withPieces] can make a copy
    private val srcCells = cells.toList()
    private val srcHeights = heights?.toList()
    private val srcObst = obstacles?.toList()
    private val srcLooks = looks?.toList()
    private val srcSmoke = smoke
    private val cells: Array<Terrain>
    private val ground: IntArray = heights?.toIntArray() ?: IntArray(width * height)
    private val obst: IntArray = obstacles?.toIntArray() ?: IntArray(width * height)
    private val looks: Array<Look> = looks?.toTypedArray() ?: Array(width * height) { Look.NONE }
    /** Ground plus obstacle: how high a model standing on the cell is. */
    private val total: IntArray
    private val featureIdx = IntArray(width * height) { -1 }
    private val smokeAt = BooleanArray(width * height)
    private val roughAt = BooleanArray(width * height)
    private val landmarkOn: Array<LandmarkShape.Cell?>?
    private val solidAt: BooleanArray
    private val deckFeature = HashMap<Pos, Int>()
    // APP-177: the decks and the sets of cells looked up at every step of a route, by cell index (hashing a [Pos] each time was the slowest part of a batch)
    private val deckOn: Array<Deck?> = arrayOfNulls(if (decks.isEmpty()) 0 else width * height)
    private val pieceOn = marks(pieces)
    private val fireOn = marks(fire)
    private val ladderOn = marks(ladders)
    /** The cells of [s] on the table, those with `up` = 1 after the others; null when there are none. */
    private fun marks(s: Set<Pos>): BooleanArray? {
        if (s.isEmpty()) return null
        val n = width * height; val on = BooleanArray(2 * n)
        for (p in s) if (p.up in 0..1 && p.x in 0 until width && p.y in 0 until height) on[p.up * n + p.y * width + p.x] = true
        return on
    }
    private fun BooleanArray?.has(p: Pos): Boolean = this != null && p.up in 0..1 && p.x in 0 until width && p.y in 0 until height && this[(p.up * height + p.y) * width + p.x]

    init {
        require(cells.size == width * height) { "terrain size mismatch" }
        this.cells = cells.toTypedArray()
        require(obst.size == width * height && this.looks.size == width * height) { "obstacle size mismatch" }
        for (i in cells.indices) {
            val o = obst[i]
            require(o == 0 || cells[i] == Terrain.COVER || cells[i] == Terrain.BLOCKER) { "obstacle on a ${cells[i]} cell" }
            require(cells[i] != Terrain.COVER || o <= MAX_COVER_HEIGHT) { "cover obstacle taller than $MAX_COVER_HEIGHT\"" }
            require(cells[i] != Terrain.BLOCKER || o in 1..MAX_BLOCKER_HEIGHT) { "sight blocker must be 1-$MAX_BLOCKER_HEIGHT\" high" }
        }
        total = IntArray(width * height) { ground[it] + obst[it] }
        for ((p, d) in decks) {
            require(p.up == 1 && p.x in 0 until width && p.y in 0 until height) { "a deck off the table: $p" }
            require(d.solid >= 0 && d.h - d.solid > total[p.y * width + p.x]) { "a deck at ${d.h}\" is not above what stands under it: $p" }
            require(d.t == Terrain.OPEN || d.t == Terrain.DIFFICULT || d.t == Terrain.COVER) { "a deck of ${d.t}: $p" }
            require(d.ob == 0 || d.t == Terrain.COVER) { "obstacle on a ${d.t} deck: $p" }
            require(d.ob <= MAX_COVER_HEIGHT) { "cover obstacle taller than $MAX_COVER_HEIGHT\"" }
            deckOn[p.y * width + p.x] = d
        }
        for ((k, f) in features.withIndex()) if (f.kind != FeatureKind.SMOKE) for (c in f.cells) if (inBounds(c)) { if (c.up == 0) featureIdx[c.y * width + c.x] = k else deckFeature[c] = k }
        for (c in smoke) if (inBounds(c)) smokeAt[c.y * width + c.x] = true
        // Terrain can be both Difficult and Dangerous (core rules): swamp water is both (the rulebook lists swamps under each); a river is only Dangerous and a stream only Difficult (rulebook p.30), wire and fire are only Dangerous.
        for (i in cells.indices) roughAt[i] = cells[i] == Terrain.DIFFICULT ||
            (cells[i] == Terrain.DANGEROUS && featureIdx[i].let { k -> k >= 0 && features[k].kind == FeatureKind.SWAMP })
        for (c in elements.keys) if (c.up == 0 && inBounds(c)) roughAt[c.y * width + c.x] = true
        for (f in features) if (f.kind == FeatureKind.SMOKE) for (c in f.cells) if (inBounds(c)) smokeAt[c.y * width + c.x] = true
        landmarkOn = landmarks()
        solidAt = BooleanArray(width * height) { smokeAt[it] || (cells[it] == Terrain.WALL && landmarkOn?.get(it) == null) }
    }

    /** SIM-68: the shape of each [LandmarkShape] piece by cell index, worked out once; null when the table has none. */
    private fun landmarks(): Array<LandmarkShape.Cell?>? {
        var on: Array<LandmarkShape.Cell?>? = null
        for ((k, f) in features.withIndex()) if (f.kind == FeatureKind.LANDMARK || f.kind == FeatureKind.TOWER || f.kind == FeatureKind.LAVA) {
            fun at(c: Pos) = c.y * width + c.x
            val shape = LandmarkShape.of(f, f.cells.filter { it.up == 0 && inBounds(it) && cells[at(it)] == Terrain.WALL && featureIdx[at(it)] == k }) ?: continue
            val all = on ?: arrayOfNulls<LandmarkShape.Cell>(width * height).also { on = it }
            for (c in shape.cells) all[at(c)] = shape.on(c, ground[at(c)], ground[at(shape.cells.first())])
        }
        return on
    }
    internal fun landmark(i: Int): LandmarkShape.Cell? = landmarkOn?.get(i)
    /** SIM-68: the shape of the landmark, tower or lava whose impassable cell [p] is; null anywhere else. */
    fun landmarkAt(p: Pos): LandmarkShape? = if (p.up != 0 || p.x !in 0 until width || p.y !in 0 until height) null else landmark(p.y * width + p.x)?.shape

    /** SIM-70: the solid parts of its terrain that the cells' heights do not say, worked out once, also for its copies with the same terrain; null when it has none. */
    val solidParts: SolidParts? get() = solids.value
    private var solids: Lazy<SolidParts?> = lazy { SolidParts.of(this) }
    /** SIM-69: what its obstacles look like, for the drawing and for sight; worked out once, also for its copies with the same terrain. */
    val obstacleShapes: ObstacleShapes get() = shapes.value
    private var shapes: Lazy<ObstacleShapes> = lazy { ObstacleShapes.of(this) }
    private fun share(copy: Board) { copy.solids = solids; copy.shapes = shapes }

    private val byId: Map<String, TerrainFeature> by lazy { features.associateBy { it.id } }

    /** The terrain feature a cell belongs to, or null for bare ground. */
    fun featureAt(p: Pos): TerrainFeature? = if (!inBounds(p)) null else (if (p.up == 0) featureIdx[p.y * width + p.x] else deckFeature[p] ?: -1).let { if (it < 0) null else features[it] }
    fun feature(id: String): TerrainFeature? = byId[id]
    /**
     * APP-280: the cells inside a building, each with its piece: at ground level, within a ruined building or a tower that has walls along all four sides. A doorway or a
     * breach in the outer wall is not inside, nor is anything of a corner ruin or a gantry. For the drawing only ([tc.engine.play.HeightCut]): no rule reads it.
     */
    val indoors: Map<Pos, TerrainFeature> by lazy {
        val out = HashMap<Pos, TerrainFeature>()
        for (f in features) {
            if (f.kind != FeatureKind.RUINED_BUILDING && f.kind != FeatureKind.TOWER) continue
            val own = f.cells.filterTo(HashSet()) { it.up == 0 && inBounds(it) }
            if (own.isEmpty()) continue
            fun wall(p: Pos) = p in own && (lookAt(p) == Look.MASONRY || at(p) == Terrain.WALL)
            val x0 = own.minOf { it.x }; val x1 = own.maxOf { it.x }; val y0 = own.minOf { it.y }; val y1 = own.maxOf { it.y }
            // at least a third of each side: halls have wide doors, a gantry has no wall on one side
            val sides = listOf((x0..x1).map { Pos(it, y0) }, (x0..x1).map { Pos(it, y1) }, (y0..y1).map { Pos(x0, it) }, (y0..y1).map { Pos(x1, it) })
            if (sides.any { side -> side.count(::wall) * 3 < side.size }) continue
            for (p in own) if (!wall(p) && p.step(0, -1) in own && p.step(1, 0) in own && p.step(0, 1) in own && p.step(-1, 0) in own) out[p] = f
        }
        out
    }
    /** True when a Smoke overlay covers the cell. */
    fun isSmoke(p: Pos): Boolean = inBounds(p) && smokeAt[p.y * width + p.x]
    val hasSmoke: Boolean by lazy { smokeAt.any { it } }
    val objectiveFeatures: List<TerrainFeature> by lazy { features.filter { it.isObjective } }
    /** APP-242: the Trench sections IV scores ([sectionAreas]), found once for the screens. */
    val scoredSections: List<Set<Pos>> by lazy { sectionAreas() }

    /**
     * The cells that count for an objective whose marker is at `marker`: the whole terrain piece the marker stands on (v1.1: the piece is the objective,
     * a ring of 1" round it is not), or, on a table whose objective is only a point, the 3x3 cells round it.
     */
    fun objectiveArea(marker: Pos): Set<Pos> = areas.getOrPut(marker) { areaOf(marker) }
    private val areas = concurrentMap<Pos, Set<Pos>>()
    private fun areaOf(marker: Pos): Set<Pos> {
        val f = features.firstOrNull { it.objectiveMarker == marker } ?: featureAt(marker)?.takeIf { it.isObjective }
        // MOVE-17 (Christian, 2026-12-21): the area counts on both levels, under a deck and on it
        if (f != null) return if (decks.isEmpty()) f.cells else f.cells.flatMap { levels(it.x, it.y) }.toSet()
        val out = HashSet<Pos>()
        for (dx in -1..1) for (dy in -1..1) out += levels(marker.x + dx, marker.y + dy)
        return out
    }

    /**
     * SIM-48: how many cells [p] is from the area of the objective whose marker is at [marker], 0 inside it. Never measured to the marker itself: the middle
     * of the table lies between four cells, so its marker is a cell nearer the right and bottom edges than the left and top ones.
     */
    fun objectiveSteps(marker: Pos, p: Pos): Int = areaSteps.getOrPut(marker) {
        val area = objectiveArea(marker)
        IntArray(width * height) { i -> area.minOf { maxOf(Math.abs(it.x - i % width), Math.abs(it.y - i / width)) } }
    }[p.y * width + p.x]
    private val areaSteps = concurrentMap<Pos, IntArray>()

    /** On the table; for a cell with `up` = 1, there is a deck there. */
    fun inBounds(p: Pos) = p.x in 0 until width && p.y in 0 until height && (p.up == 0 || (p.up == 1 && deckAt(p.x, p.y) != null))
    /** The deck over a spot (whatever the level of `p`), or null. */
    fun deckOver(p: Pos): Deck? = deckAt(p.x, p.y)
    internal fun deckAt(x: Int, y: Int): Deck? = if (deckOn.isEmpty() || x !in 0 until width || y !in 0 until height) null else deckOn[y * width + x]
    /** The deck the cell `p` (`up` = 1) is on. */
    private fun deck(p: Pos): Deck = (if (p.up == 1) deckAt(p.x, p.y) else null) ?: decks.getValue(p)
    /**
     * MOVE-17: the level at a spot that something standing at height `h` meets there: its deck when the deck's top is no more than 1" above `h` (level with it, a
     * step up, or below it), else the ground (it is under the deck, or there is none). SCENARIOS-25: beside a deck's [Deck.solid] body it meets that deck.
     */
    fun surface(x: Int, y: Int, h: Int): Pos {
        return Pos(x, y, surfaceUp(x, y, h))
    }
    /** The level of [surface]. */
    internal fun surfaceUp(x: Int, y: Int, h: Int): Int { val d = deckAt(x, y); return if (d != null && (d.h <= h + 1 || d.low < h)) 1 else 0 }
    /** MOVE-17: the ground cell at a spot and, where there is one, its deck; none off the table. */
    fun levels(x: Int, y: Int): List<Pos> {
        val g = Pos(x, y)
        if (!inBounds(g)) return emptyList()
        return if (deckOver(g) == null) listOf(g) else listOf(g, Pos(x, y, 1))
    }
    /** MOVE-17: a body `body` inches tall fits under the deck at this spot, standing at height `h` (true when no deck is overhead). */
    fun roomUnder(p: Pos, h: Int, body: Double): Boolean {
        val d = deckOver(p) ?: return true
        return d.h <= h || d.low - h + 1e-9 >= body
    }

    /** SCENARIOS-11: the battlefield's first and last column (inside the [rim]). */
    val fieldLeft: Int get() = rim
    val fieldRight: Int get() = width - 1 - rim
    /** The battlefield's width, in inches: the board without its [rim]. */
    val fieldWidth: Int get() = width - 2 * rim
    /** SCENARIOS-12: No Man's Land's first and last column, between the zones and their [parapet]s. */
    val stripLeft: Int get() = fieldLeft + zoneDepth + parapet
    val stripRight: Int get() = fieldRight - zoneRight - parapet
    /** SCENARIOS-28: how deep the zone along the left or the right edge is. */
    fun zoneOn(left: Boolean): Int = if (left) zoneDepth else zoneRight
    /** SCENARIOS-12: the width of the table's layout (map files and [MapLayout]s are drawn without the [rim] and the [parapet]s). */
    val layoutWidth: Int get() = fieldWidth - 2 * parapet
    /** True for a cell of the battlefield: on the board and not on the [rim]. */
    fun onBattlefield(p: Pos) = p.x in fieldLeft..fieldRight && p.y in 0 until height
    /** True for a cell of the [rim] beyond the battlefield's left or right edge. */
    fun isRim(p: Pos) = inBounds(p) && !onBattlefield(p)
    /** SCENARIOS-12: true for a cell of a [parapet] column, between a zone and No Man's Land, or of a thicker section's part on No Man's Land (SCENARIOS-14). */
    fun isParapet(p: Pos) = parapet > 0 && inBounds(p) && (p.x in fieldLeft + zoneDepth until stripLeft || p.x in stripRight + 1..fieldRight - zoneRight ||
        (p.x in stripLeft until stripLeft + Maps.MAX_WALL - Maps.PARAPET || p.x in stripRight - (Maps.MAX_WALL - Maps.PARAPET) + 1..stripRight) && Maps.isParapet(featureAt(p)))
    /** SCENARIOS-12: the board column of a layout column (the [rim], and the [parapet]s past each zone, are added). */
    fun fromLayoutX(x: Int): Int = x + rim + (if (x >= zoneDepth) parapet else 0) + (if (x >= layoutWidth - zoneRight) parapet else 0)
    fun fromLayout(p: Pos) = Pos(fromLayoutX(p.x), p.y, p.up)
    /** How many whole cells lie between [p] and the nearest edge of the battlefield (0: in contact with it); -1 off the battlefield. */
    fun edgeGap(p: Pos): Int = if (!onBattlefield(p)) -1 else minOf(p.x - fieldLeft, fieldRight - p.x, p.y, height - 1 - p.y)
    /** True for a battlefield cell in contact with one of its edges ("in contact with any edge of the battlefield", Sultanate p.17). */
    fun atEdge(p: Pos) = edgeGap(p) == 0

    /**
     * SCENARIOS-11: the battlefield alone, the [rim] cut off and every cell, feature, section and marker moved [rim] columns left, as a board of its own.
     * The [parapet]s stay (they are battlefield). This board when it has no rim.
     */
    fun battlefield(): Board = if (rim == 0) this else columns((fieldLeft..fieldRight).toList(), parapet)

    /**
     * SCENARIOS-12: the table as its layout draws it: the [rim] and the [parapet] columns cut off, 36" wide on a book table (map files, the map validator's
     * measures and the generator read this). This board when it has neither.
     */
    fun layoutView(): Board = if (rim == 0 && parapet == 0) this else columns((0 until layoutWidth).map(::fromLayoutX), 0)

    /** A board of these columns alone, in this order; every cell, feature, section and marker on the others left out. */
    private fun columns(xs: List<Int>, keepParapet: Int): Board {
        val w = xs.size
        val idx = IntArray(width) { -1 }; xs.forEachIndexed { i, x -> idx[x] = i }
        fun sh(p: Pos) = Pos(idx[p.x], p.y, p.up)
        fun keep(p: Pos) = inBounds(p) && idx[p.x] >= 0
        // SCENARIOS-14: without the parapets, what a thick section takes of No Man's Land is the bare ground it was built on
        val bare = if (keepParapet > 0) emptySet() else features.filter(Maps::isParapet).flatMap { it.cells }.toSet()
        fun <T> crop(l: List<T>, ground: T) = (0 until w * height).map { if (bare.isNotEmpty() && Pos(xs[it % w], it / w) in bare) ground else l[(it / w) * width + xs[it % w]] }
        fun crop(s: Set<Pos>) = s.filter(::keep).map(::sh).toSet()
        val feats = features.filter { keepParapet > 0 || !Maps.isParapet(it) }.map { f -> f.copy(cells = crop(f.cells), objectiveMarker = f.objectiveMarker?.takeIf(::keep)?.let(::sh)) }.filter { it.cells.isNotEmpty() }
        return Board(w, height, crop(srcCells, Terrain.OPEN), crop(srcHeights ?: List(width * height) { 0 }, 0), trenchSections.map { s -> s.filter(::keep).map(::sh) }.filter { it.isNotEmpty() },
            srcObst?.let { crop(it, 0) }, srcLooks?.let { crop(it, Look.NONE) }, feats, crop(srcSmoke), crop(pieces), crop(fire), crop(ladders),
            elements.filterKeys(::keep).mapKeys { sh(it.key) }, crop(guns), zoneDepth, 0, keepParapet, decks.filterKeys(::keep).mapKeys { sh(it.key) }, paving.filterKeys(::keep).mapKeys { sh(it.key) }, setting, zoneRight)
    }

    /** What [Sight] has worked out between two spots on this table, shared by every game on it (see [Sight.key]). */
    internal val sightCache = concurrentMap<Long, Int>()
    /** RULES-14: a number (0-63) for each base and height pair [Sight] has seen on this table, so a pair fits its cache key ([Sight.key]). */
    internal val sightSizes = concurrentMap<Int, Int>()
    private val clearanceMaps = concurrentMap<Int, ClearanceMap>()
    /** Where a base of `mm` can stand and pass on this table ([ClearanceMap]); built once per board and base size, shared by every game on it. */
    private val clearanceBySize = arrayOfNulls<ClearanceMap>(128)
    /** APP-177: the map asked for last, looked at first: a search asks for the same one at every step. */
    private var last: ClearanceMap? = null
    /** MOVE-17: `heightMm`, the model's height ([Geometry.bodyHeight]; 0: from its base), says which decks it fits under; it changes nothing on a table without decks. */
    fun clearanceFor(mm: Int, heightMm: Int = 0): ClearanceMap {
        val l = last
        if (l != null && l.mm == mm && (l.heightMm == heightMm || decks.isEmpty())) return l
        return (if (decks.isNotEmpty()) clearanceMaps.computeIfAbsent(mm * 1024 + heightMm) { ClearanceMap(this, mm, heightMm) }
            else if (mm in 0 until 128) clearanceBySize[mm] ?: clearanceMaps.computeIfAbsent(mm) { ClearanceMap(this, it) }.also { clearanceBySize[mm] = it }
            else clearanceMaps.computeIfAbsent(mm) { ClearanceMap(this, it) }).also { last = it }
    }
    fun at(p: Pos): Terrain = if (p.up == 0) cells[p.y * width + p.x] else deck(p).t
    /** The height a base of `mm` stands at in this cell: [heightAt], or for a 60mm base the level more than half of it reaches onto ([ClearanceMap.height], MOVE-6). */
    fun standHeight(p: Pos, mm: Int, heightMm: Int = 0): Int = if (mm < Geometry.RAISED_MM || p.up != 0) heightAt(p) else clearanceFor(mm, heightMm).height(p)
    /** Height in inches of what a model standing here stands on: the ground (platforms, ledges, hills) plus any obstacle on it. */
    fun heightAt(p: Pos): Int = if (p.up == 0) total[p.y * width + p.x] else deck(p).let { it.h + it.ob }
    /** Height of the ground itself, without the obstacle on it. */
    fun groundAt(p: Pos): Int = if (p.up == 0) ground[p.y * width + p.x] else deck(p).h
    /** Height of the obstacle on the cell: 0 when there is none. */
    fun obstacleAt(p: Pos): Int = if (p.up == 0) obst[p.y * width + p.x] else deck(p).ob
    fun lookAt(p: Pos): Look = if (p.up == 0) looks[p.y * width + p.x] else deck(p).look
    /** A model may stand on this cell's surface: no obstacle, or one whose [Look] is [Look.standable] (MOVE-3). */
    fun standableAt(p: Pos): Boolean = obstacleAt(p) == 0 || lookAt(p).standable
    /**
     * Anything that gives Cover: the cells of a cover obstacle or a Line-of-Sight blocker. Cover is a property of those terrain pieces (barrels, crates,
     * rocks, debris, hedges, sandbags, wall fragments, pillars, wrecks: Rulebook p.19, a piece at least 1/2" high), never a marker of its own: on the
     * tables of [Maps] and [MapGenerator] every such cell belongs to a piece and carries an obstacle 1"-3" high (the validator's `cover-from-pieces`).
     */
    private fun isCover(t: Terrain) = t == Terrain.COVER || t == Terrain.BLOCKER

    private val northSouth: BooleanArray by lazy { BooleanArray(width * height) { i -> runOf(Pos(i % width, i / width)) } }

    /**
     * Whether the line of the obstacle on [p] goes on `dx`, `dy` from it, as it is drawn: the same look in the same piece; SCENARIOS-18: for sandbags also another
     * piece's, of the same height, so strips and corners laid end to end are one line. Drawing asks this, and SIM-71: [Sight] measures the width of such a line as one piece.
     */
    fun lineGoesOn(p: Pos, dx: Int, dy: Int): Boolean {
        val q = p.step(dx, dy)
        if (!inBounds(q) || obstacleAt(q) == 0 || lookAt(q) != lookAt(p)) return false
        return featureAt(q) == featureAt(p) || lookAt(p) == Look.SANDBAGS && obstacleAt(q) == obstacleAt(p) && heightAt(q) == heightAt(p)
    }

    /**
     * For a cell of an obstacle (sandbags, a hedge, a wall fragment): true when the line it belongs to runs north-south (along the table's height), so
     * its picture is drawn turned a quarter and faces the deployment zones at the left and right edges. Read off the obstacle cells of the same line
     * beside it ([lineGoesOn]); a lone cell (between two gaps) follows the shape of its piece. Corners and clusters count as east-west.
     */
    fun runsNorthSouth(p: Pos): Boolean = inBounds(p) && (if (p.up == 0) northSouth[p.y * width + p.x] else runOf(p))

    private fun runOf(p: Pos): Boolean {
        if (obstacleAt(p) == 0) return false
        val f = featureAt(p)
        fun same(dx: Int, dy: Int) = lineGoesOn(p, dx, dy)
        val ns = same(0, -1) || same(0, 1); val ew = same(-1, 0) || same(1, 0)
        if (ns != ew) return ns
        if (ns) return false
        if (f == null) return false
        val ys = f.cells.map { it.y }; val xs = f.cells.map { it.x }
        return ys.max() - ys.min() > xs.max() - xs.min()
    }
    /**
     * APP-201: the corners (steps in x and y) of a line's cell where the line goes on in the cell beyond that corner and in neither cell beside it: a curve of
     * sandbags. Empty for every other cell; a wall with its own piece's rubble or floor in the corner is no curve.
     */
    fun cornersJoined(p: Pos): List<Pair<Int, Int>> {
        if (!inBounds(p) || obstacleAt(p) == 0 || lookAt(p) !in CURVED) return emptyList()
        val f = featureAt(p) ?: return emptyList()
        fun own(dx: Int, dy: Int) = p.step(dx, dy).let { inBounds(it) && featureAt(it) == f } || lineGoesOn(p, dx, dy)
        return CORNERS.filter { (dx, dy) -> lineGoesOn(p, dx, dy) && !own(dx, 0) && !own(0, dy) }
    }
    /** SCENARIOS-25: the tops of the railway embankments, whose sides are Open terrain (V, Rulebook p.84); a wagon standing on one is no part of it. */
    val openSides: Set<Pos> by lazy { features.filter { it.dress == Dress.EMBANKMENT }.flatMapTo(HashSet()) { f -> f.cells.filter { featureAt(it) === f } } }
    /** True when some ground is 3" or more above other ground, so Diving Charges can exist at all. */
    val hasDrops: Boolean by lazy { maxOf(total.maxOrNull() ?: 0, decks.values.maxOfOrNull { it.h } ?: 0) - (total.minOrNull() ?: 0) >= 3 }
    /**
     * SCENARIOS-7 P5: spots on the table's platforms, for the AI to look at: clear ground (or a deck) 3" or more above the table in a level block of 2" x 2" or
     * more, one spot of each such block, on the block's side toward the nearer Deployment Zone (SIM-48: each half of the table is read from its own edge, so
     * a table that is the same turned half way round has the same spots turned). The [parapet]s are no platforms.
     */
    val platformSpots: List<Pos> by lazy {
        val out = ArrayList<Pos>()
        for (up in 0..(if (decks.isEmpty()) 0 else 1)) for (d in listOf(1, -1)) {
            fun top(p: Pos): Int = if (!inBounds(p) || (up == 1 && p !in decks) || !passable(p) || obstacleAt(p) > 0 || isParapet(p) || isRim(p)) -1 else heightAt(p)
            val half = ArrayList<Pos>()
            for (i in 0..(width - 1) / 2) for (j in 0 until height) {
                val x = if (d > 0) i else width - 1 - i; val y = if (d > 0) j else height - 1 - j
                val h = top(Pos(x, y, up)); if (h < 3) continue
                val block = listOf(Pos(x + d, y, up), Pos(x, y + d, up), Pos(x + d, y + d, up))
                if (block.all { top(it) == h } && half.none { it.x in x - 1..x + 1 && it.y in y - 1..y + 1 }) half += Pos(x, y, up)
            }
            out += half
        }
        out.distinct()
    }
    /**
     * MOVE-29: some cell round the ground cell `p` is Impassable or more than 1" above it, or above the ground under an obstacle nobody stands on: where a step may be
     * shut in or a straight run cut a corner ([pinched]). True for every cell of a deck.
     */
    internal fun besideRise(p: Pos): Boolean = p.up != 0 || rises[p.y * width + p.x]
    private val rises: BooleanArray by lazy { BooleanArray(width * height) { i ->
        val p = Pos(i % width, i / width); val from = if (standableAt(p)) heightAt(p) else groundAt(p)
        neighbors(p).any { !passable(it) || heightAt(it) > from + 1 }
    } }
    fun passable(p: Pos) = inBounds(p) && at(p) != Terrain.WALL && !pieceOn.has(p)
    /** APP-177: for [Sight.blocker], the ground cell number `i` (y * width + x): whether nothing is seen through it whatever the height, the height of its top ([Sight.top]) and of its ground. */
    internal fun solid(i: Int): Boolean = solidAt[i]
    internal fun topOf(i: Int): Int = total[i] + if (pieceOn != null && pieceOn[i]) Sight.PIECE_HEIGHT else 0
    internal fun groundOf(i: Int): Int = ground[i]
    /** SIM-69: whether ground cell number `i` hides all that is behind it up to its top, whatever stands on it: smoke, a wall, a piece set up during the game. */
    internal fun filled(i: Int): Boolean = solidAt[i] || pieceOn != null && pieceOn[i]
    /** One of the [pieces] stands on `p`. */
    fun hasPiece(p: Pos): Boolean = pieceOn.has(p)
    /** A copy of this board with more impassable pieces on it (the board itself never changes, games run side by side on one table). */
    fun withPieces(extra: Set<Pos>, gun: Boolean = false): Board = Board(width, height, srcCells, srcHeights, trenchSections, srcObst, srcLooks, features, srcSmoke, pieces + extra, fire, ladders, elements, if (gun) guns + extra else guns, zoneDepth, rim, parapet, decks, paving, setting, zoneRight).also(::share).also { it.before = this; it.added = extra }
    /** APP-177: for a copy made by [withPieces], the board it was made from and the pieces put on it: its [ClearanceMap]s differ from that board's only round them. */
    internal var before: Board? = null
    internal var added: Set<Pos> = emptySet(); private set
    /** The other way round: these set-up pieces taken off again, with the ground under them as it was (RULES-12). */
    fun withoutPieces(gone: Set<Pos>): Board = Board(width, height, srcCells, srcHeights, trenchSections, srcObst, srcLooks, features, srcSmoke, pieces - gone, fire, ladders, elements, guns - gone, zoneDepth, rim, parapet, decks, paving, setting, zoneRight).also(::share)
    /** A copy of this board with more cells ablaze (Undo Creation). */
    fun withFire(extra: Set<Pos>): Board = Board(width, height, srcCells, srcHeights, trenchSections, srcObst, srcLooks, features, srcSmoke, pieces, fire + extra, ladders, elements, guns, zoneDepth, rim, parapet, decks, paving, setting, zoneRight).also(::share)
    /** A copy of this board with an Elemental Obstacle on it (SIM-12). */
    fun withElement(cells: Set<Pos>, element: String): Board =
        Board(width, height, srcCells, srcHeights, trenchSections, srcObst, srcLooks, features, srcSmoke, pieces, fire, ladders, elements + cells.associateWith { element }, guns, zoneDepth, rim, parapet, decks, paving, setting, zoneRight).also(::share)
    /** A copy of this board with a terrain piece taken away: its cells become Open ground at the level beside them (Explosive Charges, Sultanate p.20). */
    fun without(gone: Set<Pos>): Board {
        val level = gone.flatMap { neighbors(it) }.filter { it.up == 0 && it !in gone }.minOfOrNull { groundAt(it) } ?: 0
        fun <T> swap(l: List<T>, v: T) = l.mapIndexed { i, x -> if (Pos(i % width, i / width) in gone) v else x }
        val lost = features.filter { f -> f.cells.any { it in gone } }.flatMap { it.cells }.toSet()          // MOVE-17: a destroyed piece takes its decks with it
        return Board(width, height, swap(srcCells, Terrain.OPEN), swap(ground.toList(), level), trenchSections, srcObst?.let { swap(it, 0) }, srcLooks?.let { swap(it, Look.NONE) },
            features.filter { f -> f.cells.none { it in gone } }, srcSmoke, pieces, fire - gone, ladders - gone, elements - gone, guns = guns, zoneDepth = zoneDepth, rim = rim, parapet = parapet,
            decks = decks.filterKeys { it !in gone && it !in lost }, paving = paving, setting = setting, zoneRight = zoneRight)
    }
    /** RULES-34: the ground level beside the cells [of], the lowest there is. */
    private fun levelBeside(of: Set<Pos>): Int = of.flatMap { neighbors(it) }.filter { it.up == 0 && it !in of }.minOfOrNull { groundAt(it) } ?: 0
    /**
     * RULES-34, Lordship of This World (Rulebook p.72): the one level the piece [f] would stand on when shifted by [dx], [dy], or null where it cannot: a cell off the
     * battlefield, or on another terrain piece, an obstacle, a set-up piece, burning ground or ground of two levels. The floor of a zone trench is ground.
     */
    fun levelFor(f: TerrainFeature, dx: Int, dy: Int): Int? {
        var level = -1
        for (c in f.cells) {
            if (c.up != 0) continue
            val p = Pos(c.x + dx, c.y + dy)
            if (!onBattlefield(p)) return null
            val own = p in f.cells
            if (!own && (featureAt(p).let { it != null && !Maps.isZoneTrench(it) } || (at(p) != Terrain.OPEN && at(p) != Terrain.TRENCH) || obstacleAt(p) != 0 || deckOver(p) != null)) return null
            if (hasPiece(p) || dangerous(p) && !own) return null
            val h = if (own) levelBeside(f.cells) else groundAt(p)
            if (level < 0) level = h else if (level != h) return null
        }
        return level.takeIf { it >= 0 }
    }
    /** RULES-34: a copy of this board with the piece [f] moved by [dx], [dy], with its heights, looks, ladders and decks, and open ground where it stood; null where [levelFor] refuses. */
    fun moved(f: TerrainFeature, dx: Int, dy: Int): Board? {
        val to = levelFor(f, dx, dy) ?: return null
        val up = to - levelBeside(f.cells)
        fun sh(p: Pos) = Pos(p.x + dx, p.y + dy, p.up)
        fun swap(s: Set<Pos>): Set<Pos> = s.filterTo(HashSet()) { it !in f.cells } + s.filter { it in f.cells }.map(::sh)
        val bare = without(f.cells)
        val from = f.cells.filter { it.up == 0 }.associateBy(::sh)
        fun <T> lay(l: List<T>, what: (Pos) -> T) = l.mapIndexed { i, x -> from[Pos(i % width, i / width)]?.let(what) ?: x }
        val covered = from.keys
        val feats = features.map { o -> if (o === f) f.copy(cells = f.cells.map(::sh).toSet()) else if (Maps.isZoneTrench(o)) o.copy(cells = o.cells - covered) else o }.filter { it.cells.isNotEmpty() }
        return Board(width, height, lay(bare.srcCells) { at(it) }, lay(bare.ground.toList()) { groundAt(it) + up }, trenchSections.map { s -> if (s.all { it in f.cells }) s.map(::sh) else s },
            lay(bare.obst.toList()) { obstacleAt(it) }, lay(bare.looks.toList()) { lookAt(it) }, feats, srcSmoke, pieces, swap(fire), swap(ladders), elements, guns, zoneDepth, rim, parapet,
            bare.decks + decks.filterKeys { it in f.cells }.map { (p, d) -> sh(p) to d.copy(h = d.h + up) }, paving, setting, zoneRight)
    }
    /**
     * MOVE-5, Rulebook p.19: "ladders, ramps, ropes, stairs, and other devices meant for climbing ... are treated as Open terrain". A step between
     * neighbouring cells more than 1" apart in height where either cell carries a ladder: no Risky roll to climb it and no Fall coming down it.
     */
    fun ladderBetween(a: Pos, b: Pos): Boolean =
        ladderOn != null && (ladderOn.has(a) || ladderOn.has(b)) && cheb(a, b) == 1 && inBounds(a) && inBounds(b) && Math.abs(heightAt(a) - heightAt(b)) > 1
    /** The steps of a route (its start cell first) that go up or down a ladder or rugged face: no Risky roll and no Fall there (MOVE-5). */
    fun laddersOn(route: List<Pos>): List<Pair<Pos, Pos>> = route.zipWithNext().filter { (a, b) -> ladderBetween(a, b) }
    /**
     * SCENARIOS-18: the cells of a door or a window (`.` or `1` in [Canvas.wallRun]) that begins beside the wall cell [p] toward `dx`, `dy`: one or two of
     * them, with masonry of the same piece at least 3" high at both ends, one of which goes on as a wall. Empty when there is none.
     */
    fun opening(p: Pos, dx: Int, dy: Int): List<Pos> {
        if (p.up != 0 || !inBounds(p)) return emptyList()
        val f = featureAt(p) ?: return emptyList(); val g = groundAt(p)
        fun jamb(q: Pos) = lookAt(q) == Look.MASONRY && obstacleAt(q) >= 3
        fun open(q: Pos) = groundAt(q) == g && if (obstacleAt(q) == 0) at(q) == Terrain.OPEN else lookAt(q) == Look.MASONRY && obstacleAt(q) == 1 && f.dress != Dress.PILLBOX       // its firing slits are no windows
        if (!jamb(p)) return emptyList()
        val out = ArrayList<Pos>(2); var q = p.step(dx, dy)
        while (out.size < 3 && inBounds(q) && featureAt(q) == f && open(q)) { out += q; q = q.step(dx, dy) }
        return if (out.size in 1..2 && inBounds(q) && featureAt(q) == f && jamb(q) && (lineGoesOn(p, -dx, -dy) || lineGoesOn(q, dx, dy))) out else emptyList()
    }
    /** MOVE-26: one of [cells], a door's or a window's, touches a ladder's cell: the ladder goes up there, so nothing lies over it. */
    fun laddered(cells: List<Pos>): Boolean = ladders.isNotEmpty() && cells.any { c -> ladders.any { Math.abs(it.x - c.x) + Math.abs(it.y - c.y) <= 1 } }
    /** MOVE-26: the ground cells with stone over them: the doors and windows of [opening], and a pillbox's firing slits, but for those where a ladder goes up. */
    private val lintelOn: BooleanArray? by lazy {
        val out = HashSet<Pos>()
        for (f in features) for (c in f.cells) {
            if (c.up != 0) continue
            for ((dx, dy) in listOf(1 to 0, 0 to 1)) opening(c, dx, dy).let { if (it.isNotEmpty() && !laddered(it)) out += it }
            if (f.dress == Dress.PILLBOX && inBounds(c) && lookAt(c) == Look.MASONRY && obstacleAt(c) == 1 && !laddered(listOf(c))) out += c
        }
        marks(out)
    }
    /** MOVE-26: a model in this cell has the stone over a door or a window above it: it goes through, never up or down there (Rulebook p.19). */
    fun underLintel(p: Pos): Boolean = p.up == 0 && lintelOn.has(p)
    /** MOVE-26: something on the table lies over a cell a model can be in: a deck, or the stone over a door. */
    val roofed: Boolean by lazy { decks.isNotEmpty() || lintelOn != null }
    /** MOVE-26: the ground cell `p` has a deck or the stone over a door above it, so a flight leaves it level ([Flights]). */
    fun covered(p: Pos): Boolean = p.up == 0 && (deckOver(p) != null || underLintel(p))
    /** Dangerous terrain: DANGEROUS cells and cells set ablaze. */
    fun dangerous(p: Pos): Boolean = at(p) == Terrain.DANGEROUS || fireOn.has(p) || (elements.isNotEmpty() && p in elements)
    /** Terrain set ablaze by Undo Creation, whose Injury Rolls carry the FIRE Keyword. */
    fun ablaze(p: Pos): Boolean = p in fire || elements[p] == "FIRE"
    private fun coverAt(p: Pos) = isCover(at(p)) || p in pieces
    /** Ground that costs double movement: Difficult terrain (streams included), and the water of a swamp (Dangerous and Difficult at once). */
    fun isDifficult(p: Pos): Boolean = inBounds(p) && (if (p.up == 0) roughAt[p.y * width + p.x] else at(p) == Terrain.DIFFICULT || p in elements)

    /** The 8 cells round `p`; MOVE-17: each on the ground and, where there is one, on its deck, whatever the level of `p`. */
    fun neighbors(p: Pos): List<Pos> {
        val out = ArrayList<Pos>(8)
        for (dx in -1..1) for (dy in -1..1) {
            if (dx == 0 && dy == 0) continue
            val q = Pos(p.x + dx, p.y + dy)
            if (inBounds(q)) { out += q; if (deckAt(q.x, q.y) != null) out += Pos(q.x, q.y, 1) }
        }
        return out
    }

    /** MOVE-17: the ends keep their level; between them each cell is on the level met there from the height of the cell before ([surface]). Bresenham line, both endpoints included. Computed from a canonical end so a->b equals b->a. */
    fun line(a: Pos, b: Pos): List<Pos> {
        val forth = a.x < b.x || (a.x == b.x && a.y <= b.y)
        return if (forth) lineOut(a, b) else lineOut(b, a).asReversed()
    }

    /**
     * SIM-48: the cells from [a] (excluded) to [b], for a model going that way. Computed from [a], not from the leftmost end as [line] is: where a line passes between two cells it
     * takes the one on the same hand whichever way the model faces, so both sides find the same straight runs.
     */
    fun lineFrom(a: Pos, b: Pos): List<Pos> = lineOut(a, b).drop(1)

    private fun lineOut(s: Pos, e: Pos): List<Pos> {
        val pts = ArrayList<Pos>()
        var x = s.x; var y = s.y
        val dx = abs(e.x - s.x); val dy = abs(e.y - s.y)
        val sx = if (s.x < e.x) 1 else -1
        val sy = if (s.y < e.y) 1 else -1
        var err = dx - dy
        while (true) {
            pts += Pos(x, y)
            if (x == e.x && y == e.y) break
            val e2 = 2 * err
            if (e2 > -dy) { err -= dy; x += sx }
            if (e2 < dx) { err += dx; y += sy }
        }
        if (decks.isNotEmpty()) {
            if (pts.size == 1 && s != e) return listOf(s, e)
            pts[0] = s; pts[pts.size - 1] = e
            var h = if (inBounds(s)) heightAt(s) else 0
            for (i in 1 until pts.size - 1) { val q = surface(pts[i].x, pts[i].y, h); pts[i] = q; if (inBounds(q)) h = heightAt(q) }
        }
        return pts
    }

    private fun between(a: Pos, b: Pos): List<Pos> = line(a, b).let { if (it.size <= 2) emptyList() else it.subList(1, it.size - 1) }

    /**
     * Line of Sight: walls always block it. Ground (a hill, a platform) and Line-of-Sight blockers block it when they rise above the line between
     * the two models' eyes (1.5" above their feet), so a model on a 3" platform sees over a 3" wall that hides everyone on the ground.
     * Cover obstacles (barrels, crates, rocks, debris) never block it.
     */
    fun hasLos(a: Pos, b: Pos): Boolean {
        val mid = between(a, b)
        if (mid.isEmpty()) return true
        val ha = heightAt(a) + EYE; val hb = heightAt(b) + EYE
        val n = mid.size + 1
        for ((i, c) in mid.withIndex()) {
            val t = at(c)
            if (t == Terrain.WALL) return false
            if (hasSmoke && isSmoke(c)) return false
            val eye = ha + (hb - ha) * (i + 1) / n
            if (t == Terrain.BLOCKER && heightAt(c) > eye) return false
            val gh = groundAt(c)
            if (gh > 1 && gh > eye) return false
        }
        return true
    }

    /**
     * Cover (v1.1): the target is in contact with a terrain piece at least 1/2" high that lies between it and the attacker and is at least as wide as the
     * target's base. On the grid: the target stands on a cover cell, or a cover cell on the line of fire lies within the base's reach of it (the cell
     * touches the base), and the connected cover there measures, across the line of fire, at least the base's width. A barrel two cells in front of a
     * model, or one beside the shooter, is not cover; a 40mm model needs a piece two cells wide. Smoke is no cover (it only blocks sight).
     */
    fun targetInCover(attacker: Pos, target: Pos, baseMm: Int = 25): Boolean {
        val reach = maxOf(1, Math.floor(Sizes.radiusIn(baseMm) + 0.6).toInt())
        val width = baseMm / 25.4
        val dx = (target.x - attacker.x).toDouble(); val dy = (target.y - attacker.y).toDouble()
        val len = Math.hypot(dx, dy)
        val nx = if (len == 0.0) 1.0 else -dy / len; val ny = if (len == 0.0) 0.0 else dx / len     // across the line of fire
        val candidates = ArrayList<Pos>()
        if (isCover(at(target))) candidates += target
        val mid = between(attacker, target)
        for (c in mid) if (coverAt(c) && cheb(c, target) <= reach) candidates += c
        for (c in candidates) if (coverWidth(c, nx, ny) + 1e-9 >= width) return true
        return false
    }

    /** How wide, across the direction (nx, ny), the connected run of cover cells through `start` is, in inches. */
    private fun coverWidth(start: Pos, nx: Double, ny: Double): Double {
        val seen = HashSet<Pos>(); val q = ArrayDeque<Pos>(); q += start; seen += start
        var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE
        while (q.isNotEmpty() && seen.size <= 60) {
            val c = q.removeFirst()
            val pr = c.x * nx + c.y * ny
            if (pr < lo) lo = pr; if (pr > hi) hi = pr
            for (n in neighbors(c)) if (n.up == start.up && coverAt(n) && seen.add(n)) q += n
        }
        return hi - lo + Math.abs(nx) + Math.abs(ny)
    }

    companion object {
        /** The looks of a line drawn as one band of its own thickness, which may bend round a corner ([cornersJoined]). */
        private val CURVED = setOf(Look.SANDBAGS, Look.HEDGE, Look.STONE_WALL, Look.MASONRY)
        private val CORNERS = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1)
        /** Eye height of a model above the ground it stands on, in inches. */
        const val EYE = 1.5

        fun open(w: Int, h: Int) = Board(w, h, List(w * h) { Terrain.OPEN })

        /**
         * A busier table for the scenarios: wire, craters, two raised platforms (3" high) and optionally trench
         * sections. Mirror-symmetric on both axes so neither deployment edge has an advantage.
         */
        fun fields(w: Int = 24, h: Int = 14, trenches: Boolean = false, dense: Boolean = false): Board {
            val t = MutableList(w * h) { Terrain.OPEN }
            val ht = MutableList(w * h) { 0 }
            val claimed = HashSet<Int>()
            fun mirrors(x: Int, y: Int) = listOf(x to y, w - 1 - x to y, x to h - 1 - y, w - 1 - x to h - 1 - y)
            fun put(x: Int, y: Int, v: Terrain, height: Int = 0) {
                for ((mx, my) in mirrors(x, y)) {
                    val i = my * w + mx
                    if (t[i] == v && ht[i] == height && claimed.contains(i)) continue
                    require(claimed.add(i)) { "fields(): cell $mx,$my placed twice" }
                    t[i] = v; ht[i] = height
                }
            }
            listOf(10 to 2, 11 to 2, 11 to 3).forEach { put(it.first, it.second, Terrain.WALL) }
            listOf(8 to 5, 9 to 5, 11 to 6).forEach { put(it.first, it.second, Terrain.COVER) }
            listOf(5 to 6, 6 to 6).forEach { put(it.first, it.second, Terrain.DIFFICULT) }        // craters
            listOf(10 to 6).forEach { put(it.first, it.second, Terrain.DANGEROUS) }                // wire
            for (x in 8..9) for (y in 6..6) put(x, y, Terrain.OPEN, 3)                                 // platforms
            if (dense) {
                // No Man's Land: a ruined wall, extra shell holes, wire in front of the centre, more cover, a second platform.
                // Coordinates are written for a 25 x 15 table; nothing touches the objective cells (12,7) (7,3) (17,3) (7,11) (17,11).
                listOf(5 to 7, 6 to 7).forEach { put(it.first, it.second, Terrain.WALL) }
                listOf(4 to 4, 5 to 4, 3 to 5, 7 to 7, 13 to 9).forEach { put(it.first, it.second, Terrain.COVER) }
                listOf(14 to 4, 15 to 4, 3 to 7, 4 to 9).forEach { put(it.first, it.second, Terrain.DIFFICULT) }
                listOf(8 to 4, 12 to 5).forEach { put(it.first, it.second, Terrain.DANGEROUS) }
                for (x in 8..9) put(x, 7, Terrain.OPEN, 3)
            }
            val sections = ArrayList<List<Pos>>()
            if (trenches) {
                for (x in 4..9) put(x, 3, Terrain.TRENCH)
                for ((tx, ty) in listOf(4 to 3, 4 to h - 4)) {
                    sections += (0 until 6).map { Pos(tx + it, ty) }
                    sections += (0 until 6).map { Pos(w - 1 - (tx + it), ty) }
                }
            }
            return Board(w, h, t, ht, sections, obstacles = t.map { if (it == Terrain.COVER) 1 else 0 }, looks = t.map { if (it == Terrain.COVER) Look.CRATES else Look.NONE })
        }

        /** Symmetric 24 x 14 table with a few walls and 1" crates for cover. Deployment strips are the 3 outer columns. */
        fun skirmish(w: Int = 24, h: Int = 14): Board {
            val t = MutableList(w * h) { Terrain.OPEN }
            fun set(x: Int, y: Int, v: Terrain) { for ((mx, my) in listOf(x to y, w - 1 - x to y, x to h - 1 - y, w - 1 - x to h - 1 - y)) t[my * w + mx] = v }
            listOf(10 to 2, 11 to 2, 11 to 3).forEach { set(it.first, it.second, Terrain.WALL) }
            listOf(5 to 3, 5 to 4, 8 to 5, 9 to 5, 11 to 6).forEach { set(it.first, it.second, Terrain.COVER) }
            // the cover is a piece: 1" crates (Rulebook p.19, at least 1/2" high), not a flag on bare ground
            return Board(w, h, t, obstacles = t.map { if (it == Terrain.COVER) 1 else 0 }, looks = t.map { if (it == Terrain.COVER) Look.CRATES else Look.NONE })
        }
    }
}
