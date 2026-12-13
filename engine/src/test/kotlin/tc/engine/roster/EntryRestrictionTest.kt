package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * An entry's Battlekit restriction ("apart from Ranged Weapons and Grenades", "cannot have any other Battlekit", "costs up to 10 ducats") holds for kit from
 * every source, a warband variant's own armoury included (docs/fixed-bugs.md, 2026-12-12). `validate` refuses it and `Rosters.options` never offers it.
 */
class EntryRestrictionTest {
    private val data = GameData.loadBundled()

    private fun errs(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text.replace(Regex("[0-9]+"), "#") }.toSet()
    /** Does adding `kit` to the bare entry bring no new error in warband variant `variant`? */
    private fun accepted(variant: String?, id: String, vararg kit: String): Boolean {
        val bare = Rosters.bareKey(data, id)
        val key = Rosters.bareKey(data, id, kit.toList())
        return (errs(Roster("t", mapOf(key to 1), 100000, variant, 1000)) - errs(Roster("t", mapOf(bare to 1), 100000, variant, 1000))).isEmpty()
    }
    /** The ids `Rosters.options` lets the Builder add to the bare entry `id`. */
    private fun offered(variant: String?, id: String, vararg kit: String): Set<String> {
        val key = Rosters.bareKey(data, id, kit.toList())
        return Rosters.options(data, Roster("t", mapOf(key to 1), 100000, variant, 1000), key).filter { it.allowed && !it.has }.map { it.id.substringBefore('@') }.toSet()
    }

    @Test fun `a Sorcerer has no Ranged Weapons or Grenades from a Sin armoury (Court p11)`() {
        // "A Sorcerer can have any Battlekit from The Court's Armoury Tables apart from Ranged Weapons and Grenades" (p.11);
        // the Lightbringer Rifle is ELITE only, Limit 1, 40 ducats in the Pride Armoury (p.18): the Sorcerer is ELITE, but its entry still forbids it
        val pride = offered("pride", "sorcerer")
        assertFalse("lightbringer-rifle" in pride)
        // the Rocket-Propelled Grenade is Equipment for this rule (RULES-4, Rulebook p.73)
        assertFalse(pride.any { data.weapons[it]?.let { w -> Rosters.isRangedWeaponForKit(w) } == true })
        assertFalse(accepted("pride", "sorcerer", "lightbringer-rifle"))
        assertFalse(accepted("greed", "sorcerer", "ring-gun-40"))          // 40-Bore Ring Gun, Greed p.22
        assertFalse(accepted("sloth", "sorcerer", "desidian-matchlock"))   // Sloth p.41
        // a Praetor, also ELITE, may still take the rifle
        assertTrue(accepted("pride", "praetor", "lightbringer-rifle"))
        assertTrue("lightbringer-rifle" in offered("pride", "praetor"))
    }

    @Test fun `a Pit Locust has only a Crown of Hellfire, in every Sin warband (Court p14)`() {
        assertFalse(accepted("greed", "pit-locust", "ring-gun-40"))
        assertFalse(accepted("greed", "pit-locust", "stolen-sentimentality"))
        assertFalse(accepted("lust", "pit-locust", "altar-of-torment-lust"))
        assertFalse(accepted("gluttony", "pit-locust", "meaty-cleaver"))
        assertFalse(accepted("wrath", "pit-locust", "ruinous-pernach"))
        assertFalse(accepted("sloth", "pit-locust", "flail-scourge"))
        for (v in listOf(null, "pride", "greed", "lust", "envy", "gluttony", "wrath", "sloth"))
            assertTrue(offered(v, "pit-locust").all { it == "crown-of-hellfire" || data.weapons[it] == null && "EQUIPMENT" !in data.rule(it).tags }, "$v: ${offered(v, "pit-locust")}")
    }

