package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals

/** APP-190: the measuring tape reads what the rules measure (Rulebook p.15: from the base, to the nearest part; p.16: at any time). */
class TapeTest {
    private val data = TestShared.data
    private val board = Board(30, 12, List(30 * 12) { Terrain.OPEN }, List(30 * 12) { if (it % 30 >= 20) 3 else 0 })
    private val g = GameState(data, board, listOf(ModelState(0, 0, 0, data.model("yeoman"), Pos(3, 3)), ModelState(1, 1, 0, data.model("brazen-bull"), Pos(12, 7)),
        ModelState(2, 1, 1, data.model("yeoman"), Pos(24, 5))), 5, TestShared.cache, ArrayList())
    private fun end(i: Int) = g.models[i].let { m ->
        TapeEnd.of(ModelView(m.id, 'A', "m", true, m.pos, Status.ACTIVE, 0, 6, false, 0, baseMm = g.baseMm(m), heightMm = g.heightMm(m), atX = m.at.x / 100f, atY = m.at.y / 100f), board)
    }

    @Test fun betweenTwoBasesItIsTheGapTheRulesUse() {
        for ((a, b) in listOf(0 to 1, 0 to 2, 2 to 1)) assertEquals(g.gapIn(g.models[a], g.models[a].pos, g.models[b], g.models[b].pos), measure(end(a), end(b)).inches, 1e-6, "$a to $b")
        assertEquals(3.0, measure(end(0), end(2)).up); assertEquals(-3.0, measure(end(2), end(0)).up); assertEquals(0.0, measure(end(0), end(1)).up)
    }

    @Test fun toAPointItIsMeasuredFromTheBasesEdge() {
        for (p in listOf(Pos(15, 3), Pos(25, 9))) {
            val at = TapeEnd.of(p.x + 0.5, p.y + 0.5, p, board)
            assertEquals(g.toPoint(g.models[0], p), measure(end(0), at).inches, 1e-6, "$p")
            assertEquals(measure(end(0), at).inches, measure(at, end(0)).inches, 1e-9)
        }
        assertEquals(5.0, measure(TapeEnd.of(1.0, 1.0, Pos(1, 1), board), TapeEnd.of(4.0, 5.0, Pos(4, 5), board)).inches, 1e-6)
    }

    @Test fun onABaseItReadsZero() = assertEquals(0.0, measure(end(0), TapeEnd.of(3.6, 3.5, Pos(3, 3), board)).inches)
}
