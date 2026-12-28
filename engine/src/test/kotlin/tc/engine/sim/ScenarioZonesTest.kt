package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.net.BoardDto
import tc.engine.play.net.ScenarioDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-5 P2: the Deployment Zones and the table of the book's size for each scenario the app plays. The maps of I (Rulebook p.79), IX (p.93)
 * and XII (p.98) are one drawing with 24" between the zones; XI, the same drawing, needs "at least 36" by 36"" (p.96): a 36" square table with a 6"
 * zone along each side edge. Elimination, the app's own scenario, uses XII's.
 */
class ScenarioZonesTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    @Test fun `p79 p93 p98 every scenario is played on a 36 inch square with 6 inch zones and 24 inches between them`() {
        for (s in Scenario.all + Scenario.V - Scenario.VI - Scenario.VIII - Scenario.X) {   // 40" and 28" (p.86, p.91): DragonTest, FromBelowTest; X keeps the book's zones (p.94): DontBreatheTest
            val b = s.board()
            assertEquals(6, s.zoneDepth, s.id)
            // SCENARIOS-14: inside a 2" rim on each side edge, a 2" parapet between each zone and No Man's Land (44" board, 36" layout)
            val size = if (s == Scenario.V) 48 else 36   // SCENARIOS-25 (Rulebook p.84)
            assertEquals(size to size, b.layoutWidth to b.height, s.id)
            assertEquals(size + 8, b.width, s.id)
            assertEquals(6, b.zoneDepth, s.id)
            assertEquals(size - 12, b.stripRight - b.stripLeft + 1, s.id)
        }
    }

    @Test fun `p77 the zones are the six columns along each side edge`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, Scenario.XII, ArrayList())
        val left = if (Deployment.isLeft(g, 0)) 0 else 1
        // SCENARIOS-11: inside the rim
        assertTrue(Deployment.zoneCells(g, left).all { it.x in 2..7 })
        assertTrue(Deployment.zoneCells(g, 1 - left).all { it.x in 36..41 })
        assertTrue(Deployment.inZone(g, left, Pos(7, 10)) && !Deployment.inZone(g, left, Pos(8, 10)))
        assertTrue(Deployment.inZone(g, 1 - left, Pos(36, 10)) && !Deployment.inZone(g, 1 - left, Pos(35, 10)))
        // a deployment fills the zones of the scenario's table only
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        assertEquals(emptyList(), g.invariantViolations())
        assertTrue(g.models.filter { it.onTable }.all { Deployment.inZone(g, it.side, it.pos) })
    }

    @Test fun `p77 p79 in Claim No Mans Land an Infiltrator deploys in or up to 6 inches outside its zone`() {
        assertTrue(Scenario.I.infiltratorsNormal)
        assertFalse(Scenario.IX.infiltratorsNormal || Scenario.XII.infiltratorsNormal || Scenario.SKIRMISH.infiltratorsNormal)
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("sultanate-assassin", "janissary")), Warband("b", listOf("yuzbasi", "janissary")), true, Scenario.I, ArrayList())
        val a = g.models.first { it.def.id == "sultanate-assassin" }
        val zone = Deployment.zoneCells(g, a.side, a).toSet()
        val cells = Deployment.allowedCells(g, a)
        assertTrue(cells.any { it !in zone }, "some cells outside the zone")
        assertTrue(cells.all { c -> zone.any { maxOf(Math.abs(c.x - it.x), Math.abs(c.y - it.y)) <= 6 } }, "never more than 6\" outside the zone")
        val far = if (Deployment.isLeft(g, a.side)) Pos(22, 18) else Pos(21, 18)
        assertFalse(far in cells, "the middle of the table is too far")
        Deployment.run(g, SeededRng(5), humanSide = null) { error("no human") }
        assertEquals(emptyList(), g.invariantViolations())
        assertTrue(zone.any { maxOf(Math.abs(a.pos.x - it.x), Math.abs(a.pos.y - it.y)) <= 6 }, "deployed at ${a.pos}")
    }

    @Test fun `p93 Trench Raider measures 8 inches from the edge of the 6 inch zone`() {
        fun board(x: Int) = Board(36, 36, List(36 * 36) { Terrain.OPEN }, trenchSections = listOf((10..15).map { Pos(x, it) }), zoneDepth = 6)
        assertEquals(1, board(13).raidSections(enemyLeft = true).size, "column 13 is 8\" from the left zone's edge (columns 0-5)")
        assertEquals(0, board(14).raidSections(enemyLeft = true).size, "column 14 is 9\" away")
        assertEquals(1, board(22).raidSections(enemyLeft = false).size, "column 22 is 8\" from the right zone's edge (columns 30-35)")
        assertEquals(0, board(21).raidSections(enemyLeft = false).size)
    }

    @Test fun `the zone depth survives a table file and the wire`() {
        val l = Places.canalDocks
        val back = MapIo.fromJson(MapIo.toJson(l))
        assertEquals(6, back.zone)
        assertEquals(6, Maps.board(back).zoneDepth)
        val b = Maps.board(l)
        assertEquals(6, BoardDto.of(b).board().zoneDepth)
        assertEquals(6, b.withFire(setOf(Pos(18, 18))).zoneDepth)
        val s = ScenarioDto(Scenario.I).scenario(b)
        assertEquals(6, s.zoneDepth); assertTrue(s.infiltratorsNormal)
        // a table saved before SCENARIOS-5 (43" x 37", 3" zones) keeps its own zones
        val old = MapIo.toDto(l).copy(width = 43, height = 37, zoneDepth = 3, features = emptyList())
        assertEquals(3, MapIo.fromDto(old).zone)
    }

    @Test fun `every table of the collection is the book's square and passes the validator's hard checks`() {
        for (l in Maps.all) {
            val side = if (l.id == Scenario.VI.mapId || l === Maps.weepingQuarry) 40 else if (l === Maps.armouredTrain || l === Maps.gasLine) 48 else 36   // Dragon Hunt is played on 40" (Rulebook p.86), Armoured Train on 48" (p.84)
            assertEquals(side to side, l.w to l.h, l.id)
            assertEquals(if (l === Maps.gasLine) 10 to 18 else 6 to 6, l.zone to l.zoneRight, l.id)
            val r = MapValidator.validate(l)
            assertTrue(r.hardPass, "${l.id}: ${r.hardFailures.map { it.id + ": " + it.message }}")
        }
    }
}
