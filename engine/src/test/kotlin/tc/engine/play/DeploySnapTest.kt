package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Deployment
import tc.engine.sim.Geometry
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import tc.engine.sim.canStandAt
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-57: a model is dragged onto an exact ¼" point of its Deployment Zone, its base wholly inside it (Rulebook p.77). */
class DeploySnapTest {
    private val data = GameData.loadBundled()

    /** A game waiting at its first Deploy prompt; [then] runs while it waits, and the second Deploy prompt ends [placed]. */
    private fun game(mine: List<String>, then: (InteractiveSession, Prompt.Deploy, CountDownLatch) -> Unit) {
        val s = InteractiveSession(data, Warband("me", mine), Warband("ai", listOf("janissary")), Scenario.SKIRMISH, 3L, 0, manualDeploy = true).noPause()
        val first = CountDownLatch(1); val placed = CountDownLatch(1); var n = 0
        s.listener = { p -> if (p is Prompt.Deploy) { if (n++ == 0) first.countDown() else placed.countDown() } }
        s.start()
        assertTrue(first.await(30, TimeUnit.SECONDS))
        try { then(s, s.prompt as Prompt.Deploy, placed) } finally { s.stopAndWait() }
    }

    /** The zone's inner edge, in hundredths: side 0 deploys on the left here. Only a 25mm base (the Azeb) may stand in the last column: a wider one would cross the line from its centre. */
    private val line = (Maps.RIM + Maps.ZONE) * Geometry.UNIT   // SCENARIOS-5: the 6" zone of the scenario tables, inside the 1" rim (SCENARIOS-11)

    @Test fun `a point whose base crosses the zone's inner edge is refused, the cell's best spot is accepted (Rulebook p77)`() = game(listOf("azeb-skirmisher", "janissary", "yuzbasi")) { s, p, _ ->
        val g = s.state
        assertTrue(Deployment.isLeft(g, 0))
        var crossing = 0
        for (m in p.remaining) for (c in p.zoneOf(m)) {
            assertTrue(Deployment.pointOk(g, m, g.ptOf(m, c)), "best spot of $c for ${m.def.id}")
            for (pt in g.board.clearanceFor(g.baseMm(m)).lattice(c)) {
                val over = pt.x + g.rad(m) * Geometry.UNIT > line + 1.5
                if (over) { if (g.canStandAt(m, pt)) crossing++; assertFalse(Deployment.pointOk(g, m, pt), "$pt for ${m.def.id}") }
            }
        }
        assertTrue(crossing > 0, "some points fit the table but cross the line")
    }

    @Test fun `the snap never offers a refused point, and a finger inside a free cell snaps into it`() = game(listOf("azeb-skirmisher", "janissary", "yuzbasi")) { s, p, _ ->
        val g = s.state; val m = p.remaining.first(); val zone = p.zoneOf(m)
        var y = -1f
        while (y < g.board.height + 1f) {
            var x = -1f
            while (x < 6f) {
                val snap = assertNotNull(s.deploySnap(m, x, y))
                assertTrue(snap.to in zone)
                snap.at?.let { assertEquals(snap.to, it.cell); assertTrue(Deployment.pointOk(g, m, it), "$it") }
                assertEquals(0f, snap.of)
                x += 0.37f
            }
            y += 0.61f
        }
        for (c in zone) {
            val spot = g.ptOf(m, c)
            if (spot == Pt.centreOf(c)) assertEquals(c, s.deploySnap(m, c.x + 0.5f, c.y + 0.5f)?.to)
        }
    }

    @Test fun `deploying on the snapped point puts the base there, and a point over the line is not accepted`() = game(listOf("azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher")) { s, p, placed ->
        val g = s.state; val m: ModelState = p.remaining.first()
        val bad = p.zoneOf(m).flatMap { c -> g.board.clearanceFor(g.baseMm(m)).lattice(c) }.first { g.canStandAt(m, it) && !Deployment.pointOk(g, m, it) }
        s.deploy(m, bad.cell, bad)                                  // dropped: the prompt stays open
        val snap = p.zoneOf(m).sortedWith(compareBy({ it.x }, { it.y })).firstNotNullOf { c -> s.deploySnap(m, c.x + 0.8f, c.y + 0.8f)?.takeIf { it.at != null } }
        s.deploy(m, snap.to, snap.at)
        assertTrue(placed.await(30, TimeUnit.SECONDS))
        assertEquals(snap.at, m.at)
    }

    @Test fun `without a Deploy prompt there is nothing to snap`() = game(listOf("janissary", "janissary")) { s, p, _ ->
        s.stopAndWait()
        val done = InteractiveSession(data, Warband("me", listOf("janissary")), Warband("ai", listOf("janissary")), Scenario.SKIRMISH, 3L, 0)
        assertNull(done.deploySnap(p.remaining.first(), 1f, 1f))
    }
}
