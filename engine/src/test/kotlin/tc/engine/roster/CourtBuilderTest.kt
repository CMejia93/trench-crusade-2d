package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Who may carry what in a Court warband: the Battlekit sentences of the V1.1 compendium (pp.7-15) and the data fixes of the audit. */
class CourtBuilderTest {
    private val data = GameData.loadBundled()
    private fun errs(vararg m: Pair<String, Int>, variant: String? = null, budget: Int = 2000, glory: Int = 20) =
        Rosters.validate(data, Roster("t", m.toMap(), budget, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }

    @Test fun `a Hell Knight has Infernal Iron Armour in its profile and costs 100 (p12)`() {
        val hk = data.model("hell-knight")
        assertEquals(100, hk.baseCost)
        assertTrue("infernal-iron-armour" in hk.fixed)
        assertEquals(0, data.rule("infernal-iron-armour").cost)
        assertEquals(115, data.totalCost(hk), "with the Hellblade it has by default")
        // the builder starts a Hell Knight with the armour (it is INNATE) and cannot take it away or replace it
        assertTrue("infernal-iron-armour" in data.model(Rosters.bareKey(data, "hell-knight")).gear)
        assertTrue(errs("praetor" to 1, "hell-knight+~infernal-iron-armour" to 1).any { "always has Infernal Iron Armour" in it })
        assertTrue(errs("praetor" to 1, "hell-knight+reinforced-armour" to 1).any { "no other armour" in it || "more than one" in it || "only one suit" in it })
    }

    @Test fun `a Sorcerer cannot have Ranged Weapons or Grenades (p11)`() {
        assertTrue(errs("sorcerer" to 1, "praetor" to 1).isEmpty())
        assertTrue(errs("sorcerer+pistol" to 1).any { "Sorcerer cannot have Ranged" in it })
        assertTrue(errs("sorcerer+gas-grenade" to 1).any { "Sorcerer cannot have Ranged" in it })
        assertTrue(errs("sorcerer+~sword-axe+hellblade" to 1).isEmpty(), "melee weapons and the rest of the armoury are fine")
    }

    @Test fun `the Auxilia Sorcerer may be a LEADER for 5 ducats (p11)`() {
        val s = data.model("sorcerer+auxilia-sorcerer")
        assertTrue("LEADER" in s.keywords)
        assertEquals(data.totalCost(data.model("sorcerer")) + 5, data.totalCost(s))
        assertTrue(errs("praetor+auxilia-sorcerer" to 1).any { "cannot take" in it }, "only a Sorcerer")
        assertTrue(errs("sorcerer+auxilia-sorcerer" to 1).isEmpty())
    }

    @Test fun `a Hunter of the Left-Hand Path cannot have 2-Handed Weapons or Shields (p13)`() {
        assertTrue(errs("praetor" to 1, "hunter-left-hand-path" to 1).isEmpty())
        assertTrue(errs("praetor" to 1, "hunter-left-hand-path+trench-shield" to 1).any { "cannot have Shields" in it })
        assertTrue(errs("praetor" to 1, "hunter-left-hand-path+~sword-axe+trench-shield" to 1).any { "cannot have Shields" in it }, "even with the sword dropped")
        assertTrue(errs("praetor" to 1, "hunter-left-hand-path+shotgun" to 1).any { "2-Handed" in it })
    }

    @Test fun `a Wretched has Battlekit up to 10 ducats and at least one weapon (p14)`() {
        assertTrue(errs("praetor" to 1, "sorcerer" to 1, "yoke-fiend" to 4, "wretched" to 2).isEmpty())
        assertTrue(errs("praetor" to 1, "yoke-fiend" to 4, "wretched+hellblade" to 1).any { "10 or less" in it }, "Hellblade is 15")
        assertTrue(errs("praetor" to 1, "yoke-fiend" to 4, "wretched+flamethrower" to 1).any { "10 or less" in it })
        assertTrue(errs("praetor" to 1, "yoke-fiend" to 4, "wretched+standard-armour" to 1).any { "10 or less" in it })
        assertTrue(errs("praetor" to 1, "yoke-fiend" to 4, "wretched+pistol" to 1).isEmpty(), "Pistol is 6")
        assertTrue(errs("praetor" to 1, "yoke-fiend" to 4, "wretched+~trench-club" to 1).any { "at least 1 Weapon" in it })
    }

    @Test fun `a Yoke Fiend has one Ranged Weapon costing at most 30 (p15)`() {
        assertEquals(emptyList(), errs("praetor" to 1, "yoke-fiend+shotgun" to 1))
        assertTrue(errs("praetor" to 1, "yoke-fiend+heavy-flamethrower" to 1).any { "30 or less" in it })
        assertTrue(errs("praetor" to 1, "yoke-fiend+serpent-assault-gun" to 1).any { "30 or less" in it })
        assertTrue(errs("praetor" to 1, "yoke-fiend+pistol+dup:pistol" to 1).any { "only have 1 Ranged" in it })
        assertEquals(emptyList(), errs("praetor" to 1, "yoke-fiend+gas-grenade" to 1), "a Grenade is not a Ranged Weapon from the table")
    }

    @Test fun `a Pit Locust can only have a Crown of Hellfire (p14)`() {
        assertTrue(errs("praetor" to 1, "pit-locust+crown-of-hellfire" to 1).isEmpty())
        assertTrue(errs("praetor" to 1, "pit-locust+standard-armour" to 1).any { "only have a Crown" in it })
        assertTrue(errs("praetor" to 1, "pit-locust+gas-mask" to 1).any { "only have a Crown" in it })
        assertTrue(errs("praetor" to 1, "pit-locust+pistol" to 1).any { "only have a Crown" in it })
    }

    @Test fun `Crown of Hellfire is for ELITE models and Pit Locusts only (p8)`() {
        assertTrue(errs("praetor+crown-of-hellfire" to 1, "hell-knight+crown-of-hellfire" to 1).isEmpty())
        assertTrue(errs("praetor" to 1, "yoke-fiend+crown-of-hellfire" to 1).any { "cannot take" in it })
        assertTrue(errs("praetor" to 1, "wretched+crown-of-hellfire" to 1).any { "cannot take" in it || "10 or less" in it })
    }

    @Test fun `Troop Flag is limit 1 in the Court (p7) but not elsewhere`() {
        assertTrue(errs("praetor+troop-flag" to 1, "hell-knight+troop-flag" to 1).any { "limit 1" in it })
        assertTrue(errs("praetor+troop-flag+~pistol" to 1, "hell-knight" to 1).isEmpty())
        assertEquals(1, Loadout.limitOf(data, "Court", "troop-flag"))
        assertEquals(null, Loadout.limitOf(data, "New Antioch", "troop-flag"))
    }

    @Test fun `the Shovel is for Yoke Fiends and Wretched in the Court (p7)`() {
        assertTrue(errs("praetor" to 1, "yoke-fiend+~trench-club+shovel-kit" to 1, "wretched+~trench-club+shovel-kit" to 1).isEmpty())
        assertTrue(errs("praetor+shovel-kit" to 1).any { "cannot take" in it })
        assertTrue(errs("praetor" to 1, "hell-knight+~hellblade+shovel-kit" to 1).any { "cannot take" in it })
    }

    @Test fun `a Desecrated Saint may use a hand for a Tormentor Chain (p15)`() {
        assertTrue(errs("praetor" to 1, "desecrated-saint+~trench-club+tormentor-chain" to 1).isEmpty())
        assertTrue(errs("praetor" to 1, "desecrated-saint+tormentor-chain" to 1).any { "up to three" in it }, "three hands full of weapons already")
        assertTrue(errs("praetor" to 1, "desecrated-saint+~trench-club+~sword-axe+~hellblade+tormentor-chain" to 1).isEmpty())
        assertTrue(errs("praetor" to 1, "desecrated-saint+pistol" to 1).any { "only carry Melee" in it })
    }

    @Test fun `data prices of the Sloth and Gluttony items follow the compendium (pp35 and 42)`() {
        assertEquals(10, data.rule("flower-of-lytos").cost)
        assertEquals(2, data.gloryCost(data.model("hell-knight+iscariots-rope")) - data.gloryCost(data.model("hell-knight")))
        assertEquals(listOf("LEADER"), data.rule("ostentatious-ornamentation").tags.first { it.startsWith("REQ:") }.removePrefix("REQ:").split('+'))
    }

    @Test fun `p42 Maximum Elites - a warband never has more than 6 ELITE models, a hired Mercenary included`() {
        // in the Golden Seat of Greed the Goetic Warlock is ELITE: Praetor, Sorcerer, Hunter, 3 Hell Knights and the Warlock are 7
        val six = arrayOf("praetor" to 1, "sorcerer" to 1, "hunter-left-hand-path" to 1, "hell-knight" to 2, "goetic-warlock" to 1)
        val seven = arrayOf("praetor" to 1, "sorcerer" to 1, "hunter-left-hand-path" to 1, "hell-knight" to 3, "goetic-warlock" to 1)
        val limit = "ELITE models: at most 6 (you have 7)"
        assertTrue(limit in errs(*seven, variant = "greed", budget = 5000), "${errs(*seven, variant = "greed", budget = 5000)}")
        assertTrue(errs(*six, variant = "greed", budget = 5000).none { "ELITE models" in it })
        // the Hungering Throne's ELITE Sin Eater counts too (its shared limit with the Hell Knights refuses this one as well)
        assertTrue(limit in errs("praetor" to 1, "sorcerer" to 1, "hunter-left-hand-path" to 1, "hell-knight" to 3, "sin-eater" to 1, variant = "gluttony", budget = 5000))
    }
}
