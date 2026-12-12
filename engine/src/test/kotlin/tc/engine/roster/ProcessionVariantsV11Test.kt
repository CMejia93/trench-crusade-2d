package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Procession of the Sacred Affliction Compendium V1.1, Warband Variants: The Knights of Saint Lazarus (p.41) and Procession of the Blessed Flock (p.44).
 * A legal warband at the printed prices and one illegal warband per restriction. Audit: docs/procession-audit-v1.1.md.
 */
class ProcessionVariantsV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val prophet = key("lazarist-prophet", "sword-axe", "pistol")
    private fun errs(v: String, vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("t", mapOf(prophet to 1, *m), 2000, v, 20)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun cost(v: String, vararg m: Pair<String, Int>) = Rosters.cost(data, Roster("t", mapOf(prophet to 1, *m), 2000, v, 20))
    private fun bad(v: String, text: String, vararg m: Pair<String, Int>) { val e = errs(v, *m); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun allowed(v: String, k: String, vararg others: Pair<String, Int>) =
        Rosters.options(data, Roster("t", mapOf(prophet to 1, *others, k to 1), 2000, v, 20), k).filter { it.allowed }.map { it.id }

    // ---- The Knights of Saint Lazarus (p.41)
    private val knight = key("leper-knight", "great-sword-axe", "standard-armour")
    private val nun = key("procession-stigmatic-nun", "sword-axe")

    @Test fun `Knights of Saint Lazarus - a legal warband at the printed prices (p41)`() {
        assertEquals(emptyList(), errs("lazarus", knight to 3, nun to 6, key("leper-pilgrim", "automatic-pistol") to 2))
        val base = cost("lazarus")
        // Leper-Knight 50 + Great Sword 7 (Blessed Armoury) + Standard Armour 15
        assertEquals(72, cost("lazarus", knight to 1) - base)
        // Automatic Pistol 15 (Blessed Armoury)
        assertEquals(45, cost("lazarus", key("leper-pilgrim", "automatic-pistol") to 1) - base)
        val k = data.model(knight)
        assertEquals(2, k.melee); assertTrue("knightly-code" in k.abilities); assertFalse("whip-of-god" in k.abilities)
        assertEquals("Leper-Knight", k.name)
        assertTrue("zealot-strength-castigator" in allowed("lazarus", knight, nun to 1))
    }

    @Test fun `Knightly Order - 1-3 Leper-Knights in Armour (p41)`() {
        bad("lazarus", "Leper-Knight", nun to 1)
        bad("lazarus", "at most 3", knight to 4, nun to 1)
        bad("lazarus", "suit of Armour", key("leper-knight", "sword-axe") to 1, nun to 1)
        assertTrue(Rosters.validate(data, Roster("t", mapOf(prophet to 1, knight to 1), 2000, null, 20)).any { it.severity == Severity.ERROR && "variant" in it.text })
    }

    @Test fun `Sacred Code - 1-6 Nuns, no Communicants or Castigators (p41)`() {
        bad("lazarus", "Stigmatic Nun", knight to 1)
        bad("lazarus", "at most 6", knight to 1, nun to 7)
        bad("lazarus", "not allowed", knight to 1, nun to 1, key("lazarist-communicant") to 1)
        bad("lazarus", "not allowed", knight to 1, nun to 1, key("lazarist-castigator") to 1)
    }

    @Test fun `Blessed Armoury - no Ranged Weapon over 15 ducats or costing Glory (p41)`() {
        for (w in listOf("flamethrower", "punt-gun", "sniper-rifle", "submachine-gun")) bad("lazarus", "not allowed", knight to 1, nun to 1, key("leper-pilgrim", w) to 1)
        val opts = allowed("lazarus", key("leper-pilgrim"), knight to 1, nun to 1)
        assertTrue("shotgun" in opts && "semi-automatic-rifle" in opts && "automatic-pistol" in opts); assertFalse("flamethrower" in opts)
    }

    // ---- Procession of the Blessed Flock (p.44)
    private val cast = key("lazarist-castigator", "sword-axe")
    private val comm = key("lazarist-communicant", "great-hammer-maul")

    @Test fun `Blessed Flock - a legal warband at the printed prices (p44)`() {
        assertEquals(emptyList(), errs("flock", cast to 3, comm to 6, key("procession-ecclesiastic-prisoner", "musket", "ragged-vestments") to 2, nun to 2))
        val base = cost("flock")
        assertEquals(100 + 10, cost("flock", comm to 1) - base)
        // Prisoner 20 + Musket 5 + Ragged Vestments 10; Ranged -1 DICE at no cost
        assertEquals(35, cost("flock", key("procession-ecclesiastic-prisoner", "musket", "ragged-vestments") to 1) - base)
        val v = Variants.byId("flock")
        assertEquals(-1, data.model(Variants.granted(v, key("procession-ecclesiastic-prisoner"))).ranged)
        assertFalse("ELITE" in data.model(Variants.granted(v, comm)).keywords)
        assertTrue("ELITE" in data.model(comm).keywords)
    }

    @Test fun `Shepherds and Lambs - 1-3 Castigators, 1-6 Communicants, 1 Castigator per 2 (p44)`() {
        bad("flock", "Lazarist Castigator", comm to 1)
        bad("flock", "Lazarist Communicant", cast to 1)
        bad("flock", "need 2 Lazarist Castigators", cast to 1, comm to 3)
        assertEquals(emptyList(), errs("flock", cast to 2, comm to 4))
        bad("flock", "at most 6", cast to 3, comm to 7)
        // Communicants lose ELITE: no ELITE-only kit
        bad("flock", "cannot take", cast to 1, key("lazarist-communicant", "bells-of-warding") to 1)
    }

    @Test fun `Dishevelled Procession and Scavenged Armoury (p44)`() {
        bad("flock", "at most 2", cast to 1, comm to 1, nun to 3)
        bad("flock", "not allowed", cast to 1, comm to 1, key("leper-pilgrim") to 1)
        bad("flock", "not allowed", cast to 1, comm to 1, key("procession-anchorite-shrine") to 1)
        for (w in listOf("automatic-pistol", "semi-automatic-rifle", "sniper-rifle", "submachine-gun", "incendiary-grenade")) bad("flock", "not allowed", cast to 1, comm to 1, key("procession-stigmatic-nun", w) to 1)
        bad("flock", "not allowed", key("lazarist-castigator", "reinforced-armour") to 1, comm to 1)
    }

    @Test fun `Flagellant Flock - Prisoners buy six items, nothing else (p44)`() {
        val opts = allowed("flock", key("procession-ecclesiastic-prisoner"), cast to 1, comm to 1)
        assertTrue(listOf("musket", "blunderbuss", "warcross", "flail-scourge", "ragged-vestments", "trench-shield", "martyrdom-device").all { it in opts }, "$opts")
        assertFalse("sword-axe" in opts)
        bad("flock", "Martyrdom Device and a Minenhelm", cast to 1, comm to 1, key("procession-ecclesiastic-prisoner", "sword-axe") to 1)
        assertTrue(Rosters.validate(data, Roster("t", mapOf(prophet to 1, key("procession-ecclesiastic-prisoner", "musket") to 1), 2000, null, 20)).any { "Martyrdom Device and a Minenhelm" in it.text })
    }
}
