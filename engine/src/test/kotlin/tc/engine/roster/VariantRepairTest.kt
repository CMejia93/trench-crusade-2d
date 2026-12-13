package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * BUILDER-7: changing a warband's variant is repaired by the engine (`Rosters.repairForVariant`), and the Builder shows what it removes.
 * Free State of Prussia has no Trench Cleric and no Martyrdom Pills (Prussia Armoury Table and entries, see the Prussia audit doc).
 */
class VariantRepairTest {
    private val data = TestShared.data
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun noNever(r: Roster) {
        for (k in r.models.keys) {
            val o = Rosters.options(data, r, k)
            val carriedNever = o.filter { it.has && it.kind == Block.NEVER }
            assertTrue(carriedNever.isEmpty(), "$k carries $carriedNever")
        }
    }

    @Test fun `New Antioch to Prussia drops the Trench Cleric and the Martyrdom Pills and keeps the Shock Troopers`() {
        val pills = Rosters.withKit(data, key("yeoman"), "martyrdom-pills")
        val r = Roster("na", mapOf(key("lieutenant") to 1, key("trench-cleric") to 1, pills to 2, key("shock-trooper") to 2), 700)
        val rep = Rosters.repairForVariant(data, r, "prussia")
        assertEquals("prussia", rep.roster.variant)
        assertEquals(listOf(key("trench-cleric")), rep.dropped)
        assertEquals(listOf(pills to "martyrdom-pills"), rep.removed)
        assertEquals(2, rep.roster.models.filterKeys { it.substringBefore('+') == "shock-trooper" }.values.sum())
        assertEquals(2, rep.roster.models.filterKeys { it.substringBefore('+') == "yeoman" }.values.sum(), "the Yeomen stay, without the pills")
        assertTrue(rep.roster.models.keys.none { "martyrdom-pills" in it })
        noNever(rep.roster)
    }

    @Test fun `Prussia back to New Antioch keeps legal kit and a removal`() {
        val r = Roster("p", mapOf(key("lieutenant") to 1, key("shock-trooper") to 2), 700, "prussia")
        val rep = Rosters.repairForVariant(data, r, null)
        assertTrue(rep.removed.isEmpty(), rep.removed.toString())
        assertTrue(rep.dropped.isEmpty())
        assertEquals(3, rep.roster.size)
        val noPistol = Roster("p", mapOf("lieutenant+~pistol" to 1), 700, "prussia")
        assertEquals(setOf("lieutenant+~pistol"), Rosters.repairForVariant(data, noPistol, "eire").roster.models.keys, "a ~x removal survives")
    }

    @Test fun `a new max drops the copies listed last`() {
        // Éire Rangers: at most 2 Trench Clerics
        val r = Roster("na", mapOf(key("lieutenant") to 1, key("trench-cleric") to 3), 700)
        val rep = Rosters.repairForVariant(data, r, "eire")
        assertEquals(1, rep.dropped.size)
        assertEquals(2, rep.roster.models[key("trench-cleric")])
    }

    @Test fun `a preset with another variant's item does not fit`() {
        val sloth = data.weapons.values.first { "VARIANT-ITEM:sloth" in it.tags && "ARMOURY:TP" !in it.tags }.id
        val preset = Rosters.withKit(data, key("hell-knight"), sloth).takeIf { sloth in it } ?: (key("hell-knight") + "+" + sloth)
        assertFalse(Rosters.presetFits(data, "envy", preset))
        assertTrue(Rosters.presetFits(data, "sloth", preset))
        assertTrue(Rosters.presetFits(data, "prussia", key("lieutenant")))
        assertFalse(Rosters.presetFits(data, "prussia", key("trench-cleric")), "an entry the variant forbids")
    }
}
