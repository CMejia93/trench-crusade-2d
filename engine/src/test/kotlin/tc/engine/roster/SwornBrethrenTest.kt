package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    /** BUILDER-30 (Mercenaries p.12): the Builder opens the Faris for its Fireteam, and still offers it no kit. */
    @Test fun `a Faris opens the editor with no kit to choose, another Mercenary does not`() {
        val faris = data.models.values.filter { Rosters.isFaris(it) }
        assertEquals(6, faris.size, "${faris.map { it.id }}")
        for (d in faris) {
            assertTrue(Rosters.opensEditor(null, d), d.id); assertFalse(Rosters.hasChoices(null, d), d.id)
            assertEquals(emptyList(), Rosters.options(data, Roster("t", mapOf(d.id to 1), 3000, null, 30), d.id), d.id)
        }
        for (id in listOf("witchburner-antioch", "ammo-monk-antioch", "sin-eater")) assertFalse(Rosters.opensEditor(null, data.model(id)), id)
        assertTrue(Rosters.opensEditor(null, data.model("lieutenant")))
    }

    @Test fun `the Fireteam is not other Battlekit for any Faris`() {
        for (d in data.models.values.filter { Rosters.isFaris(it) }) {
            val leader = if (d.faction == "Sultanate") "yuzbasi" else "lieutenant"
            val errors = Rosters.validate(data, Roster("t", mapOf("$leader+sworn-brethren" to 1, "${d.id}+sworn-brethren" to 1), 3000, null, 30)).filter { it.severity == Severity.ERROR }
            assertEquals(emptyList(), errors.map { it.text }, d.id)
        }
    }
}
