package tc.engine.roster

import tc.engine.sim.Simulator
import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * BUILDER-8: Free State of Prussia prints its New Antioch entries under its own names (Free State of Prussia compendium, entries "1 Hauptmann",
 * "Prussian Yeomen" and "2 - 8 Stosstruppen"; the assembly guide names one model "Prussian Yeoman" and "Stosstruppen").
 */
class VariantNamesTest {
    private val data = TestShared.data

    @Test fun `Prussia names its Lieutenant Shock Troopers and Yeomen as the book does`() {
        assertEquals("Hauptmann", Rosters.displayName(data, "prussia", "lieutenant"))
        assertEquals("Stosstruppen", Rosters.displayName(data, "prussia", Rosters.bareKey(data, "shock-trooper")))
        assertEquals("Prussian Yeoman", Rosters.displayName(data, "prussia", "yeoman"))
        assertEquals("Feldkaplan", Rosters.displayName(data, "prussia", "feldkaplan"))
    }

    @Test fun `New Antioch keeps the entry names`() {
        assertEquals("Lieutenant", Rosters.displayName(data, null, "lieutenant"))
        assertEquals("Lieutenant", Rosters.displayName(data, "alba", "lieutenant"))
    }

    @Test fun `a Prussian game and its log name the Hauptmann`() {
        val r = Roster("p", mapOf("lieutenant" to 1, "yeoman" to 1), 1000, "prussia")
        val log = mutableListOf<String>()
        val g = Simulator.newGameUndeployed(data, TestShared.cache, Rosters.warband(data, r, "A"), Rosters.warband(data, Roster("n", mapOf("lieutenant" to 1)), "B"), true, log = log)
        assertEquals(listOf("Hauptmann", "Prussian Yeoman", "Lieutenant"), g.models.map { it.def.name })
        assertEquals("lieutenant", g.models[0].def.id, "the rules are still the Lieutenant's")
        assertEquals(data.totalCost(data.model("lieutenant")), g.cost(g.models[0]))
    }
}
