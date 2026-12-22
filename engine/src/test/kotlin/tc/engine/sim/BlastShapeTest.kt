package tc.engine.sim

import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * APP-168: the ball of a BLAST as terrain cuts it. Rulebook p.24, BLAST X": every model with a Line of Sight to the target (or the visible point) within X"
 * is hit, "including vertically".
 */
class BlastShapeTest {
    private val w = 20; private val h = 12
    private fun board(cells: Map<Pos, Pair<Terrain, Int>> = emptyMap(), decks: Map<Pos, Deck> = emptyMap()) =
        Board(w, h, List(w * h) { cells[Pos(it % w, it / w)]?.first ?: Terrain.OPEN }, obstacles = List(w * h) { cells[Pos(it % w, it / w)]?.second ?: 0 }, decks = decks)
    private fun game(b: Board, vararg at: Pos) =
        GameState(TestShared.data, b, at.mapIndexed { i, p -> ModelState(i, if (i == 0) 0 else 1, 0, TestShared.data.model("yeoman"), p) }, 5, TestShared.cache)
    private fun at(b: Board, c: Pos, r: Double = 3.0) = BlastShape.of(b, BlastAt(c.x + 0.5, b.heightAt(c).toDouble(), c.y + 0.5, r))
    private fun dist(s: BlastShape, i: Int) = s.end(i).let { (x, y, z) -> sqrt((x - s.x) * (x - s.x) + (y - s.y) * (y - s.y) + (z - s.z) * (z - s.z)) }

    @Test fun `p24 on open ground the ball reaches its radius and stops at the ground`() {
        val s = at(board(), Pos(10, 6))
        assertEquals(BlastShape.AROUND * (BlastShape.RINGS - 1) + 2, s.size)
        for (i in 0 until s.size) {
            val y = s.end(i).second
            assertTrue(y > -1e-6, "nothing under the ground: $y")
            if (s.cut[i]) assertEquals(0.0, y, 1e-6) else assertEquals(3.0, dist(s, i), 1e-6)
        }
        assertTrue(s.cut.first() && !s.cut.last())
        assertEquals(3.0, s.end(s.size - 1).second, 1e-6, "vertically too")
    }

    @Test fun `p24 rays into a wall stop at its face and those beside it do not`() {
        val b = board((0..6).associate { Pos(12, it) to (Terrain.BLOCKER to 4) })   // a corner of a building at (12, 7)
        val s = at(b, Pos(10, 6))
        val onFace = (0 until s.size).filter { s.cut[it] && s.end(it).second > 0.01 }
        assertTrue(onFace.size > 50)
        for (i in onFace) assertTrue(kotlin.math.abs(s.end(i).first - 12.0) < 1e-6 || kotlin.math.abs(s.end(i).third - 7.0) < 1e-6, "${s.end(i)}")
        assertTrue((0 until s.size).any { !s.cut[it] && s.end(it).first > 12.5 }, "past the corner the ball goes on")
        assertTrue((0 until s.size).any { s.onRim(it) && s.end(it).second > 1.0 }, "the edge of the cut is known")
    }

    @Test fun `p24 the shape and the rule agree on a model behind a corner`() {
        val g = game(board((0..6).associate { Pos(12, it) to (Terrain.BLOCKER to 4) }), Pos(2, 6), Pos(13, 5), Pos(10, 8))
        val c = Pos(10, 6)
        assertEquals(listOf(2), g.blastHits(c, 4, g.models[0]).map { it.first.id }, "the model behind the corner is out of sight of the point")
        val area = g.pointArea(g.models[0], g.data.weapon("grenade-launcher"), c, 4)
        val s = BlastShape.of(g.board, assertNotNull(g.blastAt(area)))
        fun covers(m: ModelState): Boolean {
            // the ray that points nearest the middle of its body reaches it
            val tx = Geometry.toInches(m.at.x) - s.x; val tz = Geometry.toInches(m.at.y) - s.z; val ty = 0.7 - s.rise; val far = sqrt(tx * tx + ty * ty + tz * tz)
            val i = (0 until s.size).maxBy { k -> s.end(k).let { (x, y, z) -> ((x - s.x) * tx + (y - s.y - s.rise) * ty + (z - s.z) * tz) / (s.reach[k] * far) } }
            return s.reach[i] >= far
        }
        assertFalse(covers(g.models[1])); assertTrue(covers(g.models[2]))
    }

    @Test fun `p24 a deck stops the ball from above and below`() {
        val b = board(decks = (6..14).flatMap { x -> (2..10).map { y -> Pos(x, y, 1) to Deck(2) } }.toMap())
        assertEquals(2 - Deck.THICKNESS, at(b, Pos(10, 6)).let { it.end(it.size - 1).second }, 1e-6)
        assertEquals(2.0, at(b, Pos(10, 6, 1)).end(0).second, 1e-6)
    }

    @Test fun `p24 at the table's edge the ball does not hang below the table`() {
        val s = at(board(), Pos(0, 0)); assertTrue((0 until s.size).all { s.end(it).second > -1e-6 })
    }

    @Test fun `p24 a blast at a model is measured from its base and looked for from its body`() {
        val b = board((0 until h).associate { Pos(12, it) to (Terrain.BLOCKER to 1) })   // a 1" wall beside the target
        val g = game(b, Pos(2, 6), Pos(11, 6), Pos(13, 6))
        val area = g.blastArea(g.models[0], g.data.weapon("grenade-launcher"), g.models[1], 3)
        val s = BlastShape.of(g.board, assertNotNull(g.blastAt(area)))
        assertEquals(Geometry.toInches(g.models[1].at.x), s.x, 1e-6); assertEquals(0.0, s.y); assertTrue(s.rise > 0.5)
        for (i in 0 until s.size) if (!s.cut[i]) assertEquals(3.0, dist(s, i), 1e-6)
    }

    @Test fun `p24 the tinted ground is round`() {
        val g = game(board(), Pos(2, 6))
        val c = Pos(10, 6); val cells = g.pointArea(g.models[0], g.data.weapon("grenade-launcher"), c, 3).cells
        assertTrue(Pos(13, 6) in cells && Pos(12, 8) in cells && Pos(13, 9) !in cells)
        assertTrue(cells.all { hypot((it.x - c.x).toDouble(), (it.y - c.y).toDouble()) <= 3.5 })
    }

    @Test fun `the surface is closed and only blasts have one`() {
        val s = at(board(), Pos(10, 6)); val t = s.triangles()
        val edges = HashMap<Pair<Int, Int>, Int>()
        for (k in t.indices step 3) for ((a, b) in listOf(t[k] to t[k + 1], t[k + 1] to t[k + 2], t[k + 2] to t[k])) edges.merge(minOf(a, b) to maxOf(a, b), 1, Int::plus)
        assertTrue(edges.values.all { it == 2 }, "every edge joins two triangles")
        val g = game(board(), Pos(2, 6)); assertNull(g.blastAt(Area("line", setOf(Pos(3, 6)), emptyList())))
    }
}
