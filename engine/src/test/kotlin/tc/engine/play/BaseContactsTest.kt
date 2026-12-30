package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** APP-292: where a ghost base would be in contact with another base or with terrain (Rulebook p.15, "In Contact"). A 25 mm base has a radius of 0.49". */
class BaseContactsTest {
    private val w = 12
    private fun board(t: (Int, Int) -> Terrain = { _, _ -> Terrain.OPEN }, h: (Int, Int) -> Int = { _, _ -> 0 }, ob: (Int, Int) -> Int = { _, _ -> 0 }, decks: Map<Pos, Deck> = emptyMap()) =
        Board(w, w, List(w * w) { t(it % w, it / w) }, List(w * w) { h(it % w, it / w) }, obstacles = List(w * w) { ob(it % w, it / w) }, decks = decks)
    private fun model(id: Int, x: Double, y: Double) = ModelView(id, 'A', "m$id", id < 2, Pos(x.toInt(), y.toInt()), Status.ACTIVE, 0, 6, false, 10, atX = x.toFloat(), atY = y.toFloat())
    private fun of(b: Board, models: List<ModelView> = emptyList(), at: Pt = Pt(500, 500), mm: Int = 25) = BaseContacts.of(b, models, 0, at, mm, 0)
    private val wallAt7 = { x: Int, _: Int -> if (x == 7) Terrain.WALL else Terrain.OPEN }

    @Test fun `open ground, the model's old place and a model that is out touch nothing`() {
        assertEquals(emptyList(), of(board(), listOf(model(0, 5.4, 5.0), model(2, 6.1, 5.0).copy(status = Status.OUT))))
    }

    @Test fun `a friend and an enemy touched get one X each on the rim towards them, down to a gap of 0,3 inches`() {
        assertEquals(listOf(Pt(549, 500), Pt(451, 500)), of(board(), listOf(model(1, 6.18, 5.0), model(2, 3.82, 5.0))))
        assertEquals(1, of(board(), listOf(model(1, 6.28, 5.0))).size)
        assertEquals(0, of(board(), listOf(model(1, 6.34, 5.0))).size)
    }

    @Test fun `a flat wall gives one X to a small base and to a big one, a corner two`() {
        assertEquals(listOf(Pt(680, 550)), of(board(wallAt7), at = Pt(631, 550)))
        assertEquals(listOf(Pt(680, 550)), of(board(wallAt7), at = Pt(562, 550), mm = 60))
        val corner = board({ x, y -> if (x == 7 || y == 7) Terrain.WALL else Terrain.OPEN })
        assertEquals(setOf(Pt(680, 631), Pt(631, 680)), of(corner, at = Pt(631, 631)).toSet())
    }

    @Test fun `a crate stack beside it gives one X, standing on it none`() {
        val crate = board({ x, y -> if (x == 7 && y == 5) Terrain.COVER else Terrain.OPEN }, ob = { x, y -> if (x == 7 && y == 5) 2 else 0 })
        assertEquals(listOf(Pt(680, 550)), of(crate, at = Pt(631, 550)))
        assertEquals(emptyList(), of(crate, at = Pt(750, 550)))
    }

    @Test fun `wire and a drop touch nothing, nor does a model on a ledge 3 inches up`() {
        assertEquals(emptyList(), of(board({ x, _ -> if (x == 7) Terrain.DIFFICULT else Terrain.OPEN }), at = Pt(631, 550)))
        assertEquals(emptyList(), of(board(h = { x, _ -> if (x >= 7) -2 else 0 }), at = Pt(631, 550)))
        val ledge = board(h = { x, _ -> if (x >= 7) 3 else 0 })
        val up = model(1, 7.5, 5.5)
        assertEquals(of(ledge, at = Pt(631, 550)), of(ledge, listOf(up), at = Pt(631, 550)))
    }

    @Test fun `a base that overhangs the foot of a wall gets one X on the side of that wall`() {
        val ledge = board(h = { x, _ -> if (x >= 7) 3 else 0 })
        assertEquals(listOf(Pt(724, 550)), of(ledge, at = Pt(675, 550)))
    }

    @Test fun `a deck overhead is not touched`() {
        val b = board(decks = mapOf(Pos(6, 5, 1) to Deck(3), Pos(7, 5, 1) to Deck(3)))
        assertEquals(emptyList(), of(b, at = Pt(631, 550)))
    }

    @Test fun `a Charge offers the point where the model ends when the dice cover the route (Rulebook p18)`() {
        val data = GameData.loadBundled()
        var full = 0
        for (seed in 1L..12L) {
            val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary")), Warband("ai", listOf("azeb-flamer")), Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), seed, 0, manualDeploy = false).noPause()
            val done = CountDownLatch(1)
            var charge: Option? = null; var mover = -1; var failure: Throwable? = null
            s.listener = { p ->
                try {
                    when (p) {
                        is Prompt.PickModel -> if (charge == null) {
                            val m = s.state.models.first { it.id == p.candidates.first().id }; val foe = s.state.models.first { it.side != m.side }
                            m.pos = Pos(10, 10); m.at = Pt.centreOf(m.pos); foe.pos = Pos(15, 10); foe.at = Pt.centreOf(foe.pos)
                            s.chooseModel(p.candidates.first())
                        } else done.countDown()
                        is Prompt.PickAction -> {
                            val o = p.charges.firstOrNull()
                            if (charge == null && o != null) { charge = o; mover = p.active.id; assertNotNull(o.endsAt); s.act(o.action) }
                            else {
                                val c = charge; val m = s.state.models.firstOrNull { it.id == mover }
                                if (c != null && m != null && m.pos == c.route!!.last()) { assertEquals(c.endsAt, m.at); full++ }
                                done.countDown()
                            }
                        }
                        is Prompt.SpendOnTest -> s.spendOnTest(0)
                        is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                        else -> done.countDown()
                    }
                } catch (t: Throwable) { failure = t; done.countDown() }
            }
            s.start()
            done.await(20, TimeUnit.SECONDS)
            s.stop()
            failure?.let { throw it }
        }
        assertTrue(full > 0, "no Charge covered its whole route in 12 games")
    }
}
