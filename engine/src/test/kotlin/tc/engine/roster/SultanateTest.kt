package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Iron Sultanate warband building (V1.1 compendium pp.6-26): the Armoury Tables, entry limits, Battlekit lines and the three variants. */
class SultanateTest {
    private val data = GameData.loadBundled()
    private fun errs(variant: String?, vararg m: Pair<String, Int>, budget: Int = 3000) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(variant: String?, vararg m: Pair<String, Int>) = assertEquals(emptyList(), errs(variant, *m))
    private fun bad(variant: String?, needle: String, vararg m: Pair<String, Int>) =
        assertTrue(errs(variant, *m).any { needle in it }, "expected an error with '$needle', got ${errs(variant, *m)}")

    // ---- entries (pp.11-16, 17)
    @Test fun `entry prices and Keywords are the book's`() {
        val cost = mapOf("yuzbasi" to 75, "jabirean-alchemist" to 55, "sultanate-assassin" to 85, "master-assassin" to 95, "sultanate-sapper" to 50,
            "lion-of-jabir" to 60, "janissary" to 55, "brazen-bull" to 115, "azeb-skirmisher" to 25, "dervish" to 55, "takwin-homunculus" to 40)
        for ((id, c) in cost) assertEquals(c, data.totalCost(data.model(Rosters.bareKey(data, id))), id)
        // a Lion of Jabir has FEAR only as a Royal Lion (+5)
        assertFalse(data.model("lion-of-jabir").abilities.any { it == "fear" || it == "fear-innate" })
        assertEquals(65, data.totalCost(data.model("lion-of-jabir+royal-lion-fear+~standard-armour")))
        assertTrue(data.model("brazen-bull").abilities.contains("fear-innate"))
    }

    // ---- warband limits (the entry headings)
    @Test fun `the warband limits of each entry`() {
        ok(null, "yuzbasi" to 1, "jabirean-alchemist" to 1, "sultanate-sapper" to 2, "lion-of-jabir" to 2, "janissary" to 6, "brazen-bull" to 1, "sultanate-assassin" to 1)
        bad(null, "must include 1", "janissary" to 2)
        bad(null, "must include 1", "yuzbasi" to 2)
        bad(null, "at most 1", "yuzbasi" to 1, "jabirean-alchemist" to 2)
        bad(null, "at most 2", "yuzbasi" to 1, "sultanate-sapper" to 3)
        bad(null, "at most 2", "yuzbasi" to 1, "lion-of-jabir" to 3)
        bad(null, "at most 6", "yuzbasi" to 1, "janissary" to 7)
        bad(null, "at most 1", "yuzbasi" to 1, "brazen-bull" to 2)
        bad(null, "at most 1", "yuzbasi" to 1, "sultanate-assassin" to 2)
    }

    // ---- the Armoury Tables (p.7)
    @Test fun `the Armoury Tables restrict who may carry what`() {
        val y = "yuzbasi" to 1
        // every common item of the table can be taken
        for (kit in listOf("pistol", "shotgun", "musket", "polearm", "sword-axe", "great-hammer-maul", "frag-grenade", "gas-grenade", "medi-kit", "gas-mask", "troop-flag", "binoculars", "musical-instrument"))
            assertTrue(errs(null, y, "janissary+$kit" to 1).none { "Armoury" in it }, kit)
        // ELITE only
        ok(null, y, "jabirean-alchemist+cloak-of-alamut" to 1)
        bad(null, "cannot take", y, "janissary+cloak-of-alamut" to 1)
        bad(null, "cannot take", y, "azeb-skirmisher+binoculars" to 1)
        // Limit 1
        bad(null, "limit 1", "yuzbasi+cloak-of-alamut" to 1, "jabirean-alchemist+cloak-of-alamut" to 1)
        bad(null, "limit 1", y, "janissary+machine-gun" to 2)
        // Sniper Rifle: ELITE & Janissaries only, Limit 2
        ok(null, y, "janissary+~siege-jezzail+sniper-rifle" to 2)
        bad(null, "cannot take", y, "azeb-skirmisher+sniper-rifle" to 1)
        bad(null, "limit 2", y, "janissary+sniper-rifle" to 3)
        // Flamethrower Limit 3, Mountaineer Kit Limit 2
        bad(null, "limit 3", y, "azeb-flamer" to 4)
        ok(null, y, "azeb-flamer" to 3)
        bad(null, "limit 2", y, "janissary+mountaineer-kit" to 3)
        ok(null, y, "janissary+mountaineer-kit" to 2)
        // Reinforced Armour: ELITE & Janissaries only; Alchemist Armour: ELITE only, Limit 1
        bad(null, "cannot take", y, "azeb-skirmisher+reinforced-armour" to 1)
        bad(null, "cannot take", y, "janissary+alchemist-armour" to 1)
        bad(null, "limit 1", "jabirean-alchemist+alchemist-armour" to 1, "yuzbasi+alchemist-armour" to 1)
        // Alchemist only / Sappers only / Assassin only
        bad(null, "cannot take", y, "azeb-skirmisher+al-inbiq-kit" to 1)
        ok(null, y, "jabirean-alchemist+al-inbiq-kit" to 1)
        bad(null, "cannot take", y, "janissary+alaybozan" to 1)
        ok(null, y, "sultanate-sapper+alaybozan" to 1)
        bad(null, "cannot take", y, "janissary+assassins-dagger" to 1)
        // not in the Armoury at all
        bad(null, "not in the Sultanate Armoury", y, "janissary+bolt-action-rifle" to 1)
    }

