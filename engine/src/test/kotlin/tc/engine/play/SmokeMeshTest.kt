package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.smokeCells
import tc.engine.sim.withSmoke
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-228: the smoke the 3D view draws covers the cells that block Line of Sight (Rulebook V1.1 p.31, Smoke), and no other. */
class SmokeMeshTest {
    private fun board(smoke: Set<Pos>, ground: Map<Pos, Int> = emptyMap()) =
        Board(12, 10, List(120) { Terrain.OPEN }, List(120) { ground[Pos(it % 12, it / 12)] ?: 0 }, smoke = smoke)

    /** The 4 x 3 cloud with its corners cut, at (`x`, `y`). */
    private fun cloud(x: Int, y: Int) = (0..11).map { it % 4 to it / 4 }.filterNot { (a, b) -> (a == 0 || a == 3) && b != 1 }.map { (a, b) -> Pos(x + a, y + b) }.toSet()

    private fun SmokeMesh.sides() = faces.filterNot { it.isTop }.map { Triple(it.cell, it.dx, it.dz) }

    @Test fun aCloudHasItsOuterSidesAndItsTop() {
        val c = cloud(3, 3); val m = SmokeMesh.of(board(c))
        assertEquals(8, c.size)
        assertEquals(c, m.faces.filter { it.isTop }.map { it.cell }.toSet()); assertEquals(8, m.faces.count { it.isTop })
        assertEquals(14, m.sides().size, "the way round a 4 x 3 shape")
        assertEquals(14, m.sides().toSet().size)
        for ((p, dx, dz) in m.sides()) assertTrue(p in c && Pos(p.x + dx, p.y + dz) !in c, "$p $dx $dz")
        assertEquals(22 * 4, m.vertexCount); assertEquals(22 * 6, m.indices().size); assertEquals(m.vertexCount - 1, m.indices().max())
        assertEquals(m.vertexCount * 3, m.positions(false).size); assertEquals(m.vertexCount, m.alphas(null).size)
    }

    @Test fun theSidesMeetAtEveryCornerInAndOut() {
        val m = SmokeMesh.of(board(cloud(3, 3))); val pos = m.positions(false)
        val ends = m.faces.indices.filter { !m.faces[it].isTop }.flatMap { i -> (0..1).map { k -> pos[(i * 4 + k) * 3] to pos[(i * 4 + k) * 3 + 2] } }
        assertEquals(28, ends.size)
        for (e in ends) assertEquals(2, ends.count { kotlin.math.abs(it.first - e.first) < 1e-4 && kotlin.math.abs(it.second - e.second) < 1e-4 }, "$e")
    }

    @Test fun twoCloudsAreTwoShapesAndNoSmokeIsNothing() {
        assertEquals(28, SmokeMesh.of(board(cloud(0, 0) + cloud(7, 6))).sides().size)
        assertTrue(SmokeMesh.of(board(emptySet())).faces.isEmpty())
    }

    @Test fun itStandsOnEachCellsGround() {
        val c = setOf(Pos(4, 4), Pos(5, 4)); val m = SmokeMesh.of(board(c, mapOf(Pos(5, 4) to 2)))
        assertEquals(6, m.sides().size, "none where the ground steps up under it")
        val pos = m.positions(false)
        for ((i, f) in m.faces.withIndex()) {
            val ys = (0..3).map { pos[(i * 4 + it) * 3 + 1] }
            val low = if (f.isTop) 6f else if (f.cell.x == 5) 2f else 0f
            assertEquals(listOf(low, low, 6f, 6f), ys)
        }
    }

    @Test fun aHazeOnTheTableAndAWallToTheEye() {
        val c = cloud(3, 3); val m = SmokeMesh.of(board(c, mapOf(Pos(0, 0) to 6)))
        val a = m.alphas(null)
        for ((i, f) in m.faces.withIndex()) for (k in 0..3) assertEquals(if (f.isTop || k > 1) SmokeMesh.HIGH else SmokeMesh.LOW, a[i * 4 + k])
        assertTrue(m.alphas(V3(0.5, 1.2, 0.5)).all { it == SmokeMesh.EYE })
        // eyes on the 6" floor do not look over it
        val eyes = (m.positions(true).toList().chunked(3)).maxOf { it[1] }
        assertTrue(eyes >= 6 + 3, "$eyes"); assertEquals(6f, (m.positions(false).toList().chunked(3)).maxOf { it[1] })
        // from inside the smoke: only the eye's own cell is not drawn, as the crosshair does not stop at it (EyeCamera.hit)
        val own = Pos(3, 4); val inside = m.alphas(V3(3.4, 1.2, 4.6))
        for ((i, f) in m.faces.withIndex()) assertEquals(if (f.cell == own) 0f else SmokeMesh.EYE, inside[i * 4])
        assertTrue(m.faces.any { it.cell == own && !it.isTop })
    }

    /** On every table's ground, with a cloud and its twin added (SCENARIOS-17: the tables have none of their own). */
    @Test fun everySmokeCellOfATableIsCoveredAndNoOther() {
        var tables = 0
        for (l in Maps.places + Maps.generated) {
            val b = Maps.board(l.withSmoke(10, 9)); val m = SmokeMesh.of(b)
            val want = smokeCells(b)
            assertTrue(want.isNotEmpty(), l.id)
            assertEquals(want, m.faces.filter { it.isTop }.map { it.cell }.toSet(), l.id)
            for (eye in listOf(false, true)) {
                val pos = m.positions(eye)
                for ((i, f) in m.faces.withIndex()) {
                    val mid = (0..2).map { a -> (0..3).sumOf { pos[(i * 4 + it) * 3 + a].toDouble() } / 4 }
                    assertEquals(f.cell, Pos(floor(mid[0]).toInt(), floor(mid[2]).toInt()), "${l.id}: a face over its own cell")
                    assertTrue((0..3).all { pos[(i * 4 + it) * 3 + 1] >= b.groundAt(f.cell) }, l.id)
                }
            }
            tables++
        }
        assertEquals(15, tables, "eleven, and the four battlefields of SCENARIOS-29")
    }
}
