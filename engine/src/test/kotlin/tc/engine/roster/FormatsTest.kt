package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-72: the match formats 700, 800 with 6 Glory and 900 with 8 Glory flex (Rulebook p.62, p.76). */
class FormatsTest {
    private val data = TestShared.data
    private fun list(budget: Int, glory: Int) = Roster("t", mapOf("yuzbasi" to 1), budget, null, glory)

    @Test fun `700 and 800 take exactly their ducats and Glory`() {
        assertEquals(Format.F700, Format.of(list(700, 0)))
        assertNull(Format.of(list(700, 1)))
        assertEquals(Format.F800, Format.of(list(800, 6)))
        assertNull(Format.of(list(800, 0)))
    }

    @Test fun `900 flex trades 30 ducats for a Glory Point up to five each way`() {
        for (s in -5..5) assertEquals(Format.F900, Format.of(list(900 + 30 * s, 8 - s)), "swap $s")
        assertNull(Format.of(list(1080, 2)), "swap 6")
        assertNull(Format.of(list(720, 14)), "swap -6")
        assertNull(Format.of(list(1000, 8)))
        assertNull(Format.of(list(900, 0)))
        assertEquals(Format.F900, Format.of(list(960, 6)))
    }

    @Test fun `every template fits its own category`() {
        for (t in Templates.all(data)) assertTrue(Format.byKey(t.category)!!.fits(t.roster()), t.name)
    }
}
