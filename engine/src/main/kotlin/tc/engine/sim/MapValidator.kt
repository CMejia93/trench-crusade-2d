package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.formatted
import tc.engine.platform.Math

/** One check of the validator: hard checks decide whether a table is legal and playable, the rest feed the score. */
data class MapCheck(
    val id: String, val hard: Boolean, val passed: Boolean, val message: String,
    /** SCENARIOS-16: where it fails, as cells of the whole board, for the map builder to mark; empty when it passes or is about no one place. */
    val cells: Set<Pos> = emptySet(),
)

/** SCENARIOS-16: one thing wrong with a player's own table. It [blocks] play, or only warns. */
data class PlayFinding(val check: MapCheck, val blocks: Boolean)

/** SCENARIOS-16: whether a player's own table can be played on ([MapValidator.playable]): what blocks it, and what it only warns about. */
class PlayReport(val findings: List<PlayFinding>) {
    val blocking: List<MapCheck> get() = findings.filter { it.blocks }.map { it.check }
    val warnings: List<MapCheck> get() = findings.filterNot { it.blocks }.map { it.check }
    val playable: Boolean get() = findings.none { it.blocks }
}

/** One category of the soft score (0..1) with the reasons for it. */
data class CategoryScore(val name: String, val weight: Double, val score: Double, val notes: List<String>)

/** Numbers about the table, reported whatever the score. Percentages are of the whole table. */
data class MapMetrics(
    val footprintPct: Double, val footprintByKind: Map<String, Int>, val movementBlockPct: Double, val losBlockPct: Double, val coverCellPct: Double,
    val difficultPct: Double, val dangerousPct: Double, val elevatedByBand: Map<String, Int>, val objectiveArea: Int, val zoneClearCells: Int,
    /** Share of random 6"-24" pairs of cells that see each other, and of those whose target is in cover (32mm base). */
    val losPairPct: Double, val coverGivenLosPct: Double, val longestOpenLane: Int, val zoneToZoneLosPct: Double,
    /** SCENARIOS-10: cells whose ground is below the table (the floors of dug trenches). */
    val belowTableCells: Int = 0,
)

/** What the app can draw on top of the table to show why it scored as it did. */
data class MapDiagnostics(
    /** Cells that cannot be reached from the deployment zone at all (hard failure when not empty). */
    val unreachable: Set<Pos> = emptySet(),
    /** Cells only reachable by a way a 60mm base cannot take (an opening under 1.2"). */
    val narrow: Set<Pos> = emptySet(),
    /** The longest unbroken firing lanes found: start and end cells. */
    val longLanes: List<Pair<Pos, Pos>> = emptyList(),
    /** Entrance cells of each objective piece (inside cells next to the outside). */
    val objectiveEntrances: Map<String, List<Pos>> = emptyMap(),
    /** A cheapest safe route for each route family, deployment edge to deployment edge. */
    val routes: Map<String, List<Pos>> = emptyMap(),
    /** Cells that give Cover to a 32mm model (contact rule), for the cover overlay. */
    val coverCells: Set<Pos> = emptySet(),
)

class MapQualityReport(
    val mapId: String, val checks: List<MapCheck>, val categories: List<CategoryScore>, val metrics: MapMetrics, val diagnostics: MapDiagnostics,
) {
    val hardFailures: List<MapCheck> get() = checks.filter { it.hard && !it.passed }
    val hardPass: Boolean get() = hardFailures.isEmpty()
    /** 0..100: the weighted soft score (0 when a hard check fails). */
    val score: Double get() = if (!hardPass) 0.0 else categories.sumOf { it.weight * it.score } * 100.0
    fun summary(): String = buildString {
        appendLine("$mapId: " + (if (hardPass) "legal, score %.1f".formatted(score) else "ILLEGAL (${hardFailures.joinToString { it.id }})"))
        for (c in categories) appendLine("  %-9s %3.0f%%  %s".formatted(c.name, c.score * 100, c.notes.joinToString("; ")))
        for (c in checks.filter { !it.passed }) appendLine("  ${if (c.hard) "FAIL" else "warn"} ${c.id}: ${c.message}")
    }
}

/**
 * Validates a table (hard rule checks, base-size-aware movement, cover and Line-of-Sight sampling, fairness) and scores it. Everything is read from
 * the engine: the cells and features of [Board], its Line of Sight and cover rules, and the movement search of [GameState] (difficult ground,
 * climbs, falls, impassable cells), so the validator never has a second rules engine of its own.
 */
object MapValidator {
    private val data: GameData by lazy { GameData.loadBundled() }
    private val cache: OddsCache by lazy { OddsCache(data) }

    /** Opening width (in 1" cells) a base needs, from the v1.1 rule: an opening of at least half the base's width. */
    /** Looks of the obstacles that are built as lines (Rulebook p.29, linear terrain: walls, hedges) and so have a side that faces the enemy. */
    val LINE_LOOKS = setOf(Look.SANDBAGS, Look.HEDGE, Look.STONE_WALL, Look.PLANKS, Look.FENCE, Look.LEDGE, Look.MASONRY)

    /** A piece that is one line of sandbags, hedge, fence, planks or wall (gaps allowed): one cell wide, every cell such an obstacle. */
    fun isLine(b: Board, f: TerrainFeature): Boolean =
        f.cells.isNotEmpty() && f.cells.all { b.obstacleAt(it) > 0 && b.lookAt(it) in LINE_LOOKS } && (f.cells.map { it.x }.toSet().size == 1 || f.cells.map { it.y }.toSet().size == 1)

    fun openingCells(baseMm: Int): Int = Math.ceil(baseMm / 50.8 - 1e-9).toInt().coerceAtLeast(1)

    /** The base classes the movement checks run for: the standard 25-32mm model, 40mm, 50mm (hard gates) and 60mm, 80mm (warnings). */
    /** A firing lane along a row of at least this many inches counts as long. */
    const val LONG_LANE = 24

    val BASE_CLASSES = listOf(32, 40, 50, 60, 80)

    /** SCENARIOS-5: the least share of each Deployment Zone (in %) left as clear flat ground, where models can be set up: 108 of a 6" x 36" zone's 216 cells, room for any Field Strength. */
    const val ZONE_CLEAR_PCT = 50

