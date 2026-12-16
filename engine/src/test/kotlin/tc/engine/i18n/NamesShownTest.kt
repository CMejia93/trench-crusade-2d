package tc.engine.i18n

import tc.engine.roster.*
import tc.engine.sim.TestShared
import kotlin.test.*

/** APP-64 LN: the names the player sees come from the approved table under Spanish, and nothing the game compares changes. */
class NamesShownTest {
    private val data = TestShared.data

    @Test fun `a name is Spanish under Spanish and the data's own under English`() {
        assertEquals("Shotgun", Names.shown("Shotgun")); assertEquals("Knights of Avarice", Names.variantNamed("Knights of Avarice"))
        Tr.with(Lang.ES) {
            assertEquals("Escopeta", Names.shown("Shotgun")); assertEquals("Lanza", Names.weaponNamed("Polearm"))
            assertEquals("Caballeros de la Avaricia", Names.variantNamed("Knights of Avarice"))
            assertEquals("Nueva Antioquía", Names.faction("New Antioch"))
            assertEquals("Magia de sangre", Names.shown("Blood Magic"))
            assertEquals("Brujo goético", Names.shown("Goetic Warlock (4 Glory)"))
            assertEquals("a warband I named", Names.shown("a warband I named"))
        }
    }

    @Test fun `a name handed to a text as the data has it reads in Spanish`() {
        Tr.with(Lang.ES) { assertTrue("Escopeta" in Tr.t("prompt.cannot_shoot_now", "weapon" to "Shotgun")) }
        assertTrue("Shotgun" in Tr.t("prompt.cannot_shoot_now", "weapon" to "Shotgun"))
    }

    @Test fun `a search finds a name by either language, accents ignored`() {
        assertTrue(Names.matches("antioquia", "New Antioch", "Nueva Antioquía"))
        assertTrue(Names.matches("new ant", "New Antioch", "Nueva Antioquía"))
        assertFalse(Names.matches("corte", "New Antioch", "Nueva Antioquía"))
    }

    @Test fun `a warband has the same problems and cost in both languages`() {
        val rosters = listOf(Roster("a", mapOf("praetor" to 5), 10, null, 0), Roster("b", mapOf("yeoman" to 3), 700, null, 0), Roster("c", mapOf("shock-trooper" to 12), 100, null, 0))
        for (r in rosters) {
            fun read() = Rosters.cost(data, r) to Rosters.validate(data, r).map { it.severity to it.budget }
            assertEquals(read(), Tr.with(Lang.ES) { read() }, r.name)
        }
    }
}
