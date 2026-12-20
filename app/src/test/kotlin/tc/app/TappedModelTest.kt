package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.ModelView
import tc.engine.sim.Pos
import tc.engine.sim.Status

/** SIM-27: two small bases may stand in one cell, so a tap goes by the base under the finger. */
class TappedModelTest {
    private fun mv(id: Int, x: Float, y: Float) = ModelView(id, 'a', "m$id", true, Pos(x.toInt(), y.toInt()), Status.ACTIVE, 0, 6, false, 30, atX = x, atY = y)

    @Test fun aTapPicksTheBaseUnderTheFinger() {
        val a = mv(1, 5.0f, 3.0f); val b = mv(2, 5.75f, 3.75f); val cell = Pos(5, 3)
        assertEquals(1, tapped(listOf(a, b), cell, 1)?.id)
        assertEquals(2, tapped(listOf(a, b), cell, 2)?.id)
        assertEquals("no base under the finger: the one nearest the cell's centre", 2, tapped(listOf(a, b), cell, null)?.id)
        assertEquals("the finger is on a model that is not a choice", null, tapped(listOf(b), cell, 1)?.id)
    }

    /** APP-101: a tap on a model centres the camera on it, unless it is a target of what is being aimed. */
    @Test fun aTappedModelIsCentredOnUnlessItIsTargeted() {
        assertEquals("the ground", false, centresOn(null, false, emptySet(), false))
        assertEquals("a model, nothing aimed", true, centresOn(1, false, setOf(1), false))
        assertEquals("a target while aiming", false, centresOn(1, true, setOf(1, 2), false))
        assertEquals("another model while aiming", true, centresOn(3, true, setOf(1, 2), false))
        assertEquals("the tap armed an attack", false, centresOn(1, false, setOf(1), true))
    }
}
