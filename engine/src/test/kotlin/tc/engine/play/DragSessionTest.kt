package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import tc.engine.sim.climbs
import tc.engine.sim.drop
import tc.engine.sim.openStep
import tc.engine.sim.legPlan
import tc.engine.sim.planHazards
import tc.engine.sim.movePlanH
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
        val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 7L, 0, manualDeploy = false).noPause()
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

    /** MOVE-11, Rulebook p.19: "enough movement to clear the entire surface"; the drag's ruler never reads less than the height of the wall the route climbs. */
    @Test fun `p19 the ruler of a dragged climb or trench wall reads at least its height`() {
        val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I.withMap(tc.engine.sim.Places.crossroads), 7L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1)
        var measured = 0; var walls = 0; val short = ArrayList<String>()
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val g = s.state; val m = p.active; val b = g.board
                    if (done.count > 0) for (i in 0 until b.width * b.height) {
                        val from = Pos(i % b.width, i / b.width)
                        for (to in b.neighbors(from)) {
                            val up = b.heightAt(to) - b.heightAt(from)
                            // MOVE-23: a trench wall takes no roll, but its height counts too
                            val wall = up in 2..3 && g.openStep(from, to)
                            if (up !in 2..6 || (!wall && !g.climbs(from, to))) continue
                            val home = m.pos
                            m.pos = from
                            val plan = g.movePlanH(m, to, budget = g.moveBudgetH())
                            if (plan != null && plan.cells == listOf(to)) for (q in b.clearanceFor(g.baseMm(m)).lattice(to)) {
                                val sn = s.dragTo(q.x / 100f, q.y / 100f, setOf(to)) ?: continue
                                if (sn.to != to) continue
                                // the point the drag settled on: `q` itself may have no room for the base, and the nearest one that has may take another way
                                val at = sn.at ?: tc.engine.sim.Pt(Math.round(sn.x * 100), Math.round(sn.y * 100), to.up)
                                // MOVE-18: a point whose straight run goes up by a low step beside the wall takes no Climb
                                val leg = g.legPlan(m, at, plan)!!
                                if (if (wall) (listOf(from) + leg.cells).zipWithNext().none { (f, t) -> g.openStep(f, t, m) && g.drop(t, f, m) == up } else g.planHazards(m, leg).none { (f, t) -> g.climbs(f, t, m) }) continue
                                if (wall) walls++ else measured++
                                if (sn.inches < up) short += "$from to $to, $up\" up: ${sn.inches}"
                            }
                            m.pos = home
                        }
                    }
                    done.countDown()
                    s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                else -> {}
            }
        }
        s.start()
        // it measures every climb of the map, about 20 s alone, longer beside the other test JVMs
        assertTrue(done.await(120, TimeUnit.SECONDS))
        s.stop()
        assertTrue(measured > 0 && walls > 0, "the map has something to climb ($measured) and trench walls ($walls)")
        assertEquals(emptyList(), short)
    }

    @Test fun `the ruler reads like a tape measure`() {
        assertEquals("5.6 of 8", DragSnap(tc.engine.sim.Pos(0, 0), 0f, 0f, 5.62f, 8f, 0.5f).ruler)
        assertEquals("6 of 6", DragSnap(tc.engine.sim.Pos(0, 0), 0f, 0f, 6f, 6f, 0.5f).ruler)
    }
}
