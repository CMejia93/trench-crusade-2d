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

    @Test fun `each new table passes the validator for every base size p77`() {
        for (l in Maps.newTables) {
            val r = MapValidator.validate(l)
            assertTrue(r.hardPass, "${l.id}: ${r.hardFailures.map { it.id + ": " + it.message }}")
            // 60mm and 80mm bases have every route too (their checks are warnings, here they must pass)
            assertEquals(emptyList(), r.checks.filter { it.id.startsWith("route-") && !it.passed }.map { it.id }, l.id)
            for (id in listOf("zone-exit", "objectives-reachable", "no-unreachable-cells", "two-levels", "objectives-protected", "objective-protection-kinds", "objective-access"))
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
            if (tops.any { t -> t.none { it in reach } }) climbedOnly += l.id
            assertTrue(l.placements.all { maxOf(it.piece.w, it.piece.h) <= 12 }, "${l.id}: a piece over 12\"")
        }
        // some platforms are only climbed (the rock stacks: Christian, 2026-12-20)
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
                    val counts = noMansLandCounts(b)
                    assertTrue(counts.values.all { it >= 2 }, "${l.id}: $counts")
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

    @Test fun `a junction's cross-saps are measured across their own run`() {
        val b = Maps.board(Maps.crossingSaps)
        val j = b.features.first { it.id == "obj-mid" }
        assertEquals(setOf(2), MapValidator.trenchWidths(b, j).toSet())
    }
}
