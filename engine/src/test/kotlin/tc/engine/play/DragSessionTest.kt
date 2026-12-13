package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import tc.engine.sim.reachAt
import tc.engine.sim.moveBudgetH
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** P5b of docs/tabletop-movement-v1.1.md (decision 7): a dragged ghost base settles on the reachable spot nearest the finger, with its ruler. */
class DragSessionTest {
    private val data = GameData.loadBundled()

    @Test fun `a dragged base snaps to the reachable spot nearest the finger and measures the route`() {
        val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I, 7L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1)
        var checked = false
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    if (!checked) {
                        checked = true
                        val m = p.active
                        val far = p.moveCells.maxBy { Math.abs(it.x - m.pos.x) + Math.abs(it.y - m.pos.y) }
                        // the finger a little off that cell's spot: it still lands there
                        val spot = s.state.ptOf(m, far)
                        val snap = assertNotNull(s.dragTo(spot.x / 100f + 0.1f, spot.y / 100f - 0.1f, p.moveCells))
                        assertEquals(far, snap.to)
                        assertEquals(spot.x / 100f, snap.x, 1e-4f); assertEquals(spot.y / 100f, snap.y, 1e-4f)
                        assertEquals(m.def.move.toFloat(), snap.of, 1e-4f)
                        assertTrue(snap.inches > 0f && snap.inches <= snap.of + 1e-4f, "within the allowance: ${snap.ruler}")
                        assertEquals(s.routeFor(far)!!.second, Math.ceil(snap.inches - 1e-4).toInt(), "the ruler agrees with the route")
                        // a finger far off the table snaps to the nearest reachable spot, never off the reach
                        val off = assertNotNull(s.dragTo(-50f, -50f, p.moveCells))
                        assertTrue(off.to in p.moveCells)
                        // MOVE-2: every snap of a fine drag is a ¼" lattice point the engine accepts as the Move's end
                        val g = s.state
                        for (c in p.moveCells.take(12)) for ((dx, dy) in listOf(0.13f to 0.37f, -0.31f to 0.08f, 0.44f to -0.21f)) {
                            val sp = g.ptOf(m, c)
                            val sn = assertNotNull(s.dragTo(sp.x / 100f + dx, sp.y / 100f + dy, p.moveCells))
                            val pt = sn.at ?: g.ptOf(m, sn.to)
                            assertEquals(0, pt.x % tc.engine.sim.Geometry.LATTICE); assertEquals(0, pt.y % tc.engine.sim.Geometry.LATTICE)
                            if (sn.at != null) assertNotNull(g.reachAt(m, sn.at!!, g.moveBudgetH()), "snap $pt is a legal end")
                        }
                        done.countDown()
                    }
                    s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(30, TimeUnit.SECONDS))
        s.stop()
    }

    @Test fun `the ruler reads like a tape measure`() {
        assertEquals("5.6 of 8", DragSnap(tc.engine.sim.Pos(0, 0), 0f, 0f, 5.62f, 8f, 0.5f).ruler)
        assertEquals("6 of 6", DragSnap(tc.engine.sim.Pos(0, 0), 0f, 0f, 6f, 6f, 0.5f).ruler)
    }
}
