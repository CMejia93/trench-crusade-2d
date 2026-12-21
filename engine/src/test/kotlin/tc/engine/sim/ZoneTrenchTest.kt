package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SCENARIOS-5 P3: each 6" Deployment Zone is dug as a trench along its front (Rulebook p.31 Trench Lines, p.77 every model can leave its zone).
 * Christian (2026-12-21): the trench is dug only where the zone is free of pieces, so on today's tables it runs in stretches; SCENARIOS-7's tables
 * leave the zones free for it. SCENARIOS-12 (Christian, 2026-12-21): the whole 6" zone is the corridor, a 1" parapet stands between it and No Man's
 * Land, and small scatter (crates, barrels, a sandbag stub) may stand in the corridor without breaking it.
 */
class ZoneTrenchTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val bare = MapLayout("bare-36", "Bare 36", 36, 36, emptyList())

    @Test fun `p31 the piece is a corridor as deep as the zone and the parapet a 3 inch bank that slopes at each end`() {
        // SCENARIOS-12 P1 (Christian, 2026-12-21): the whole 6" zone is the corridor, at table level; the parapet is a 1" bank of its own
        val p = TerrainPieces.zoneTrench(10)
        assertEquals(6 to 10, p.w to p.h)
        for (y in 0 until 10) for (x in 0 until 6) assertEquals(Cell(Terrain.TRENCH), p.cells[Pos(x, y)], "$x,$y")
        assertEquals(FeatureKind.TRENCH_CORRIDOR, p.featureKind)
        val bank = TerrainPieces.zoneParapet(10)
        assertEquals(1 to 10, bank.w to bank.h)
        assertEquals(listOf(1, 2, 3, 3, 3, 3, 3, 3, 2, 1), (0 until 10).map { bank.cells[Pos(0, it)]!!.h })
        assertEquals(FeatureKind.RAISED_GROUND, bank.featureKind)
    }

    @Test fun `p77 a free zone holds the trench its whole length with two level gaps to walk out`() {
        val b = Maps.board(bare)
        assertEquals(40, b.width)
        val runs = b.features.filter { Maps.isZoneTrench(it) && it.id.endsWith("-a") }.map { f -> f.cells.minOf { it.y }..f.cells.maxOf { it.y } }
        assertEquals(listOf(0..8, 12..23, 27..35), runs.sortedBy { it.first })
        val gaps = Maps.zoneTrenchGaps(36)
        for (y in gaps) for (x in 1..7) assertTrue(b.at(Pos(x, y)) == Terrain.OPEN && b.heightAt(Pos(x, y)) == 0, "gap $x,$y")
        // SCENARIOS-11: the rim runs through the gaps too
        for (y in 0 until 36) assertTrue(b.isRim(Pos(0, y)) && b.isRim(Pos(39, y)))
        for (f in b.features.filter { Maps.isZoneTrench(it) }) {
            assertTrue(f.cells.all { it.x in 1..6 || it.x in 33..38 }, "${f.id} leaves its zone")
            // SCENARIOS-12: every cell of the zone on a trench row is the corridor's floor, at table level
            assertTrue(f.cells.all { b.at(it) == Terrain.TRENCH && b.heightAt(it) == 0 }, f.id)
            assertEquals(6 * f.cells.map { it.y }.toSet().size, f.cells.size, f.id)
            assertTrue(f.fixed, "${f.id} is dug in, not placed")
        }
        // the parapet: columns 7 and 32, 3" on trench rows, sloping 2" and 1" toward each gap and table end, level ground on the gap rows
        for (y in 0 until 36) {
            val run = runs.firstOrNull { y in it }
            val h = if (run == null) 0 else minOf(3, y - run.first + 1, run.last - y + 1)
            assertEquals(h, b.heightAt(Pos(7, y)), "parapet 7,$y")
            assertEquals(h, b.heightAt(Pos(32, 35 - y)), "parapet 32,${35 - y}")
            assertTrue(b.isParapet(Pos(7, y)) && b.isParapet(Pos(32, y)) && !b.isParapet(Pos(6, y)) && !b.isParapet(Pos(8, y)))
            assertEquals(run != null, Maps.isParapet(b.featureAt(Pos(7, y))), "7,$y")
        }
        assertEquals(8 to 31, b.stripLeft to b.stripRight)
        val r = MapValidator.validate(bare)
        val failed = r.checks.filter { it.hard && !it.passed }
        assertTrue(failed.isEmpty(), failed.toString())
        assertTrue(r.checks.any { it.id == "zone-exit" && it.passed })
    }

    @Test fun `p77 a 120mm base fits anywhere across a free stretch of the corridor`() {
        val b = Maps.board(bare)
        val map = b.clearanceFor(120)
        assertTrue((3..4).all { x -> (15..20).all { y -> map.canStop(Pt.centreOf(Pos(x, y))) } }, "a 120mm base stands in the left corridor")
        assertTrue((35..36).all { x -> (15..20).all { y -> map.canStop(Pt.centreOf(Pos(x, y))) } }, "and in the right one")
    }

    @Test fun `crates and sandbags may stand in the corridor without breaking the trench, larger pieces still break it`() {
        for (piece in listOf(TerrainPieces.barrels(), TerrainPieces.crates(2), TerrainPieces.sandbagsV(2))) {
            assertTrue(Maps.isCorridorScatter(piece), piece.name)
            val l = MapLayout("crate", "Crate", 36, 36, listOf(Placement(piece, 2, 15, id = "box")))
            val b = Maps.board(l)
            val runs = b.features.filter { Maps.isZoneTrench(it) && it.id.endsWith("-a") }.map { f -> f.cells.minOf { it.y }..f.cells.maxOf { it.y } }
            assertEquals(listOf(0..8, 12..23, 27..35), runs.sortedBy { it.first }, piece.name)
            val box = b.feature("box-a")!!.cells
            assertTrue(box.all { b.featureAt(it)?.id == "box-a" }, "the scatter keeps its cells")
            val trench = b.features.first { Maps.isZoneTrench(it) && it.id.endsWith("-a") && 15 in it.cells.map { c -> c.y } }
            assertEquals(6 * 12 - box.size, trench.cells.size, piece.name)
            assertTrue(b.trenchSections.none { s -> s.any { it in box } })
            val failed = MapValidator.validate(l).checks.filter { it.hard && !it.passed }
            assertTrue(failed.isEmpty(), "${piece.name}: $failed")
        }
        for (piece in listOf(TerrainPieces.crateStack(), TerrainPieces.sandbags(4), TerrainPieces.wreck())) {
            assertTrue(!Maps.isCorridorScatter(piece), piece.name)
            val b = Maps.board(MapLayout("big", "Big", 36, 36, listOf(Placement(piece, 2, 15, id = "big"))))
            assertTrue(b.features.none { Maps.isZoneTrench(it) && it.id.endsWith("-a") && 15 in it.cells.map { c -> c.y } }, piece.name)
            assertEquals(0, b.heightAt(Pos(7, 15)), "no parapet on a broken row")
        }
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
                val left = f.cells.first().x < 8
                fun scatter(o: TerrainFeature) = o.w <= 2 && o.h <= 2 && o.kind in Maps.CORRIDOR_SCATTER && o.maxHeight <= 2
                assertTrue(b.features.none { o -> !Maps.isZoneTrench(o) && !Maps.isParapet(o) && !scatter(o) && o.cells.any { it.y in rows && (if (left) it.x < 8 else it.x >= 32) } }, "${l.id} ${f.id} shares rows with a piece")
            }
            val failed = MapValidator.validate(l).checks.filter { it.hard && !it.passed }
            assertTrue(failed.isEmpty(), "${l.id}: $failed")
        }
        // SCENARIOS-7: the tables keep their zones free, so the trench runs along every one
        assertTrue(Maps.all.all { l -> Maps.board(l).features.any { Maps.isZoneTrench(it) } })
    }

    @Test fun `a map file from before the book zones gets no trench`() {
        val old = MapLayout("old-43", "Old", 43, 37, emptyList(), zone = 3)
        assertTrue(Maps.board(old).features.none { Maps.isZoneTrench(it) })
    }

    @Test fun `the AI sets fighters up in the trench and shooters behind the parapet`() {
        // SCENARIOS-12 P1: no bank in the zone now; a shooter takes the corridor's front column, right behind the parapet, a fighter keeps the corridor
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
                val front = if (Deployment.isLeft(g, m.side)) 6 else 33
                if (if (shooter) Deployment.onZoneTrench(g.board, p) && p.x == front else g.board.at(p) == Terrain.TRENCH) right++
            }
            assertTrue(right >= 15, "$id: $right of 20")
        }
        assertEquals(setOf(true, false), kinds, "both kinds tried")
    }

    @Test fun `p77 p31 every cell of a free zone takes a model, and nobody is set up on the parapet`() {
        val sc = Scenario.SKIRMISH.withMap(bare)
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, sc, ArrayList())
        val left = if (Deployment.isLeft(g, 0)) 0 else 1
        val zone = Deployment.zoneCells(g, left).toSet()
        assertEquals(6 * 36, zone.size)
        assertTrue(zone.all { g.board.heightAt(it) == 0 })
        val allowed = Deployment.allowedCells(g, g.models.first { it.side == left })
        assertTrue(allowed.none { g.board.isParapet(it) || g.board.isRim(it) })
    }
}
