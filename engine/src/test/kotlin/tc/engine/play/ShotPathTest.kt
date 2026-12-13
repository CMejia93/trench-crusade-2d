package tc.engine.play

import tc.engine.sim.Geometry
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-13 phase 5: the camera's flight path for a shot at a point never passes through a wall or a terrain top as the 3D table draws them. */
class ShotPathTest {
    @Test fun `no arcing or scattered path on the standard tables passes through a wall or a terrain top`() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            val open = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }.filter { b.at(it) != Terrain.WALL && it !in b.pieces }
            val rnd = java.util.Random(l.hashCode().toLong())
            repeat(60) {
                val a = open[rnd.nextInt(open.size)]; val c = open[rnd.nextInt(open.size)]; val s = open[rnd.nextInt(open.size)]
                if (a == c) return@repeat
                val from = V3(a.x + 0.5, TableMeshes.drawnTop(b, a) + Geometry.eyeHeight(32), a.y + 0.5)
                val to = V3(c.x + 0.5, TableMeshes.drawnTop(b, c), c.y + 0.5)
                val aimed = V3(s.x + 0.5, TableMeshes.drawnTop(b, s), s.y + 0.5)
                for (p in listOf(ShotPath.path(b, from, to, true), ShotPath.path(b, from, to, true, aimed), ShotPath.path(b, from, to, false)))
                    assertTrue(ShotPath.clear(b, p), "${l.name}: $a -> $c")
            }
        }
    }

    @Test fun `a path starts at the muzzle and ends at the landing point, and an arc rises`() {
        val b = Maps.board(Maps.all.first())
        val from = V3(2.5, 1.5, 2.5); val to = V3(12.5, 0.0, 2.5)
        val p = ShotPath.path(b, from, to, true)
        assertEquals(from, p.first()); assertEquals(to, p.last())
        assertTrue(p[p.size / 2].y > 1.5)
    }
}
