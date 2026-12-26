package tc.engine.sim

import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.platform.HashMap
import tc.engine.platform.Math

/**
 * What a generated table is built for: the table size, where the objectives go and how much of each kind of terrain it gets. A profile and a seed
 * always give the same table and the same quality report.
 */
data class MapProfile(
    val id: String,
    val name: String,
    /** Inches between the deployment zones, and across the table. */
    val playW: Int = 37, val playH: Int = 37, val zone: Int = 3,
    val scenarioId: String = "I",
    /** How far the four quarter objectives lie from the middle one, along and across the table. */
    val objectiveDx: Int = 7, val objectiveDy: Int = 8,
    /** 5 objective pieces for Claim No Man's Land; 0 for a table without objectives. */
    val objectiveFeatures: Int = 5,
    /** Pairs (a piece and its half-turn twin) of major pieces (on a strict table those past the ones it must have), of cover pieces and of extra hazards. */
    val majorPairs: IntRange = 5..7, val coverPairs: IntRange = 7..10, val hazardPairs: IntRange = 1..2,
    /** SCENARIOS-17: `smokeClouds` are rolled for but never placed, so a seed still gives the table it gave. */
    val trenchCorridors: Int = 0, val smokeClouds: Int = 0,
    /** The share of the table the pieces cover (a diagnostic, tuned by play-testing; not a rule). */
    val footprintPct: ClosedFloatingPointRange<Double> = 20.0..45.0,
    val maxAttempts: Int = 60,
    /** The least soft score (0-100) a table needs to be accepted. */
    val minScore: Double = 62.0,
    /** SCENARIOS-7: two raised levels (3"-4" and 5"+) and a mix of objective protections are hard checks (the hand-built tables and the generator's 36" ones). */
    val strictTables: Boolean = false,
) {
    val width: Int get() = playW + 2 * zone
    val height: Int get() = playH

    companion object {
        /** The table of the original No Man's Land: 43" x 37". */
        val LEGACY_43x37 = MapProfile("legacy-43x37", "No Man's Land 43x37")
        /**
         * SCENARIOS-5: the book's 36" square, 6" zones and 24" between them; Scenario I's quarter objectives 6" from a zone and 6" from an edge (Rulebook p.79).
         * SCENARIOS-7 P4: a No Man's Land table (p.32) of its own build ([MapGenerator.buildStrip]), sized for the 24" strip, the zones left free.
         */
        val SQUARE_36 = MapProfile("square-36", "No Man's Land 36x36", playW = 24, playH = 36, zone = 6, objectiveDx = 6, objectiveDy = 12,
            majorPairs = 0..2, coverPairs = 4..7, hazardPairs = 0..1, smokeClouds = 1, strictTables = true)
        /** SCENARIOS-25: the book's 48" square, 12" zones and 24" between them (Rulebook p.84). */
        val SQUARE_48 = MapProfile("square-48", "No Man's Land 48x48", playW = 24, playH = 48, zone = 12, objectiveDx = 6, objectiveDy = 14, majorPairs = 1..3, coverPairs = 7..10, hazardPairs = 1..2, strictTables = true)

        /** The profile a layout was made with, or one matching its size. */
        fun forLayout(l: MapLayout): MapProfile {
            val base = listOf(LEGACY_43x37, SQUARE_36, SQUARE_48).firstOrNull { it.width == l.w && it.height == l.h } ?: LEGACY_43x37.copy(id = "custom", playW = l.w - 2 * l.zone, playH = l.h, zone = l.zone)
            val markers = Maps.board(l).objectiveFeatures.size
            return base.copy(objectiveFeatures = markers, strictTables = l in Maps.places || l === Maps.armouredTrain || l.profileId == SQUARE_36.id || l.profileId == SQUARE_48.id)
        }
    }
}

sealed interface MapGenResult {
    val profile: MapProfile
    val seed: Long
    val attempts: Int
}

/** A construction attempt could not place a piece it had to place. */
class PlacementFailure(val what: String) : RuntimeException(what)

class MapGenSuccess(override val profile: MapProfile, override val seed: Long, override val attempts: Int, val layout: MapLayout, val report: MapQualityReport) : MapGenResult

/** The generator ran out of attempts: which hard checks failed how often, and the best table it saw. */
class MapGenFailure(
    override val profile: MapProfile, override val seed: Long, override val attempts: Int,
    val reasons: Map<String, Int>, val best: MapQualityReport?,
) : MapGenResult {
    override fun toString() = "map generation failed for ${profile.id} seed $seed after $attempts attempts: $reasons"
}

/**
 * The feature-first generator for tables made of terrain pieces, in the stages of the specification:
 * A load the profile, B lay a skeleton (the three route bands and the objective anchors), C place the five objective ruined halls first,
 * D place pairs of major pieces, E medium cover and obstacles (more of it near the objectives), F hazards, G elevation, H rasterise (the layout is the
 * list of pieces; [Maps.board] paints the cells and the feature layer), I validate and retry within a bounded number of attempts.
 * Every piece goes down together with its half-turn twin, so the two deployment edges meet the same table.
 */
