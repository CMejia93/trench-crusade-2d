package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertTrue

class GlyphTest {
    @Test fun tenthUnitIsNotAColon() {
        val data = GameData.loadBundled()
        val g = tc.engine.sim.Render.glyph(tc.engine.sim.ModelState(0, 0, 9, data.model("wretched"), tc.engine.sim.Pos(0, 0)), 0)
        kotlin.test.assertEquals('⑩', g)
    }
}
