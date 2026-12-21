package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SplitMoveSessionTest {
    private val data = GameData.loadBundled()

    @Test fun `a human move can be split over several prompts`() {
        val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 7L, 0, manualDeploy = false).noPause()
        val acts = CopyOnWriteArrayList<Prompt.PickAction>(); val done = CountDownLatch(1)
        var step = 0
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (acts.isEmpty() || step in 1..1) {
                    acts += p
                    val first = acts.size == 1
                    if (first) {
                        step = 1
                        val bd = s.state.board
                        // two cells away in a straight line over plain flat ground (SCENARIOS-7: or the zone trench's floor, at table level), so the move costs exactly 2" (a diagonal step is 1.41")
                        val to = p.moveCells.first { c -> (c.x == p.active.pos.x || c.y == p.active.pos.y) && Math.max(Math.abs(c.x - p.active.pos.x), Math.abs(c.y - p.active.pos.y)) == 2 && bd.line(p.active.pos, c).all { bd.at(it) in setOf(tc.engine.sim.Terrain.OPEN, tc.engine.sim.Terrain.TRENCH) && bd.heightAt(it) == bd.heightAt(p.active.pos) } }
                        assertNotNull(s.routeFor(to))
                        val other = java.util.concurrent.Executors.newSingleThreadExecutor()
                        val r = other.submit<Any?> { s.routeFor(to) }.get(10, TimeUnit.SECONDS)
                        assertNotNull(r, "route from another thread")
                        other.shutdown()
                        for (c in p.moveCells) { assertNotNull(s.routeFor(c), "move route $c"); s.routeNotes(c) }
                        for (c in p.dashCells) { assertNotNull(s.routeFor(c, dash = true), "dash route $c"); s.routeNotes(c, dash = true) }
                        for (c in p.retreatCells) { assertNotNull(s.routeFor(c, retreat = true), "retreat route $c"); s.routeNotes(c, retreat = true) }
                        // MOVE-14 M0: a Move is measured from where the base stands, which may be off its cell's centre: put it down exactly 2" along
                        val a0 = p.active.at
                        val at = tc.engine.sim.Pt(a0.x + 200 * Integer.signum(to.x - p.active.pos.x), a0.y + 200 * Integer.signum(to.y - p.active.pos.y))
                        s.act(Action.Move(at.cell, at))
                    } else { step = 2; s.endActivation(); done.countDown() }
                } else s.endActivation()
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(30, TimeUnit.SECONDS))
        val a = acts[0]; val b = acts[1]
        assertEquals(a.active.def.move, a.moveBudget)
        assertEquals(a.active.def.move - 2, b.moveBudget)
        assertTrue(b.moveCells.isNotEmpty())
        s.stop()
    }
}
