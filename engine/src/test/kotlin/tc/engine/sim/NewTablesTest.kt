package tc.engine.sim

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Flat tops at 3" or more where a 60mm base and two more models stand (a 3" x 3" clear block and 16 cells or more), and how each is reached. */
internal fun platforms(b: Board): List<Set<Pos>> {
    val seen = HashSet<Pos>(); val out = ArrayList<Set<Pos>>()
    fun ok(p: Pos) = b.inBounds(p) && b.groundAt(p) >= 3 && b.passable(p) && b.at(p) != Terrain.TRENCH && !b.isParapet(p)
    for (x in 0 until b.width) for (y in 0 until b.height) {
        val s = Pos(x, y); if (s in seen || !ok(s)) continue
        val h = b.groundAt(s); val comp = HashSet<Pos>(); val q = ArrayDeque(listOf(s)); seen += s
        while (q.isNotEmpty()) { val c = q.removeFirst(); comp += c
            for (n in listOf(Pos(c.x + 1, c.y), Pos(c.x - 1, c.y), Pos(c.x, c.y + 1), Pos(c.x, c.y - 1))) if (n !in seen && ok(n) && b.groundAt(n) == h) { seen += n; q += n } }
        val block = comp.any { c -> (0..2).all { i -> (0..2).all { j -> Pos(c.x + i, c.y + j).let { it in comp && b.obstacleAt(it) == 0 } } } }
        if (block && comp.size >= 16) out += comp
    }
    return out
}

/** How many pieces of a kind the book counts (p.32: a piece over 8" counts as two). */
private fun count(b: Board, pred: (TerrainFeature) -> Boolean) = b.features.filter { !Maps.isParapet(it) && pred(it) }.sumOf { if (maxOf(it.w, it.h) > 8) 2 else 1 }.toInt()

/** Rulebook p.32, No Man's Land: how many pieces of each kind of terrain it asks two of stand on the table. */
internal fun noMansLandCounts(b: Board): Map<String, Int> {
    fun has(t: Terrain) = { f: TerrainFeature -> f.cells.any { b.at(it) == t } }
    return mapOf(
        "dangerous" to count(b, has(Terrain.DANGEROUS)), "difficult" to count(b, has(Terrain.DIFFICULT)),
        "landmarks" to count(b) { it.kind == FeatureKind.LANDMARK }, "raised ground" to count(b) { it.kind == FeatureKind.RAISED_GROUND },
        "ruined buildings" to count(b) { it.kind == FeatureKind.RUINED_BUILDING || it.kind == FeatureKind.RUINED_CORNER },
        "smoke" to count(b) { it.kind == FeatureKind.SMOKE }, "trenches" to count(b) { it.kind == FeatureKind.TRENCH_CORRIDOR },
    )
}

/** What a No Man's Land table is short of: two of each kind (p.32) but smoke, of which it has none (SCENARIOS-17: only a Smokescreen makes it; Christian, 2026-12-23). */
internal fun noMansLandMisses(b: Board): Map<String, Int> = noMansLandCounts(b).filter { (kind, n) -> if (kind == "smoke") n != 0 else n < 2 }

/** The table with a smoke cloud and its twin added (a cell of the left one at ([x], [y])): no table has smoke of its own, but the rule stays (Rulebook p.31). */
internal fun MapLayout.withSmoke(x: Int, y: Int): MapLayout = with(placements = placements + Placement(TerrainPieces.smokeCloud(4, 3), x, y, id = "smoke"))

internal fun smokeCells(b: Board): Set<Pos> = (0 until b.width * b.height).map { Pos(it % b.width, it / b.width) }.filter { b.isSmoke(it) }.toSet()

/** SCENARIOS-7 P2: the six new tables (Rulebook p.29-32, p.77): their levels and platforms, protected objectives and the book's archetype counts. */
class NewTablesTest {
    private val archetype = mapOf(
        "gallows-redoubt" to "No Man's Land", "cinder-shelf" to "No Man's Land",
        "barracks-row" to "Decimated Ruins", "shattered-abbey" to "Decimated Ruins",
        "forward-saps" to "Trench Lines", "crossing-saps" to "Trench Lines",
    )

    @Test fun `there are six new tables, two for each book archetype p32`() {
        assertEquals(archetype.keys.toList(), Maps.newTables.map { it.id })
        assertEquals(mapOf("No Man's Land" to 2, "Decimated Ruins" to 2, "Trench Lines" to 2), archetype.values.groupingBy { it }.eachCount())
        for (l in Maps.newTables) assertTrue(l in Maps.all && Maps.byId(l.id) === l, l.id)
    }

    /** SCENARIOS-17 (Christian, 2026-12-23): smoke comes from a Smokescreen alone, though Rulebook p.32 suggests it for No Man's Land. */
    @Test fun `no table of the collection has smoke`() {
        for (l in Maps.all) assertEquals(emptySet(), smokeCells(Maps.board(l)), l.id)
    }

