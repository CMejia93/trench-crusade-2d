package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * RULES-5: one Bayonet Lug check for every faction. Rulebook p.36 (PDF), Bayonet, Fixed Bayonets: "A model must have a Ranged Weapon
 * with a Bayonet Lug in order to equip a Bayonet"; p.43 (PDF), Battlekit stipulations, Bayonet Lug. The Sultanate had no check before.
 */
class BayonetLugTest {
    private val data = TestShared.data
    private fun errs(variant: String?, vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("t", mapOf(*m), 3000, variant)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun lug(variant: String?, vararg m: Pair<String, Int>) = errs(variant, *m).any { "Bayonet Lug" in it }

    @Test fun `a Sultanate Bayonet needs a lugged gun`() {
        val y = "yuzbasi" to 1
        // Sultanate Armoury (compendium p.8 PDF): the Jezzail prints no Bayonet Lug, the Musket and Shotgun do
        assertTrue(lug(null, y, "janissary+~siege-jezzail+~great-sword-axe+jezzail+bayonet" to 1), "Jezzail + Bayonet")
        assertTrue(!lug(null, y, "janissary+~siege-jezzail+~great-sword-axe+musket+bayonet" to 1), "Musket + Bayonet")
        assertTrue(!lug(null, y, "janissary+~siege-jezzail+~great-sword-axe+shotgun+bayonet" to 1), "Shotgun + Bayonet")
    }

    @Test fun `the other factions behave as before`() {
        assertTrue(!lug(null, "lieutenant" to 1, "yeoman+bayonet" to 1), "a Yeoman's own rifle has a lug")
        assertTrue(lug(null, "lieutenant" to 1, "combat-medic+bayonet" to 1), "New Antioch without a lugged gun")
        assertTrue(lug(null, "war-prophet" to 1, "trench-pilgrim+pistol+bayonet" to 1), "Trench Pilgrims Pistol + Bayonet")
        // the Procession's Flamethrower has a Bayonet Lug there only (Procession p.12)
        assertTrue(!lug(null, "lazarist-prophet" to 1, "leper-pilgrim+flamethrower+bayonet" to 1), "Procession Flamethrower + Bayonet")
        assertTrue(lug(null, "war-prophet" to 1, "trench-pilgrim+flamethrower+bayonet" to 1), "Trench Pilgrims Flamethrower + Bayonet")
    }
}
