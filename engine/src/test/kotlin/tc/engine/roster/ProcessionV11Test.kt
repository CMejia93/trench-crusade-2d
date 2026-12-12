package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Procession of the Sacred Affliction Compendium V1.1 (pp.11-38, sample lists pp.45-52): the faction, its Armoury and Battlekit, its seven entries, the
 * PILGRIM Mercenaries, and both sample lists entered model by model at their printed prices (700 each). Audit: docs/procession-audit-v1.1.md.
 */
class ProcessionV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun errs(m: Map<String, Int>, glory: Int = 20) = Rosters.validate(data, Roster("t", m, 2000, null, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private val prophet = key("lazarist-prophet", "sword-axe", "pistol")
    private fun with(vararg m: Pair<String, Int>) = errs(mapOf(prophet to 1, *m))
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), with(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>) { val e = with(*m); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun price(k: String) = data.totalCost(data.model(k))
    private fun allowed(k: String) = Rosters.options(data, Roster("t", mapOf(prophet to 1, k to 1), 2000, null, 20), k).filter { it.allowed }.map { it.id }

    @Test fun `the faction is Faithful PILGRIM with its own entries (p11)`() {
        val f = WarbandRules.faction("Procession")!!
        assertTrue(f.rules.any { it.name == "Punishing Millstones" })
        val ids = data.models.values.filter { it.faction == "Procession" && "MERCENARY" !in it.keywords && Variants.all.none { v -> it.id in v.own } }.map { it.id }.toSet()
        assertEquals(setOf("lazarist-prophet", "lazarist-communicant", "lazarist-castigator", "leper-pilgrim", "procession-stigmatic-nun", "procession-ecclesiastic-prisoner", "procession-anchorite-shrine"), ids)
        assertEquals(listOf(90, 100, 50, 30, 60, 20, 140), listOf("lazarist-prophet", "lazarist-communicant", "lazarist-castigator", "leper-pilgrim", "procession-stigmatic-nun", "procession-ecclesiastic-prisoner", "procession-anchorite-shrine").map { price(key(it)) })
        assertTrue(errs(mapOf(key("leper-pilgrim") to 1)).any { "1 Lazarist Prophet" in it })
    }

    @Test fun `sample list God's Chosen Proclamation - 700 (pp47-49)`() {
        val list = listOf(
            key("lazarist-prophet", "shotgun", "flail-scourge", "sword-axe", "holy-icon-armour") to 139,
            key("lazarist-castigator", "punt-gun", "flail-scourge", "trench-club", "standard-armour", "gas-mask", "zealot-strength-castigator") to 103,
            key("leper-pilgrim", "flail-scourge", "holy-icon-shield", "blessed-millstone", "wrath-of-god") to 75,
            key("leper-pilgrim", "flamethrower", "bayonet") to 62,
            key("leper-pilgrim", "sword-axe", "molotov-cocktail", "gas-mask", "musical-instrument") to 59,
            key("leper-pilgrim", "sword-axe", "trench-shield", "gas-mask") to 49,
            key("leper-pilgrim", "shotgun", "great-flail-scourge", "standard-armour", "zealot-strength") to 75,
            key("procession-stigmatic-nun", "sword-axe", "dup:sword-axe", "warcross", "standard-armour", "medi-kit") to 93,
            key("procession-ecclesiastic-prisoner", "martyrdom-device") to 45,
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        val r = Roster("t", list.associate { it.first to 1 }, 700, null, 0)
        assertEquals(700, Rosters.cost(data, r))
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
    }

    @Test fun `sample list Purge it with Fire Proclamation - 700 (pp50-52)`() {
        val list = listOf(
            key("lazarist-prophet", "semi-automatic-rifle", "anti-tank-hammer", "molotov-cocktail", "standard-armour") to 160,
            key("lazarist-castigator", "great-sword-axe", "trench-club", "molotov-cocktail", "standard-armour", "zealot-strength-castigator") to 90,
            key("leper-pilgrim", "sword-axe", "molotov-cocktail", "trench-shield", "wrath-of-god") to 64,
            key("leper-pilgrim", "flamethrower", "bayonet") to 62,
            key("leper-pilgrim", "sword-axe", "molotov-cocktail", "musical-instrument") to 54,
            key("leper-pilgrim", "flamethrower", "trench-club") to 63,
            key("leper-pilgrim", "shotgun", "great-sword-axe", "molotov-cocktail", "zealot-strength") to 62,
            key("procession-stigmatic-nun", "anti-tank-hammer", "warcross") to 100,
            key("procession-ecclesiastic-prisoner", "martyrdom-device") to 45,
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        val r = Roster("t", list.associate { it.first to 1 }, 700, null, 0)
        assertEquals(700, Rosters.cost(data, r))
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
    }

    @Test fun `Armoury prices and limits that differ from the Trench Pilgrims (pp12-14)`() {
        assertEquals(20, data.itemCost("Procession", "holy-icon-shield")); assertEquals(0, data.itemGlory("Procession", "holy-icon-shield"))
        assertEquals(2, data.itemGlory("Trench Pilgrims", "holy-icon-shield"))
        assertEquals(2, data.itemGlory("Procession", "sniper-rifle")); assertEquals(2, data.itemGlory("Procession", "submachine-gun"))
        assertEquals(20, data.itemCost("Procession", "martyrdom-pills"))
        bad("not in the Procession", key("leper-pilgrim", "machine-gun") to 1)
        bad("not in the Procession", key("leper-pilgrim", "iron-capirote") to 1)
        bad("limit 1", key("leper-pilgrim", "punt-gun") to 2)
        ok(key("leper-pilgrim", "great-flail-scourge") to 3); bad("limit 3", key("leper-pilgrim", "great-flail-scourge") to 4)
        ok(key("leper-pilgrim", "automatic-pistol") to 2); bad("limit 2", key("leper-pilgrim", "automatic-pistol") to 3)
        ok(key("leper-pilgrim", "anti-tank-hammer") to 1)
        bad("cannot take", key("leper-pilgrim", "reinforced-armour") to 1)
        ok(key("lazarist-castigator", "reinforced-armour") to 1)
        bad("cannot take", key("leper-pilgrim", "bells-of-warding") to 1)
        ok(key("lazarist-castigator", "bells-of-warding") to 1)
        bad("cannot take", key("lazarist-castigator", "blessed-millstone") to 1)
        bad("limit 2", key("leper-pilgrim", "blessed-millstone") to 3)
        bad("limit 2", key("leper-pilgrim", "penitents-phylactery") to 3)
        assertEquals(5, data.model(key("leper-pilgrim", "blessed-millstone")).move)
        // the Bayonet Lug on a Flamethrower is the Procession's own (p.12)
        bad("Bayonet Lug", key("leper-pilgrim", "pistol", "bayonet") to 1)
        assertTrue(Rosters.validate(data, Roster("t", mapOf(key("war-prophet") to 1, key("trench-pilgrim", "flamethrower", "bayonet") to 1), 2000, null, 20)).any { "Bayonet Lug" in it.text })
    }

    @Test fun `Wrath of God - 15, up to 1, no Ranged Weapons or Armour, 32mm (p11)`() {
        val w = key("leper-pilgrim", "sword-axe", "wrath-of-god")
        assertEquals(49, price(w)); assertEquals(32, data.model(w).baseMm); assertTrue("NEGATE FEAR" in data.model(w).keywords)
        bad("limit 1", w to 2)
        bad("Ranged Weapons", key("leper-pilgrim", "pistol", "wrath-of-god") to 1)
        bad("Armour", key("leper-pilgrim", "standard-armour", "wrath-of-god") to 1)
        bad("cannot take", key("procession-stigmatic-nun", "wrath-of-god") to 1)
        ok(key("lazarist-castigator", "wrath-of-god") to 1)
    }

    @Test fun `Zealot Strength up to 3 models and the Martyr Penitent (p30)`() {
        ok(key("leper-pilgrim", "zealot-strength") to 3)
        bad("limit 3", key("leper-pilgrim", "zealot-strength") to 4)
        assertEquals(32, data.model(key("leper-pilgrim", "zealot-strength")).baseMm)
        assertEquals(45, price(key("leper-pilgrim", "martyr-penitent")))
    }

    @Test fun `Lazarist Communicant - Cross or Helm, no Martyrdom Pills (pp24-25)`() {
        val c = data.model(key("lazarist-communicant"))
        assertTrue("iron-capirote" in c.gear && "gas-mask" in c.gear)
        assertEquals(100, price(key("lazarist-communicant")))
        bad("Martyrdom Pills", key("lazarist-communicant", "martyrdom-pills") to 1)
        assertFalse("iron-capirote" in allowed(key("leper-pilgrim")))
        bad("at most 1", key("lazarist-communicant") to 2)
    }

    @Test fun `Nuns, Prisoners and the Anchorite Shrine keep their entries (pp32-38)`() {
        bad("Automatic Pistols and Pistols", key("procession-stigmatic-nun", "shotgun") to 1)
        bad("at most 4", key("procession-stigmatic-nun") to 5)
        bad("Martyrdom Device and a Minenhelm", key("procession-ecclesiastic-prisoner", "sword-axe") to 1)
        bad("limit 4", key("procession-ecclesiastic-prisoner", "martyrdom-device") to 5)
        bad("any other Battlekit", key("procession-anchorite-shrine", "gas-mask") to 1)
        bad("at most 1", key("procession-anchorite-shrine") to 2)
    }

    @Test fun `the PILGRIM Mercenaries can be hired (Mercenaries p5)`() {
        ok("witchburner-procession" to 1)
        assertEquals(6, data.models.values.count { it.faction == "Procession" && "MERCENARY" in it.keywords })
    }
}