    @Test fun `each new table passes the validator for every base size p77`() {
        for (l in Maps.newTables) {
            val r = MapValidator.validate(l)
            assertTrue(r.hardPass, "${l.id}: ${r.hardFailures.map { it.id + ": " + it.message }}")
            // 60mm and 80mm bases have every route too (their checks are warnings, here they must pass)
            assertEquals(emptyList(), r.checks.filter { it.id.startsWith("route-") && !it.passed }.map { it.id }, l.id)
            for (id in listOf("zone-exit", "objectives-reachable", "no-unreachable-cells", "deck-room", "trench-clear", "two-levels", "objectives-protected", "objective-protection-kinds", "objective-access"))
                assertTrue(r.checks.first { it.id == id }.passed, "${l.id}: $id")
        }
    }

    @Test fun `each new table has two raised levels and three platforms, reached by stairs, ramps or ladders, some only by climbing p29`() {
        val data = GameData.loadBundled(); val cache = OddsCache(data)
        val climbedOnly = ArrayList<String>()
        for (l in Maps.newTables) {
            val b = Maps.board(l)
            val tops = platforms(b)
            val heights = tops.map { b.groundAt(it.first()) }.toSet()
            assertTrue(3 in heights && heights.any { it in 5..6 }, "${l.id}: platforms at $heights")
            assertTrue(tops.size >= 3, "${l.id}: ${tops.size} platforms")
            // walked up without a Risky climb (stairs, ramps, ladders: MOVE-5), from the left zone
            val probe = ModelState(0, 0, 0, data.model("janissary"), Pos(b.fieldLeft + 1, b.height / 2))
            val reach = GameState(data, b, listOf(probe), 4, cache).probeReach(probe, 999, true) { b.passable(it) }
            val walked = tops.count { t -> t.any { it in reach } }
            assertTrue(walked >= 3, "${l.id}: $walked of ${tops.size} platforms reached without climbing")
            // MOVE-17 P7: the rock stacks have no way up of their own: climbed, or crossed to by the bridge from the shelf
            val noBridges = GameState(data, b, listOf(probe.also { it.pos = Pos(b.fieldLeft + 1, b.height / 2) }), 4, cache).probeReach(probe, 999, true) { b.passable(it) && it.up == 0 }
            if (tops.any { t -> t.none { it in noBridges } }) climbedOnly += l.id
            assertTrue(l.placements.all { maxOf(it.piece.w, it.piece.h) <= 12 }, "${l.id}: a piece over 12\"")
        }
        // some platforms have no stair or ladder (the rock stacks: Christian, 2026-12-20)
        assertTrue(climbedOnly.isNotEmpty(), "platforms reached only by climbing on $climbedOnly")
    }

    @Test fun `every objective is protected and each table mixes two kinds`() {
        for (l in Maps.newTables) {
            val b = Maps.board(l)
            assertEquals(5, b.objectiveFeatures.size, l.id)
            val kinds = b.objectiveFeatures.map { MapValidator.protectionOf(b.layoutView(), b.layoutView().features.first { f -> f.id == it.id }) }
            assertTrue(kinds.all { it != null } && kinds.toSet().size >= 2, "${l.id}: $kinds")
            assertTrue(b.objectiveFeatures.any { it.objectiveMarker == b.fromLayout(Pos(18, 18)) }, "${l.id}: the middle objective")
        }
    }

    @Test fun `each new table meets its archetype's piece counts p32`() {
        for (l in Maps.newTables) {
            val b = Maps.board(l)
            val ruins = count(b) { it.kind == FeatureKind.RUINED_BUILDING || it.kind == FeatureKind.RUINED_CORNER }
            when (archetype.getValue(l.id)) {
                "No Man's Land" -> {
                    assertEquals(emptyMap(), noMansLandMisses(b), "${l.id}: ${noMansLandCounts(b)}")
                }
                "Decimated Ruins" -> assertTrue(ruins >= 6, "${l.id}: $ruins ruined buildings")
                else -> {
                    // a trench runs from one edge to the opposite edge (the top and the bottom), dug in the strip
                    val trench = b.features.filter { it.kind == FeatureKind.TRENCH_CORRIDOR && !Maps.isZoneTrench(it) }.flatMap { b.trenchCells(it) }.toSet()
                    val start = trench.filter { it.y == 0 }
                    val seen = start.toHashSet(); val q = ArrayDeque(start)
                    while (q.isNotEmpty()) { val c = q.removeFirst(); for (n in b.neighbors(c)) if (n in trench && seen.add(n)) q += n }
                    assertTrue(seen.any { it.y == b.height - 1 }, "${l.id}: no trench from the top edge to the bottom edge")
                    assertTrue(trench.all { b.groundAt(it) < 0 }, "${l.id}: the strip's trench is dug (SCENARIOS-10)")
                }
            }
        }
    }