    @Test fun `Lions and Bulls carry only what their lines allow`() {
        val y = "yuzbasi" to 1
        ok(null, y, "lion-of-jabir+wind-amulet" to 1)
        bad(null, "can only have Armour and a Wind Amulet", y, "lion-of-jabir+medi-kit" to 1)
        bad(null, "can only have Armour and a Wind Amulet", y, "lion-of-jabir+pistol" to 1)
        ok(null, y, "lion-of-jabir+royal-lion-fear+cleave-upgrade" to 1)
        ok(null, y, "brazen-bull+marid-shovel" to 1)
        bad(null, "can only have a Marid Shovel", y, "brazen-bull+shovel-kit" to 1)
        bad(null, "not a HEAVY Weapon", y, "brazen-bull+pistol" to 1)
        ok(null, y, "brazen-bull+murad-bombard+~flame-cannon" to 1)
        bad(null, "cannot take", y, "janissary+murad-bombard" to 1)
    }

    // ---- variants
    @Test fun `the three variants keep the book's limits`() {
        // House of Wisdom: 1-2 Alchemists, one Homunculus each, 0-3 Lions, 0-2 Faris, 0-3 Kavasses; no Yuzbasi / Janissaries / Assassins
        ok("wisdom", "jabirean-alchemist+~cloak-of-alamut" to 2, "takwin-homunculus" to 2, "lion-of-jabir" to 3, "janissary-faris" to 2, "azeb-kavass-skirmisher" to 3)
        bad("wisdom", "Alchemist", "azeb-skirmisher" to 2)
        bad("wisdom", "at most 3", "jabirean-alchemist" to 1, "lion-of-jabir" to 4)
        // Defenders of the Iron Wall: a Silahdar, 0-4 Sappers, 0-2 Janissary Officers, 0-1 Sipahi; no Lions, Yuzbasi, Assassins
        ok("ironwall", "silahdar" to 1, "sultanate-sapper" to 4, "janissary-officer" to 2, "sipahi-automaton" to 1)
        bad("ironwall", "at most 4", "silahdar" to 1, "sultanate-sapper" to 5)
        bad("ironwall", "not allowed", "silahdar" to 1, "lion-of-jabir" to 1)
        ok("ironwall", "silahdar+~halberd-gun-ranged+~halberd-gun-melee+alaybozan" to 1)
        // Fida'i: a Master Assassin, 0-2 Assassins, 0-4 Dervishes, up to 3 Acolytes
        ok("fidai", "master-assassin" to 1, "sultanate-assassin" to 2, "dervish" to 4)
        bad("fidai", "not allowed", "master-assassin" to 1, "brazen-bull" to 1)
        // Dervishes cannot wear Reinforced Armour
        bad("fidai", "cannot take", "master-assassin" to 1, "dervish+reinforced-armour" to 1)
        // Hallucinogen Disguise is 10 ducats (Alamut, Art of Assassination)
        assertEquals(10, data.rules.getValue("hallucinogen-disguise").cost)
        // Light Skirmishers: Kavasses lose the ability (House of Wisdom, Kavasses)
        bad("wisdom", "cannot take", "jabirean-alchemist" to 1, "azeb-kavass-skirmisher+light-skirmishers" to 1)
    }
}
