package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.AreaRow
import tc.engine.play.AreaView
import tc.engine.sim.BlastAt
import tc.engine.sim.Pos

/** APP-168: the marks of an aimed BLAST and the edge of its ground on the map. */
class BlastMarksTest {
    private val none = tc.engine.rules.Explanation("", "", emptyList())
    private fun view(blast: BlastAt?) = AreaView("x", emptySet(), Pos(5, 5), 2, false,
        listOf(AreaRow(3, "a", false, "", 0.7, 0.426, 0.1, target = true), AreaRow(4, "b", true, "", 0.7, 0.2, 0.0)), none, blast = blast)

    @Test fun `each model a blast would hit has a mark with its chance of Down or worse`() {
        val m = blastMarks(view(BlastAt(5.5, 0.0, 5.5, 2.0)))
        assertEquals(listOf(BlastMark(3, false, true, "43%"), BlastMark(4, true, false, "20%")), m)
        assertTrue("no other area has them", blastMarks(view(null)).isEmpty())
    }

    @Test fun `the edge of the ground is where its cells end`() {
        val a = AreaDraw(setOf(Pos(4, 5), Pos(5, 5), Pos(5, 5, 1)), Pos(5, 5), 1, emptyMap())
        assertEquals(mapOf(Pos(4, 5) to 1 + 2 + 4, Pos(5, 5) to 1 + 2 + 8), a.border)
        assertTrue("a line of fire has no edge", AreaDraw(setOf(Pos(4, 5)), null, 0, emptyMap()).border.isEmpty())
    }

    @Test fun `the ground a miss would catch is round`() {
        val g = AreaDraw(emptySet(), Pos(5, 5), 3, emptyMap(), listOf(Pos(5, 5))).missGround
        assertTrue(Pos(8, 5) in g && Pos(8, 8) !in g)
    }
}
