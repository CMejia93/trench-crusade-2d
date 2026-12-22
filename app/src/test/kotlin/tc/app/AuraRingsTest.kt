package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.AuraView
import tc.engine.play.ModelView
import tc.engine.play.Reach
import tc.engine.play.ViewState
import tc.engine.sim.Pos
import tc.engine.sim.Status

/** APP-169 (docs/plans/2026-12-20-app-169-aura-rings.md, step 2): which aura rings show, and where they are drawn. */
class AuraRingsTest {
    private fun mv(id: Int, x: Float, status: Status = Status.ACTIVE, baseMm: Int = 25, pos: Pos = Pos(x.toInt(), 3)) =
        ModelView(id, 'x', "m$id", id % 2 == 0, pos, status, 0, 6, false, 0, baseMm = baseMm, atX = x, atY = 3.5f)
    private fun aura(src: Int, id: String, radius: Double, reached: List<Int>, buff: Boolean = true) =
        AuraView(src, radius, id, id, "✠", buff, if (buff) Reach.FRIENDS else Reach.ENEMIES, reached)

    // model 1 projects Onward (reaches 1 and 2), model 3 projects Lust (reaches 4), model 5 projects Banshee (reaches nobody)
    private val view = ViewState.EMPTY.copy(
        models = listOf(mv(1, 5f), mv(2, 8f), mv(3, 20f), mv(4, 22f), mv(5, 28f), mv(6, 1f)),
        auras = listOf(aura(1, "aura-onward", 8.0, listOf(1, 2)), aura(3, "aura-lust", 4.0, listOf(4), buff = false), aura(5, "aura-banshee", 8.0, emptyList(), buff = false)),
    )
    private fun ids(selected: Int?, all: Boolean) = aurasShown(view, selected, all).map { it.ruleId }

    @Test fun `with nothing selected and Show all off no ring shows`() = assertEquals(emptyList<String>(), ids(null, false))

    @Test fun `the selected model shows its own auras and those that reach it`() {
        assertEquals(listOf("aura-onward"), ids(1, false))   // its own, which reaches itself too
        assertEquals(listOf("aura-onward"), ids(2, false))   // reached by the cleric's
        assertEquals(listOf("aura-lust"), ids(3, false))     // its own only
        assertEquals(listOf("aura-lust"), ids(4, false))     // reached by the Saint's
        assertEquals(listOf("aura-banshee"), ids(5, false))  // its own, reaching nobody
        assertEquals(emptyList<String>(), ids(6, false))     // out of every aura and with none
    }

    @Test fun `Show all auras shows every aura whatever is selected`() {
        assertEquals(listOf("aura-onward", "aura-lust", "aura-banshee"), ids(null, true))
        assertEquals(listOf("aura-onward", "aura-lust", "aura-banshee"), ids(6, true))
    }

    @Test fun `an aura whose source is out or off the table is not drawn`() {
        val v = view.copy(models = view.models.map { if (it.id == 1) mv(1, 5f, Status.OUT) else if (it.id == 3) mv(3, 20f, pos = Pos(-1, -1)) else it })
        assertEquals(listOf("aura-banshee"), aurasShown(v, null, true).map { it.ruleId })
        val down = view.copy(models = view.models.map { if (it.id == 1) mv(1, 5f, Status.DOWN) else it })
        assertTrue("a Down source still shows", "aura-onward" in aurasShown(down, 1, false).map { it.ruleId })
    }

    @Test fun `a ring is the reach plus the base radius round the base centre, green-gold for a buff and red for a harm`() {
        val big = view.copy(models = view.models.map { if (it.id == 1) mv(1, 5f, baseMm = 50) else it })
        val r = auraRings(big, 1, false).single()
        assertEquals(5f, r.cx, 0f); assertEquals(3.5f, r.cy, 0f)
        assertEquals(8f + 50 / 50.8f, r.r, 0.001f)
        assertEquals(listOf(auraColor(true)), r.colors); assertTrue(auraColor(true) != auraColor(false))
        assertEquals(4f + 25 / 50.8f, auraRings(view, 3, false).single().r, 0.001f)
    }

    @Test fun `two equal circles are one ring with both notes and both colours, other radii keep their own (APP-176)`() {
        val v = view.copy(auras = listOf(aura(1, "amass-enemies", 8.0, listOf(3), buff = false), aura(1, "amass-friends", 8.0, listOf(1, 2)), aura(1, "aura-horn", 4.0, emptyList(), buff = false), aura(3, "aura-sloth", 8.0, emptyList(), buff = false)))
        val rings = auraRings(v, null, true)
        assertEquals(listOf(1 to listOf("amass-enemies", "amass-friends"), 1 to listOf("aura-horn"), 3 to listOf("aura-sloth")), rings.map { r -> r.sourceId to r.notes.map { it.name } })
        assertEquals(listOf(auraColor(false), auraColor(true)), rings[0].colors)
        assertEquals(listOf(auraColor(false)), rings[1].colors)
        // a friend inside sees only the half that reaches it
        assertEquals(listOf("amass-friends"), auraRings(v, 2, false).single().notes.map { it.name })
    }
}
