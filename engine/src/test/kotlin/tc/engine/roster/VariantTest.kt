package tc.engine.roster

import org.junit.jupiter.api.Test
import tc.engine.data.GameData
import kotlin.test.*

class VariantTest {
    private val data = GameData.loadBundled()
    private fun errs(variant: String?, vararg m: Pair<String, Int>, budget: Int = 1500) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant)).filter { it.severity == Severity.ERROR }.map { it.text }

    @Test fun variantOnlyEntriesNeedTheVariant() {
        assertTrue(errs(null, "yuzbasi" to 1, "dervish" to 1).any { "variant" in it })
        assertTrue(errs("fidai", "master-assassin" to 1, "dervish" to 2).isEmpty())
    }
    @Test fun fidaiRules() {
        assertTrue(errs("fidai", "dervish" to 1).any { "Master Assassin" in it })
        assertTrue(errs("fidai", "master-assassin" to 1, "yuzbasi" to 1).any { "not allowed" in it })
        assertTrue(errs("fidai", "master-assassin" to 1, "sultanate-assassin" to 2).isEmpty())
        assertTrue(errs("fidai", "master-assassin" to 1, "sultanate-assassin" to 3).any { "at most 2" in it })
        assertTrue(errs("fidai", "master-assassin" to 1, "dervish" to 5).any { "at most 4" in it })
        assertTrue(errs("fidai", "master-assassin+mirage-of-time" to 1, "sultanate-assassin+mirage-of-time" to 1).any { "limit 1" in it })
        assertTrue(errs("fidai", "master-assassin+mirage-of-time+secret-paths" to 1).any { "only one Art" in it })
        assertTrue(errs("fidai", "master-assassin+bow-of-alamut" to 1, "sultanate-assassin+bow-of-alamut" to 1).any { "limit 1" in it })
        assertTrue(errs("fidai", "master-assassin" to 1, "azeb-skirmisher+assassin-acolyte" to 3).isEmpty())
        assertEquals(110, data.totalCost(data.model("master-assassin")))  // 95 + default dagger 15
        // Mirage of Time: -1 DICE on attacks targeting the model. An Art of Assassination is an ability (p.17), not Battlekit.
        assertTrue(data.model("master-assassin+mirage-of-time").abilities.contains("mirage-of-time"))
        assertTrue("STRONG" in data.model("azeb-skirmisher+hashashin-leaf").keywords)
    }
    @Test fun wisdomRules() {
        assertTrue(errs("wisdom", "azeb-skirmisher" to 2).any { "Alchemist" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "takwin-homunculus" to 2).any { "Homunculi" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist" to 2, "takwin-homunculus" to 2, "janissary-faris" to 2, "lion-of-jabir" to 3, "azeb-kavass-skirmisher" to 3).any { "Cloak of Alamut: limit 1" in it })  // two default Cloaks
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "jabirean-alchemist+~cloak-of-alamut" to 1, "takwin-homunculus" to 2, "janissary-faris" to 2, "lion-of-jabir" to 3, "azeb-kavass-skirmisher" to 3).isEmpty())
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "janissary" to 1).any { "not allowed" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "lion-of-jabir" to 4).any { "at most 3" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist+secret-medicine+secret-philosophy" to 1).any { "only one Secret" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist+secret-medicine" to 2).any { "limit 1" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist+alchemist-armour+~standard-armour+~cloak-of-alamut" to 2).isEmpty())
        assertTrue(errs("sultanate-x", "jabirean-alchemist" to 1).isNotEmpty())
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "takwin-homunculus+formula-wings+formula-massive-size" to 1).any { "cannot be combined" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "takwin-homunculus+formula-hawk-eyes+formula-hypnotic-eyes" to 1).any { "cannot be combined" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "takwin-homunculus+formula-hawk-eyes+formula-hypnotic-eyes+formula-two-heads" to 1).isEmpty())
        assertTrue(errs("wisdom", "jabirean-alchemist" to 1, "takwin-homunculus+formula-gargantuan-size" to 1).any { "needs" in it })
        assertTrue(errs("wisdom", "jabirean-alchemist+elixir-of-al-khidr" to 1, "takwin-homunculus+elixir-of-al-khidr" to 1).isNotEmpty())
        val h = data.model("takwin-homunculus+formula-inhuman-strength+formula-wings")
        assertEquals(1, h.melee); assertEquals(32, h.baseMm); assertEquals(8, h.move); assertTrue("FLYING" in h.keywords && "STRONG" in h.keywords)
        assertEquals(40 + 15 + 30, data.totalCost(h))
        assertEquals(1, data.model("takwin-homunculus+formula-hawk-eyes").ranged)
        assertEquals(50, data.model("takwin-homunculus+formula-massive-size").baseMm)
    }
    @Test fun ironWallRules() {
        assertTrue(errs("ironwall", "brazen-bull" to 1).any { "Silahdar" in it })
        assertTrue(errs("ironwall", "silahdar" to 1, "sultanate-sapper" to 4, "janissary-officer" to 2, "sipahi-automaton" to 1, "brazen-bull+grand-cannon" to 1).isEmpty())  // Brazen Bull stays 0-1
        assertTrue(errs("ironwall", "silahdar" to 1, "sultanate-sapper" to 5).any { "at most 4" in it })
        assertTrue(errs("ironwall", "silahdar" to 1, "brazen-bull+grand-cannon" to 3).any { "limit 2" in it })
        assertTrue(errs("ironwall", "silahdar" to 1, "azeb-skirmisher+grand-cannon" to 1).any { "cannot take" in it })
        assertTrue(errs("ironwall", "silahdar" to 1, "jabirean-alchemist" to 1).any { "Cloak of Alamut" in it })
        assertTrue(errs("ironwall", "silahdar" to 1, "jabirean-alchemist+~cloak-of-alamut" to 1).isEmpty())
        assertTrue(errs("ironwall", "silahdar" to 1, "lion-of-jabir" to 1).any { "not allowed" in it })
        assertTrue(errs("ironwall", "silahdar" to 1, "janissary" to 1).any { "not allowed" in it })
        assertEquals(data.totalCost(data.model("yuzbasi")), data.totalCost(data.model("silahdar")))
        assertTrue(errs(null, "yuzbasi+grand-cannon" to 1).any { "variant" in it })
    }
}