object MapGenerator {
    fun generate(profile: MapProfile, seed: Long): MapGenResult {
        val failures = HashMap<String, Int>()
        var best: Pair<MapGenSuccess, Double>? = null
        var bestIllegal: MapQualityReport? = null
        for (attempt in 0 until profile.maxAttempts) {
            val layout = try { build(profile, seed, attempt) } catch (e: PlacementFailure) { failures["place:" + e.what] = (failures["place:" + e.what] ?: 0) + 1; null } ?: continue
            val report = MapValidator.validate(layout, profile)
            if (!report.hardPass) {
                for (f in report.hardFailures) failures[f.id] = (failures[f.id] ?: 0) + 1
                if (bestIllegal == null) bestIllegal = report
                continue
            }
            if (report.score >= profile.minScore) return MapGenSuccess(profile, seed, attempt + 1, layout, report)
            failures["score<${profile.minScore.toInt()}"] = (failures["score<${profile.minScore.toInt()}"] ?: 0) + 1
            if (best == null || report.score > best.second) best = MapGenSuccess(profile, seed, attempt + 1, layout, report) to report.score
        }
        return MapGenFailure(profile, seed, profile.maxAttempts, failures.entries.sortedBy { it.key }.associate { it.key to it.value }, best?.first?.report ?: bestIllegal)
    }

    /**
     * Placement bookkeeping: which cells are taken, with the table's half-turn twin of every piece taken too. [kept]: ground left clear beside the trenches
     * (SCENARIOS-14: [Maps.TRENCH_CLEAR] round a dug one; on a table of book zones, whose fronts are walls, pieces also stay that far from the [zone]).
     */
    private class Occupancy(val w: Int, val h: Int, zone: Int) {
        val taken = BooleanArray(w * h)
        val kept = BooleanArray(w * h)
        val zone = if (zone >= Maps.ZONE) zone + Maps.TRENCH_CLEAR else zone
        fun free(cells: Collection<Pos>, margin: Int): Boolean {
            for (c in cells) {
                if (c.x < zone || c.x >= w - zone || c.y < 0 || c.y >= h || kept[c.y * w + c.x]) return false
                for (dx in -margin..margin) for (dy in -margin..margin) {
                    val x = c.x + dx; val y = c.y + dy
                    if (x in 0 until w && y in 0 until h && taken[y * w + x]) return false
                }
            }
            return true
        }
        fun take(cells: Collection<Pos>) { for (c in cells) taken[c.y * w + c.x] = true }
        fun keep(cells: Collection<Pos>, margin: Int = 0) {
            for (c in cells) for (dx in -margin..margin) for (dy in -margin..margin) { val x = c.x + dx; val y = c.y + dy; if (x in 0 until w && y in 0 until h) kept[y * w + x] = true }
        }
    }

    private fun footprint(p: Piece, x: Int, y: Int) = p.cells.keys.map { Pos(x + it.x, y + it.y) }
    private fun twinFootprint(p: Piece, x: Int, y: Int, w: Int, h: Int) = p.cells.keys.map { Pos(w - 1 - (x + it.x), h - 1 - (y + it.y)) }

    /** The pool of cover pieces, 0-24. */
    private fun coverPiece(i: Int, rng: Rng): Piece {
        fun pick(a: Int, b: Int) = a + rng.nextInt(b - a + 1)
        return when (i) {
        0 -> TerrainPieces.barrels(); 1 -> TerrainPieces.crates(pick(2, 3)); 2 -> TerrainPieces.rocks(); 3 -> TerrainPieces.debris()
        4 -> TerrainPieces.sandbagsV(pick(3, 5)); 5 -> TerrainPieces.crateStack(); 6 -> TerrainPieces.pillar(); 7 -> TerrainPieces.wreck()
        8 -> TerrainPieces.lowWallV(pick(4, 6), "Hedge", gaps = setOf(pick(1, 2))); 9 -> TerrainPieces.ruinWallV(pick(3, 5), "Wall fragment", gaps = if (rng.nextInt(2) == 0) setOf(1) else emptySet())
        10 -> TerrainPieces.barricadeV(pick(2, 4)); 11 -> TerrainPieces.fenceV(pick(4, 6), gaps = setOf(pick(1, 2))); 12 -> TerrainPieces.columnRowV(pick(2, 3))
        13 -> TerrainPieces.wallL(pick(3, 4), pick(2, 3))
        // SCENARIOS-6: more sandbags, debris and battlefield clutter
        15 -> TerrainPieces.sandbagCurve(); 16 -> TerrainPieces.sandbagEmplacement(); 17 -> TerrainPieces.rubbleHeap(rng.nextInt(3))
        18 -> TerrainPieces.fallenBeams(); 19 -> TerrainPieces.wreckedCart(); 20 -> TerrainPieces.supplyDump(); 21 -> TerrainPieces.ammoBoxes(pick(2, 3))
        22 -> TerrainPieces.spentShells(); 23 -> TerrainPieces.wreckedGun(); 24 -> TerrainPieces.sandbagBank(pick(4, 6))
        else -> TerrainPieces.ledgeWallV(pick(4, 5))
    } }

