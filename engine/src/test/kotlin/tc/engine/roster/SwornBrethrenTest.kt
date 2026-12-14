package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SIM-3: Sworn Brethren (Mamluk Faris, Mercenaries compendium V1.1 p.9): a FIRETEAM of the Faris and 1 other ELITE model. */
class SwornBrethrenTest {
    private val data = TestShared.data
    private fun problems(vararg m: Pair<String, Int>, glory: Int = 30) = Rosters.validate(data, Roster("t", mapOf(*m), 3000, null, glory)).filter { "Sworn" in it.text }

    @Test fun `the Faris and an ELITE model form the Fireteam, which gives both the FIRETEAM Keyword`() {
        assertEquals(emptyList(), problems("lieutenant+sworn-brethren" to 1, "mamluk-faris-antioch+sworn-brethren" to 1))
        assertTrue("FIRETEAM" in data.model("lieutenant+sworn-brethren").keywords)
    }

    @Test fun `a Fireteam without the Faris, or with a model that is not ELITE, is refused`() {
        assertTrue(problems("lieutenant+sworn-brethren" to 1, "sniper-priest+sworn-brethren" to 1).any { it.severity == Severity.ERROR })
        assertTrue(problems("trench-cleric+sworn-brethren" to 0, "mamluk-faris-antioch+sworn-brethren" to 1, "lieutenant" to 1).any { it.severity == Severity.WARNING }, "only the Faris: pick a partner")
    }
}
