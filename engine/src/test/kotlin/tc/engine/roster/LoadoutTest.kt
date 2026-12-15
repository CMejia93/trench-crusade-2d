package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.*

class LoadoutTest {
    private val data = GameData.loadBundled()
    private fun p(key: String) = Loadout.problems(data, data.model(key))
    @Test fun standardKitsAreLegal() {
        for ((id, d) in data.models) println("BASE $id -> ${Loadout.problems(data, d)} ${Loadout.summary(data, d)}")
        for ((id, d) in data.models) assertEquals(emptyList(), Loadout.problems(data, d), id)
    }
    @Test fun twoHandedRifleBlocksSecondRangedShieldAndHeld() {
        val bare = Rosters.bareKey(data, "praetor", listOf("ophidian-rifle"))
        assertTrue(Loadout.whyNot(data, data.model(bare), "pistol") != null)
        assertTrue(Loadout.whyNot(data, data.model(bare), "trench-shield") != null)
        assertTrue(Loadout.whyNot(data, data.model(bare), "musical-instrument") != null)
        assertNull(Loadout.whyNot(data, data.model(bare), "sword-axe"))
        assertNull(Loadout.whyNot(data, data.model(bare), "combat-helmet"))
    }
    @Test fun shieldCombo() {
        val k = Rosters.bareKey(data, "praetor", listOf("shotgun", "trench-shield"))
        assertEquals(emptyList(), p(k))
        assertTrue(Loadout.whyNot(data, data.model(Rosters.bareKey(data, "praetor", listOf("trench-shield"))), "ophidian-rifle") != null)
        assertTrue(Loadout.whyNot(data, data.model(Rosters.bareKey(data, "praetor", listOf("trench-shield"))), "pistol") == null)
        assertTrue(Loadout.whyNot(data, data.model(Rosters.bareKey(data, "praetor", listOf("trench-shield", "pistol"))), "automatic-pistol") != null)
    }
    @Test fun heldAndTwoOneHanded() {
        assertEquals(emptyList(), p(Rosters.bareKey(data, "praetor", listOf("pistol", "automatic-pistol"))))
        assertTrue(p(Rosters.bareKey(data, "praetor", listOf("pistol", "ophidian-rifle"))).isNotEmpty())
        assertTrue(p(Rosters.bareKey(data, "praetor", listOf("musical-instrument", "ophidian-rifle"))).isNotEmpty())
        assertTrue(p(Rosters.bareKey(data, "praetor", listOf("musical-instrument", "pistol", "sword-axe"))).isNotEmpty())
        assertTrue(p(Rosters.bareKey(data, "praetor", listOf("musical-instrument", "pistol"))).isEmpty())
    }
    /** SIM-21: the Troop Flag is printed LEADER, HELD (Rulebook p.41); a HELD item leaves a hand for one 1-Handed Weapon or a Shield (p.26). */
    @Test fun troopFlagIsHeld() {
        for (flag in listOf("troop-flag", "troop-flag-pride")) {
            assertTrue("HELD" in data.rules.getValue(flag).tags, flag)
            assertEquals(emptyList(), p(Rosters.bareKey(data, "praetor", listOf(flag, "pistol"))), flag)
            assertEquals(emptyList(), p(Rosters.bareKey(data, "praetor", listOf(flag, "trench-shield"))), flag)
            assertTrue(p(Rosters.bareKey(data, "praetor", listOf(flag, "ophidian-rifle"))).isNotEmpty(), flag)
            assertTrue(p(Rosters.bareKey(data, "praetor", listOf(flag, "pistol", "sword-axe"))).isNotEmpty(), flag)
            assertTrue(p(Rosters.bareKey(data, "praetor", listOf(flag, "pistol", "trench-shield"))).isNotEmpty(), flag)
        }
    }

    @Test fun warbandLimit() {
        assertEquals(3, Loadout.limitOf(data, "Court", "hellblade"))
        val counts = Loadout.kitCounts(data, mapOf(Rosters.bareKey(data, "hell-knight", listOf("hellblade")) to 3))
        assertEquals(3, counts["hellblade"])
    }
}

