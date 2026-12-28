package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.FxPose
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * APP-45 steps 3-4 (docs/plans/2026-12-13-movement-and-screen-fixes.md): a moving standee follows the ground along its path, a FLYING model arcs
 * over what it crosses, and a move given only as start and end (an evade) is animated round walls, not through them.
 */
class TravelPathTest {
    private val data = TestShared.data
    private fun board(w: Int, h: Int, walls: Set<Pos> = emptySet(), heights: Map<Pos, Int> = emptyMap()) =
        Board(w, h, List(w * h) { i -> if (Pos(i % w, i / w) in walls) Terrain.WALL else Terrain.OPEN }, List(w * h) { i -> heights[Pos(i % w, i / w)] ?: 0 })
    private fun near(a: Float, b: Float, msg: String) = assertTrue(abs(a - b) < 1e-3f, "$msg: $a vs $b")

    private fun go(vararg p: Pos, kind: String = "move") = Motion.Travel(0, p.toList(), kind)

    /** APP-261: while its height changes the base stands clear of the higher surface ([r] from its cells), and it is never inside anything it stands beside. */
    private fun clear(b: Board, m: Motion.Travel, mm: Int, slack: Float = 0.15f) {
        val way = FxPose.way(b, m, mm); val r = Geometry.radius(mm).toFloat()
        for (i in 0..2000) {
            val at = way.at(i / 2000f)
            for (y in 0 until b.height) for (x in 0 until b.width) {
                if (b.heightAt(Pos(x, y)) - at.y <= 1.01f) continue
                val dx = maxOf(x - at.x, at.x - x - 1, 0f); val dz = maxOf(y - at.z, at.z - y - 1, 0f)
                assertTrue(kotlin.math.sqrt(dx * dx + dz * dz) >= r - slack, "$mm mm at ${at.x},${at.z}, ${at.y} up: inside $x,$y")
            }
        }
    }

    @Test fun `a climb goes up beside the wall and never through what it climbs onto`() {
        val b = board(9, 1, heights = (4..8).associate { Pos(it, 0) to 3 })
        val path = (0..8).map { Pos(it, 0) }
        for (mm in listOf(25, 32, 40, 60)) { clear(b, go(*path.toTypedArray()), mm); clear(b, go(*path.reversed().toTypedArray()), mm) }
        val way = FxPose.way(b, go(*path.toTypedArray()), 32)
        val up = (0..1000).map { way.at(it / 1000f) }.filter { it.y > 0.01f && it.y < 2.99f }
        assertTrue(up.all { abs(it.x - (4 - Geometry.radius(32).toFloat())) < 0.06f }, "at one spot, its base against the face: ${up.map { it.x }.distinct()}")
        assertTrue(up.size in 240..300, "3 of its 11 inches of time: ${up.size}")
    }

    @Test fun `a thin wall is gone up, over and down, a corner turned beside a wall is not climbed from afar`() {
        val b = board(7, 1, heights = mapOf(Pos(3, 0) to 3))
        for (mm in listOf(25, 32)) { clear(b, go(*(0..6).map { Pos(it, 0) }.toTypedArray()), mm); clear(b, go(Pos(0, 0), Pos(1, 0), Pos(2, 0), Pos(4, 0), Pos(5, 0)), mm) }
        // along the foot of a wall for 5", then up it: the climb is where it turns
        val c = board(8, 2, heights = (0..7).associate { Pos(it, 1) to 3 })
        val way = FxPose.way(c, go(*(0..5).map { Pos(it, 0) }.toTypedArray(), Pos(5, 1)), 32)
        val up = (0..1000).map { way.at(it / 1000f) }.filter { it.y > 0.01f && it.y < 2.99f }
        assertTrue(up.isNotEmpty() && up.all { it.x > 5.4f }, "${up.map { it.x }.distinct()}")
    }

    @Test fun `a ditch narrower than the base is gone down and up in its middle`() {
        val b = board(5, 1, heights = mapOf(Pos(0, 0) to 3, Pos(1, 0) to 3, Pos(3, 0) to 3, Pos(4, 0) to 3))
        val way = FxPose.way(b, go(*(0..4).map { Pos(it, 0) }.toTypedArray()), 32)
        val low = (0..1000).map { way.at(it / 1000f) }.filter { it.y < 2.9f }
        assertTrue(low.isNotEmpty() && low.all { abs(it.x - 2.5f) < 0.06f }, "${low.map { it.x }.distinct()}")
    }

