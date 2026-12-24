package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.net.BoardDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-11 P1 (Christian, 2026-12-21): a book table keeps its 36" of battlefield (6" zones, 24" between them, Rulebook p.79, p.96) and gains a
 * rim beyond each side edge: the zone trench's outer bank, which no model enters and which is no part of the battlefield. SCENARIOS-12 (Christian,
 * 2026-12-21): a parapet between each zone and No Man's Land. SCENARIOS-14 (Christian, 2026-12-22): both 2" thick, so the board is 44" wide: rim, 6" zone,
 * parapet, 24" No Man's Land, parapet, 6" zone, rim, and the zones 28" apart.
 */
class RimTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val bare = MapLayout("bare-36", "Bare 36", 36, 36, emptyList())

    @Test fun `a book table is 44 inches wide with a 3 inch rim no model enters along both side edges`() {
        val b = Maps.board(bare)
        assertEquals(44 to 36, b.width to b.height)
        assertEquals(2, b.rim); assertEquals(2, b.parapet); assertEquals(40, b.fieldWidth); assertEquals(36, b.layoutWidth); assertEquals(2 to 41, b.fieldLeft to b.fieldRight)
        assertEquals(24, b.stripRight - b.stripLeft + 1)
        assertEquals(28, (b.fieldRight + 1 - b.zoneDepth) - (b.fieldLeft + b.zoneDepth), "the zones are 28\" apart")
        for (y in 0 until 36) for (x in listOf(0, 1, 42, 43)) {
            val p = Pos(x, y)
            assertTrue(b.isRim(p) && !b.onBattlefield(p) && !b.passable(p), "rim $p")
            assertEquals(Terrain.WALL to 3, b.at(p) to b.groundAt(p), "rim $p")
            assertEquals(null, b.featureAt(p))
        }
        assertTrue((2..41).all { b.onBattlefield(Pos(it, 0)) })
        // a table saved with 3" zones (43" x 37") and a test board have neither
        assertEquals(0 to 0, Maps.board(MapLayout("old", "Old", 43, 37, emptyList(), zone = 3)).let { it.rim to it.parapet })
        assertEquals(0 to 0, Board.open(24, 14).let { it.rim to it.parapet })
    }

    @Test fun `every piece objective and trench section of a layout is moved 2 inches right in a zone, 4 in No Man's Land, 6 in the far zone`() {
        val piece = TerrainPieces.ruinedBuilding()
        val l = MapLayout("one", "One", 36, 36, listOf(Placement(piece, 10, 5, id = "hall", objective = Pos(12, 7))))
        val b = Maps.board(l)
        val a = b.feature("hall-a")!!
        assertEquals(piece.cells.keys.map { Pos(14 + it.x, 5 + it.y, it.up) }.toSet(), a.cells)
        assertEquals(Pos(16, 7), a.objectiveMarker)
        // the twin, turned half way round the layout, then moved the same way
        assertEquals(piece.rotated180().cells.keys.map { Pos(4 + 36 - piece.w - 10 + it.x, 36 - piece.h - 5 + it.y, it.up) }.toSet(), b.feature("hall-b")!!.cells)
        assertEquals(Pos(4 + 35 - 12, 35 - 7), b.feature("hall-b")!!.objectiveMarker)
        assertTrue(Maps.objectivesOf(l).all { b.onBattlefield(it) })
        assertTrue(b.trenchSections.flatten().all { b.onBattlefield(it) })
        // point objectives of a layout are moved with it; the layout's middle (18) stays the board's (22)
        val pts = MapLayout("pts", "Pts", 36, 36, emptyList(), objectives = listOf(Pos(17, 17), Pos(18, 18), Pos(3, 3), Pos(32, 32)))
        assertEquals(listOf(Pos(21, 17), Pos(22, 18), Pos(5, 3), Pos(38, 32)), Maps.objectivesOf(pts))
        assertEquals(listOf(2, 7, 10, 33, 38, 41), listOf(0, 5, 6, 29, 32, 35).map { b.fromLayoutX(it) })
        // a central piece stays in the middle of the board
        val c = Maps.board(MapLayout("mid", "Mid", 36, 36, listOf(Placement(TerrainPieces.crateStack(), 17, 17, central = true, id = "mid"))))
        assertEquals(setOf(Pos(21, 17), Pos(22, 17), Pos(21, 18), Pos(22, 18)), c.feature("mid")!!.cells)
    }

    @Test fun `a piece standing across the zone's front takes the parapet cells between its halves`() {
        val l = MapLayout("across", "Across", 36, 36, listOf(Placement(TerrainPieces.sandbags(4), 4, 15, id = "bags")))
        val b = Maps.board(l)
        val f = b.feature("bags-a")!!
        assertEquals((6..11).map { Pos(it, 15) }.toSet(), f.cells)
        assertTrue((8..9).all { b.at(Pos(it, 15)) == Terrain.COVER })
        // and its twin the same, turned half way round
        assertEquals((32..37).map { Pos(it, 20) }.toSet(), b.feature("bags-b")!!.cells)
        // the map file keeps the piece as the layout drew it
        assertEquals(4, MapIo.toDto(l).features.first { it.id == "bags-a" }.cells.size)
    }

    @Test fun `the battlefield alone is the board without its rim, the layout view without its parapets too`() {
        val l = MapLayout("one", "One", 36, 36, listOf(Placement(TerrainPieces.ruinedBuilding(), 10, 5, id = "hall", objective = Pos(12, 7))))
        val b = Maps.board(l)
        val f = b.battlefield()
        assertEquals(Triple(40, 0, 2), Triple(f.width, f.rim, f.parapet))
        for (x in 0 until 40) for (y in 0 until 36) {
            val p = Pos(x, y); val q = Pos(x + 2, y)
            assertEquals(b.at(q) to b.heightAt(q), f.at(p) to f.heightAt(p), "$p")
        }
        assertEquals(Pos(14, 7), f.feature("hall-a")!!.objectiveMarker)
        assertTrue(listOf(6, 7, 32, 33).all { f.isParapet(Pos(it, 18)) })
        val v = b.layoutView()
        assertEquals(Triple(36, 0, 0), Triple(v.width, v.rim, v.parapet))
        for (x in 0 until 36) for (y in 0 until 36) {
            val p = Pos(x, y); val q = b.fromLayout(p)
            // SCENARIOS-14: what a thick section takes of No Man's Land is bare ground in the layout
            assertEquals(if (b.isParapet(q)) Terrain.OPEN to 0 else b.at(q) to b.heightAt(q), v.at(p) to v.heightAt(p), "$p")
        }
        assertEquals(Pos(12, 7), v.feature("hall-a")!!.objectiveMarker)
        assertTrue(v.features.none { Maps.isParapet(it) })
        // a map file holds the battlefield: saved and read back, the table is the same
        assertEquals(10, MapIo.toDto(l).features.first { it.id == "hall-a" }.cells.minOf { it.x })
        val again = Maps.board(MapIo.fromJson(MapIo.toJson(l)))
        assertEquals(b.width, again.width)
        assertEquals(b.feature("hall-a")!!.cells, again.feature("hall-a")!!.cells)
    }

    @Test fun `the rim survives the wire`() {
        val b = Maps.board(bare)
        val back = BoardDto.of(b).board()
        assertEquals(2 to 2, back.rim to back.parapet)
        assertEquals(b.fieldRight, back.fieldRight)
        assertEquals(b.stripLeft to b.stripRight, back.stripLeft to back.stripRight)
        for (y in 0 until 36) for (x in 0 until 44) Pos(x, y).let { assertEquals(b.heightAt(it) to b.isParapet(it), back.heightAt(it) to back.isParapet(it), "$it") }
    }

    @Test fun `p77 the zones are the six battlefield columns inside the rim`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, Scenario.XII, ArrayList())
        val left = if (Deployment.isLeft(g, 0)) 0 else 1
        assertTrue(Deployment.zoneCells(g, left).all { it.x in 2..7 })
        assertTrue(Deployment.zoneCells(g, 1 - left).all { it.x in 36..41 })
        assertFalse(Deployment.inZone(g, left, Pos(1, 10)) || Deployment.inZone(g, 1 - left, Pos(42, 10)))
        assertTrue(Deployment.inZone(g, left, Pos(7, 10)) && !Deployment.inZone(g, left, Pos(8, 10)))
        assertTrue(Deployment.inZone(g, 1 - left, Pos(36, 10)) && !Deployment.inZone(g, 1 - left, Pos(35, 10)))
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        assertTrue(g.models.filter { it.onTable }.all { g.board.onBattlefield(it.pos) && Deployment.inZone(g, it.side, it.pos) })
    }

    @Test fun `Sultanate p17 Secret Paths enter in contact with the battlefield edge, never on the rim`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, Scenario.XII, ArrayList())
        val m = g.models.first()
        val cells = g.pathCells(m)
        assertTrue(cells.isNotEmpty())
        assertTrue(cells.all { g.board.atEdge(it) }, cells.filter { !g.board.atEdge(it) }.take(3).toString())
        assertTrue(cells.any { it.x == 2 } && cells.any { it.x == 41 })
        assertTrue(cells.none { g.board.isRim(it) })
    }

    @Test fun `p93 the Trench Raider reach is measured from the zone, the parapet included`() {
        val b = Maps.board(bare)
        // the zone's inner column is x = 7 (left) and x = 36 (right): 8" from there, so the parapet takes 2" of it (SCENARIOS-12)
        val near = Board(b.width, b.height, List(b.width * b.height) { Terrain.OPEN }, trenchSections = listOf((0 until 6).map { Pos(15, it) }, (0 until 6).map { Pos(16, it) }), zoneDepth = 6, rim = 2, parapet = 2)
        assertEquals(listOf(15), near.raidSections(enemyLeft = true).map { it.first().x })
        val far = Board(b.width, b.height, List(b.width * b.height) { Terrain.OPEN }, trenchSections = listOf((0 until 6).map { Pos(28, it) }, (0 until 6).map { Pos(27, it) }), zoneDepth = 6, rim = 2, parapet = 2)
        assertEquals(listOf(28), far.raidSections(enemyLeft = false).map { it.first().x })
    }
}