    private fun cells(b: Board) = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }

    /** MOVE-17 (ruling 1, Rulebook p.15): the deck cells a 32mm model does not fit under, though the ground or trench floor there is bare. */
    fun lowDecks(b: Board): List<Pos> = b.decks.keys.filter { d -> val g = d.flat
        b.passable(g) && b.groundAt(g) <= 0 && b.obstacleAt(g) == 0 && !b.roomUnder(g, b.heightAt(g), Geometry.bodyHeight(32)) }

    fun validate(l: MapLayout, profile: MapProfile? = null): MapQualityReport = validate(Maps.board(l), l.id, profile ?: MapProfile.forLayout(l), l)

    /** The checks that stop a player's own table from being played ([playable]): models could not deploy, leave their zone, or reach the enemy or the objectives. */
    val BLOCKING = setOf("table-size", "feature-ids", "feature-boundaries", "no-overlap", "zone-room", "zones-connected", "zone-exit", "objective-markers", "objectives-reachable")

    /**
     * SCENARIOS-16 (Christian, 2026-12-22: "Warn, block only broken maps"): whether a player's own table can be played on. The [BLOCKING] checks stop it; every other
     * check of [validate] that fails, hard or not, only warns: the book's layout rules are advice (Rulebook p.28-32). Never throws, whatever a file holds.
     */
    fun playable(l: MapLayout): PlayReport {
        fun broken(id: String, why: String, cells: Collection<Pos> = emptyList()) = PlayReport(listOf(PlayFinding(MapCheck(id, true, false, why, cells.map { Maps.toBoard(l, it) }.toSet()), blocks = true)))
        if (l.w < Maps.W || l.h < Maps.H) return broken("table-size", "the table is ${l.w} x ${l.h}; the book's scenarios need at least 36 x 36 (Rulebook p.76, p.96)")
        MapEdit.problem(l)?.let { p ->
            val id = when (p.reason) { EditRefusal.SAME_ID -> "feature-ids"; EditRefusal.OFF_TABLE, EditRefusal.BAD_PIECE -> "feature-boundaries"; EditRefusal.NO_MARKER -> "objective-markers"; else -> "no-overlap" }
            return broken(id, "${p.featureId}: ${p.reason}", p.cells)
        }
        val b = try { Maps.board(l) } catch (e: IllegalArgumentException) { return broken("feature-boundaries", e.message ?: "the table cannot be built") }
        val out = validate(b, l.id, MapProfile.forLayout(l), l).checks.filterNot { it.passed }.map { PlayFinding(it, it.id in BLOCKING) }
        // the profile asks for as many objectives as the table has; the book's scenario with objectives has five (Rulebook p.79)
        val n = b.objectiveFeatures.size
        val five = Maps.BOOK_OBJECTIVES.size
        val count = if (n == 0 || n == five) emptyList() else listOf(PlayFinding(MapCheck("objective-count", false, false, "$n objective pieces; Claim No Man's Land has $five", b.objectiveFeatures.map { it.objectiveMarker!! }.toSet()), blocks = false))
        return PlayReport(out + count)
    }

    fun validate(full: Board, id: String, profile: MapProfile, layout: MapLayout? = null): MapQualityReport {
        // SCENARIOS-11: the battlefield alone is measured (the rim beyond it is left out of every count and search); the trench checks read the whole
        // board, whose rim is the outer bank of the zone trenches. The diagnostics are moved back onto the whole board at the end. SCENARIOS-12: the
        // table is measured as its layout draws it, the parapets left out too; leaving a zone is measured on the battlefield, parapets and all
        val b = full.layoutView()
        val checks = ArrayList<MapCheck>()
        // SCENARIOS-16: [at] is where a failed check fails, in cells of the layout view
        fun check(cid: String, hard: Boolean, ok: Boolean, msg: String, at: () -> Collection<Pos> = { emptyList() }) {
            checks += MapCheck(cid, hard, ok, if (ok) "ok" else msg, if (ok) emptySet() else at().map { full.fromLayout(it) }.toSet())
        }
        val zone = profile.zone; val far = profile.zoneRight       // SCENARIOS-28: the left and the right zone's depth
        val all = cells(b)
        val inZone = { p: Pos -> p.x < zone || p.x >= b.width - far }
        val playable = all.filter { !inZone(it) }

        // ---- hard: rules and data
        // SCENARIOS-5: terrain may stand in a Deployment Zone (Rulebook p.77 asks only that every model can leave it), but each zone keeps most of its
        // ground clear and flat for the models to be set up on
        val zoneCells = all.filter(inZone)
        // the zone trench's corridor (SCENARIOS-5 P3; SCENARIOS-12: the whole zone) is ground to set models up on
        fun clearSpot(it: Pos) = (b.at(it) == Terrain.OPEN && b.heightAt(it) == 0 && b.featureAt(it) == null || Maps.isZoneTrench(b.featureAt(it))) && !b.isSmoke(it)
        // SCENARIOS-16: each zone by itself, since a player's own table need not be the same on both sides
        val (zoneL, zoneR) = zoneCells.partition { it.x < zone }
        val clearZone = minOf(zoneL.count(::clearSpot), zoneR.count(::clearSpot))
        check("zone-room", true, listOf(zoneL, zoneR).all { z -> z.count(::clearSpot) * 100 >= z.size * ZONE_CLEAR_PCT }, "only $clearZone of the ${zoneL.size} cells of a deployment zone are clear flat ground; $ZONE_CLEAR_PCT% is the least") {
            listOf(zoneL, zoneR).filter { z -> z.count(::clearSpot) * 100 < z.size * ZONE_CLEAR_PCT }.flatten().filterNot(::clearSpot) }
        check("table-size", true, b.width >= 36 && b.height >= 36, "the table is ${b.width} x ${b.height}; the book's scenarios need at least 36 x 36 (Rulebook p.76, p.96)")
        val ids = b.features.map { it.id }
        check("feature-ids", true, ids.size == ids.toSet().size, "feature ids are not unique")
        check("feature-boundaries", true, b.features.all { it.cells.isNotEmpty() && it.cells.all { c -> b.inBounds(c) } }, "a feature has no cells or lies off the table")
        val owner = HashMap<Pos, String>(); val clash = ArrayList<String>()
        for (f in b.features) if (f.kind != FeatureKind.SMOKE) for (c in f.cells) { val o = owner.put(c, f.id); if (o != null && f.placedOnId != o) clash += "${f.id}/$o at $c" }
        check("no-overlap", true, clash.isEmpty(), "pieces overlap: ${clash.take(3)}") { val seen = HashSet<Pos>(); b.features.filter { it.kind != FeatureKind.SMOKE && it.placedOnId == null }.flatMap { it.cells }.filterNot { seen.add(it) } }
        fun uneven(p: Pos): Boolean = if (p.up == 0) { val q = Pos(b.width - 1 - p.x, b.height - 1 - p.y)
            b.at(p) != b.at(q) || b.groundAt(p) != b.groundAt(q) || b.obstacleAt(p) != b.obstacleAt(q) || b.isSmoke(p) != b.isSmoke(q) }
            else { val q = Pos(b.width - 1 - p.x, b.height - 1 - p.y, 1); val d = b.decks.getValue(p); val e = b.decks[q]
                e == null || d.h != e.h || d.t != e.t || d.ob != e.ob || d.post != e.post || d.solid != e.solid || (p in b.ladders) != (q in b.ladders) }
        val sym = all.firstOrNull(::uneven) ?: b.decks.keys.firstOrNull(::uneven)
        // SCENARIOS-20: a table set piece by piece (a real place) has no twins to compare; what each side pays to reach the objectives says whether it is fair
        val twins = layout?.mirror ?: true
        if (twins) check("half-turn-symmetry", true, sym == null, "the table is not the same turned half way round (first difference at $sym)") { all.filter(::uneven) + b.decks.keys.filter(::uneven) }
        val low = lowDecks(b)
        check("deck-room", true, low.isEmpty(), "a 32mm model does not fit under the deck at ${low.take(3)}") { low }
        // cover is a property of terrain pieces (Rulebook p.19: a piece at least 1/2" high), never a marker on bare ground
        val looseCover = all.filter { p -> (b.at(p) == Terrain.COVER || b.at(p) == Terrain.BLOCKER) && (b.obstacleAt(p) < 1 || b.lookAt(p) == Look.NONE || (b.features.isNotEmpty() && b.featureAt(p) == null)) }
        check("cover-from-pieces", true, looseCover.isEmpty(), "cover that is not part of a terrain piece at least 1\" high at ${looseCover.take(3)}") { looseCover }
        // matches are played from the left and right edges: lines of sandbags, hedges and wall fragments run north-south, facing the deployment zones
        val across = b.features.filter { f -> isLine(b, f) && f.cells.map { it.x }.let { xs -> xs.max() - xs.min() } > f.cells.map { it.y }.let { ys -> ys.max() - ys.min() } }
        check("lines-face-zones", false, across.isEmpty(), "linear pieces running east-west, side-on to the deployment zones: ${across.take(3).joinToString { it.id }}") { across.flatMap { it.cells } }
        check("second-level", true, flatSecondLevel(b).isEmpty(), "flat ground 1\"-2\" above or below the table at ${flatSecondLevel(b).take(3)}") { flatSecondLevel(b) }
        // fixed terrain: objective pieces and pieces with another on top
        check("fixed-flags", true, b.features.none { f -> (f.isObjective || b.features.any { it.placedOnId == f.id }) && !f.fixed }, "an objective piece or a piece with another on it is not marked fixed")
        // objectives
        val objs = b.objectiveFeatures
        if (profile.objectiveFeatures > 0) {
            check("objective-count", true, objs.size == profile.objectiveFeatures, "${objs.size} objective pieces, expected ${profile.objectiveFeatures}")
            val firstN = b.features.filter { it.setupOrder in 1..profile.objectiveFeatures }
            check("objectives-placed-first", true, firstN.size == profile.objectiveFeatures && firstN.all { it.isObjective }, "the first ${profile.objectiveFeatures} pieces of the setup are not the objective pieces")
            fun bareFloor(o: TerrainFeature): Boolean { val m = o.objectiveMarker!!; return m in o.cells && b.passable(m) && b.at(m) == Terrain.OPEN && b.obstacleAt(m) == 0 }
            check("objective-markers", true, objs.all(::bareFloor), "an objective marker does not stand on bare floor of its piece") { objs.filterNot(::bareFloor).map { it.objectiveMarker!! } }
            // SCENARIOS-7 (Christian, 2026-12-20): every objective is protected by its piece (a ruined building, a raised redoubt, a sandbag ring),
            // with at least two kinds on a table of three or more objectives
            val kinds = objs.associate { it.id to protectionOf(b, it) }
            check("objectives-protected", true, kinds.values.all { it != null }, "objective pieces that do not protect their marker: ${kinds.filterValues { it == null }.keys}") { objs.filter { kinds[it.id] == null }.flatMap { it.cells } }
            check("objective-protection-kinds", profile.strictTables, objs.size < 3 || kinds.values.filterNotNull().toSet().size >= 2, "every objective is protected the same way (${kinds.values.toSet()}); a table mixes at least two kinds")
        }
        // SCENARIOS-7 (Rulebook p.29, Two (or More) Levels): a level at 3"-4" and one at 5" or more, each flat ground a model stands on. This and the mix
        // of protections are hard under a strict profile (the new tables; the generator's from SCENARIOS-7 P4), warnings on the rest
        val flatLevels = raisedLevels(b)
        check("two-levels", profile.strictTables, flatLevels.any { it in 3..4 } && flatLevels.any { it >= 5 }, "raised levels at ${flatLevels.sorted()}\"; a table needs one at 3\"-4\" and one at 5\" or more")
        // a v1.1 corridor: between raised banks (zone trenches, the book's form) or dug below the table (SCENARIOS-10, the combat strip's)
        val trenches = full.features.filter { it.kind == FeatureKind.TRENCH_CORRIDOR && full.trenchCells(it).isNotEmpty() && (Maps.isZoneTrench(it) || it.cells.any { c -> full.groundAt(c) >= 1 } || isDug(full, it)) }
        if (profile.trenchCorridors > 0) check("trench-present", true, trenches.size >= 2 * profile.trenchCorridors, "the profile asks for ${profile.trenchCorridors} trench corridor(s) and their twins, the table has ${trenches.size}")
        for (t in full.features.filter { it.kind == FeatureKind.TRENCH_CORRIDOR && it !in trenches }) checks += MapCheck("legacy-trench-${t.id}", false, false, "${t.name} is a legacy trench section of bare cells, not a v1.1 corridor between raised banks or dug below the table")
        // SCENARIOS-12: a zone trench is as wide as its zone (6") by design, between the rim and the parapet
        for (t in trenches.filter { !Maps.isZoneTrench(it) }) {
            val w = trenchWidths(full, t)
            check("trench-width-${t.id}", true, w.isNotEmpty() && w.all { it in 2..4 }, "trench ${t.id} is ${w.toSet().sorted()}\" wide; a v1.1 trench is 2\"-4\" between two raised banks")
        }
        // SCENARIOS-10 (Christian, 2026-12-21): the trenches of the combat strip are dug below the table; the zone trenches keep the book's table-level corridor
        val notDug = trenches.filter { !Maps.isZoneTrench(it) }.flatMap { t -> full.trenchCells(t).filter { it.x in full.fieldLeft + zone..full.fieldRight - far && full.groundAt(it) >= 0 } }
        check("trench-dug", true, notDug.isEmpty(), "trench cells of the combat strip not dug below the table at ${notDug.take(3)}")

        // SCENARIOS-14 (Christian, 2026-12-22): 2" of clear ground between every trench and the terrain beside it
        val tight = trenchCrowders(full)
        check("trench-clear", true, tight.isEmpty(), "terrain within ${Maps.TRENCH_CLEAR}\" of a trench: ${tight.take(4).joinToString { (f, w) -> "$f by $w" }}") { tight.map { it.first }.toSet().flatMap { b.feature(it)?.cells ?: emptySet() } }

        // ---- movement (engine search, per base class)
        val probe = ModelState(0, 0, 0, data.model("janissary"), Pos(1, b.height / 2))
        val gs = GameState(data, b, listOf(probe), 4, cache)
        val flatOpen = { p: Pos -> b.passable(p) }
        // MOVE-17: a deck has no walls, so any base walks it (p.15: more than half of even a 60mm base is on a 1" deck); under one, the tallest model of the
        // base class must fit (`body`, 0: not looked at)
        fun allowedFor(mm: Int, on: Board? = null, body: Double = 0.0): (Pos) -> Boolean {
            val b = on ?: b
            val k = openingCells(mm)
            if (k <= 1) return flatOpen
            val ok = HashSet<Pos>()
            for (x in 0..b.width - k) for (y in 0..b.height - k) {
                var full = true
                loop@ for (dx in 0 until k) for (dy in 0 until k) if (!b.passable(Pos(x + dx, y + dy))) { full = false; break@loop }
                if (full) for (dx in 0 until k) for (dy in 0 until k) ok += Pos(x + dx, y + dy)
            }
            return { p -> if (p.up != 0) b.passable(p) else p in ok && (body == 0.0 || b.roomUnder(p, b.heightAt(p), body)) }
        }
        fun reach(from: Pos, safe: Boolean, allowed: (Pos) -> Boolean): Map<Pos, Int> { probe.pos = from; return gs.probeReach(probe, 999, safe, allowed) }
        // SCENARIOS-5: terrain may stand in a zone, so each search starts on the zone's clear ground cell nearest the middle row (Pos(1, mid) on a clear zone)
        fun start(xs: List<Int>) = xs.flatMap { x -> (0 until b.height).map { Pos(x, it) } }
            .filter { b.passable(it) && b.at(it) == Terrain.OPEN && b.heightAt(it) == 0 }.minByOrNull { Math.abs(it.y - b.height / 2) * 100 + xs.indexOf(it.x) } ?: Pos(xs.first(), b.height / 2)
        val leftStart = start((1 downTo 0).toList() + (2 until zone).toList()); val rightStart = start(listOf(b.width - 2, b.width - 1) + ((b.width - far) downTo (b.width - far)).toList())
        val std = reach(leftStart, false, flatOpen)
        val unreachable = (playable.filter { b.passable(it) } + b.decks.keys.filter { !inZone(it) && b.passable(it) && b.standableAt(it) }).filter { it !in std }.toSet()
        check("no-unreachable-cells", true, unreachable.isEmpty(), "${unreachable.size} passable cells cannot be reached from the deployment zone, e.g. ${unreachable.take(3)}") { unreachable }
        val rightReach = reach(rightStart, false, flatOpen)
        check("zones-connected", true, rightStart in std && leftStart in rightReach, "the deployment zones are not connected")
        // SCENARIOS-5 P3, Rulebook p.77: every model can leave its zone. Each cell a model may be set up on is reached from the zone's start, and a
        // 60mm base walks out of the zone on level ground (MOVE-6's standing rule through `probeReach`)
        // SCENARIOS-12: on the battlefield with its parapets: a model leaves through a gap or over the parapet, and a 60mm base walks out through a gap
        val fb = full.battlefield()
        val fProbe = if (fb === b) probe else ModelState(0, 0, 0, data.model("janissary"), Pos(1, fb.height / 2))
        val fgs = if (fb === b) gs else GameState(data, fb, listOf(fProbe), 4, cache)
        fun fReach(from: Pos, safe: Boolean, allowed: (Pos) -> Boolean): Map<Pos, Int> { fProbe.pos = from; return fgs.probeReach(fProbe, 999, safe, allowed) }
        val fZone = { p: Pos -> p.x < zone || p.x >= fb.width - far }
        val setUp = cells(fb).filter { fZone(it) && fb.passable(it) && !fb.dangerous(it) && (fb.heightAt(it) == 0 || Maps.isZoneTrench(fb.featureAt(it))) }
        fun fStart(left: Boolean) = setUp.filter { (it.x < zone) == left }.minByOrNull { Math.abs(it.y - fb.height / 2) }
        val fFrom = listOf(true, false).map { left -> fStart(left)?.let { fReach(it, false) { p -> fb.passable(p) } } ?: emptyMap() }
        val stuck = setUp.filter { it !in fFrom[if (it.x < zone) 0 else 1] }
        val al60 = allowedFor(60, fb)
        fun start60(left: Boolean) = setUp.filter { al60(it) && (it.x < zone) == left }.minByOrNull { Math.abs(it.y - fb.height / 2) }
        val out60 = listOf(true, false).all { left -> start60(left)?.let { st -> fReach(st, true, al60).keys.any { !fZone(it) && !fb.isParapet(it) } } == true }
        check("zone-exit", true, stuck.isEmpty() && out60, if (stuck.isNotEmpty()) "${stuck.size} deployment cells cannot leave the zone, e.g. ${stuck.take(3)}" else "a 60mm base cannot walk out of a deployment zone on level ground")
        if (stuck.isNotEmpty()) checks[checks.lastIndex] = checks.last().copy(cells = stuck.map { Pos(it.x + full.rim, it.y, it.up) }.toSet())      // [stuck] are cells of the battlefield

        // route families: three bands, left edge to right edge, by safe ground (no Dangerous ground, no climbs, no falls)
        val bandH = b.height / 3
        val families = listOf("north" to 0, "centre" to 1, "south" to 2)
        fun tallest(mm: Int) = data.models.values.filter { it.baseMm <= mm }.maxOf { Geometry.bodyHeight(it.baseMm, it.heightMm) }
        val routeOk = LinkedHashMap<Int, MutableMap<String, Boolean>>()
        val routes = HashMap<String, List<Pos>>()
        for (mm in BASE_CLASSES) {
            val al = allowedFor(mm, body = if (mm < 60) 0.0 else tallest(mm))
            for ((fname, fi) in families) {
                val lo = fi * bandH - 3; val hi = (fi + 1) * bandH + 2 + (if (fi == 2) b.height else 0)
                val band = { p: Pos -> al(p) && p.y in lo..hi }
                val r = reach(Pos(2, (fi * bandH + bandH / 2).coerceIn(0, b.height - 1)), true, band)
                val goal = Pos(b.width - far, (fi * bandH + bandH / 2).coerceIn(0, b.height - 1))
                val ok = r.keys.any { it.x >= b.width - far } && (b.passable(goal) || r.keys.any { it.x >= b.width - far })
                routeOk.getOrPut(mm) { LinkedHashMap() }[fname] = ok
            }
        }
        for ((fname, _) in families) check("route-$fname", true, routeOk[32]!![fname] == true && routeOk[50]!![fname] == true, "no safe route along the $fname band for 32mm/50mm bases")
        for (mm in listOf(60, 80)) for ((fname, _) in families) if (routeOk[mm]!![fname] != true) check("route-$fname-${mm}mm", false, false, "a ${mm}mm base cannot take the $fname route (openings under ${openingCells(mm)}\" wide)")
        // a cheapest safe route for each family, for the overlay
        for ((fname, fi) in families) {
            val lo = fi * bandH - 3; val hi = (fi + 1) * bandH + 2 + (if (fi == 2) b.height else 0)
            val start = Pos(2, (fi * bandH + bandH / 2).coerceIn(0, b.height - 1))
            val r = reach(start, true) { flatOpen(it) && it.y in lo..hi }
            val goal = r.filterKeys { it.x >= b.width - far }.minByOrNull { it.value }?.key
            if (goal != null) routes[fname] = tracePath(b, r, start, goal)
        }
        val std60 = allowedFor(60)
        val narrow = playable.filter { b.passable(it) && !std60(it) }.toSet()

        // objective access: how many different ways in
        val entrances = HashMap<String, List<Pos>>(); val entranceClusters = HashMap<String, Int>()
        // SCENARIOS-7: a way in is a door, a breach or a gap (a cell of the piece with no obstacle) a model walks or steps through (1" at most), or
        // climbs by a ladder (MOVE-5): a ring's rim of sandbags or a ruin's window sill is crossed, but it is not counted as an entrance
        for (o in objs) {
            val inside = o.cells.filter { c -> b.passable(c) && b.obstacleAt(c) == 0 && b.neighbors(c).any { n -> n !in o.cells && b.passable(n) && b.obstacleAt(n) == 0 &&
                (Math.abs(b.heightAt(n) - b.heightAt(c)) <= 1 || c in b.ladders || n in b.ladders) && b.at(n) != Terrain.DANGEROUS } }
            entrances[o.id] = inside
            entranceClusters[o.id] = clusters(inside)
        }
        val shut = objs.filter { (entranceClusters[it.id] ?: 0) < 2 }
        if (profile.objectiveFeatures > 0) check("objective-access", true, shut.isEmpty(), "objective pieces with fewer than two entrances: ${shut.map { it.id }}") { shut.flatMap { it.cells } }
        val markerCost = objs.associate { it.id to (std[it.objectiveMarker!!] ?: Int.MAX_VALUE) }
        // SCENARIOS-16: from both zones, since a player's own table need not be the same on both sides
        val cutOff = objs.map { it.objectiveMarker!! }.filter { it !in std || it !in rightReach }
        check("objectives-reachable", true, cutOff.isEmpty(), "an objective cannot be reached") { cutOff }

        // ---- cover and Line of Sight sampling (engine rules)
        val rng = SeededRng(7919L + b.width * 31 + b.height)
        val spots = playable.filter { b.passable(it) && b.at(it) != Terrain.DANGEROUS }
        var pairs = 0; var los = 0; var covered = 0
        if (spots.isNotEmpty()) repeat(1200) {
            val a = spots[rng.nextInt(spots.size)]; val c = spots[rng.nextInt(spots.size)]
            val d = cheb(a, c)
            if (d in 6..24) { pairs++; if (b.hasLos(a, c)) { los++; if (b.targetInCover(a, c, 32)) covered++ } }
        }
        val losPct = if (pairs == 0) 0.0 else los * 100.0 / pairs
        val coverPct = if (los == 0) 0.0 else covered * 100.0 / los
        // deployment edge to deployment edge
        var zz = 0; var zzSee = 0
        for (y1 in 0 until b.height step 2) for (y2 in 0 until b.height step 3) { zz++; if (b.hasLos(Pos(zone - 1, y1), Pos(b.width - far, y2))) zzSee++ }
        val zzPct = zzSee * 100.0 / maxOf(1, zz)
        // longest open lane (rows)
        val lanes = openLanes(b, zone, far)
        val longest = lanes.maxOfOrNull { it.first } ?: 0
        val longLanes = lanes.sortedByDescending { it.first }.take(3).map { it.second to it.third }
        val coverCells = playable.filter { p -> val s = Pos(p.x - 3, p.y); b.inBounds(s) && b.targetInCover(s, p, 32) && b.hasLos(s, p) }.toSet()

        // ---- metrics
        val total = (b.width * b.height).toDouble()
        // SCENARIOS-13: the zone trenches are every book table's set-up ground, not terrain the footprint target counts
        val counted = b.features.filterNot { Maps.isZoneTrench(it) }
        val featureCells = counted.filter { it.kind != FeatureKind.SMOKE }.flatMap { it.cells }.map { it.flat }.toSet()   // MOVE-17: a deck and the ground under it are one spot
        val byKind = counted.groupBy { it.kind.name }.mapValues { (_, fs) -> fs.flatMap { it.cells }.map { it.flat }.toSet().size }
        val bands = HashMap<String, Int>()
        for (p in all) { val g = b.groundAt(p); if (g >= 3) { val k = if (g < 6) "3-5" else if (g < 9) "6-8" else "9+"; bands[k] = (bands[k] ?: 0) + 1 } }
        val below = all.count { b.groundAt(it) < 0 }
        val metrics = MapMetrics(
            footprintPct = featureCells.size * 100.0 / total, footprintByKind = byKind,
            movementBlockPct = all.count { b.at(it) == Terrain.WALL || b.obstacleAt(it) > 1 } * 100.0 / total,
            losBlockPct = all.count { b.at(it) == Terrain.WALL || b.at(it) == Terrain.BLOCKER || b.isSmoke(it) } * 100.0 / total,
            coverCellPct = all.count { b.at(it) == Terrain.COVER || b.at(it) == Terrain.BLOCKER } * 100.0 / total,
            difficultPct = all.count { b.at(it) == Terrain.DIFFICULT } * 100.0 / total, dangerousPct = all.count { b.at(it) == Terrain.DANGEROUS } * 100.0 / total,
            elevatedByBand = bands, objectiveArea = objs.sumOf { it.area },
            zoneClearCells = all.count { inZone(it) && b.at(it) == Terrain.OPEN && b.heightAt(it) == 0 },
            losPairPct = losPct, coverGivenLosPct = coverPct, longestOpenLane = longest, zoneToZoneLosPct = zzPct, belowTableCells = below,
        )

        // ---- soft score
        val moveNotes = ArrayList<String>()
        var move = 0.0
        run {
            val fams = families.size.toDouble()
            val s50 = families.count { routeOk[50]!![it.first] == true } / fams
            val s60 = families.count { routeOk[60]!![it.first] == true } / fams
            val s80 = families.count { routeOk[80]!![it.first] == true } / fams
            val open60 = 1.0 - narrow.size / maxOf(1.0, spots.size.toDouble())
            move = 0.35 * s50 + 0.25 * s60 + 0.1 * s80 + 0.3 * open60.coerceIn(0.0, 1.0)
            moveNotes += "routes open to 60mm bases: ${families.count { routeOk[60]!![it.first] == true }}/3"
            moveNotes += "%.0f%% of the ground has openings wide enough for 60mm bases".formatted(open60 * 100)
            val hz = metrics.difficultPct + metrics.dangerousPct
            if (hz > 14) { move *= 0.85; moveNotes += "hazards cover %.0f%% of the table (heavy)".formatted(hz) }
        }
        val coverNotes = ArrayList<String>()
        var covS = 0.0
        run {
            val losScore = bell(losPct, 20.0, 65.0, 20.0)
            val cvScore = bell(coverPct, 10.0, 45.0, 12.0)
            val longRows = lanes.count { it.first >= LONG_LANE }
            val laneScore = (1.0 - (longRows.toDouble() / b.height) / 0.5).coerceIn(0.0, 1.0)
            val zzScore = (1.0 - zzPct / 45.0).coerceIn(0.0, 1.0)
            var nearCover = 0.0
            for (o in objs.ifEmpty { listOf() }) {
                val m = o.objectiveMarker!!
                var n = 0
                for (dx in -7..7) for (dy in -7..7) { val c = Pos(m.x + dx, m.y + dy); if (b.inBounds(c) && c !in o.cells && b.at(c).let { it == Terrain.COVER || it == Terrain.BLOCKER }) n++ }
                nearCover += (n / 8.0).coerceAtMost(1.0)
            }
            val oc = if (objs.isEmpty()) 1.0 else nearCover / objs.size
            covS = 0.25 * losScore + 0.25 * cvScore + 0.2 * laneScore + 0.15 * zzScore + 0.15 * oc
            coverNotes += "%.0f%% of 6\"-24\" pairs see each other, %.0f%% of those shots meet cover".formatted(losPct, coverPct)
            coverNotes += "${longRows} of ${b.height} rows give a lane of ${LONG_LANE}\" or more (longest ${longest}\"), %.0f%% of deployment-edge pairs in sight".formatted(zzPct)
            coverNotes += "cover within 7\" of the objectives: %.0f%% of the target".formatted(oc * 100)
        }
        val objNotes = ArrayList<String>(); var objS = 1.0
        if (objs.isNotEmpty()) {
            val three = objs.count { (entranceClusters[it.id] ?: 0) >= 3 } / objs.size.toDouble()
            val areas = objs.map { it.area }
            val spread = 1.0 - ((areas.max() - areas.min()) / maxOf(1.0, areas.max().toDouble())).coerceIn(0.0, 1.0)
            val costs = markerCost.values.filter { it != Int.MAX_VALUE }
            val bal = if (costs.isEmpty()) 0.0 else 1.0 - ((costs.max() - costs.min()) / maxOf(1.0, costs.max().toDouble())).coerceIn(0.0, 0.8) / 0.8 * 0.5
            objS = 0.45 * (0.5 + 0.5 * three) + 0.25 * spread + 0.3 * bal
            objNotes += "${objs.count { (entranceClusters[it.id] ?: 0) >= 3 }}/${objs.size} objective pieces have three or more entrances"
            objNotes += "objective areas ${areas.min()}-${areas.max()} cells"
        } else objNotes += "no objectives on this table"
        // fairness: what each side sees and pays to reach the objectives, by half-turn pairs
        val fairNotes = ArrayList<String>(); var fair = 1.0
        run {
            val sym2 = if (sym == null) 1.0 else 0.0
            var d = 0.0; var n = 0; var left = 0.0; var right = 0.0
            for (o in objs) {
                val m = o.objectiveMarker!!
                val rm = if (twins) Pos(b.width - 1 - m.x, b.height - 1 - m.y, m.up) else m
                val cl = std[m]; val cr = rightReach[rm]
                if (cl != null && cr != null) { d += Math.abs(cl - cr) / maxOf(1.0, maxOf(cl, cr).toDouble()); n++; left += cl; right += cr }
            }
            // without twins, both sides' way to all the objectives together
            val costDiff = if (n == 0) 0.0 else if (twins) d / n else Math.abs(left - right) / maxOf(1.0, left, right)
            fair = if (twins) 0.7 * sym2 + 0.3 * (1.0 - costDiff).coerceIn(0.0, 1.0) else (1.0 - costDiff).coerceIn(0.0, 1.0)
            fairNotes += if (!twins) "set piece by piece, no twin sides" else if (sym == null) "turned half way round the table is identical" else "not half-turn symmetric"
            fairNotes += "objective approach costs differ by %.0f%% between the sides".formatted(costDiff * 100)
        }
        val vNotes = ArrayList<String>()
        val kinds = b.features.map { it.kind }.toSet().size
        val rangeOk = profile.footprintPct.let { r -> if (metrics.footprintPct in r) 1.0 else (1.0 - Math.abs(metrics.footprintPct - (if (metrics.footprintPct < r.start) r.start else r.endInclusive)) / 20.0).coerceIn(0.0, 1.0) }
        val variety = (kinds / 8.0).coerceAtMost(1.0)
        val dominant = (b.features.groupBy { it.kind }.maxOfOrNull { it.value.size } ?: 0) / maxOf(1.0, b.features.size.toDouble())
        val visual = 0.4 * rangeOk + 0.4 * variety + 0.2 * (1.0 - (dominant - 0.35).coerceAtLeast(0.0) / 0.4).coerceIn(0.0, 1.0)
        vNotes += "%.0f%% of the table is terrain (target %.0f-%.0f%%), $kinds kinds of feature".formatted(metrics.footprintPct, profile.footprintPct.start, profile.footprintPct.endInclusive)
        if (profile.footprintPct.let { metrics.footprintPct !in it }) checks += MapCheck("footprint-range", false, false, "terrain footprint %.1f%% is outside %.0f-%.0f%%".formatted(metrics.footprintPct, profile.footprintPct.start, profile.footprintPct.endInclusive))

        // elevation is a hint, not a gate: a raised level should be reachable without a Risky climb
        val safeUp = reach(leftStart, true, flatOpen)
        val elevatedSafe = playable.count { b.groundAt(it) >= 3 && it in safeUp }
        val elevated = playable.count { b.groundAt(it) >= 3 }
        if (elevated > 0 && elevatedSafe == 0) checks += MapCheck("elevation-access", false, false, "raised ground can only be reached by climbing")
        if (elevated == 0) checks += MapCheck("elevation-present", false, false, "no raised ground on the table")
        if (below > 0) vNotes += "$below cells below the table (dug trenches)"

        val cats = listOf(
            CategoryScore("movement", 0.25, move.coerceIn(0.0, 1.0), moveNotes),
            CategoryScore("cover/LOS", 0.25, covS.coerceIn(0.0, 1.0), coverNotes),
            CategoryScore("objective", 0.20, objS.coerceIn(0.0, 1.0), objNotes),
            CategoryScore("fairness", 0.20, fair.coerceIn(0.0, 1.0), fairNotes),
            CategoryScore("visual", 0.10, visual.coerceIn(0.0, 1.0), vNotes),
        )
        fun sh(p: Pos) = full.fromLayout(p)
        val diag = MapDiagnostics(unreachable.map(::sh).toSet(), narrow.map(::sh).toSet(), longLanes.map { sh(it.first) to sh(it.second) },
            entrances.mapValues { e -> e.value.map(::sh) }, routes.mapValues { r -> r.value.map(::sh) }, coverCells.map(::sh).toSet())
        return MapQualityReport(id, checks, cats, metrics, diag)
    }

    /** The cheapest route from `start` to `goal` through a cost map, followed back from the goal. */
    private fun tracePath(b: Board, cost: Map<Pos, Int>, start: Pos, goal: Pos): List<Pos> {
        val out = ArrayList<Pos>(); var c = goal
        while (c != start && out.size < 400) {
            out += c
            val next = b.neighbors(c).filter { it in cost && cost.getValue(it) < cost.getValue(c) }.minByOrNull { cost.getValue(it) } ?: break
            c = next
        }
        out += start
        return out.reversed()
    }

    /**
     * The unbroken firing lanes along the rows of the table: for every row and every fourth start cell between the zones, how far a model there sees
     * along the row (run length in cells, start, end), longest first per row.
     */
    fun openLanes(b: Board, zone: Int, far: Int = zone): List<Triple<Int, Pos, Pos>> {
        val lanes = ArrayList<Triple<Int, Pos, Pos>>()
        for (y in 0 until b.height) {
            var best: Triple<Int, Pos, Pos>? = null
            for (x in zone until b.width - far step 3) {
                var e = x + 1
                while (e < b.width - far && b.passable(Pos(e, y)) && b.hasLos(Pos(x, y), Pos(e, y))) e++
                val run = e - x - 1
                if (run > 0 && (best == null || run > best.first)) best = Triple(run, Pos(x, y), Pos(e - 1, y))
            }
            if (best != null) lanes += best
        }
        return lanes
    }

    /** 1 inside [lo, hi], falling to 0 `fall` points outside it. */
    private fun bell(v: Double, lo: Double, hi: Double, fall: Double): Double = when { v in lo..hi -> 1.0; v < lo -> (1.0 - (lo - v) / fall).coerceIn(0.0, 1.0); else -> (1.0 - (v - hi) / fall).coerceIn(0.0, 1.0) }

    /** Number of separate groups (8-connected, each level of a deck by itself) among the cells. */
    private fun clusters(cs: List<Pos>): Int {
        val rest = cs.toMutableSet(); var n = 0
        while (rest.isNotEmpty()) {
            n++; val q = ArrayDeque<Pos>(); val s = rest.first(); q += s; rest -= s
            while (q.isNotEmpty()) { val c = q.removeFirst(); for (dx in -1..1) for (dy in -1..1) { val o = Pos(c.x + dx, c.y + dy, c.up); if (rest.remove(o)) q += o } }
        }
        return n
    }

    /** Cells at 1" or 2" ground that sit in a flat 2 x 2 block (the second level starts at 3"; 1"-2" ground is only ever a step). SCENARIOS-29: nor 1"-2" below the table, but for a dug trench's floor. */
    private fun flatSecondLevel(b: Board): List<Pos> {
        val out = ArrayList<Pos>()
        for (x in 0 until b.width - 1) for (y in 0 until b.height - 1) {
            val g = b.groundAt(Pos(x, y))
            if ((g in 1..2 || g in -2..-1 && b.at(Pos(x, y)) != Terrain.TRENCH) && b.groundAt(Pos(x + 1, y)) == g && b.groundAt(Pos(x, y + 1)) == g && b.groundAt(Pos(x + 1, y + 1)) == g) out += Pos(x, y)
        }
        return out
    }

    /**
     * SCENARIOS-7: how an objective piece protects its marker, or null: "ruin" (inside a ruined building of 20 cells or more), "redoubt" (on raised ground
     * of 3" or more: a redoubt, a command post, an upper floor) or "ring" (inside a ring of sandbags: the piece's sandbags lie on all four sides of the marker, its gaps aside).
     */
    fun protectionOf(b: Board, o: TerrainFeature): String? {
        val m = o.objectiveMarker ?: return null
        if (o.kind == FeatureKind.RUINED_BUILDING && o.area >= 20) return "ruin"
        if (b.groundAt(m) >= 3) return "redoubt"
        val bags = o.cells.filter { b.at(it) == Terrain.COVER && b.lookAt(it) == Look.SANDBAGS }
        val ring = bags.any { it.x < m.x } && bags.any { it.x > m.x } && bags.any { it.y < m.y } && bags.any { it.y > m.y }
        return if (ring) "ring" else null
    }

    /** SCENARIOS-7: the heights of the raised levels (3" or more) where a 2" x 2" block of flat ground stands clear of obstacles. */
    fun raisedLevels(b: Board): Set<Int> {
        val out = HashSet<Int>()
        for (x in 0 until b.width - 1) for (y in 0 until b.height - 1) {
            val g = b.groundAt(Pos(x, y))
            if (g >= 3 && listOf(Pos(x, y), Pos(x + 1, y), Pos(x, y + 1), Pos(x + 1, y + 1)).all { b.groundAt(it) == g && b.obstacleAt(it) == 0 && b.passable(it) }) out += g
        }
        return out
    }

    /**
     * SCENARIOS-14: the pieces standing within [Maps.TRENCH_CLEAR] inches of a trench, each with the zone parapet or the dug trench it crowds. Left out: smoke and
     * craters ([Maps.needsClearGround]), decks that cross a trench, pieces standing on one, scatter in a zone's corridor, and one length of dug trench beside the next.
     */
    fun trenchCrowders(b: Board): List<Pair<String, String>> {
        val dug = b.features.filter { it.kind == FeatureKind.TRENCH_CORRIDOR && !Maps.isZoneTrench(it) && isDug(b, it) }
        val trenches = b.features.filter { Maps.isParapet(it) } + dug
        if (trenches.isEmpty()) return emptyList()
        val near = HashMap<Pos, MutableSet<TerrainFeature>>(); val k = Maps.TRENCH_CLEAR
        for (t in trenches) for (c in t.cells) for (dx in -k..k) for (dy in -k..k) near.getOrPut(Pos(c.x + dx, c.y + dy)) { LinkedHashSet() } += t
        val ids = trenches.map { it.id }.toSet()
        fun zoned(c: Pos) = b.onBattlefield(c) && (c.x < b.fieldLeft + b.zoneDepth || c.x > b.fieldRight - b.zoneRight)
        fun spared(f: TerrainFeature) = !Maps.needsClearGround(f.kind) || Maps.isParapet(f) || Maps.isZoneTrench(f) || f.placedOnId in ids ||
            f.cells.all { it.up != 0 } && f.cells.any { b.at(it.flat) == Terrain.TRENCH } ||
            f.cells.all(::zoned) && f.w <= 2 && f.h <= 2 && f.kind in Maps.CORRIDOR_SCATTER
        return b.features.filterNot(::spared).flatMap { f ->
            f.cells.flatMap { near[it.flat] ?: emptySet<TerrainFeature>() }.toSet().filter { it.id != f.id && !(f in dug && it in dug) }.map { f.id to it.id } }
    }

    /** SCENARIOS-10: a trench dug into the table: some of its floor lies below 0". */
    fun isDug(b: Board, f: TerrainFeature): Boolean = b.trenchCells(f).any { b.groundAt(it) < 0 }

    /**
     * The widths, in inches, of a trench corridor measured across it at every position along it; empty for legacy sections of bare trench cells. SCENARIOS-7:
     * a cell's width is the side of the largest square of the trench's cells that holds it, so a junction's cross-saps are measured across their own run, not along the
     * corridor they join. A side is a wall when the ground just past the corridor (across its shorter run through the cell) stands 1" or more above the
     * floor: a raised bank, or the table beside a dug trench (SCENARIOS-10); a missing wall reads 99.
     */
    fun trenchWidths(b: Board, f: TerrainFeature): List<Int> {
        val tc = b.trenchCells(f)
        if (tc.isEmpty()) return emptyList()
        val set = tc.toHashSet()
        fun run(c: Pos, dx: Int, dy: Int): Pair<Pos, Pos> {
            var lo = c; while (Pos(lo.x - dx, lo.y - dy) in set) lo = Pos(lo.x - dx, lo.y - dy)
            var hi = c; while (Pos(hi.x + dx, hi.y + dy) in set) hi = Pos(hi.x + dx, hi.y + dy)
            return lo to hi
        }
        // the largest all-trench square with its top-left corner at each cell, then the largest square holding each cell
        val corner = HashMap<Pos, Int>()
        for (c in tc.sortedWith(compareByDescending<Pos> { it.y }.thenByDescending { it.x })) {
            val r = Pos(c.x + 1, c.y); val d = Pos(c.x, c.y + 1); val rd = Pos(c.x + 1, c.y + 1)
            corner[c] = 1 + minOf(corner[r] ?: 0, corner[d] ?: 0, corner[rd] ?: 0)
        }
        val width = HashMap<Pos, Int>()
        for ((c, k) in corner) for (i in 0 until k) for (j in 0 until k) { val q = Pos(c.x + i, c.y + j); if ((width[q] ?: 0) < k) width[q] = k }
        fun wall(side: Pos, floor: Int) = b.inBounds(side) && b.groundAt(side) >= floor + 1 && (b.groundAt(side) >= 1 || floor < 0)
        fun walled(c: Pos): Boolean {
            val (hl, hh) = run(c, 1, 0); val (vl, vh) = run(c, 0, 1)
            val across = if (hh.x - hl.x <= vh.y - vl.y) listOf(Pos(hl.x - 1, c.y) to hl, Pos(hh.x + 1, c.y) to hh) else listOf(Pos(c.x, vl.y - 1) to vl, Pos(c.x, vh.y + 1) to vh)
            return across.all { (side, end) -> wall(side, b.groundAt(end)) }
        }
        // one width per position along the trench (its longer extent), the widest square met there
        val horizontal = tc.maxOf { it.x } - tc.minOf { it.x } >= tc.maxOf { it.y } - tc.minOf { it.y }
        val out = ArrayList<Int>()
        for ((_, g) in (if (horizontal) tc.groupBy { it.x } else tc.groupBy { it.y })) {
            out += g.maxOf { width[it] ?: 1 }
            if (!g.all(::walled)) out += 99      // a side is missing: not a corridor between raised ground nor dug into the table
        }
        return out
    }
}

/** The TRENCH-terrain cells of a feature (a v1.1 corridor has them between its two banks; legacy sections are made of them alone). */
fun Board.trenchCells(f: TerrainFeature): List<Pos> = f.cells.filter { at(it) == Terrain.TRENCH }
