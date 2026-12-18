package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-14 M0 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): routes start where the base stands, not at its cell's centre, and end on the
 * exact point. Rulebook p.17 (Move): up to the Movement characteristic, by any path, measured from the base; p.19: Difficult ground counts double, a
 * climb costs at least its height (MOVE-11).
 */
class FreeMoveTest {
    private val data = TestShared.data
    private val w = 24; private val h = 24
    private val start = Pt(1030, 1070)

    private fun board(terrain: (Pos) -> Terrain = { Terrain.OPEN }, height: (Pos) -> Int = { 0 }) =
        Board(w, h, List(w * h) { terrain(Pos(it % w, it / w)) }, List(w * h) { height(Pos(it % w, it / w)) })

    private fun game(b: Board, at: Pt = start, id: String = "azeb-skirmisher"): GameState {
        val m = ModelState(0, 0, 0, data.model(id), at.cell)
        val e = ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(w - 1, h - 1))
        val g = GameState(data, b, listOf(m, e), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(m)
        m.at = at
        return g
    }

    private fun lattice(g: GameState, around: Pt, r: Double) = buildList {
        val k = Math.ceil(r * 4).toInt() + 1
        for (i in -k..k) for (j in -k..k) {
            val p = Pt(Math.floorDiv(around.x, 25) * 25 + i * 25, Math.floorDiv(around.y, 25) * 25 + j * 25)
            if (g.board.inBounds(p.cell)) add(p)
        }
    }

    @Test fun `p17 on an open table a point costs its straight distance from where the base stands`() {
        val g = game(board()); val m = g.models[0]
        var near = 0; var far = 0
        for (p in lattice(g, start, 6.5)) {
            val d = start.distTo(p)
            if (d in 5.80..5.95) {
                val c = assertNotNull(g.reachAt(m, p, 600), "$p at ${"%.2f".format(d)}\" is in reach")
                assertTrue(Math.abs(c - d * 100) <= 2, "$p costs $c for ${"%.2f".format(d)}\"")
                near++
            }
            if (d in 6.05..6.40) { assertNull(g.reachAt(m, p, 600), "$p at ${"%.2f".format(d)}\" is out of reach"); far++ }
        }
        assertTrue(near > 20 && far > 20, "$near points inside, $far outside")
    }

    @Test fun `p17 the route's first corner is where the base stands`() {
        val g = game(board()); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(14, 13), budget = 600))
        assertEquals(start, plan.pts.first())
        assertEquals(Pt.centreOf(Pos(14, 13)), plan.pts.last())
        assertEquals(Math.round(start.distTo(Pt.centreOf(Pos(14, 13))) * 100).toInt(), plan.len, "one straight run from the base's own point")
    }

    @Test fun `p17 round a 3in pillar the cost is the way round, never the straight line`() {
        // a pillar (Impassable) on columns 12-14, rows 9-11; the model left of it, the point right of it on the same line
        val b = board({ p -> if (p.x in 12..14 && p.y in 9..11) Terrain.WALL else Terrain.OPEN })
        val from = Pt(1030, 1050)
        val g = game(b, from); val m = g.models[0]
        val to = Pt(1650, 1050)
        val c = assertNotNull(g.reachAt(m, to, 1200))
        // the shortest way round passes the pillar's corners with half the base clear of them (Rulebook p.19): no shorter than the way round the bare
        // corners, no longer than the way round square corners pushed out by half the base (plus the quarter-inch lattice)
        fun round(off: Double): Double {
            val o = (off * 100).toInt(); val c1 = Pt(1200 - o, 900 - o); val c2 = Pt(1500 + o, 900 - o)
            return (from.distTo(c1) + c1.distTo(c2) + c2.distTo(to)) * 100
        }
        val r = Geometry.radius(m.def.baseMm) / 2
        assertTrue(c >= round(0.0), "costs $c, round the bare corners ${round(0.0).toInt()}")
        assertTrue(c <= round(r) + 25, "costs $c, round corners pushed out ${round(r).toInt()}")
        assertTrue(c > Math.round(from.distTo(to) * 100) + 50, "never the straight line through the pillar")
    }

    @Test fun `p19 Difficult ground crossed counts double`() {
        // a 2in strip of Difficult ground across the way
        val b = board({ p -> if (p.x in 12..13) Terrain.DIFFICULT else Terrain.OPEN })
        val g = game(b); val m = g.models[0]
        val to = Pt(1550, 1050)
        val c = assertNotNull(g.reachAt(m, to, 1200))
        val d = start.distTo(to) * 100
        assertTrue(c >= d + 200 - 10, "costs $c: ${d.toInt()} plus 2in more for the strip")
        assertTrue(c <= d + 200 + 40, "costs $c: ${d.toInt()} plus 2in more for the strip")
    }

    @Test fun `p19 a climb up a 2in wall costs at least its height`() {
        val b = board(height = { p -> if (p.x >= 12) 2 else 0 })
        val g = game(b); val m = g.models[0]
        val to = Pt(1225, 1075)
        val c = assertNotNull(g.reachAt(m, to, 1200))
        assertTrue(c >= 200 + 100, "costs $c: the ground to the foot of the wall plus 2in up")
        assertTrue(c >= Math.round(start.distTo(to) * 100), "never less than the straight line")
    }

    @Test fun `p17 a Move to an exact point puts the base there and spends its distance`() {
        val g = game(board()); val m = g.models[0]
        g.multiStepSide = 0
        val to = Pt(1525, 1300)
        val d = Math.round(start.distTo(to) * 100).toInt()
        g.apply(Action.Move(to.cell, to), SeededRng(2))
        assertEquals(to, m.at)
        assertEquals(600 - d, g.act.moveLeft, "the movement left is the budget less the straight distance")
    }
}