class ItemInfoTest {
    private val data = tc.engine.data.GameData.loadBundled()
    @Test fun automaticRiflePanel() {
        val rows = tc.engine.data.ItemInfo.rows(data, "automatic-rifle").associate { it.label to it.value }
        assertEquals("24\"", rows["Range"]); assertEquals("2 Hands (Ranged)", rows["Hands"]); assertEquals("Ranged", rows["Category"])
        assertTrue(rows["Keywords"]!!.contains("Assault") && rows["Keywords"]!!.contains("Automatic 2") && rows["Keywords"]!!.contains("Bayonet Lug"))
        assertTrue(rows["Rules"]!!.startsWith("Focused Fire:")); assertTrue(rows["Lore"]!!.startsWith("A marvel"))
    }
    @Test fun everyItemHasAPanel() {
        for (id in data.weapons.keys + data.rules.keys) assertTrue(tc.engine.data.ItemInfo.rows(data, id).isNotEmpty(), id)
        assertTrue(tc.engine.data.ItemInfo.rows(data, "trench-shield").associate { it.label to it.value }["Category"] == "Shield")
    }
}

class GloryTest {
    private val data = tc.engine.data.GameData.loadBundled()
    private fun errs(glory: Int, vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("g", mapOf(*m), 1000, null, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    @Test fun gloryPoolIsSeparateFromDucats() {
        assertEquals(6, data.gloryCost(data.model("sin-eater")))
        assertEquals(0, data.totalCost(data.model("sin-eater")))
        assertTrue(errs(0, "praetor" to 1, "sin-eater" to 1).any { "Glory" in it })
        assertTrue(errs(6, "praetor" to 1, "sin-eater" to 1).isEmpty())
        assertTrue(errs(9, "praetor" to 1, "sin-eater" to 1, "goetic-warlock" to 1).any { "Glory" in it })
        assertEquals(2, data.gloryCost(data.model("lieutenant+troop-flag")) + 1)
        assertEquals(1, data.gloryCost(data.model("lieutenant+troop-flag")))
        assertEquals(data.totalCost(data.model("lieutenant")) , data.totalCost(data.model("lieutenant+troop-flag")))
    }
}

class GloryItemTest {
    private val data = tc.engine.data.GameData.loadBundled()
    private fun errs(glory: Int, vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("g", mapOf(*m), 1500, null, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    @Test fun glorySpendingAndPrerequisites() {
        assertEquals(4, data.gloryCost(data.model("lieutenant+knighthood")))
        assertEquals(0, data.totalCost(data.model("lieutenant+knighthood")) - data.totalCost(data.model("lieutenant")))
        assertTrue(errs(4, "lieutenant+knighthood" to 1).isEmpty())
        assertTrue(errs(3, "lieutenant+knighthood" to 1).any { "Glory" in it })
        assertTrue(errs(20, "lieutenant+knighthood+ducal-winged-armour+~standard-armour" to 1).isEmpty())
        assertTrue(errs(20, "lieutenant+ducal-winged-armour+~standard-armour" to 1).any { "needs" in it })
        assertEquals(10, data.model("lieutenant+knighthood+ducal-winged-armour+~standard-armour").move)
        assertTrue(errs(20, "lieutenant+knighthood" to 2).any { "limit 1" in it })
        assertTrue(errs(20, "praetor+knighthood" to 1, "sorcerer+koraktor" to 1).isEmpty())
        assertEquals(8, data.gloryCost(data.model("sorcerer+koraktor")))
        assertEquals(3, Loadout.limitOf(data, "Court", "restraining-muzzle"))
        assertTrue(data.rules.values.count { "GLORY" in it.tags } + data.weapons.values.count { "GLORY" in it.tags } >= 23)
    }
    @Test fun muzzlesAndCompanions() {
        assertEquals(1, data.gloryCost(data.model("yoke-fiend+restraining-muzzle-glory")))
        assertEquals(data.totalCost(data.model("yoke-fiend")), data.totalCost(data.model("yoke-fiend+restraining-muzzle-glory")))
        // 3 ducat muzzles and 3 Glory muzzles are separate limits
        assertTrue(errs(10, "yoke-fiend-muzzled" to 3, "yoke-fiend+restraining-muzzle-glory" to 3, "praetor" to 1).isEmpty())
        assertTrue(errs(10, "yoke-fiend+restraining-muzzle-glory" to 4, "praetor" to 1).any { "limit 3" in it })
        assertEquals("Trench Companion", data.rules.getValue("trench-companion").name)
        assertNull(data.rules["trench-dog"])
        assertTrue(tc.engine.data.ItemInfo.rows(data, "trench-companion").associate { it.label to it.value }["Rules"]!!.contains("Fireteam"))
    }
}

class DuplicateWeaponTest {
    private val data = tc.engine.data.GameData.loadBundled()
    @Test fun secondCopyOfAOneHandedWeapon() {
        val k = Rosters.bareKey(data, "praetor", listOf("sword-axe", "dup:sword-axe"))
        val d = data.model(k)
        assertEquals(2, d.weapons.count { it == "sword-axe" })
        assertEquals(2 * 4, data.totalCost(d) - data.totalCost(data.model(Rosters.bareKey(data, "praetor"))))
        assertEquals(emptyList(), Loadout.problems(data, d))
        assertNull(Loadout.whyNot(data, data.model(Rosters.bareKey(data, "praetor", listOf("sword-axe"))), "sword-axe", second = true))
        assertTrue(Loadout.whyNot(data, data.model(Rosters.bareKey(data, "praetor", listOf("sword-axe", "dup:sword-axe"))), "pistol") == null)
        // a third one-handed melee weapon or a second Shield-less 2H does not fit
        assertTrue(Loadout.whyNot(data, data.model(Rosters.bareKey(data, "praetor", listOf("sword-axe", "dup:sword-axe"))), "trench-club") != null)
        assertTrue(Loadout.problems(data, data.model(Rosters.bareKey(data, "praetor", listOf("pistol", "dup:pistol", "ophidian-rifle")))).isNotEmpty())
        // two Hellblades count twice against the warband limit of 3
        val c = Loadout.kitCounts(data, mapOf(Rosters.bareKey(data, "praetor", listOf("sword-axe", "dup:sword-axe")) to 2))
        assertEquals(4, c["sword-axe"])
    }
}

class MultiArmedTest {
    private val data = GameData.loadBundled()
    private fun p(key: String) = Loadout.problems(data, data.model(key))
    @Test fun saintTakesThreeMeleeWeaponsAndNothingElse() {
        assertEquals(emptyList(), p("desecrated-saint"))
        assertEquals(emptyList(), p("desecrated-saint+~hellblade+dup:sword-axe"))
        assertTrue(p("desecrated-saint+dup:sword-axe").isNotEmpty(), "a fourth weapon")
        assertTrue(p("desecrated-saint+dup:sword-axe+dup:sword-axe+dup:sword-axe+dup:trench-club").isNotEmpty(), "seven weapons")
        assertTrue(p("desecrated-saint+~hellblade+dup:sword-axe+dup:sword-axe+great-hammer-maul").isNotEmpty(), "two 2-Handed")
        assertTrue(p("desecrated-saint+pistol").isNotEmpty(), "no ranged weapons")
        assertTrue(p("desecrated-saint+standard-armour").isNotEmpty(), "no other Battlekit")
        assertNotNull(Loadout.whyNot(data, data.model("desecrated-saint"), "polearm"))
    }
    @Test fun otherStandardKitsDoNotHideExtraKit() {
        assertEquals(emptyList(), p("yuzbasi"))
        assertEquals(emptyList(), p("hunter-left-hand-path"))
        assertTrue(p("yuzbasi+pistol").isNotEmpty(), "a pistol on top of the halberd-gun and shield")
    }
}
