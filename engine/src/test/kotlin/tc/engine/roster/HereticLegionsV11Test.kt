package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Heretic Legions Compendium V1.1 (pp.6-13): the faction, its Armoury and Battlekit, its eight entries and the HERETIC Mercenaries. The book has no sample
 * lists: a full legal warband at the printed prices, and one illegal warband per Limit and restriction. Audit: docs/heretic-legions-audit-v1.1.md.
 */
class HereticLegionsV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val priest = key("heretic-priest", "sword-axe", "pistol")
    private fun errs(vararg m: Pair<String, Int>, budget: Int = 2000, glory: Int = 30) =
        Rosters.validate(data, Roster("t", mapOf(priest to 1, *m), budget, null, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), errs(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>, budget: Int = 2000) { val e = errs(*m, budget = budget); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun price(k: String) = data.totalCost(data.model(k))
    private fun glory(k: String) = data.gloryCost(data.model(k))
    private fun allowed(k: String) = Rosters.options(data, Roster("t", mapOf(priest to 1, k to 1), 2000, null, 30), k).filter { it.allowed }.map { it.id }

    @Test fun `the faction is Fallen HERETIC with its entries at their printed prices (pp6-13)`() {
        val f = WarbandRules.faction("Heretic Legions")!!
        assertTrue(f.rules.isNotEmpty())
        val ids = listOf("heretic-priest", "death-commando", "chorister", "heretic-trooper", "legion-wretched", "anointed-heavy-infantry", "artillery-witch", "war-wolf")
        assertEquals(listOf(80, 90, 65, 30, 25, 95, 100, 145), ids.map { price(key(it)) })
        assertTrue(errs().isEmpty())
        assertTrue(Rosters.validate(data, Roster("t", mapOf(key("heretic-trooper", "sword-axe") to 1), 2000, null, 0)).any { "1 Heretic Priest" in it.text })
    }

    @Test fun `a full legal warband at the printed prices`() {
        val list = listOf(
            key("heretic-priest", "blasphemous-staff", "pistol", "standard-armour") to (80 + 6 + 15),
            key("death-commando", "tartarus-claws", "silenced-pistol", "gas-grenade") to (90 + 15 + 15 + 10),
            key("chorister", "sacrificial-blade", "reinforced-armour") to (65 + 23 + 40),
            key("heretic-trooper", "bolt-action-rifle", "bayonet", "hellbound-soul-contract") to (30 + 10 + 2 + 5),
            key("heretic-trooper", "shotgun", "legionnaire-ranged") to (30 + 10 + 10),
            key("legion-wretched", "trench-club", "frag-grenade") to (25 + 3 + 7),
            key("anointed-heavy-infantry", "great-hammer-maul", "machine-gun") to (95 + 10 + 40),
            key("artillery-witch", "trench-knife") to (100 + 1),
            key("war-wolf") to 145,
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        assertEquals(2, glory(list[0].first))
        val r = Roster("t", list.associate { it.first to 1 }, 1200, null, 10)
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
    }

    @Test fun `Armoury prices and limits (p6)`() {
        assertEquals(3, glory(key("heretic-trooper", "anti-materiel-rifle-hl")) ); bad("limit 1", key("heretic-trooper", "anti-materiel-rifle-hl") to 2)
        assertEquals(2, glory(key("heretic-trooper", "automatic-rifle"))); bad("limit 2", key("heretic-trooper", "automatic-rifle") to 3)
        assertEquals(2, glory(key("heretic-trooper", "submachine-gun")))
        assertEquals(1, glory(key("heretic-trooper", "hellblade"))); assertEquals(30, price(key("heretic-trooper", "hellblade")))
        bad("limit 2", key("heretic-trooper", "hellblade") to 3)
        assertEquals(15, data.itemCost("Court", "hellblade"))
        ok(key("heretic-trooper", "tormentor-chain") to 2); bad("limit 2", key("heretic-trooper", "tormentor-chain") to 3)
        ok(key("heretic-trooper", "flamethrower") to 3); bad("limit 3", key("heretic-trooper", "flamethrower") to 4)
        bad("limit 2", key("heretic-trooper", "heavy-flamethrower") to 3)
        bad("limit 1", key("heretic-trooper", "machine-gun") to 2)
        bad("limit 2", key("chorister", "sacrificial-blade") to 1, key("heretic-priest", "sacrificial-blade") to 1, key("death-commando", "sacrificial-blade") to 1)
        bad("limit 3", key("heretic-trooper", "hellbound-soul-contract") to 4)
        bad("cannot take", key("chorister", "hellbound-soul-contract") to 1)
        bad("cannot take", key("heretic-trooper", "silenced-pistol") to 1)
        bad("cannot take", key("heretic-trooper", "blasphemous-staff") to 1)
        bad("cannot take", key("heretic-trooper", "reinforced-armour") to 1)
        bad("cannot take", key("chorister", "tartarus-claws") to 1)
        bad("not in the Heretic Legions", key("heretic-trooper", "automatic-pistol") to 1)
        assertTrue("NEGATE FIRE" in data.rule("infernal-brand").tags)
    }

    @Test fun `Heretic Legionnaires - +10, Ranged or Melee +1, no more than Troopers (p10)`() {
        val r = key("heretic-trooper", "legionnaire-ranged"); val m = key("heretic-trooper", "legionnaire-melee")
        assertEquals(1, data.model(r).ranged); assertEquals(1, data.model(m).melee); assertEquals(40, price(m))
        ok(r to 1, m to 1, key("heretic-trooper") to 2)
        bad("no more Legionnaires", r to 2, key("heretic-trooper") to 1)
        bad("either its Ranged or its Melee", key("heretic-trooper", "legionnaire-ranged", "legionnaire-melee") to 1, key("heretic-trooper") to 1)
    }

    @Test fun `Death Commando, Wretched, Anointed, Artillery Witch and War Wolf Battlekit (pp9-13)`() {
        bad("Silenced Pistols and Tormentor Chains", key("death-commando", "pistol") to 1)
        bad("Gas Grenades", key("death-commando", "frag-grenade") to 1)
        bad("at most 1", key("death-commando") to 2)
        bad("up to 10 ducats", key("legion-wretched", "sword-axe", "standard-armour") to 1)
        bad("at least 1 Weapon", key("legion-wretched") to 1)
        assertFalse("great-sword-axe" in allowed(key("legion-wretched", "trench-club")))
        val a = data.model(key("anointed-heavy-infantry"))
        assertTrue("reinforced-armour" in a.gear && "infernal-brand" in a.gear)
        bad("other Armour", key("anointed-heavy-infantry", "standard-armour") to 1)
        bad("at most 5", key("anointed-heavy-infantry") to 6)
        assertTrue("infernal-bomb" in data.model(key("artillery-witch")).weapons)
        bad("Ranged Weapons or Grenades", key("artillery-witch", "pistol") to 1)
        bad("1,000", key("artillery-witch") to 2, budget = 999)
        assertTrue(errs(key("artillery-witch") to 2, budget = 1000).none { "Artillery Witch" in it })
        val wolf = data.model(key("war-wolf")); assertTrue("chainsaw-mouth" in wolf.weapons && "shredding-claws" in wolf.weapons)
        bad("any other Battlekit", key("war-wolf", "standard-armour") to 1)
        assertTrue(allowed(key("war-wolf")).none { it != "chainsaw-mouth" && it != "shredding-claws" })
        // printed abilities are not upgrades
        assertFalse("unholy-hymns" in allowed(key("chorister")))
    }

    @Test fun `HERETIC Mercenaries - Goetic Warlock and Sin Eater (Mercenaries pp13-14)`() {
        ok("goetic-warlock-legions" to 1); ok("sin-eater-legions" to 1)
    }
}