    /** One construction of a table: the same (profile, seed, attempt) always gives the same layout. */
    fun build(profile: MapProfile, seed: Long, attempt: Int): MapLayout? {
        if (profile.strictTables) return buildStrip(profile, seed, attempt)
        val rng = SeededRng(seed * 1_000_003L + attempt * 7_919L + profile.id.hashCode())
        val W = profile.width; val H = profile.height; val zone = profile.zone
        val occ = Occupancy(W, H, zone)
        val placements = ArrayList<Placement>()
        val cx = W / 2; val cy = H / 2
        var n = 0
        fun nextId(prefix: String) = "$prefix-${++n}"
        fun pick(a: Int, b: Int) = a + rng.nextInt(b - a + 1)

        // ---- C: the objective ruined halls, placed first
        if (profile.objectiveFeatures >= 1) {
            val ws = (6..10).filter { (W - it) % 2 == 0 }; val hs = (6..8).filter { (H - it) % 2 == 0 }
            val pw = ws[rng.nextInt(ws.size)]; val ph = hs[rng.nextInt(hs.size)]
            val piece = TerrainPieces.objectiveRuin(pw, ph, rng.nextInt(3))
            val x0 = (W - pw) / 2; val y0 = (H - ph) / 2
            val marker = Pos(x0 + pw / 2, y0 + ph / 2)
            placements += Placement(piece, x0, y0, central = true, id = "obj-0", objective = marker)
            occ.take(footprint(piece, x0, y0))
        }
        if (profile.objectiveFeatures >= 5) {
            for ((k, sy) in listOf(-1, 1).withIndex()) {
                val ax = cx - profile.objectiveDx; val ay = cy + sy * profile.objectiveDy
                var placed = false
                repeat(40) {
                    if (placed) return@repeat
                    val pw = pick(7, 9); val ph = pick(6, 7)
                    val piece = TerrainPieces.objectiveRuin(pw, ph, rng.nextInt(3), "Ruined hall")
                    val x = ax - pw / 2 + pick(-1, 1); val y = ay - ph / 2 + pick(-1, 1)
                    val own = footprint(piece, x, y); val twin = twinFootprint(piece, x, y, W, H)
                    if (!occ.free(own, 1) || !occ.free(twin, 1)) return@repeat
                    if (own.any { o -> twin.any { t -> cheb(o, t) <= 1 } }) return@repeat
                    val marker = Pos(ax.coerceIn(x + 2, x + pw - 3), ay.coerceIn(y + 2, y + ph - 3))
                    val local = Pos(marker.x - x, marker.y - y)
                    val cell = piece.cells[local]
                    // the marker stands on bare floor: slide it to the nearest bare floor cell of the hall
                    val spot = if (cell != null && cell == Cell(Terrain.OPEN)) marker else piece.cells.filter { (_, c) -> c == Cell(Terrain.OPEN) }.keys
                        .filter { it.x in 2 until pw - 2 && it.y in 2 until ph - 2 }.minByOrNull { cheb(Pos(x + it.x, y + it.y), Pos(ax, ay)) }?.let { Pos(x + it.x, y + it.y) } ?: return@repeat
                    placements += Placement(piece, x, y, id = "obj-${k + 1}", objective = spot)
                    occ.take(own); occ.take(twin); placed = true
                }
                if (!placed) throw PlacementFailure("objective hall ${k + 1}")
            }
        }

        // trench corridors (v1.1, p.31), dug 3" below the table in the combat strip (SCENARIOS-10)
        repeat(profile.trenchCorridors) {
            var ok = false; var tries = 0
            while (!ok && tries++ < 250) {
                val piece = TerrainPieces.dugTrench(pick(9, 11), pick(2, 4))
                val x = pick(zone + 2, W - zone - piece.w - 2); val y = pick(1, H - piece.h - 1)
                val own = footprint(piece, x, y); val twin = twinFootprint(piece, x, y, W, H)
                if (!occ.free(own, Maps.TRENCH_CLEAR) || !occ.free(twin, Maps.TRENCH_CLEAR) || own.any { o -> twin.any { t -> cheb(o, t) <= 1 } }) continue
                placements += Placement(piece, x, y, id = nextId("trench")); occ.take(own); occ.take(twin); occ.keep(own + twin, Maps.TRENCH_CLEAR); ok = true
            }
            if (!ok) throw PlacementFailure("trench corridor")
        }

        // ---- D, F, G: pairs of major pieces; some pieces are required so the table always has every kind of ground
        fun majorPiece(i: Int): Piece = when (i) {
            0 -> TerrainPieces.hill(pick(8, 10), pick(8, 10), 3, "Raised ground")
            1 -> TerrainPieces.mesa(pick(5, 7), pick(3, 4), if (rng.nextInt(2) == 0) 3 else 6, "Rock shelf")
            2 -> TerrainPieces.cornerRuin("Corner ruin", rng.nextInt(3))
            3 -> TerrainPieces.craterField(pick(5, 8), pick(3, 5))
            4 -> TerrainPieces.wireField(pick(6, 9), pick(2, 3))
            5 -> TerrainPieces.ruinedBuilding("Ruined building")
            // lines of wall, sandbags and hedge run north-south, facing the deployment zones at the left and right edges
            6 -> TerrainPieces.ruinWallV(pick(5, 8), "Wall fragment", gaps = setOf(pick(2, 3)))
            7 -> TerrainPieces.brokenWallV(pick(5, 8))
            11 -> TerrainPieces.ledgeWallV(pick(5, 7))
            12 -> TerrainPieces.wallL(pick(4, 6), pick(3, 4))
            8 -> TerrainPieces.colonnade(if (rng.nextInt(2) == 0) 9 else 11)
            9 -> TerrainPieces.swamp(pick(5, 7), pick(4, 5))
            10 -> TerrainPieces.mesa(pick(5, 7), pick(3, 4), 6, "Rock shelf")
            // SCENARIOS-6: masonry (climbed, p.30), the barracks, statues (landmarks, p.30), the redoubt and wrecks
            13 -> TerrainPieces.barracks()
            14 -> TerrainPieces.masonryWall(pick(4, 8), pick(3, 4))
            15 -> TerrainPieces.buttressedWall(pick(5, 8))
            16 -> TerrainPieces.windowWall(pick(5, 8))
            17 -> TerrainPieces.firingStepWall(pick(4, 7))
            18 -> TerrainPieces.rampart(pick(5, 7))
            19 -> TerrainPieces.StatueFigure.values()[rng.nextInt(TerrainPieces.StatueFigure.values().size)].let { TerrainPieces.statue(it, pick(2, 3), pick(2, 3), rubble = rng.nextInt(2) == 0) }
            20 -> TerrainPieces.redoubt(pick(6, 8))
            21 -> TerrainPieces.wreckedTank()
            22 -> TerrainPieces.wreckedTransport()
            else -> TerrainPieces.cornerRuin("Corner ruin", rng.nextInt(3))
        }
        val required = listOf(0, 10, 2, 3, 4)
        val extra = listOf(1, 2, 3, 4, 5, 6, 7, 11, 12, 8, 9, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22)
        val nMajor = pick(profile.majorPairs.first, profile.majorPairs.last)
        val kinds = (required + List(maxOf(0, nMajor - required.size)) { extra[rng.nextInt(extra.size)] }).take(maxOf(nMajor, required.size))
        for ((ki, k) in kinds.withIndex()) {
            var ok = false
            var tries = 0
            while (!ok && tries++ < 250) {
                val piece = majorPiece(k)
                val x = pick(zone, W - zone - piece.w); val y = pick(0, H - piece.h)
                val own = footprint(piece, x, y); val twin = twinFootprint(piece, x, y, W, H)
                val margin = 1 + rng.nextInt(2)
                if (!occ.free(own, margin) || !occ.free(twin, margin)) continue
                if (own.any { o -> twin.any { t -> cheb(o, t) <= margin } }) continue
                placements += Placement(piece, x, y, id = nextId("maj"))
                occ.take(own); occ.take(twin); ok = true
            }
            if (!ok && ki < required.size) throw PlacementFailure("required piece $k ${majorPiece(k).name}")          // the required kinds of ground must all be on the table
        }
        // ---- E: medium cover; about half of it within 3"-8" of an objective, so a holder always has something to fight behind
        val markers = placements.filter { it.objective != null }.map { it.objective!! }
        fun coverPiece(i: Int): Piece = coverPiece(i, rng)
        val nCover = pick(profile.coverPairs.first, profile.coverPairs.last)
        for (i in 0 until nCover) {
            var ok = false; var tries = 0
            val near = markers.isNotEmpty() && i % 2 == 0
            while (!ok && tries++ < 80) {
                val piece = coverPiece(rng.nextInt(25))
                val x: Int; val y: Int
                if (near) {
                    val m = markers[rng.nextInt(markers.size)]
                    x = m.x + pick(-8, 8) - piece.w / 2; y = m.y + pick(-8, 8) - piece.h / 2
                    if (cheb(Pos(x + piece.w / 2, y + piece.h / 2), m) < 4) continue
                } else { x = pick(zone, W - zone - piece.w); y = pick(0, H - piece.h) }
                if (x < zone || x + piece.w > W - zone || y < 0 || y + piece.h > H) continue
                val own = footprint(piece, x, y); val twin = twinFootprint(piece, x, y, W, H)
                if (!occ.free(own, 1) || !occ.free(twin, 1) || own.any { o -> twin.any { t -> cheb(o, t) <= 1 } }) continue
                placements += Placement(piece, x, y, id = nextId("cov")); occ.take(own); occ.take(twin); ok = true
            }
        }
        // ---- stage: break the long firing lanes (few rows may give a model 24" or more of unbroken sight along them); breakers are sight-blocking pieces and go down in pairs
        fun draft(): MapLayout = MapLayout("draft", "draft", W, H, placements, madeFor = listOf(profile.scenarioId), zone = zone, digs = zone <= Maps.ZONE)
        repeat(16) {
            val lane = MapValidator.openLanes(Maps.board(draft()).layoutView(), zone).filter { it.first >= MapValidator.LONG_LANE }.maxByOrNull { it.first } ?: return@repeat
            var ok = false; var tries = 0
            while (!ok && tries++ < 60) {
                val piece = when (rng.nextInt(10)) { 0 -> TerrainPieces.wreck(); 1 -> TerrainPieces.crateStack(); 2, 3 -> TerrainPieces.wallL(pick(3, 5), pick(2, 3)); 4 -> TerrainPieces.ledgeWallV(pick(4, 6)); 5 -> TerrainPieces.ruinWallV(pick(3, 5)); 6 -> TerrainPieces.pillar(); 7 -> TerrainPieces.brokenWallV(pick(4, 6)); else -> TerrainPieces.ruinWallV(pick(4, 6)) }
                val x = pick(lane.second.x + 3, maxOf(lane.second.x + 3, lane.third.x - 3 - piece.w + 1)); val y = lane.second.y - pick(0, piece.h - 1)
                if (x < zone || x + piece.w > W - zone || y < 0 || y + piece.h > H) continue
                val own = footprint(piece, x, y); val twin = twinFootprint(piece, x, y, W, H)
                if (!occ.free(own, 1) || !occ.free(twin, 1) || own.any { o -> twin.any { t -> cheb(o, t) <= 1 } }) continue
                placements += Placement(piece, x, y, id = nextId("brk")); occ.take(own); occ.take(twin); ok = true
            }
        }
        // extra hazards
        repeat(pick(profile.hazardPairs.first, profile.hazardPairs.last)) {
            var ok = false; var tries = 0
            while (!ok && tries++ < 60) {
                val piece = if (rng.nextInt(2) == 0) TerrainPieces.craterField(pick(4, 6), pick(3, 4)) else TerrainPieces.wireField(pick(5, 7), 2)
                val x = pick(zone, W - zone - piece.w); val y = pick(0, H - piece.h)
                val own = footprint(piece, x, y); val twin = twinFootprint(piece, x, y, W, H)
                if (!occ.free(own, 1) || !occ.free(twin, 1) || own.any { o -> twin.any { t -> cheb(o, t) <= 1 } }) continue
                placements += Placement(piece, x, y, id = nextId("haz")); occ.take(own); occ.take(twin); ok = true
            }
        }
        // SCENARIOS-17: no smoke on a table (Christian, 2026-12-23), but its rolls are still made, so a seed gives the other pieces it always gave
        repeat(profile.smokeClouds) {
            val piece = TerrainPieces.smokeCloud(pick(3, 5), pick(2, 3))
            for (t in 0 until 40) {
                val x = pick(zone + 3, W - zone - piece.w - 3); val y = pick(1, H - piece.h - 1)
                if (markers.any { m -> cheb(m, Pos(x + piece.w / 2, y + piece.h / 2)) < 7 }) continue
                nextId("smoke"); break
            }
        }

        // ---- H: the table
        val layout = MapLayout(
            "${profile.id}-$seed", "${profile.name} #$seed", W, H, placements,
            blurb = "Generated for ${profile.name} from seed $seed.",
            levels = emptyList(), scene = SCENE, logic = LOGIC, madeFor = listOf(profile.scenarioId),
            fixedTournamentLayout = true, profileId = profile.id, seed = seed, zone = zone, digs = zone <= Maps.ZONE,
        )
        return layout.withLevels()
    }

