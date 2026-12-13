package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * BUILDER-7: the Builder greys out kit a model could take but cannot right now (Block.NOW, with the reason) and hides kit it can never take here
 * (Block.NEVER). The Bayonet needs a gun with a Bayonet Lug (Rulebook pp.36, 43): a Janissary with a Jezzail (no lug) can buy it once it has a Musket or Shotgun.
 */
class KitOptionKindTest {
    private val data = TestShared.data
    private fun opts(variant: String?, key: String, others: Map<String, Int> = emptyMap()) =
        Rosters.options(data, Roster("t", others + (key to (others[key] ?: 0) + 1), 100000, variant, 1000), key)

    @Test fun `a Bayonet without a lugged gun is blocked for now with the Bayonet Lug reason`() {
        val o = opts(null, "janissary+~siege-jezzail+~great-sword-axe+jezzail").single { it.id == "bayonet" }
        assertFalse(o.allowed)
        assertEquals(Block.NOW, o.kind)
        assertTrue(o.reason!!.contains("Bayonet Lug", ignoreCase = true), o.reason)
    }

    @Test fun `a second two-handed gun is blocked for now by the model's kit`() {
        val o = opts(null, "janissary+~siege-jezzail+~great-sword-axe+musket").single { it.id == "jezzail" }
        assertEquals(Block.NOW, o.kind)
    }

    @Test fun `another faction's piece and another variant's piece are never offered`() {
        val yeoman = Rosters.bareKey(data, "yeoman")
        assertEquals(Block.NEVER, opts(null, yeoman).single { it.id == "jezzail" }.kind, "a Sultanate gun on a New Antioch Yeoman")
        val knight = Rosters.bareKey(data, "hell-knight")
        val sloth = opts("envy", knight).filter { o -> !o.allowed && (data.weapons[o.id]?.tags ?: data.rules[o.id]?.tags).orEmpty().contains("VARIANT-ITEM:sloth") }
        assertTrue(sloth.isNotEmpty())
        assertTrue(sloth.all { it.kind == Block.NEVER }, sloth.toString())
    }

    @Test fun `a Limit reached in the warband is blocked for now`() {
        // Free State of Prussia: Machine Gun Limit 1 (Prussia Armoury Table)
        val mg = Rosters.withKit(data, Rosters.bareKey(data, "shock-trooper"), "machine-gun")
        val other = Rosters.bareKey(data, "shock-trooper")
        val o = opts("prussia", other, mapOf(mg to 1)).single { it.id == "machine-gun" }
        assertFalse(o.allowed)
        assertEquals(Block.NOW, o.kind, o.reason)
    }

    @Test fun `allowed and carried kit has no block`() {
        assertTrue(opts(null, Rosters.bareKey(data, "yeoman")).filter { it.allowed }.all { it.kind == null })
    }
}
