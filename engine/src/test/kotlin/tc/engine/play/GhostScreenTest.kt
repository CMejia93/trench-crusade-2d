package tc.engine.play

import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.beginActivation
import tc.engine.sim.startTurn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-14 M3-M5 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): what the 2D map and the 3D table share: laying and changing a path of ghosts,
 * the range cut into pieces for the 3D scene, and the walk along the drawn line. Rulebook p.16 (pre-measuring), p.17 (a Move goes by any path up to
 * the Movement characteristic).
 */
class GhostScreenTest {
    // ---------- laying a path: an open table, a 6" budget, every point legal
    private val home = Pt(1000, 1000)
    private fun preview(asked: List<Pt>, dash: Boolean, budget: Int = 600, chain: Boolean = true): PathView? {
        val pts = ArrayList<Pt>(); val far = ArrayList<Boolean>(); val legs = ArrayList<Int>(); var from = home; var left = budget
        for (q in asked) {
            val d = from.distTo(q) * 100
            val at = if (d <= left) q else Pt(Math.floor(from.x + (q.x - from.x) * left / d).toInt(), Math.floor(from.y + (q.y - from.y) * left / d).toInt())
            pts += at; far += q.distTo(at) > 0.5; legs += Math.round(from.distTo(at) * 100).toInt(); left -= legs.last(); from = at
        }
        return PathView(pts, far, listOf(home) + pts, legs, legs.sum(), budget, emptyList(), emptyList(), dash, Action.Move(pts.last().cell, pts.last(), pts.dropLast(1)), chain)
    }
    private val paths = GhostPaths({ p, d -> preview(p, d, if (d) 300 else 600) }, { p, _ -> listOf(listOf(p.last())) })

    @Test fun `p17 taps lay ghosts while movement is left, and the last one can be taken away`() {
        val a = assertNotNull(paths.tap(null, Pt(1300, 1000), false))
        val b = assertNotNull(paths.tap(a, Pt(1300, 1200), false))
        assertEquals(listOf(Pt(1300, 1000), Pt(1300, 1200)), b.ghosts)
        assertEquals(100, b.view!!.left)
        assertNull(paths.tap(b, Pt(1300, 1700), false), "7.6\" from the model is out of reach")
        assertNotNull(b.action); assertTrue(b.ring.isNotEmpty())
        assertEquals(a.ghosts, paths.removeLast(b)!!.ghosts)
        assertNull(paths.removeLast(a))
    }

    @Test fun `p17 dragging the first ghost away loses the later ones until it comes back`() {
        val two = paths.tap(paths.tap(null, Pt(1200, 1000), false), Pt(1200, 1300), false)!!
        val held = paths.drag(two, 0, Pt(800, 1000))
        assertEquals(listOf(Pt(1200, 1300)), held.waiting)
        assertTrue(held.ring.isEmpty()); assertNull(held.action, "nothing is confirmed while a ghost is held")
        val away = paths.settle(held)!!
        assertEquals(listOf(Pt(1200, 1300)), away.lost)
        assertNull(away.action)
        val back = paths.settle(paths.drag(away, 0, Pt(1100, 1000)))!!
        assertTrue(back.lost.isEmpty()); assertNotNull(back.action)
        assertTrue(back.view!!.left > two.view!!.left, "a ghost nearer the model leaves a larger range round the last one")
    }

    @Test fun `a dragged ghost stops at the edge of the range and the Dash toggle keeps what is in reach`() {
        val edge = paths.dragModel(Pt(2000, 1000), false)!!
        assertEquals(Pt(1600, 1000), edge.ghosts.single(), "the ghost goes as far as it can towards the finger")
        val two = paths.tap(paths.tap(null, Pt(1200, 1000), false), Pt(1200, 1300), false)!!
        val dash = paths.switchTo(two, true)!!
        assertEquals(1, dash.good, "a 3\" Dash reaches the first ghost only")
        assertEquals(1, dash.lost.size); assertNull(dash.action)
    }

    @Test fun `MOVE-20 a tap the range left cannot reach takes the last ghost's place`() {
        val a = paths.tap(null, Pt(1300, 1000), false)!!
        val b = paths.tap(a, Pt(1300, 1200), false)!!
        assertEquals(b.ghosts + Pt(1300, 1250), paths.tap(b, Pt(1300, 1250), false)!!.ghosts, "inside the ring it is one more")
        val moved = paths.tap(b, Pt(1500, 1000), false)!!
        assertEquals(listOf(Pt(1300, 1000), Pt(1500, 1000)), moved.ghosts, "outside it, the last one moves")
        assertNotNull(moved.action)
    }

