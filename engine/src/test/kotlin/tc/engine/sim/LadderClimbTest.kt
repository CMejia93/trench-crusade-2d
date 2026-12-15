package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * MOVE-5 (docs/plans/2026-12-13-movement-and-screen-fixes.md), Rulebook p.19, Climbing & Jumping: "ladders, ramps, ropes, stairs, and other devices
 * meant for climbing ... are treated as Open terrain". A face with a ladder is climbed with no Risky Success Roll and gone down with no Fall; it still
 * costs its height in movement, as the model has to clear the whole surface.
 */
class LadderClimbTest {
    private val data = TestShared.data

    /** Ground on columns 0-1, a 3" platform on columns 2-5; a ladder on (2, 1) only. */
    private fun board(ladders: Set<Pos> = setOf(Pos(2, 1))): Board {
        val w = 6; val h = 3
        return Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> if (i % w >= 2) 3 else 0 }, ladders = ladders)
    }

    private fun game(b: Board, at: Pos): GameState {
        val m = ModelState(0, 0, 0, data.model("wretched"), at)
        val g = GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(m)
        return g
    }

    @Test fun `p19 a ladder is climbed with no Risky roll and gone down with no Fall`() {
        val g = game(board(), Pos(1, 1))
        val m = g.models[0]
        assertFalse(g.climbs(Pos(1, 1), Pos(2, 1)), "up the ladder is not a Climb")
        assertFalse(g.falls(Pos(2, 1), Pos(1, 1)), "down the ladder is not a Fall")
        g.walk(m, listOf(Pos(2, 1)), ScriptedRng(emptyList()))      // any dice roll would fail: none is made
        assertEquals(Pos(2, 1), m.pos)
        g.walk(m, listOf(Pos(1, 1)), ScriptedRng(emptyList()))
        assertEquals(Pos(1, 1), m.pos)
    }

    @Test fun `p19 the same face away from the ladder still needs the roll`() {
        val g = game(board(), Pos(1, 0))
        assertTrue(g.climbs(Pos(1, 0), Pos(2, 0)))
        assertTrue(g.falls(Pos(2, 0), Pos(1, 0)))
        assertFailsWith<IllegalStateException>("a Risky roll is asked for") { g.walk(g.models[0], listOf(Pos(2, 0)), ScriptedRng(emptyList())) }
    }

    @Test fun `p19 a route marks the steps that go up or down a ladder`() {
        val b = board()
        assertEquals(listOf(Pos(1, 1) to Pos(2, 1)), b.laddersOn(listOf(Pos(0, 1), Pos(1, 1), Pos(2, 1), Pos(3, 1))))
        assertEquals(emptyList(), b.laddersOn(listOf(Pos(0, 0), Pos(1, 0), Pos(2, 0))))
    }

    @Test fun `p19 a ladder still costs its height`() {
        val g = game(board(), Pos(1, 1))
        assertEquals(300, g.stepCost(Pos(1, 1), Pos(2, 1)), "3\" up")
        assertEquals(300, g.stepCost(Pos(2, 1), Pos(1, 1)), "3\" down")
        assertEquals(100, g.stepCost(Pos(1, 1), Pos(1, 2)), "level ground unchanged")
    }

    @Test fun `ladders survive the board copies and the generated pieces carry them`() {
        val b = board()
        assertEquals(b.ladders, b.withPieces(setOf(Pos(5, 0))).ladders)
        assertEquals(b.ladders, b.withFire(setOf(Pos(5, 0))).ladders)
        for (p in listOf(TerrainPieces.ziggurat(), TerrainPieces.ziggurat12x10(), TerrainPieces.mesa(6, 4, 3), TerrainPieces.ridge())) {
            val ls = p.cells.filterValues { it.ladder }.keys
            assertTrue(ls.isNotEmpty(), "${p.name} has a ladder")
            for (l in ls) {
                val h = p.cells.getValue(l).h
                val faces = listOf(Pos(l.x - 1, l.y), Pos(l.x + 1, l.y), Pos(l.x, l.y - 1), Pos(l.x, l.y + 1)).count { n -> h - (p.cells[n]?.h ?: 0) > 1 }
                assertTrue(faces > 0, "${p.name}: the ladder at $l is on a sheer face")
            }
        }
        assertTrue(TerrainPieces.ziggurat().isPointSymmetric, "the ziggurat stays point-symmetric with its ladders")
    }
}
