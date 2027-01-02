package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import tc.engine.sim.dashPrey
import tc.engine.sim.moveBudgetH
import tc.engine.sim.pathLegs
import tc.engine.sim.pointMoveLegal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * MOVE-14 M1-M2 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): the prompt carries the Move and Dash ranges as smooth shapes, and the
 * session measures a path through ghosts without moving anything; the path's action commits it as one Move. Rulebook p.16 (pre-measuring is allowed),
 * p.17 (Move).
 */
class GhostPathSessionTest {
    private val data = GameData.loadBundled()

    @Test fun `p16 p17 the ranges come with the prompt and a ghost path is measured, then walked`() {
        val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I.withMap(tc.engine.sim.Places.crossroads), 7L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1)
        var sent: Action? = null; var start: Pt? = null; var moverId = -1
        var failure: Throwable? = null
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                    is Prompt.PickAction -> {
                        if (sent == null && p.moveCells.isNotEmpty()) {
                            val m = p.active; val g = s.state
                            assertTrue(p.reach.move.isNotEmpty(), "the Move range is drawn")
                            assertEquals(g.moveBudgetH(), p.reach.moveBudget)
                            // a border point is never further than the Move from where the base stands (p.17), and one base more past a jump (p.20, MOVE-19)
                            for (loop in p.reach.move) for (q in loop) assertTrue(m.at.distTo(q) <= m.def.move + m.def.baseMm / 25.4 + 0.1, "border point $q is ${m.at.distTo(q)}\" away")
                            // two ghosts towards the middle of the table, the finger wherever: each lands on a legal point
                            val mid = Pt(g.board.width * 50, g.board.height * 50)
                            val g1 = Pt(m.at.x + (mid.x - m.at.x).coerceIn(-150, 150), m.at.y + (mid.y - m.at.y).coerceIn(-150, 150))
                            val g2 = Pt(g1.x + (mid.x - g1.x).coerceIn(-150, 150), g1.y + 200)
                            val pv = assertNotNull(s.pathPreview(listOf(g1, g2)))
                            assertEquals(2, pv.points.size)
                            assertEquals(m.at, pv.line.first(), "the line starts at the model")
                            assertEquals(pv.points.last(), pv.line.last(), "and ends at the last ghost")
                            assertTrue(pv.total <= pv.budget, "${pv.ruler}")
                            assertEquals(pv.legs.sum(), pv.total)
                            assertEquals(pv.legs.runningReduce { a, b -> a + b }, g.pathLegs(m, pv.points.dropLast(1), pv.points.last(), pv.budget), "the session and the engine agree")
                            assertTrue(s.remainingField(listOf(g1, g2)).isNotEmpty() || pv.left < 30, "a range is left round the last ghost")
                            val a = assertNotNull(pv.action)
                            sent = a; start = m.at; moverId = m.id
                            s.act(a)
                        } else if (sent != null && done.count > 0) {
                            val a = sent as Action.Move
                            val m = s.state.models.first { it.id == moverId }
                            assertTrue(m.at == a.at || m.at != start, "the model walked the path")
                            done.countDown(); s.endActivation()
                        } else s.endActivation()
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    else -> {}
                }
            } catch (t: Throwable) { failure = t; done.countDown() }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        s.stop()
        failure?.let { throw it }
    }

    @Test fun `Rulebook p26 - the end points of a bound Dash are marked, and a ghost put near one settles on it (MOVE-10)`() {
        val s = InteractiveSession(data, Warband("me", listOf("trench-pilgrim", "trench-pilgrim")), Warband("ai", listOf("azeb-skirmisher", "azeb-flamer")), Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 7L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1)
        var checked = 0; var failure: Throwable? = null; val walked = HashSet<Int>()
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                    is Prompt.PickAction -> {
                        val g = s.state; val m = p.active
                        if (done.count > 0 && p.dashCells.isNotEmpty() && p.reach.move.isNotEmpty() && g.dashPrey(m).isNotEmpty()) {
                            assertTrue(p.reach.dash.isEmpty() && p.reach.dashPoints.isNotEmpty(), "marks, not an area")
                            assertTrue(p.reach.move.isNotEmpty(), "the Move stays free")
                            for (q in p.reach.dashPoints) {
                                val pv = assertNotNull(s.pathPreview(listOf(q), dash = true))
                                assertEquals(q, pv.points.single()); assertTrue(!pv.chain, "a bound Dash takes one ghost")
                                assertTrue(g.pointMoveLegal(m, assertNotNull(pv.action)), "$q")
                            }
                            val near = assertNotNull(s.pathPreview(listOf(m.at), dash = true))
                            assertTrue(near.points.single() in p.reach.dashPoints, "a ghost elsewhere settles on a mark")
                            checked = p.reach.dashPoints.size; done.countDown()
                        }
                        // SCENARIOS-12: both sides set up in the zone trench, behind its parapet, out of each other's sight: walk out towards the enemy
                        // first (once per Activation), so a bound Dash comes up
                        val foe = g.models.filter { it.side != m.side && it.onTable && it.alive }
                        if (done.count > 0 && m.id !in walked && p.moveCells.isNotEmpty() && foe.isNotEmpty()) {
                            walked += m.id
                            s.act(Action.Move(p.moveCells.minBy { c -> foe.minOf { Math.abs(it.pos.x - c.x) + Math.abs(it.pos.y - c.y) } }))
                        } else { walked -= m.id; s.endActivation() }
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.GameOver -> done.countDown()
                    else -> {}
                }
            } catch (t: Throwable) { failure = t; done.countDown() }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        s.stop()
        failure?.let { throw it }
        assertTrue(checked > 0, "no bound Dash came up")
    }

    /**
     * APP-295: the hops of the paths through each of [ghosts] (columns of the mover's own row), for a model [id] on ground 4" high cut by a gap down to the table over the
     * columns 10 to [last], along the whole table or only in the mover's row ([hole]).
     */
    private fun hops(id: String, last: Int, hole: Boolean, vararg ghosts: List<Int>): List<List<Hop>> {
        val s = InteractiveSession(data, Warband("me", listOf(id)), Warband("ai", listOf("azeb-skirmisher")), Scenario.I.withMap(tc.engine.sim.Places.crossroads), 7L, 0, manualDeploy = false).noPause()
        val done = CountDownLatch(1); var failure: Throwable? = null; var out: List<List<Hop>> = emptyList()
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (done.count > 0) {
                    val g = s.state; val m = p.active; val b = g.board; val home = m.at
                    try {
                        val w = b.width; val h = b.height
                        g.board = tc.engine.sim.Board(w, h, List(w * h) { tc.engine.sim.Terrain.OPEN }, List(w * h) { i -> if (i % w in 10..last && (!hole || i / w == 12)) 0 else 4 })
                        m.pos = tc.engine.sim.Pos(8, 12)
                        out = ghosts.map { l -> assertNotNull(s.pathPreview(l.map { Pt(it * 100 + 50, 1250) })).also { assertNotNull(it.action) }.hops }
                    } catch (t: Throwable) { failure = t }
                    g.board = b; m.at = home
                    done.countDown(); s.endActivation()
                }
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS)); s.stop()
        failure?.let { throw it }
        return out
    }

    @Test fun `p20 a path says which gaps it goes over, and whether it jumps them`() {
        fun at(x: Int) = tc.engine.sim.Pos(x, 12)
        // one leg, then two with the jump in the second, then one that stays on this side
        val wide = hops("janissary", 11, false, listOf(12), listOf(9, 12), listOf(9))
        assertEquals(listOf(listOf(Hop(at(9), at(12), true)), listOf(Hop(at(9), at(12), true)), emptyList()), wide)
        assertEquals(listOf(listOf(Hop(at(9), at(11), false))), hops("lion-of-jabir", 10, false, listOf(11)), "narrower than its base: stepped across")
        assertEquals(listOf(emptyList()), hops("janissary", 10, true, listOf(11)), "walked round")
    }
}
