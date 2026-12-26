package tc.engine.play

import tc.engine.sim.Pos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** APP-242: the ring round an objective ([RangeShape.around]). */
class RangeShapeTest {
    private class Strip(val x0: Double, val z0: Double, val x1: Double, val z1: Double, val y: Double) {
        fun has(x: Double, z: Double) = x > x0 && x < x1 && z > z0 && z < z1
        val size get() = (x1 - x0) * (z1 - z0)
    }
    private fun strips(q: DoubleArray): List<Strip> {
        assertEquals(0, q.size % 9)
        return (q.indices step 9).map { i ->
            Strip(minOf(q[i], q[i + 4]), minOf(q[i + 1], q[i + 5]), maxOf(q[i], q[i + 4]), maxOf(q[i + 1], q[i + 5]), q[i + 8])
        }
    }
    private val w = 0.16

    /** Every point no more than `w` outside the area (in x and in z) is in exactly one strip, and no other point is. */
    private fun assertRing(area: Set<Pos>, ss: List<Strip>) {
        val step = 0.04; val lo = -1.0; val n = (9 / step).toInt()
        for (i in 0 until n) for (j in 0 until n) {
            val x = lo + (i + 0.5) * step; val z = lo + (j + 0.5) * step
            fun inside(px: Double, pz: Double) = Pos(kotlin.math.floor(px).toInt(), kotlin.math.floor(pz).toInt()) in area
            val ring = !inside(x, z) && listOf(-w, 0.0, w).any { a -> listOf(-w, 0.0, w).any { b -> inside(x + a, z + b) } }
            assertEquals(if (ring) 1 else 0, ss.count { it.has(x, z) }, "($x, $z)")
        }
    }

    @Test fun `the ring closes round one cell, an L and two cells that touch at a corner, outside the area and without overlaps`() {
        val one = setOf(Pos(3, 3)); val l = setOf(Pos(2, 2), Pos(2, 3), Pos(2, 4), Pos(3, 4), Pos(4, 4)); val corner = setOf(Pos(2, 2), Pos(3, 3))
        for (a in listOf(one, l, corner)) assertRing(a, strips(RangeShape.around(a, w, false) { 0.0 }))
        assertEquals(4 * w + 4 * w * w, strips(RangeShape.around(one, w, false) { 0.0 }).sumOf { it.size }, 1e-9)
    }

    @Test fun `a cell under a deck and the deck over it are one cell of the ring`() {
        val flat = setOf(Pos(3, 3), Pos(4, 3)); val both = flat + flat.map { it.copy(up = 1) }
        assertEquals(RangeShape.around(flat, w, false) { 0.0 }.toList(), RangeShape.around(both, w, false) { 0.0 }.toList())
    }

    @Test fun `the ring lies on the ground outside, and at the edge of the table at the height of the cell inside`() {
        val area = setOf(Pos(0, 3))
        val ss = strips(RangeShape.around(area, w, false) { p -> if (p.x < 0) null else if (p in area) 5.0 else if (p.x == 1) 2.0 else 0.0 })
        assertRing(area, ss)
        fun at(x: Double, z: Double) = ss.single { it.has(x, z) }.y
        assertEquals(5.0, at(-0.05, 3.5)); assertEquals(2.0, at(1.05, 3.5)); assertEquals(0.0, at(0.5, 2.95))
        assertEquals(2.0, at(1.05, 2.95), "the corner lies on its own cell"); assertEquals(0.0, at(-0.05, 2.95), "off the table it goes on from the strip")
    }

    @Test fun `a corner on ground level with neither strip is left out, so no square lies on its own beside a bank`() {
        val ss = strips(RangeShape.around(setOf(Pos(3, 3)), w, false) { p -> if (p == Pos(4, 4)) 0.0 else 3.0 })
        assertEquals(4 + 3, ss.size); assertTrue(ss.none { it.has(4.05, 4.05) } && ss.all { it.y == 3.0 })
    }

    @Test fun `a dashed ring has gaps, keeps its corners and stays inside the solid one`() {
        val area = setOf(Pos(3, 3), Pos(4, 3), Pos(5, 3))
        val solid = strips(RangeShape.around(area, w, false) { 0.0 }); val dashed = strips(RangeShape.around(area, w, true) { 0.0 })
        assertTrue(dashed.sumOf { it.size } in solid.sumOf { it.size } * 0.5..solid.sumOf { it.size } * 0.85)
        for (s in dashed) assertTrue(solid.any { it.has((s.x0 + s.x1) / 2, (s.z0 + s.z1) / 2) })
        for ((x, z) in listOf(2.95 to 2.95, 6.05 to 2.95, 2.95 to 4.05, 6.05 to 4.05)) assertTrue(dashed.any { it.has(x, z) })
        assertFalse(dashed.any { it.has(4.5, 3.5) })
    }
}
