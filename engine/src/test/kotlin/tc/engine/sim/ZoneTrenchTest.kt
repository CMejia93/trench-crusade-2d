package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SCENARIOS-5 P3: each 6" Deployment Zone is dug as a trench along its front (Rulebook p.31 Trench Lines, p.77 every model can leave its zone).
 * Christian (2026-12-21): the trench is dug only where the zone is free of pieces, so on today's tables it runs in stretches; SCENARIOS-7's tables
 * leave the zones free for it.
 */
class ZoneTrenchTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val bare = MapLayout("bare-36", "Bare 36", 36, 36, emptyList())

    @Test fun `p31 the piece is a 3 inch corridor between two 3 inch banks that slope at each end`() {
        val p = TerrainPieces.zoneTrench(10)
        assertEquals(6 to 10, p.w to p.h)
        for (y in 0 until 10) {
            val bank = when (y) { 0, 9 -> 1; 1, 8 -> 2; else -> 3 }
            assertEquals(listOf(bank, 0, 0, 0, bank, bank), (0 until 6).map { p.cells[Pos(it, y)]!!.h }, "row $y")
            assertEquals(listOf(1, 2, 3), (0 until 6).filter { p.cells[Pos(it, y)]!!.t == Terrain.TRENCH }, "row $y")
        }
        assertEquals(FeatureKind.TRENCH_CORRIDOR, p.featureKind)
    }

    @Test fun `p77 a free zone holds the trench its whole length with two level gaps to walk out`() {
        val b = Maps.board(bare)
        val runs = b.features.filter { Maps.isZoneTrench(it) && it.id.endsWith("-a") }.map { f -> f.cells.minOf { it.y }..f.cells.maxOf { it.y } }
        assertEquals(listOf(0..8, 12..23, 27..35), runs.sortedBy { it.first })
        for (y in Maps.zoneTrenchGaps(36)) for (x in 0 until 6) assertTrue(b.at(Pos(x, y)) == Terrain.OPEN && b.heightAt(Pos(x, y)) == 0, "gap $x,$y")
        for (f in b.features.filter { Maps.isZoneTrench(it) }) {
            assertTrue(f.cells.all { it.x < 6 || it.x >= 30 }, "${f.id} leaves its zone")
            assertTrue(f.fixed, "${f.id} is dug in, not placed")
            assertTrue(MapValidator.trenchWidths(b, f).all { it == 3 }, "${f.id}: ${MapValidator.trenchWidths(b, f)}")
        }
        val r = MapValidator.validate(bare)
        val failed = r.checks.filter { it.hard && !it.passed }
        assertTrue(failed.isEmpty(), failed.toString())
        assertTrue(r.checks.any { it.id == "zone-exit" && it.passed })
    }

    @Test fun `p93 the enemy zone trench counts for Trench Raider`() {
        val b = Maps.board(bare)
        assertEquals(6, b.trenchSections.size)
        assertTrue(b.raidSections(enemyLeft = true).isNotEmpty() && b.raidSections(enemyLeft = false).isNotEmpty())
        assertEquals(null, Scenario.IX.advice(bare))
    }

    @Test fun `the trench breaks where a piece stands in the zone and keeps clear of it`() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (f in b.features.filter { Maps.isZoneTrench(it) }) {
                val rows = f.cells.map { it.y }.toSet()
                assertTrue(rows.size >= 6, "${l.id} ${f.id}")
                val left = f.cells.first().x < 6
                assertTrue(b.features.none { o -> !Maps.isZoneTrench(o) && o.cells.any { it.y in rows && (if (left) it.x < 6 else it.x >= 30) } }, "${l.id} ${f.id} shares rows with a piece")
            }
            val failed = MapValidator.validate(l).checks.filter { it.hard && !it.passed }
            assertTrue(failed.isEmpty(), "${l.id}: $failed")
        }
        assertTrue(Maps.board(Maps.wireGardens).features.any { Maps.isZoneTrench(it) }, "wire-gardens has a free stretch of zone")
    }

    @Test fun `a map file from before the book zones gets no trench`() {
        val old = MapLayout("old-43", "Old", 43, 37, emptyList(), zone = 3)
        assertTrue(Maps.board(old).features.none { Maps.isZoneTrench(it) })
    }

    @Test fun `the AI sets models up in the trench`() {
        val sc = Scenario.SKIRMISH.withMap(bare)
        var inTrench = 0
        repeat(20) { i ->
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("azeb-skirmisher")), true, sc, ArrayList())
            val p = Deployment.aiChoose(g, g.models[0], SeededRng(i.toLong()))
            if (g.board.at(p) == Terrain.TRENCH) inTrench++
        }
        assertTrue(inTrench >= 15, "$inTrench of 20 in the trench")
    }
}