    @Test fun `MOVE-20 earlier ghosts go too until the point can be reached, and the path stays when nothing reaches it`() {
        var three = paths.tap(null, Pt(1100, 1000), false)!!
        for (x in listOf(1200, 1300)) three = paths.tap(three, Pt(x, 1000), false)!!
        assertEquals(3, three.ghosts.size)
        assertEquals(listOf(Pt(500, 1000)), paths.tap(three, Pt(500, 1000), false)!!.ghosts, "only the model's own place reaches it")
        assertNull(paths.tap(three, Pt(300, 1000), false))
        assertEquals(3, three.ghosts.size)
        val dash = paths.tap(null, Pt(1200, 1000), true)!!
        assertEquals(listOf(Pt(800, 1000)), paths.tap(dash, Pt(800, 1000), true)!!.ghosts, "the same as a Dash")
    }

    @Test fun `a bound Dash has one ghost, which a tap moves`() {
        val bound = GhostPaths({ p, d -> preview(p, d, chain = false) }, { _, _ -> emptyList() })
        val a = bound.tap(null, Pt(1200, 1000), true)!!
        assertEquals(listOf(Pt(1000, 1200)), bound.tap(a, Pt(1000, 1200), true)!!.ghosts)
    }

    @Test fun `the line is cut at the ghosts`() {
        val v = preview(listOf(Pt(1200, 1000), Pt(1200, 1100)), false)!!
        assertEquals(listOf(listOf(home, Pt(1200, 1000)), listOf(Pt(1200, 1000), Pt(1200, 1100))), v.legLines)
        assertEquals(listOf("2", "1"), listOf(v.legText(0), v.legText(1)))
    }

    // ---------- the range as pieces on the 3D table
    private fun circle(x: Int, y: Int, r: Int) = (0 until 96).map { i -> Pt((x + r * cos(2 * PI * i / 96)).toInt(), (y + r * sin(2 * PI * i / 96)).toInt()) }
    private fun area(q: DoubleArray) = (q.indices step 5).sumOf { (q[it + 2] - q[it]) * (q[it + 3] - q[it + 1]) }

    @Test fun `p17 the fill covers the circle, leaves the hole out and follows the ground`() {
        val ring = listOf(circle(1000, 1000, 600), circle(1300, 1000, 100))
        val q = RangeShape.fill(ring) { if (it.x >= 10) 2.0 else 0.0 }
        assertEquals(PI * 36 - PI, area(q), 0.6)
        for (i in q.indices step 5) {
            assertTrue(q[i + 2] > q[i])
            assertEquals(if (q[i] >= 10 - 1e-6) 2.0 else 0.0, q[i + 4], "no piece spans the step up at x = 10")
        }
        assertTrue(RangeShape.contains(ring, 7.0, 10.0)); assertFalse(RangeShape.contains(ring, 13.0, 10.0)); assertFalse(RangeShape.contains(ring, 17.0, 10.0))
        val solid = RangeShape.border(ring, 0.08, false) { 0.0 }.size; val dashed = RangeShape.border(ring, 0.08, true) { 0.0 }.size
        assertTrue(dashed in solid / 3..solid * 9 / 10, "a Dash border has gaps: $dashed of $solid")
    }

    @Test fun `p19 a refused climb is marked on the side the range touches`() {
        assertEquals(listOf(Pt(500, 350), Pt(850, 850)), RangeShape.climbMarks(linkedSetOf(Pos(5, 3), Pos(8, 8)), setOf(Pos(4, 3))))
    }

    // ---------- the walk
    private val step = Board(12, 3, List(36) { Terrain.OPEN }, List(36) { if (it % 12 >= 6) 3 else if (it % 12 == 4) 1 else 0 })