    @Test fun `a 1 inch step is a slope, not a snap`() {
        val b = board(2, 1, heights = mapOf(Pos(1, 0) to 1)); val m = go(Pos(0, 0), Pos(1, 0))
        near(0.5f, FxPose.travelHeight(b, m, 0.5f), "half way up the slope")
        near(1f, FxPose.travelHeight(b, m, 1f), "at the top at the end")
    }

    @Test fun `a flying model stays above the wall it crosses`() {
        val b = board(7, 1, heights = mapOf(Pos(3, 0) to 4)); val m = go(Pos(0, 0), Pos(6, 0))
        val over = FxPose.travelHeight(b, m, 0.5f, flying = true)
        assertTrue(over >= 4f + FxPose.FLY_CLEAR - 1e-3f, "over the 4\" block: $over")
        near(0f, FxPose.travelHeight(b, m, 0f, flying = true), "takes off from the ground")
        near(0f, FxPose.travelHeight(b, m, 1f, flying = true), "lands on the ground")
    }

    @Test fun `a flight out of a pillbox never crosses its roof`() {
        val b = Maps.board(MapLayout("p", "P", 22, 21, listOf(Placement(BattlefieldPieces.pillbox(), 8, 8, single = true, id = "p")), zone = 0, mirror = false))
        val def = data.models.values.first { "FLYING" in it.keywords && it.baseMm <= 40 && Geometry.bodyHeight(it.baseMm, it.heightMm) <= 2.7 }
        for ((from, to) in listOf(Pos(9, 9) to Pos(9, 6), Pos(9, 9) to Pos(9, 9, 1), Pos(12, 9, 1) to Pos(12, 9), Pos(9, 6) to Pos(12, 10))) {
            val m = ModelState(0, 0, 0, def, from); val g = GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList())
            val p = g.movePlanH(m, to, budget = 3000)!!
            val way = FxPose.way(b, Motion.Travel(0, listOf(from) + p.cells, "move", p.pts), def.baseMm, def.heightMm, true)
            var was = way.at(0f)
            for (i in 1..1000) {
                val at = way.at(i / 1000f); val c = Pos(floorOf(at.x), floorOf(at.z)); val roof = b.deckOver(c)
                if (roof != null) assertTrue((was.y < 3f) == (at.y < 3f), "$from to $to: through the roof at $c, ${was.y} to ${at.y}")
                was = at
            }
        }
    }
    private fun floorOf(v: Float) = kotlin.math.floor(v).toInt()

    @Test fun `the figure never jumps between two frames`() {
        val b = board(12, 2, heights = mapOf(Pos(3, 0) to 3, Pos(6, 0) to 1, Pos(7, 0) to 3, Pos(8, 0) to 6, Pos(9, 0) to -3))
        for (kind in listOf("move", "dash", "charge", "retreat", "evade")) for (byAi in listOf(false, true)) for (fly in listOf(false, true)) {
            val m = go(*(0..11).map { Pos(it, 0) }.toTypedArray(), kind = kind); val way = FxPose.way(b, m, 32, 0, fly)
            val frames = (tc.engine.play.travelBase(m, byAi, way) * 1.1 * 1.25 * 60 / 1000).toInt()
            fun at(i: Int) = way.at(FxPose.travelEase(kind, i.toFloat() / frames))
            for (i in 1..frames) { val p = at(i - 1); val q = at(i); assertTrue(maxOf(abs(q.x - p.x), abs(q.z - p.z)) < 0.9f && abs(q.y - p.y) < 1.8f, "$kind $byAi fly $fly frame $i of $frames: ${p.x},${p.y} to ${q.x},${q.y}") }
        }
    }

    @Test fun `a two point move round a wall is animated round it`() {
        // a wall across column 3 from row 0 to row 3; row 4 is open
        val walls = (0..3).map { Pos(3, it) }.toSet()
        val b = board(7, 6, walls)
        val m = ModelState(0, 0, 0, data.model("wretched"), Pos(1, 1))
        val g = GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1))
        val path = g.travelPath(m, Pos(1, 1), Pos(5, 1))
        assertEquals(Pos(1, 1), path.first()); assertEquals(Pos(5, 1), path.last())
        assertTrue(path.none { it in walls }, "never through the wall: $path")
        for (i in 0 until path.size - 1) assertTrue(cheb(path[i], path[i + 1]) == 1, "one step at a time: $path")
        assertEquals(listOf(Pos(1, 1), Pos(2, 2)), g.travelPath(m, Pos(1, 1), Pos(2, 2)), "a clear line stays a line")
    }
}
