package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-14 M1 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): the range drawn on the map is the border of the points a model can end on.
 * Rulebook p.17 (Move: up to the Movement characteristic by any path, never within 1" of an enemy), p.19 (Difficult ground counts double; Impassable
 * terrain cannot be crossed), p.25 (terrain types).
 */
class ReachFieldTest {
    private val data = TestShared.data
    private val w = 30; private val h = 30
    private val start = Pt(1530, 1570)

    private fun board(terrain: (Pos) -> Terrain = { Terrain.OPEN }) = Board(w, h, List(w * h) { terrain(Pos(it % w, it / w)) }, List(w * h) { 0 })

    private fun game(b: Board, at: Pt = start, id: String = "azeb-skirmisher", enemyAt: Pos = Pos(w - 1, h - 1)): GameState {
        val m = ModelState(0, 0, 0, data.model(id), at.cell)
        val e = ModelState(1, 1, 1, data.model("azeb-skirmisher"), enemyAt)
        val g = GameState(data, b, listOf(m, e), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(m)
        m.at = at
        return g
    }

    @Test fun `p17 on an open table the Move range is a circle of the budget`() {
        val g = game(board()); val m = g.models[0]
        val f = g.reachField(m, start, 600, MoveMode.MOVE)
        val loops = f.outline()
        assertEquals(1, loops.size, "one border")
        for (p in loops[0]) assertTrue(Math.abs(start.distTo(p) - 6.0) <= 0.05, "border point $p is ${"%.3f".format(start.distTo(p))}\" away")
        assertTrue(loops[0].size > 60, "a smooth border, ${loops[0].size} points")
    }

    @Test fun `p19 a wall cuts the range and the ground behind it is reached only round its end`() {
        // an Impassable wall across the way, from row 10 to row 20, at column 17
        val g = game(board({ p -> if (p.x == 17 && p.y in 10..20) Terrain.WALL else Terrain.OPEN })); val m = g.models[0]
        val f = g.reachField(m, start, 600, MoveMode.MOVE)
        val behind = Pt(1900, 1575)
        assertTrue(start.distTo(behind) < 6.0, "behind the wall, within 6\" as the crow flies")
        assertNull(f.costAt(behind), "but the way round the wall is longer than 6\"")
        val fBig = g.reachField(m, start, 1400, MoveMode.MOVE)
        val c = assertNotNull(fBig.costAt(behind))
        assertTrue(c > 900, "round the end of the wall: $c")
    }

    @Test fun `p17 an enemy's 1in zone is a hole in the range`() {
        val g = game(board(), enemyAt = Pos(18, 15)); val m = g.models[0]
        val e = g.models[1]
        val f = g.reachField(m, start, 900, MoveMode.MOVE)
        assertNull(f.costAt(g.board.clearanceFor(25).snap(e.at)), "never on the enemy")
        assertTrue(f.outline().size >= 2, "the border and the hole round the enemy")
        for ((p, _) in f.points()) assertTrue(Geometry.edgeDistance(p, g.rad(m), 0.0, e.at, g.rad(e), 0.0) > 1.0, "$p keeps 1\" from the enemy")
    }

    @Test fun `p19 a whole Difficult table halves the range`() {
        val g = game(board({ Terrain.DIFFICULT })); val m = g.models[0]
        val loops = g.reachField(m, start, 600, MoveMode.MOVE).outline()
        assertEquals(1, loops.size)
        for (p in loops[0]) assertTrue(start.distTo(p) in 2.5..3.3, "border point $p is ${"%.2f".format(start.distTo(p))}\" away, about 3\"")
    }

    @Test fun `p19 every point the range offers at the edge of Difficult ground is one a Move may end on`() {
        // SCENARIOS-3: the route to a Difficult cell's centre costs up to 1.4" more than a point at its near edge, and was not searched that far
        val g = game(board({ p -> if (p.x in 17..18 || p.y in 12..13) Terrain.DIFFICULT else Terrain.OPEN })); val m = g.models[0]
        for (from in listOf(Pt(1500, 1600), Pt(1550, 1550), Pt(1600, 1575))) for (budget in listOf(200, 250, 284, 325)) {
            m.at = from
            val offered = g.reachField(m, from, budget, MoveMode.MOVE).points().filter { it.value <= budget }
            assertTrue(offered.size > 50)
            for ((p, c) in offered) assertEquals(c, g.reachAt(m, p, budget), "$p from $from with $budget")
        }
    }

    @Test fun `p17 a range from a ghost with 2_4in left is a 2_4in circle there`() {
        val g = game(board()); val m = g.models[0]
        val ghost = Pt(1900, 1700)
        val loops = g.reachField(m, ghost, 240, MoveMode.MOVE).outline()
        assertEquals(1, loops.size)
        for (p in loops[0]) assertTrue(Math.abs(ghost.distTo(p) - 2.4) <= 0.05, "border point $p is ${"%.3f".format(ghost.distTo(p))}\" from the ghost")
        assertEquals(start, m.at, "the model is put back")
    }

    @Test fun `Slow a Slow model's Dash range is a 3in circle`() {
        val g = game(board(), id = "scripture-guardian"); val m = g.models[0]
        assertEquals(300, g.dashBudgetH(), "Slow: Movement 3\" for a Dash (Mercenaries p.11)")
        val loops = g.reachField(m, m.at, g.dashBudgetH(), MoveMode.DASH).outline()
        assertEquals(1, loops.size)
        for (p in loops[0]) assertTrue(Math.abs(m.at.distTo(p) - 3.0) <= 0.05, "border point $p is ${"%.3f".format(m.at.distTo(p))}\" away")
    }

    @Test fun `a Retreat range keeps more than 1in from every enemy`() {
        val g = game(board(), enemyAt = Pos(16, 15)); val m = g.models[0]; val e = g.models[1]
        val f = g.reachField(m, m.at, 600, MoveMode.RETREAT)
        assertTrue(f.points().isNotEmpty())
        for ((p, _) in f.points()) assertTrue(Geometry.edgeDistance(p, g.rad(m), 0.0, e.at, g.rad(e), 0.0) > 1.0, "$p is more than 1\" from the enemy")
    }

    @Test fun `p17 p20 no point offered on Gallows Redoubt is further than the Move and one base for each jump (MOVE-19)`() {
        val b = Maps.board(Maps.gallowsRedoubt)
        val g = game(b, Pt.centreOf(Pos(0, 0)), id = "janissary", enemyAt = Pos(b.width - 1, b.height - 1)); val m = g.models[0]
        var checked = 0
        for (y in 1 until b.height step 3) for (x in 1 until b.width step 3) {
            val c = Pos(x, y)
            if (!g.fits(c, m) || cheb(c, g.models[1].pos) < 3) continue
            val from = Pt.centreOf(c)
            for ((q, cost) in g.reachField(m, from, 600, MoveMode.MOVE).points()) if (cost <= 600) {
                checked++
                if (from.distTo(q) <= 6.02) continue
                // placing the model on the far side of a jump is free (p.20), so each jump on the way adds one base (32mm) and nothing else does
                m.at = from
                val route = listOf(c) + assertNotNull(g.movePlanH(m, q.cell, budget = 600 + ROUTE_MARGIN), "$q from $from").cells
                val jumps = route.zipWithNext().count { (a, z) -> cheb(a, z) > 1 && !g.climbsOver(a, z, m) }
                assertTrue(from.distTo(q) <= 6.0 + 1.26 * jumps + 0.02, "$q is ${from.distTo(q)}\" from $from for $cost, $jumps jumps")
            }
        }
        assertTrue(checked > 10_000, "$checked points")
    }

    @Test fun `time to build a 12in Move field on a dense table`() {
        val l = Maps.all.maxBy { l -> Maps.board(l).let { b -> (0 until b.width).sumOf { x -> (0 until b.height).count { y -> b.at(Pos(x, y)) != Terrain.OPEN } } } }
        val b = Maps.board(l)
        var s = Pos(b.width / 2, b.height / 2)
        val probe = game(b, Pt.centreOf(s))
        if (!probe.fits(s, probe.models[0])) s = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }
            .filter { b.at(it) == Terrain.OPEN && probe.fits(it, probe.models[0]) }.minBy { cheb(it, Pos(b.width / 2, b.height / 2)) }
        val g = game(b, Pt.centreOf(s), enemyAt = Pos(0, 0)); val m = g.models[0]
        repeat(3) { g.reachField(m, m.at, 1200, MoveMode.MOVE).outline() }   // warm up
        val runs = 5
        val t0 = System.nanoTime()
        repeat(runs) { g.reachField(m, m.at, 1200, MoveMode.MOVE).outline() }
        val ms = (System.nanoTime() - t0) / 1e6 / runs
        println("MOVE-14 ReachField: 12\" Move field and outline on ${l.id} (${b.width}x${b.height}): ${"%.1f".format(ms)} ms warm")
        assertTrue(ms < 2000, "a field takes $ms ms")
    }
}