    /** A piece for an objective, and where its marker stands on it. */
    private class Protection(val piece: Piece, val mx: Int, val my: Int, val up: Int = 0)

    /**
     * SCENARIOS-7 P4: a No Man's Land table (Rulebook p.32) on the book's 24" strip. The objectives first, each protected in its own way (a sandbag ring, a
     * redoubt, a ruined building; at least two kinds on a table), then the pieces every such table has: a platform at 5"-6" and one at 3" (p.29, Two (or
     * More) Levels), a ruin, wire, broken ground, a landmark, each with its half-turn twin; then extra pieces and cover while there is room, and last the decks (MOVE-17 P7, [bridges]).
     * Nothing stands in a zone, nor in front of the gaps the models walk out by. A piece goes to one of all the spots it fits, 2" clear of the
     * others where it can and 1" where it cannot, and 2" clear of the trenches always (SCENARIOS-14), whose walls get room for a thick section.
     */
    private fun buildStrip(profile: MapProfile, seed: Long, attempt: Int): MapLayout {
        val rng = SeededRng(seed * 1_000_003L + attempt * 7_919L + profile.id.hashCode())
        val W = profile.width; val H = profile.height; val zone = profile.zone
        val occ = Occupancy(W, H, zone)
        val placements = ArrayList<Placement>()
        var n = 0
        fun nextId(prefix: String) = "$prefix-${++n}"
        fun pick(a: Int, b: Int) = a + rng.nextInt(b - a + 1)
        val exits = Maps.zoneTrenchGaps(H)
        fun atExit(cells: List<Pos>) = cells.any { it.y in exits && (it.x < zone + 2 || it.x >= W - zone - 2) }
        fun fits(p: Piece, x: Int, y: Int, margin: Int): Boolean {
            val own = footprint(p, x, y); val twin = twinFootprint(p, x, y, W, H)
            return !atExit(own) && occ.free(own, margin) && occ.free(twin, margin) && own.none { o -> twin.any { t -> cheb(o, t) <= margin } }
        }
        fun put(p: Piece, at: Pos, id: String, marker: Pos? = null) {
            placements += Placement(p, at.x, at.y, id = id, objective = marker)
            occ.take(footprint(p, at.x, at.y)); occ.take(twinFootprint(p, at.x, at.y, W, H))
        }
        /** Puts the piece on one of the spots it fits (those [ok] takes), or says it found none. */
        fun place(p: Piece, prefix: String, margins: List<Int> = listOf(2, 1), ok: (Int, Int) -> Boolean = { _, _ -> true }): Boolean {
            for (m in margins) {
                val spots = ArrayList<Pos>()
                for (x in zone..W - zone - p.w) for (y in 0..H - p.h) if (ok(x, y) && fits(p, x, y, m)) spots += Pos(x, y)
                if (spots.isNotEmpty()) { put(p, spots[rng.nextInt(spots.size)], nextId(prefix)); return true }
            }
            return false
        }

        // ---- the objectives: the middle one a redoubt or a ruin, the quarters a sandbag ring and (three times in four) the kind the middle is not
        fun ruin(): Protection = when (rng.nextInt(4)) {
            0 -> Protection(TerrainPieces.ruinedBuilding(), 3, 4)
            1 -> Protection(TerrainPieces.barracks(deck = true), 2, 2, up = 1)     // MOVE-17 P7: room under the upper floor
            else -> Protection(TerrainPieces.objectiveRuin(8, 6, rng.nextInt(3)), 4, 3)
        }
        val redoubtInMiddle = rng.nextInt(2) == 0
        if (profile.objectiveFeatures >= 1) {
            val p = if (redoubtInMiddle) TerrainPieces.redoubt(6) else TerrainPieces.objectiveRuin(if (rng.nextInt(3) == 0) 10 else 8, 6, rng.nextInt(3))
            placements += Placement(p, (W - p.w) / 2, (H - p.h) / 2, central = true, id = "obj-0", objective = Pos(W / 2, H / 2))
            occ.take(footprint(p, (W - p.w) / 2, (H - p.h) / 2))
        }
        var ruinedPair = false
        if (profile.objectiveFeatures >= 5) {
            val ring = TerrainPieces.sandbagRing(if (rng.nextInt(2) == 0) 5 else 7).let { Protection(it, it.w / 2, it.h / 2) }
            ruinedPair = redoubtInMiddle != (rng.nextInt(4) == 0)
            val other = if (ruinedPair) ruin() else TerrainPieces.redoubt(pick(6, 7)).let { Protection(it, it.w / 2, it.h / 2) }
            val quarters = if (rng.nextInt(2) == 0) listOf(ring, other) else listOf(other, ring)
            for ((k, q) in quarters.withIndex()) {
                val ax = W / 2 - profile.objectiveDx; val ay = if (k == 0) H / 2 - profile.objectiveDy else H / 2 + profile.objectiveDy - 1      // BOOK_OBJECTIVES
                val spots = ArrayList<Pos>()
                for (dx in -1..1) for (dy in -1..1) { val x = ax + dx - q.mx; val y = ay + dy - q.my; if (x >= zone && y >= 0 && y + q.piece.h <= H && fits(q.piece, x, y, 2)) spots += Pos(x, y) }
                if (spots.isEmpty()) throw PlacementFailure("objective ${q.piece.name}")
                val at = spots[rng.nextInt(spots.size)]
                put(q.piece, at, "obj-${k + 1}", Pos(at.x + q.mx, at.y + q.my, q.up))
            }
        }

        // ---- the ground every table has. The platforms stand on their own side of the middle, their parapets facing the enemy
        fun must(p: Piece, prefix: String = "maj", ok: (Int, Int) -> Boolean = { _, _ -> true }) { if (!place(p, prefix, ok = ok)) throw PlacementFailure("required piece ${p.name}") }
        fun own(p: Piece): (Int, Int) -> Boolean = { x, _ -> 2 * x + p.w <= W }
        repeat(profile.trenchCorridors) { val t = if (rng.nextInt(2) == 0) TerrainPieces.dugTrenchV(pick(8, 11)) else TerrainPieces.dugTrench(pick(8, 11))
            if (!place(t, "trench", listOf(Maps.TRENCH_CLEAR))) throw PlacementFailure("required piece ${t.name}")
            placements.last().let { p -> occ.keep(footprint(t, p.x, p.y) + twinFootprint(t, p.x, p.y, W, H), Maps.TRENCH_CLEAR) } }
        // SCENARIOS-14: room for one section of the zone's wall to be 3" or 4" thick (Maps.wallThickness), where the pieces so far leave it
        fun front(run: IntRange, extra: Int) = (run.first - Maps.TRENCH_CLEAR..run.last + Maps.TRENCH_CLEAR).filter { it in 0 until H }.flatMap { y -> (zone until zone + extra + Maps.TRENCH_CLEAR).map { Pos(it, y) } }
        val sections = Maps.zoneTrenchRuns(H, zone) { false }.map { run -> run to (Maps.MAX_WALL - Maps.PARAPET downTo 1).firstOrNull { e -> front(run, e).none { occ.taken[it.y * W + it.x] } } }.filter { it.second != null }
        if (sections.isNotEmpty()) sections[rng.nextInt(sections.size)].let { (run, most) -> front(run, pick(1, most!!)).let { c -> occ.keep(c); occ.keep(c.map { Pos(W - 1 - it.x, H - 1 - it.y) }) } }
        fun tower() = TerrainPieces.scaffoldTower(4, 5, ladders = rng.nextInt(3) > 0)
        val high = when (rng.nextInt(3)) {
            0 -> TerrainPieces.scaffoldTower(4, 5)
            1 -> TerrainPieces.bastion(pick(6, 7), pick(5, 7), 6)
            else -> TerrainPieces.mesa(pick(5, 6), 4, 6, "Rock shelf")
        }
        must(high, ok = own(high))
        val low = if (rng.nextInt(3) == 0) TerrainPieces.mesa(pick(5, 6), 4, 3, "Rock shelf") else TerrainPieces.gunDeck(6, pick(4, 5))
        must(low, ok = own(low))
        if (!ruinedPair) must(TerrainPieces.cornerRuin("Corner ruin", rng.nextInt(3)))
        must(TerrainPieces.wireField(pick(5, 7), 2))
        must(if (rng.nextInt(3) == 0) TerrainPieces.swamp(pick(5, 6), 4) else TerrainPieces.craterField(pick(3, 5), pick(3, 5)))
        must(TerrainPieces.statue(TerrainPieces.StatueFigure.values()[rng.nextInt(TerrainPieces.StatueFigure.values().size)], 2, pick(2, 3)))

        // ---- extra pieces, where there is room
        repeat(pick(profile.majorPairs.first, profile.majorPairs.last)) {
            val p = when (rng.nextInt(10)) {
                0, 1 -> tower()
                2 -> TerrainPieces.cornerRuin("Corner ruin", rng.nextInt(3))
                3 -> TerrainPieces.masonryWall(pick(4, 6), pick(3, 4))
                4 -> TerrainPieces.buttressedWall(5)
                5 -> TerrainPieces.windowWall(pick(5, 6))
                6 -> TerrainPieces.firingStepWall(pick(4, 6))
                7 -> TerrainPieces.wreckedTank()
                8 -> TerrainPieces.wreckedTransport()
                else -> TerrainPieces.brokenWallV(pick(5, 7))
            }
            place(p, "maj")
        }
        repeat(pick(profile.hazardPairs.first, profile.hazardPairs.last)) { place(if (rng.nextInt(2) == 0) TerrainPieces.craterField(pick(3, 4), pick(3, 4)) else TerrainPieces.wireField(5, 2), "haz") }
        // ---- cover, every other pair within 8" of an objective
        val markers = placements.mapNotNull { it.objective }
        for (i in 0 until pick(profile.coverPairs.first, profile.coverPairs.last)) {
            val p = coverPiece(rng.nextInt(24), rng)          // not the sandbag bank: its flat 1" top is no level (the validator's second-level)
            place(p, "cov", listOf(1)) { x, y -> i % 2 == 1 || markers.isEmpty() || markers.any { cheb(Pos(x + p.w / 2, y + p.h / 2), it) <= 8 } }
        }
        // ---- SCENARIOS-25: a deep zone has level ground behind its trench; pieces stand there too, 2" clear of the trench's rear bank
        val rear = zone - Maps.ZONE - Maps.TRENCH_CLEAR
        if (rear > 0) repeat(pick(3, 5)) {
            val p = when (rng.nextInt(7)) {
                0 -> TerrainPieces.scaffoldTower(4, 5); 1 -> TerrainPieces.craterField(4, 4); 2 -> TerrainPieces.supplyDump(); 3 -> TerrainPieces.crateStack()
                4 -> PlacePieces.building("gardeners-lodge").with(name = "Ruined house"); 5 -> TerrainPieces.sandbagEmplacement(); else -> TerrainPieces.rubbleHeap(0)
            }
            val spots = (0..rear - p.w).flatMap { x -> (0..H - p.h).map { Pos(x, it) } }.filter { at -> footprint(p, at.x, at.y).all { c -> (-3..3).all { dx -> (-3..3).all { dy ->
                Pos(c.x + dx, c.y + dy).let { q -> q.x !in 0 until W || q.y !in 0 until H || !occ.taken[q.y * W + q.x] } } } } }
            if (spots.isNotEmpty()) put(p, spots[rng.nextInt(spots.size)], nextId("rear"))
        }
        // ---- SCENARIOS-17: no smoke on a table (Christian, 2026-12-23), but its rolls and its failure stay, so a seed gives the other pieces it always gave
        repeat(profile.smokeClouds) {
            val p = TerrainPieces.smokeCloud(4, 3)
            val spots = ArrayList<Pos>()
            for (x in zone + 1..W - zone - p.w - 1) for (y in 1..H - p.h - 1) {
                val own = footprint(p, x, y)
                if (markers.none { m -> own.any { cheb(it, m) < 3 || cheb(it, Pos(W - 1 - m.x, H - 1 - m.y)) < 3 } } && own.none { o -> twinFootprint(p, x, y, W, H).any { cheb(o, it) <= 1 } }) spots += Pos(x, y)
            }
            if (spots.isEmpty()) throw PlacementFailure("smoke")
            rng.nextInt(spots.size); nextId("smoke")
        }
        // ---- MOVE-17 P7: the decks, last, so every roll and piece above is what it was without them. No room for one is no failure
        fun ground() = Maps.board(MapLayout("draft", "draft", W, H, placements, zone = zone)).layoutView()
        fun some(c: List<Placement>) = c.isNotEmpty() && placements.add(c[rng.nextInt(c.size)].let { Placement(it.piece, it.x, it.y, id = nextId("deck")) })
        if (!some(bridges(ground(), zone, ::atExit))) (8 downTo 5).any { place(TerrainPieces.catwalk(it), "deck", listOf(1)) }
        for (t in placements.filter { it.piece.featureKind == FeatureKind.TRENCH_CORRIDOR }) some(duckboards(ground(), t))
        return MapLayout(
            "${profile.id}-$seed", "${profile.name} #$seed", W, H, placements, blurb = "Generated for ${profile.name} from seed $seed.",
            scene = STRIP_SCENE, logic = STRIP_LOGIC, madeFor = listOf(profile.scenarioId), fixedTournamentLayout = true, profileId = profile.id, seed = seed, zone = zone,
        ).withLevels()
    }