    @Test fun `a Wretched has only Battlekit that costs up to 10 ducats, Sin kit and Glory items included (Court p14)`() {
        assertFalse(accepted("greed", "wretched", "ring-gun-40"))            // 25
        assertFalse(accepted("greed", "wretched", "stolen-sentimentality"))  // 12, Greed p.23
        assertFalse(accepted("lust", "wretched", "altar-of-torment-lust"))   // 60, Lust p.26
        assertFalse(accepted("gluttony", "wretched", "meaty-cleaver"))       // 25, Gluttony p.34
        assertFalse(accepted("wrath", "wretched", "ruinous-pernach"))        // 15, Wrath p.37
        // a Glory price is not a cost "up to 10 ducats" (decision of 2026-12-12; as for the Wretched of the Legions, Heretic Legions p.11)...
        assertFalse(accepted(null, "wretched", "troop-flag"))
        assertFalse(accepted(null, "wretched", "rocket-propelled-grenade"))
        assertFalse(accepted("lust", "wretched", "iron-maiden-flail"))
        // ...except Glory kit made for them: the Cruel Helmet is "Headgear, Wretched only, Limit: 2", 2 Glory (Rulebook p.69)
        assertTrue(accepted(null, "wretched", "cruel-helmet"))
        assertTrue("cruel-helmet" in offered(null, "wretched"))
        assertTrue(accepted("pride", "wretched", "cruel-helmet"))
        // what the entry allows still passes: a Shovel (5) and the Pride Wretched's Petals of Blood Roses stay
        assertTrue(accepted(null, "wretched", "shovel-kit"))
        assertTrue(offered(null, "wretched").all { it == "cruel-helmet" || data.itemCost("Court", it) <= 10 && data.itemGlory("Court", it) == 0 })
    }

    @Test fun `a Desecrated Saint has only Melee Weapons, a Tormentor Chain and the kit its Sin names (Court p15)`() {
        // "It cannot have any other Battlekit" (p.15): no Grenades, Special Battlekit or another Sin's kit
        assertFalse(accepted(null, "desecrated-saint", "incendiary-grenade"))
        assertFalse(accepted(null, "desecrated-saint", "gas-grenade"))
        assertFalse(accepted(null, "desecrated-saint", "rocket-propelled-grenade"))
        assertFalse(accepted("greed", "desecrated-saint", "ring-gun-40"))
        assertFalse(accepted("greed", "desecrated-saint", "stolen-sentimentality"))
        assertFalse(accepted("lust", "desecrated-saint", "altar-of-torment-lust"))
        assertTrue(offered(null, "desecrated-saint").all { data.weapons[it]?.kind == tc.engine.data.WeaponKind.MELEE || it == "tormentor-chain" }, "${offered(null, "desecrated-saint")}")
        // the exceptions the Sins print: Pride's Troop Flag, Glorious Light and Cloak (p.17), Lust's Lance of Asmoday (p.27),
        // Envy's Usurper's Saw-Wire (p.29), Sloth's Desidian Matchlock in place of a 1-Handed Melee Weapon (p.39)
        assertTrue(accepted("pride", "desecrated-saint", "troop-flag-pride"))
        assertTrue(accepted("pride", "desecrated-saint", "glorious-light"))
        assertTrue(accepted("lust", "desecrated-saint", "lance-of-asmoday"))
        assertTrue(accepted("envy", "desecrated-saint", "usurpers-saw-wire"))
        assertTrue(accepted("sloth", "desecrated-saint", "desidian-matchlock"))
        assertTrue(accepted(null, "desecrated-saint", "tormentor-chain"))
    }

    @Test fun `a Lustful Yoke Fiend cannot have Armour or Shields (Court p25)`() {
        assertFalse("trench-shield" in offered("lust", "yoke-fiend"))
        assertFalse(accepted("lust", "yoke-fiend", "trench-shield"))
        assertFalse(accepted("lust", "yoke-fiend", "standard-armour"))
        // a muzzled Yoke Fiend is not Lustful; elsewhere a Yoke Fiend may carry a Shield
        assertTrue(accepted("lust", "yoke-fiend", "restraining-muzzle", "trench-shield"))
        assertTrue(accepted(null, "yoke-fiend", "trench-shield"))
    }

    @Test fun `a Brazen Bull has only HEAVY Weapons, so no Bayonet (Sultanate p16)`() {
        assertFalse("bayonet" in offered(null, "brazen-bull"))
        assertFalse(accepted(null, "brazen-bull", "bayonet"))
        // Special Battlekit is Equipment, not a Weapon (Rulebook p.73): the Rocket-Propelled Grenade stays allowed
        assertTrue(accepted(null, "brazen-bull", "rocket-propelled-grenade"))
    }
}
