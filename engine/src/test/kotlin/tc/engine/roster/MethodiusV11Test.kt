package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Trench Pilgrims Compendium V1.1, Warband Variant War Pilgrimage of Saint Methodius (pp.15-17): Anchorite Armoury, Anchorite Cloister, Chaste Order,
 * Communicant Heresy, Mortal Sin, Treasure in Heaven, the variant's Ranged Weapons, Anchorite Ranged Weapons and Anchorite Battlekit. A legal warband at
 * the printed prices and one illegal warband per restriction. Audit: docs/trench-pilgrims-audit-v1.1.md, section "War Pilgrimage of Saint Methodius".
 */
class MethodiusV11Test {
    private val data = GameData.loadBundled()
    private val v = Variants.byId("methodius")!!
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val prophet = key("war-prophet", "sword-axe", "pistol")
    private fun errs(vararg m: Pair<String, Int>, variant: String? = "methodius", glory: Int = 20) =
        Rosters.validate(data, Roster("t", mapOf(prophet to 1, *m), 2000, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), errs(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>) { val e = errs(*m); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun allowed(key: String, vararg others: Pair<String, Int>) =
        Rosters.options(data, Roster("t", mapOf(prophet to 1, *others, key to 1), 2000, "methodius", 20), key).filter { it.allowed }.map { it.id }
    private fun cost(vararg m: Pair<String, Int>) = Rosters.cost(data, Roster("t", mapOf(prophet to 1, *m), 2000, "methodius", 20))
    private fun glory(vararg m: Pair<String, Int>) = Rosters.gloryCost(data, Roster("t", mapOf(prophet to 1, *m), 2000, "methodius", 20))
    private val nun = key("stigmatic-nun", "standard-armour")

    @Test fun `the variant and its rules (p15)`() {
        assertEquals("Trench Pilgrims", v.faction)
        val names = WarbandRules.variant("methodius")!!.rules.map { it.name }
        assertTrue(listOf("Anchorite Armoury", "Anchorite Cloister", "Chaste Order", "Communicant Heresy", "Followers of Saint Methodius", "Mortal Sin", "Treasure in Heaven").all { it in names }, "$names")
    }

    @Test fun `a legal warband at the printed prices (pp15-17)`() {
        val shrine = key("anchorite-shrine", "trench-mortar", "sacred-geometry", "gas-filters")
        val shrine2 = key("anchorite-shrine", "anchorite-punt-gun", "piston-legs")
        val mg = key("trench-pilgrim", "machine-gun")
        val ar = key("trench-pilgrim", "automatic-rifle")
        val smg = key("trench-pilgrim", "submachine-gun")
        ok(shrine to 1, shrine2 to 1, mg to 2, ar to 1, smg to 1, nun to 3)
        val base = cost()
        // Anchorite Shrine 140 + Trench Mortar 40 + Sacred Geometry 10 + Gas Filters 5; 140 + Punt Gun 10 + Piston Legs 10
        assertEquals(195, cost(shrine to 1) - base)
        assertEquals(160, cost(shrine2 to 1) - base)
        // Machine Gun 50, Automatic Rifle 40, Submachine Gun 30 on a 30-ducat Trench Pilgrim, no Glory (p.16)
        assertEquals(80, cost(mg to 1) - base); assertEquals(70, cost(ar to 1) - base); assertEquals(60, cost(smg to 1) - base)
        assertEquals(glory(), glory(mg to 2, smg to 1))
        // Stigmatic Nun 60 + Standard Armour 15
        assertEquals(75, cost(nun to 1) - base)
    }

    @Test fun `the base Trench Pilgrims still pay Glory for a Machine Gun`() {
        val mg = key("trench-pilgrim", "machine-gun")
        val r = Roster("t", mapOf(prophet to 1, mg to 1), 2000, null, 20)
        assertEquals(2 + Rosters.gloryCost(data, Roster("t", mapOf(prophet to 1), 2000, null, 20)), Rosters.gloryCost(data, r))
        assertTrue(Rosters.validate(data, Roster("t", mapOf(prophet to 1, key("trench-pilgrim", "automatic-rifle") to 1), 2000, null, 20)).any { "Armoury" in it.text })
    }

    @Test fun `Ranged Weapon limits (p16)`() {
        bad("limit 2", key("trench-pilgrim", "machine-gun") to 3)
        bad("limit 1", key("trench-pilgrim", "automatic-rifle") to 2)
        bad("limit 1", key("trench-pilgrim", "submachine-gun") to 2)
    }

    @Test fun `Anchorite Cloister - up to 2 Anchorite Shrines (p15)`() {
        ok(key("anchorite-shrine") to 2)
        bad("at most 2", key("anchorite-shrine") to 3)
        assertTrue(Rosters.validate(data, Roster("t", mapOf(prophet to 1, key("anchorite-shrine") to 2), 2000, null, 20)).any { it.severity == Severity.ERROR })
    }

    @Test fun `Anchorite Armoury - Ranged +0 and a ranged weapon in place of the Catherine Wheel (pp15-16)`() {
        val bare = data.model(Variants.granted(v, key("anchorite-shrine")))
        assertEquals(0, bare.ranged)
        assertEquals(null, data.model(key("anchorite-shrine")).ranged)
        val armed = data.model(Variants.granted(v, key("anchorite-shrine", "autocannon")))
        assertTrue("autocannon" in armed.weapons); assertFalse("catherine-wheel" in armed.weapons); assertTrue("bonebreaker-mace" in armed.weapons)
        assertEquals(1, data.weapon("autocannon").hands)
        val geo = data.model(Variants.granted(v, key("anchorite-shrine", "sacred-geometry")))
        assertEquals(1, geo.ranged)
        val opts = allowed(key("anchorite-shrine"))
        assertTrue(listOf("anchorite-anti-materiel-rifle", "autocannon", "gas-censer", "anchorite-heavy-flamethrower", "anchorite-punt-gun", "trench-mortar").all { it in opts }, "$opts")
        assertFalse("machine-gun" in opts); assertFalse("standard-armour" in opts)
        bad("only one Anchorite Ranged Weapon", key("anchorite-shrine", "autocannon", "trench-mortar") to 1)
        // Anchorite weapons are for the Shrine only, and only in this variant
        bad("cannot take", key("trench-pilgrim", "autocannon") to 1)
        assertTrue(Rosters.validate(data, Roster("t", mapOf(prophet to 1, key("anchorite-shrine", "autocannon") to 1), 2000, null, 20)).any { it.severity == Severity.ERROR })
    }

    @Test fun `Anchorite Battlekit - up to 2 per Shrine, Limits (pp16-17)`() {
        ok(key("anchorite-shrine", "grand-anchorite", "wrathful-cherub-face") to 1)
        bad("up to 2", key("anchorite-shrine", "gas-filters", "holy-diesel-engine", "piston-legs") to 1)
        bad("limit 1", key("anchorite-shrine", "grand-anchorite") to 2)
        bad("limit 1", key("anchorite-shrine", "hallowed-anchorite") to 2)
        bad("limit 1", key("anchorite-shrine", "sacred-geometry") to 2)
        bad("cannot take", key("war-prophet", "gas-filters") to 1)
        assertEquals(listOf(20, 10, 15, 10, 5, 10, 10), listOf("wrathful-cherub-face", "piston-legs", "grand-anchorite", "hallowed-anchorite", "gas-filters", "holy-diesel-engine", "sacred-geometry").map { data.itemCost("Trench Pilgrims", it) })
        assertTrue("NEGATE GAS" in data.rule("gas-filters").tags)
    }

    @Test fun `Chaste Order - Nuns must have Standard Armour, at most 3 (p15)`() {
        bad("must have Standard Armour", key("stigmatic-nun") to 1)
        bad("at most 3", nun to 4)
        assertTrue(errs(key("stigmatic-nun") to 4, variant = null).none { "Standard Armour" in it })
    }

    @Test fun `Communicant Heresy - no Communicants, Ammo Monks or Anti-Tank Hunters (p15)`() {
        for (id in listOf("communicant", "ammo-monk-pilgrims", "communicant-anti-tank-hunter-pilgrims")) bad("not allowed", key(id) to 1)
    }

    @Test fun `Mortal Sin - no Martyrdom Device, no Broken on the Wheel (p15)`() {
        bad("Martyrdom Device", key("ecclesiastic-prisoner", "martyrdom-device") to 1)
        assertFalse("martyrdom-device" in allowed(key("ecclesiastic-prisoner")))
        assertFalse("broken-on-the-wheel" in data.model(Variants.granted(v, key("anchorite-shrine"))).abilities)
    }

    @Test fun `Treasure in Heaven - no Martyr Penitents (p15)`() {
        bad("not allowed", key("trench-pilgrim", "martyr-penitent") to 1)
        val tp = data.model(Variants.granted(v, key("trench-pilgrim")))
        assertFalse("resurrection" in tp.abilities)
    }
}
