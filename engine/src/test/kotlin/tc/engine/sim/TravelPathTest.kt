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

    @Test fun `a climb rises only at the wall face`() {
        val b = board(4, 1, heights = mapOf(Pos(2, 0) to 3, Pos(3, 0) to 3))
        val path = listOf(Pos(0, 0), Pos(1, 0), Pos(2, 0), Pos(3, 0))
        near(0f, FxPose.travelHeight(b, path, 0.4f), "still on the ground before the face")
        near(3f, FxPose.travelHeight(b, path, 0.6f), "on top just after it")
        val mid = FxPose.travelHeight(b, path, 0.5f)
        assertTrue(mid > 0f && mid < 3f, "half way up the face at the boundary: $mid")
    }

    @Test fun `a 1 inch step is a slope, not a snap`() {
        val b = board(2, 1, heights = mapOf(Pos(1, 0) to 1))
        val path = listOf(Pos(0, 0), Pos(1, 0))
        near(0.5f, FxPose.travelHeight(b, path, 0.5f), "half way up the slope")
        near(1f, FxPose.travelHeight(b, path, 1f), "at the top at the end")
    }

    @Test fun `a flying model stays above the wall it crosses`() {
        val b = board(7, 1, heights = mapOf(Pos(3, 0) to 4))
        val path = listOf(Pos(0, 0), Pos(6, 0))
        val over = FxPose.travelHeight(b, path, 0.5f, flying = true)
        assertTrue(over >= 4f + FxPose.FLY_CLEAR - 1e-3f, "over the 4\" block: $over")
        near(0f, FxPose.travelHeight(b, path, 0f, flying = true), "takes off from the ground")
        near(0f, FxPose.travelHeight(b, path, 1f, flying = true), "lands on the ground")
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