    @Test fun `the walk follows the drawn line and the ground under it`() {
        val m = Motion.Travel(1, (2..8).map { Pos(it, 1) }, "move", listOf(Pt(225, 150), Pt(875, 150)))
        assertEquals(2.25f to 1.5f, FxPose.along(m, 0f)); assertEquals(8.75f to 1.5f, FxPose.along(m, 1f))
        assertEquals(6.5f, FxPose.travelInches(m), 1e-4f)
        // APP-261: by time, 3" of it up the face; the 25 mm base stands clear of the edge at x 6 while it climbs
        val way = FxPose.way(step, m); val foot = 6 - tc.engine.sim.Geometry.radius(25)
        assertEquals(9.5f, way.total, 1e-3f)
        fun h(x: Double) = way.at(((x - 2.25 + (if (x > foot) 3.0 else 0.0)) / 9.5).toFloat()).y
        assertEquals(0f, h(3.0)); assertEquals(0.5f, h(4.0), 0.02f); assertEquals(1f, h(4.5), 1e-4f)
        assertEquals(0f, h(foot - 0.02), 1e-4f); assertEquals(1.5f, way.at(((foot - 2.25 + 1.5) / 9.5).toFloat()).y, 0.05f); assertEquals(3f, h(foot + 0.05), 1e-4f)
        assertEquals(3f, FxPose.travelHeight(step, m, 1f))
        // a gap jumped over is not on the path: the model stays level across it
        val jump = m.copy(path = listOf(Pos(6, 1), Pos(8, 1)), pts = listOf(Pt(650, 150), Pt(850, 150)))
        val hole = Board(12, 3, List(36) { Terrain.OPEN }, List(36) { if (it % 12 == 7) 0 else 3 })
        for (i in 0..20) assertEquals(3f, FxPose.travelHeight(hole, jump, i / 20f))
    }

    @Test fun `p17 a path through ghosts is walked as one motion along its line`() {
        val w = 30; val b = Board(w, w, List(w * w) { if (it % w == 12 && it / w in 10..11) Terrain.WALL else Terrain.OPEN }, List(w * w) { 0 })
        val start = Pt(1030, 1050)
        val m = ModelState(0, 0, 0, TestShared.data.model("azeb-skirmisher"), start.cell); val e = ModelState(1, 1, 1, TestShared.data.model("azeb-skirmisher"), Pos(29, 29))
        val g = GameState(TestShared.data, b, listOf(m, e), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(m); g.multiStepSide = 0; m.at = start
        val seen = ArrayList<Motion.Travel>(); g.motion = { if (it is Motion.Travel) seen += it }
        val p1 = Pt(1175, 1250); val p2 = Pt(1325, 1250); val end = Pt(1375, 1075)
        g.apply(Action.Move(end.cell, end, listOf(p1, p2)), SeededRng(3))
        val t = seen.single()
        assertEquals(listOf(start, p1, p2, end), t.pts)
        assertEquals(start.cell, t.path.first()); assertEquals(end.cell, t.path.last())
        assertTrue(abs(FxPose.travelInches(t) - (600 - g.act.moveLeft) / 100f) < 0.05f, "the walk is as long as the movement spent")
    }

    @Test fun `APP-183 p19 a path up a sheer side is walked to its foot, then climbed`() {
        val w = 30; val b = Board(w, w, List(w * w) { Terrain.OPEN }, List(w * w) { if (it % w >= 14) 2 else 0 })
        val start = Pt(1150, 1050); val via = Pt(1225, 1075); val end = Pt(1475, 1050)
        var climbed = 0; var failed = 0
        for (seed in 1L..30L) {
            val m = ModelState(0, 0, 0, TestShared.data.model("azeb-skirmisher"), start.cell); val e = ModelState(1, 1, 1, TestShared.data.model("azeb-skirmisher"), Pos(29, 29))
            val g = GameState(TestShared.data, b, listOf(m, e), 5, TestShared.cache, scenario = Scenario.SKIRMISH)
            g.startTurn(SeededRng(1)); g.beginActivation(m); g.multiStepSide = 0; m.at = start
            val seen = ArrayList<Motion.Travel>(); val stood = ArrayList<Pt>(); g.motion = { if (it is Motion.Travel) { seen += it; stood += m.at } }
            g.apply(Action.Move(end.cell, end, listOf(via)), SeededRng(seed))
            assertEquals(listOf(true, false), seen.map { it.part }, "seed $seed: $seen")
            val (walk, climb) = seen
            assertEquals(start, walk.pts.first()); assertTrue(via in walk.pts, "through the ghost: ${walk.pts}")
            assertEquals(13, walk.path.last().x, "to the foot"); assertEquals(stood[0], walk.pts.last(), "drawn to where it stands")
            assertEquals(walk.pts.last(), climb.pts.first(), "the climb starts there"); assertEquals(walk.path.last(), climb.path.first())
            assertEquals(stood[1], climb.pts.last())
            if (m.pos == end.cell) { climbed++; assertEquals(end, climb.pts.last()) } else { failed++; assertEquals(0f, FxPose.travelInches(climb), "nowhere further to go") }
        }
        assertTrue(climbed > 5 && failed > 3, "$climbed up, $failed not")
    }
}
