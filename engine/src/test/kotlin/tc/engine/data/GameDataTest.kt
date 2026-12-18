package tc.engine.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GameDataTest {
    private val data = GameData.loadBundled()

    @Test
    fun `bundled data is rules version 1_1 with the Sultanate and Court models`() {
        assertEquals("1.1", data.rulesVersion)
        assertEquals(25, data.models.values.count { it.faction == "Sultanate" })   // the Sipahi and the Mamluk Faris Mercenary have one entry per loadout (Mercenaries p.12)
        assertEquals(13, data.models.values.count { it.faction == "Court" })
    }

    @Test
    fun `computed costs match the totals in the pilot roster`() {
        val expected = mapOf(
            "yuzbasi" to 155, "jabirean-alchemist" to 115, "janissary" to 137, "lion-of-jabir" to 75,
            "brazen-bull" to 220, "sultanate-sapper" to 63, "azeb-skirmisher" to 35, "azeb-flamer" to 56,
        )
        for ((id, cost) in expected) assertEquals(cost, data.totalCost(data.model(id)), id)
    }

    @Test
    fun `unknown references are rejected with every problem listed`() {
        val models = """{"rulesVersion":"1.1","items":[{"id":"x","name":"X","faction":"f","role":"r","baseMm":25,"move":6,
            "melee":0,"baseCost":10,"weapons":["nope","jezzail"],"gear":["ghost"]}]}"""
        val weapons = """{"rulesVersion":"1.1","items":[{"id":"jezzail","name":"J","kind":"RANGED"}]}"""
        val rules = """{"rulesVersion":"1.1","items":[]}"""
        val e = assertFailsWith<DataError> { GameData.fromJson(models, weapons, rules) }
        assertEquals(3, e.problems.size, e.message)
        assertTrue(e.problems.any { "unknown weapon 'nope'" in it })
        assertTrue(e.problems.any { "unknown rule 'ghost'" in it })
        assertTrue(e.problems.any { "no Ranged stat" in it })
    }

    @Test
    fun `mismatched rules versions are rejected`() {
        val e = assertFailsWith<DataError> {
            GameData.fromJson(
                """{"rulesVersion":"1.0","items":[]}""", """{"rulesVersion":"1.1","items":[]}""", """{"rulesVersion":"1.1","items":[]}""",
            )
        }
        assertTrue(e.problems.single().contains("rulesVersion"))
    }

    @Test
    fun `ammunition must be bound to a legal ranged weapon`() {
        fun load(ammoOn: String) = GameData.fromJson(
            """{"rulesVersion":"1.1","items":[{"id":"m","name":"M","faction":"f","role":"r","baseMm":25,"move":6,"ranged":0,"melee":0,
                "baseCost":0,"weapons":["gun","club","bad"],"gear":["ammo"]$ammoOn}]}""",
            """{"rulesVersion":"1.1","items":[{"id":"gun","name":"G","kind":"RANGED"},{"id":"bad","name":"B","kind":"RANGED"},{"id":"club","name":"C","kind":"MELEE"}]}""",
            """{"rulesVersion":"1.1","items":[{"id":"ammo","name":"A","tags":["AMMUNITION"],"onlyWeapons":["gun"]}]}""",
        )
        load(""","ammoOn":{"ammo":"gun"}""")
        assertTrue(assertFailsWith<DataError> { load("") }.problems.single().contains("no ammoOn binding"))
        assertTrue(assertFailsWith<DataError> { load(""","ammoOn":{"ammo":"club"}""") }.problems.any { "non-ranged" in it })
        assertTrue(assertFailsWith<DataError> { load(""","ammoOn":{"ammo":"bad"}""") }.problems.any { "cannot be used" in it })
    }

    /** BUILD-19: the data reads are recorded only for the test map (-Dtc.testmap.data=true); everywhere else the maps are the plain ones. */
    @Test
    fun `without the test map the data maps are the plain maps and nothing is recorded`() {
        org.junit.jupiter.api.Assumptions.assumeFalse(DataReads.enabled, "the test map records on purpose")
        DataReads.drain()
        assertTrue(data.models is LinkedHashMap && data.weapons is LinkedHashMap && data.rules is LinkedHashMap)
        data.model("hell-knight"); data.weapon(data.weapons.keys.first()); data.models.values.count()
        DataReads.read("models.json", "x"); DataReads.readAll("rules.json")
        assertEquals(emptyList(), DataReads.drain())
    }

    /** BUILD-19: what the test map's recording view keeps: a lookup (found or not) records its id, a walk records the whole file. */
    @Test
    fun `the recording view records lookups by id and walks as the whole file`() {
        // in the test map its drain() would throw away this class's own reads (DumpPerClass drains after the class)
        org.junit.jupiter.api.Assumptions.assumeFalse(DataReads.enabled, "the test map records this class's reads")
        DataReads.drain()
        val m = DataReads.RecordingMap("weapons.json", mapOf("a" to 1, "b" to 2))
        assertEquals(1, m["a"]); assertTrue("zz" !in m)
        assertEquals(listOf("weapons.json\ta", "weapons.json\tzz"), DataReads.drain())
        assertEquals(2, m.values.size)
        assertEquals(listOf("weapons.json\t*"), DataReads.drain())
    }
}