    /**
     * MOVE-17 P7: the bridges that fit on a table without them (Rulebook p.29: levels "linked by ramshackle walkways and bridges"): between two pieces of
     * raised ground 3" or higher, over a straight gap of 1"-5" with nothing in it as high as the bridge, their tops at most 2" apart. The bridge is level with the
     * lower top, or 1" above it when they are 2" apart, so every step along it is 1" at most (over a parapet too). 2" wide where one fits, else 1".
     */
    private fun bridges(b: Board, zone: Int, atExit: (List<Pos>) -> Boolean): List<Placement> {
        fun platform(p: Pos): TerrainFeature? = if (!b.inBounds(p) || b.groundAt(p) < 3 || !b.passable(p)) null else b.featureAt(p)?.takeIf { it.kind == FeatureKind.RAISED_GROUND }
        // the edge cell a bridge ends on is clear, or a parapet with clear ground behind it
        fun landing(edge: Pos, dx: Int, dy: Int): Boolean = b.obstacleAt(edge) == 0 ||
            (b.obstacleAt(edge) == 1 && Pos(edge.x + dx, edge.y + dy).let { platform(it) == platform(edge) && b.groundAt(it) == b.groundAt(edge) && b.obstacleAt(it) == 0 })
        for (wide in 2 downTo 1) {
            val out = ArrayList<Placement>()
            for (vertical in listOf(false, true)) for (len in 1..5) {
                val dx = if (vertical) 0 else 1; val dy = 1 - dx
                val w = if (vertical) wide else len; val h = if (vertical) len else wide
                for (x in zone..b.width - zone - w) for (y in 0..b.height - h) {
                    val starts = (0 until wide).map { Pos(x + it * dy - dx, y + it * dx - dy) }                    // the last cells of the near platform
                    val ends = starts.map { Pos(it.x + dx * (len + 1), it.y + dy * (len + 1)) }
                    val from = platform(starts[0]) ?: continue; val to = platform(ends[0]) ?: continue
                    if (from == to || starts.any { platform(it) != from } || ends.any { platform(it) != to }) continue
                    val tops = (starts + ends).map { b.groundAt(it) }
                    val low = tops.min(); val top = if (tops.max() - low == 2) low + 1 else low
                    if (tops.max() - low > 2 || (starts + ends).any { Math.abs(b.heightAt(it) - top) > 1 }) continue
                    if (starts.any { !landing(it, -dx, -dy) } || ends.any { !landing(it, dx, dy) }) continue
                    val cells = (0 until w).flatMap { i -> (0 until h).map { j -> Pos(x + i, y + j) } }
                    if (atExit(cells) || cells.any { !b.passable(it) || b.groundAt(it) > 0 || b.heightAt(it) >= top || b.deckOver(it) != null || b.featureAt(it)?.isObjective == true }) continue
                    if (cells.any { c -> cells.any { cheb(c, Pos(b.width - 1 - it.x, b.height - 1 - it.y)) <= 1 } }) continue      // clear of its twin
                    out += Placement(TerrainPieces.bridge(len, wide, top, vertical), x, y)
                }
            }
            if (out.isNotEmpty()) return out
        }
        return emptyList()
    }

