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

    @Test fun `p31 the piece is a 3 inch corridor along the edge behind a 3 inch bank that slopes at each end`() {
        // SCENARIOS-11 P2: the outer bank is the board's rim; the inner bank fills the rest of the zone
        val p = TerrainPieces.zoneTrench(10)
        assertEquals(6 to 10, p.w to p.h)
        for (y in 0 until 10) {
            val bank = when (y) { 0, 9 -> 1; 1, 8 -> 2; else -> 3 }
            assertEquals(listOf(0, 0, 0, bank, bank, bank), (0 until 6).map { p.cells[Pos(it, y)]!!.h }, "row $y")
            assertEquals(listOf(0, 1, 2), (0 until 6).filter { p.cells[Pos(it, y)]!!.t == Terrain.TRENCH }, "row $y")
        }
        assertEquals(FeatureKind.TRENCH_CORRIDOR, p.featureKind)
    }

    @Test fun `p77 a free zone holds the trench its whole length with two level gaps to walk out`() {
        val b = Maps.board(bare)
        val runs = b.features.filter { Maps.isZoneTrench(it) && it.id.endsWith("-a") }.map { f -> f.cells.minOf { it.y }..f.cells.maxOf { it.y } }
        assertEquals(listOf(0..8, 12..23, 27..35), runs.sortedBy { it.first })
        for (y in Maps.zoneTrenchGaps(36)) for (x in 1..6) assertTrue(b.at(Pos(x, y)) == Terrain.OPEN && b.heightAt(Pos(x, y)) == 0, "gap $x,$y")
        // SCENARIOS-11: the rim runs through the gaps too
        for (y in 0 until 36) assertTrue(b.isRim(Pos(0, y)) && b.isRim(Pos(37, y)))
        for (f in b.features.filter { Maps.isZoneTrench(it) }) {
            assertTrue(f.cells.all { it.x in 1..6 || it.x in 31..36 }, "${f.id} leaves its zone")
            // the corridor is the first 3 battlefield columns, along the rim
            assertTrue(b.trenchCells(f).all { it.x in 1..3 || it.x in 34..36 }, "${f.id}")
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
                val left = f.cells.first().x < 7
                assertTrue(b.features.none { o -> !Maps.isZoneTrench(o) && o.cells.any { it.y in rows && (if (left) it.x < 7 else it.x >= 31) } }, "${l.id} ${f.id} shares rows with a piece")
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

    @Test fun `the AI sets fighters up in the trench and shooters on its bank`() {
        // SCENARIOS-11 P2: a shooter takes the bank's top, to see over No Man's Land; a fighter keeps the corridor
        val sc = Scenario.SKIRMISH.withMap(bare)
        val ids = listOf("janissary", "azeb-skirmisher", "yuzbasi", "sultanate-assassin")
        val kinds = HashSet<Boolean>()
        for (id in ids) {
            var right = 0
            repeat(20) { i ->
                val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf(id)), Warband("b", listOf("azeb-skirmisher")), true, sc, ArrayList())
                val m = g.models[0]
                val shooter = (m.def.ranged ?: -9) > (m.def.melee ?: -9)
                kinds += shooter
                val p = Deployment.aiChoose(g, m, SeededRng(i.toLong()))
                if (if (shooter) Deployment.onZoneTrench(g.board, p) && g.board.heightAt(p) == 3 else g.board.at(p) == Terrain.TRENCH) right++
            }
            assertTrue(right >= 15, "$id: $right of 20")
        }
        assertEquals(setOf(true, false), kinds, "both kinds tried")
    }

    @Test fun `p77 p31 every cell of a free zone takes a model, the bank's top included`() {
        val sc = Scenario.SKIRMISH.withMap(bare)
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, sc, ArrayList())
        val left = if (Deployment.isLeft(g, 0)) 0 else 1
        val zone = Deployment.zoneCells(g, left).toSet()
        assertEquals(6 * 36, zone.size)
        val bankTop = zone.filter { g.board.heightAt(it) == 3 }
        assertTrue(bankTop.isNotEmpty() && bankTop.all { Deployment.onZoneTrench(g.board, it) })
        // a model may be set up on the bank: the AI's cells and a hand placement both offer it
        assertTrue(Deployment.allowedCells(g, g.models.first { it.side == left }).any { it in bankTop })
    }

    @Test fun `MOVE-6 a 60mm base fits on the bank's 3 inch top`() {
        val b = Maps.board(bare)
        val map = b.clearanceFor(60)
        val top = Pos(5, 18)
        assertEquals(3, b.heightAt(top))
        assertTrue(map.canStop(Pt.centreOf(top)), "a 60mm base stands on the bank's middle column")
    }
}
