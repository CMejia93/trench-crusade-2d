package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.net.BoardDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-11 P1 (Christian, 2026-12-21): a book table keeps its 36" of battlefield (6" zones, 24" between them, Rulebook p.79, p.96) and gains a
 * 1" rim beyond each side edge: the zone trench's outer bank, which no model enters and which is no part of the battlefield. The board is 38" wide.
 */
class RimTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val bare = MapLayout("bare-36", "Bare 36", 36, 36, emptyList())

    @Test fun `a book table is 38 inches wide with a 3 inch rim no model enters along both side edges`() {
        val b = Maps.board(bare)
        assertEquals(38 to 36, b.width to b.height)
        assertEquals(1, b.rim); assertEquals(36, b.fieldWidth); assertEquals(1 to 36, b.fieldLeft to b.fieldRight)
        for (y in 0 until 36) for (x in listOf(0, 37)) {
            val p = Pos(x, y)
            assertTrue(b.isRim(p) && !b.onBattlefield(p) && !b.passable(p), "rim $p")
            assertEquals(Terrain.WALL to 3, b.at(p) to b.groundAt(p), "rim $p")
            assertEquals(null, b.featureAt(p))
        }
        assertTrue((1..36).all { b.onBattlefield(Pos(it, 0)) })
        // a table saved with 3" zones (43" x 37") and a test board have none
        assertEquals(0, Maps.board(MapLayout("old", "Old", 43, 37, emptyList(), zone = 3)).rim)
        assertEquals(0, Board.open(24, 14).rim)
    }

    @Test fun `every piece objective and trench section of a layout is moved 1 inch right`() {
        val piece = TerrainPieces.ruinedBuilding()
        val l = MapLayout("one", "One", 36, 36, listOf(Placement(piece, 10, 5, id = "hall", objective = Pos(12, 7))))
        val b = Maps.board(l)
        val a = b.feature("hall-a")!!
        assertEquals(piece.cells.keys.map { Pos(11 + it.x, 5 + it.y) }.toSet(), a.cells)
        assertEquals(Pos(13, 7), a.objectiveMarker)
        // the twin, turned half way round the battlefield (not the board)
        assertEquals(piece.cells.keys.map { Pos(1 + 36 - piece.w - 10 + it.x, 36 - piece.h - 5 + it.y) }.toSet(), b.feature("hall-b")!!.cells)
        assertEquals(Pos(1 + 35 - 12, 35 - 7), b.feature("hall-b")!!.objectiveMarker)
        assertTrue(Maps.objectivesOf(l).all { b.onBattlefield(it) })
        assertTrue(b.trenchSections.flatten().all { b.onBattlefield(it) })
        // point objectives of a layout are moved with it
        val pts = MapLayout("pts", "Pts", 36, 36, emptyList(), objectives = listOf(Pos(17, 17)))
        assertEquals(listOf(Pos(18, 17)), Maps.objectivesOf(pts))
    }

    @Test fun `the battlefield alone is the board without its rim`() {
        val l = MapLayout("one", "One", 36, 36, listOf(Placement(TerrainPieces.ruinedBuilding(), 10, 5, id = "hall", objective = Pos(12, 7))))
        val b = Maps.board(l)
        val f = b.battlefield()
        assertEquals(36 to 0, f.width to f.rim)
        for (x in 0 until 36) for (y in 0 until 36) {
            val p = Pos(x, y); val q = Pos(x + 1, y)
            assertEquals(b.at(q) to b.heightAt(q), f.at(p) to f.heightAt(p), "$p")
        }
        assertEquals(Pos(12, 7), f.feature("hall-a")!!.objectiveMarker)
        // a map file holds the battlefield: saved and read back, the table is the same
        assertEquals(10, MapIo.toDto(l).features.first { it.id == "hall-a" }.cells.minOf { it.x })
        val again = Maps.board(MapIo.fromJson(MapIo.toJson(l)))
        assertEquals(b.width, again.width)
        assertEquals(b.feature("hall-a")!!.cells, again.feature("hall-a")!!.cells)
    }

    @Test fun `the rim survives the wire`() {
        val b = Maps.board(bare)
        val back = BoardDto.of(b).board()
        assertEquals(1, back.rim)
        assertEquals(b.fieldRight, back.fieldRight)
    }

    @Test fun `p77 the zones are the six battlefield columns inside the rim`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, Scenario.XII, ArrayList())
        val left = if (Deployment.isLeft(g, 0)) 0 else 1
        assertTrue(Deployment.zoneCells(g, left).all { it.x in 1..6 })
        assertTrue(Deployment.zoneCells(g, 1 - left).all { it.x in 31..36 })
        assertFalse(Deployment.inZone(g, left, Pos(0, 10)) || Deployment.inZone(g, 1 - left, Pos(37, 10)))
        assertTrue(Deployment.inZone(g, left, Pos(6, 10)) && !Deployment.inZone(g, left, Pos(7, 10)))
        assertTrue(Deployment.inZone(g, 1 - left, Pos(31, 10)) && !Deployment.inZone(g, 1 - left, Pos(30, 10)))
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        assertTrue(g.models.filter { it.onTable }.all { g.board.onBattlefield(it.pos) && Deployment.inZone(g, it.side, it.pos) })
    }

    @Test fun `Sultanate p17 Secret Paths enter in contact with the battlefield edge, never on the rim`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, Scenario.XII, ArrayList())
        val m = g.models.first()
        val cells = g.pathCells(m)
        assertTrue(cells.isNotEmpty())
        assertTrue(cells.all { g.board.atEdge(it) }, cells.filter { !g.board.atEdge(it) }.take(3).toString())
        assertTrue(cells.any { it.x == 1 } && cells.any { it.x == 36 })
        assertTrue(cells.none { g.board.isRim(it) })
    }

    @Test fun `p93 the Trench Raider reach is measured from the zone, as on the 36 inch board`() {
        val b = Maps.board(bare)
        // the zone's inner column is x = 6 (left) and x = 31 (right): 8" from there
        val near = Board(b.width, b.height, List(b.width * b.height) { Terrain.OPEN }, trenchSections = listOf((0 until 6).map { Pos(14, it) }, (0 until 6).map { Pos(15, it) }), zoneDepth = 6, rim = 1)
        assertEquals(listOf(14), near.raidSections(enemyLeft = true).map { it.first().x })
        val far = Board(b.width, b.height, List(b.width * b.height) { Terrain.OPEN }, trenchSections = listOf((0 until 6).map { Pos(23, it) }, (0 until 6).map { Pos(22, it) }), zoneDepth = 6, rim = 1)
        assertEquals(listOf(23), far.raidSections(enemyLeft = false).map { it.first().x })
    }
}