    /** MOVE-17 P7: where duckboards 2" wide cross the dug trench [t] at table level: over its full depth, clear level ground at both ends. */
    private fun duckboards(b: Board, t: Placement): List<Placement> {
        val along = t.piece.w > t.piece.h          // the trench runs east-west, so the boards north-south
        val len = minOf(t.piece.w, t.piece.h)
        val depth = t.piece.cells.values.minOf { it.h }
        fun clear(p: Pos) = b.inBounds(p) && b.passable(p) && !b.dangerous(p) && b.heightAt(p) == 0 && b.deckOver(p) == null
        return (0 until maxOf(t.piece.w, t.piece.h) - 1).mapNotNull { i ->
            val x = if (along) t.x + i else t.x; val y = if (along) t.y else t.y + i
            val rows = (0..1).map { k -> (-1..len).map { j -> if (along) Pos(x + k, y + j) else Pos(x + j, y + k) } }
            if (rows.all { r -> clear(r.first()) && clear(r.last()) && r.subList(1, len + 1).all { b.groundAt(it) == depth && b.deckOver(it) == null } }) Placement(TerrainPieces.bridge(len, 2, 0, along), x, y) else null
        }
    }

    private const val STRIP_SCENE = "map.generated_scene"
    private const val STRIP_LOGIC = "map.generated_logic"
    private const val SCENE = "A shelled strip of ground between two lines: ruined halls hold the objectives, with shell holes, wire, wall stubs and cover scattered round them."
    private const val LOGIC = "Five ruined halls hold the objectives, each with several doors, so no objective has a single approach. Three routes (north, middle, south) stay open for every base size. Cover pieces sit within a short dash of each objective, wall fragments and wrecks break the long firing lanes, hazards leave a way round, and raised ground is reached by ramps so it can be fought over. Every piece has a twin turned half way round the table: neither side has the better ground."
}

/** The raised levels (3" and above) a layout's table has, read off its board. */
fun MapLayout.withLevels(): MapLayout {
    val b = Maps.board(this).layoutView()   // SCENARIOS-11, SCENARIOS-12: the rim and the parapets are no level
    // flat levels: heights with at least 4 cells that have two orthogonal neighbours at the same height (a platform top, not a stair or a slope)
    val flatCells = HashMap<Int, Int>()
    for (x in 0 until b.width) for (y in 0 until b.height) {
        val g = b.groundAt(Pos(x, y)); if (g < 3 || Maps.isZoneBank(b.featureAt(Pos(x, y)))) continue
        val same = listOf(Pos(x + 1, y), Pos(x - 1, y), Pos(x, y + 1), Pos(x, y - 1)).count { b.inBounds(it) && b.groundAt(it) == g }
        if (same >= 2) flatCells[g] = (flatCells[g] ?: 0) + 1
    }
    val lv = flatCells.filter { it.value >= 4 }.keys.sorted()
    return with(levels = lv.takeLast(3))
}