    /**
     * A deck of a table (MOVE-17 P7), in layout coordinates: the ground it is entered from, its first and last cell, the ground it leads to, and a spot under it
     * where a 32mm model stands (null where the gap under it is too narrow or a wall).
     */
    private class Crossing(val table: String, val id: String, val from: Pos, val first: Pos, val last: Pos, val to: Pos, val under: Pos?)
    private fun d(x: Int, y: Int) = Pos(x, y, 1)
    private val crossings = listOf(
        Crossing("gallows-redoubt", "bridge", Pos(14, 11), d(15, 11), d(16, 11), Pos(17, 11), Pos(15, 11)),
        Crossing("gallows-redoubt", "bridge-mid", Pos(17, 13), d(17, 14), d(17, 14), Pos(17, 16), null),
        Crossing("cinder-shelf", "bridge", Pos(14, 11), d(15, 11), d(15, 11), Pos(16, 11), null),
        Crossing("cinder-shelf", "ruin", Pos(11, 21), d(10, 21), d(9, 20), d(9, 20), Pos(9, 20)),                   // SCENARIOS-18: up its ladder and over its floor
        Crossing("barracks-row", "obj-q1", Pos(13, 3), d(12, 3), d(10, 6), Pos(13, 3), Pos(11, 5)),
        Crossing("barracks-row", "bridge", Pos(11, 8), d(11, 7), d(11, 7), d(11, 6), null),
        Crossing("shattered-abbey", "bridge", Pos(12, 20), d(14, 20), d(14, 20), Pos(16, 19), null),
        Crossing("shattered-abbey", "obj-q2", Pos(13, 26), d(12, 26), d(10, 25), d(10, 25), Pos(10, 26)),
        Crossing("forward-saps", "bridge", Pos(18, 10), d(19, 10), d(19, 10), Pos(20, 10), null),
        Crossing("forward-saps", "boards-n", Pos(7, 9), d(8, 9), d(9, 9), Pos(10, 9), Pos(8, 9)),
        Crossing("forward-saps", "boards-s", Pos(7, 25), d(8, 25), d(9, 25), Pos(10, 25), Pos(8, 25)),
        Crossing("crossing-saps", "catwalk", Pos(13, 17), d(14, 17), d(16, 17), Pos(17, 17), Pos(15, 17)),
        Crossing("crossing-saps", "boards", Pos(14, 9), d(15, 9), d(16, 9), Pos(17, 9), Pos(15, 9)),
    )

    @Test fun `every bridge and catwalk is walked from end to end with no Climb and no Fall, and stood under p15 p20 p29`() {
        val data = TestShared.data; val bad = ArrayList<String>()
        for (l in Maps.newTables) {
            val b = Maps.board(l); val mine = crossings.filter { it.table == l.id }
            assertEquals(mine.map { it.id }.toSet(), b.features.filter { f -> f.cells.any { it.up == 1 } }.map { it.pairId }.toSet(), "${l.id}: its decks")
            val m = ModelState(0, 0, 0, data.model("janissary"), Pos(b.fieldLeft + 1, b.height / 2))
            val g = GameState(data, b, listOf(m, ModelState(1, 1, 0, data.model("janissary"), Pos(b.fieldRight - 1, 0))), 5, TestShared.cache, ArrayList())
            g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(m)
            for (c in mine) {
                val stops = listOf(c.from, c.first, c.last, c.to).map(b::fromLayout)
                for ((p, q) in stops.zipWithNext()) if (p != q) {
                    m.pos = p
                    val plan = g.movePlanH(m, q, budget = 1200)
                    val tests = plan?.let { g.routeTests(m, it, dash = false) }
                    val falls = plan?.let { r -> (listOf(p) + r.cells).zipWithNext().filter { (x, y) -> g.falls(x, y, m) } }
                    if (plan == null || tests!!.isNotEmpty() || falls!!.isNotEmpty()) bad += "${l.id} ${c.id}: $p -> $q: route ${plan?.cells}, tests $tests, falls $falls"
                }
                if (c.under != null && !b.clearanceFor(32, m.def.heightMm).stopsIn(b.fromLayout(c.under))) bad += "${l.id} ${c.id}: no room under it at ${c.under}"
            }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test fun `the barracks' marker is on its upper floor and both levels count`() {
        val b = Maps.board(Maps.barracksRow); val f = b.features.first { it.id == "obj-q1-a" }
        val marker = f.objectiveMarker!!
        assertEquals(1, marker.up); assertEquals(3, b.heightAt(marker))
        assertTrue(marker in b.objectiveArea(marker) && marker.flat in b.objectiveArea(marker))
    }

    @Test fun `a junction's cross-saps are measured across their own run`() {
        val b = Maps.board(Maps.crossingSaps)
        val j = b.features.first { it.id == "obj-mid" }
        assertEquals(setOf(2), MapValidator.trenchWidths(b, j).toSet())
    }
}
