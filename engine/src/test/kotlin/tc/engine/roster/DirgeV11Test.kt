package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Cult of the Black Grail V1.1 warband variant Dirge of the Lost Hegemon (pp.17-18). Audit: docs/black-grail-audit-v1.1.md. */
class DirgeV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val exec = key("executor", "standard-armour", "sword-axe")
    private fun errs(vararg m: Pair<String, Int>, lead: String? = exec) =
        Rosters.validate(data, Roster("t", (if (lead != null) mapOf(lead to 1) else emptyMap()) + mapOf(*m), 2000, "dirge", 30)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), errs(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>, lead: String? = exec) { val e = errs(*m, lead = lead); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun price(k: String) = data.totalCost(data.model(k))

    @Test fun `a legal Dirge warband at the printed prices (pp17-18)`() {
        val list = listOf(
            key("executor", "reinforced-armour", "sword-axe", "urn-of-bitter-ashes", "executor-companion-ranged") to (80 + 40 + 4 + 40 + 5),
            key("plague-knight", "standard-armour", "plague-blade", "broken-crown") to (60 + 15 + 7 + 20),
            key("bereaved", "bolt-action-rifle", "gas-grenade", "standard-armour") to (35 + 10 + 10 + 15),
            key("bereaved", "viscera-cannon", "hellfly-host") to (35 + 50),
            key("grail-hound") to 55,
            key("herald-of-beelzebub", "putrid-shotgun") to (50 + 20),
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        assertEquals(emptyList(), Rosters.validate(data, Roster("t", list.associate { it.first to 1 }, 1000, "dirge", 0)).filter { it.severity == Severity.ERROR }.map { it.text })
        val e = data.model(list[0].first); assertEquals(2, e.ranged); assertTrue("LEADER" in e.keywords && "TOUGH" in e.keywords)
        assertEquals(0, data.model(key("bereaved")).ranged)
    }

    @Test fun `The Executor and The Fallen - 1 Executor, 0-2 Plague Knights, no Lord, Amalgam or Thralls (p17)`() {
        bad("needs exactly 1 Executor", key("plague-knight", "standard-armour") to 1, lead = null)
        bad("at most 2", key("plague-knight", "standard-armour") to 3)
        ok(key("plague-knight", "standard-armour") to 2)
        for (id in listOf("lord-of-tumours", "amalgam", "grail-thrall")) bad("not allowed", key(id) to 1)
        bad("must have a suit of Armour", lead = key("executor", "sword-axe"))
    }

    @Test fun `The Bereaved - Ranged Weapons, Grenades and some kit, only Hellfly Host (p17)`() {
        bad("only Ranged Weapons, Grenades", key("bereaved", "sword-axe") to 1)
        bad("only Ranged Weapons, Grenades", key("bereaved", "combat-helmet") to 1)
        bad("only Grail Strain a Bereaved", key("bereaved", "leech-grip") to 1)
        ok(key("bereaved", "shotgun", "trench-shield", "standard-armour") to 1)
    }

    @Test fun `Dishonoured, Last Blessing, The Lost and the Battlekit (pp17-18)`() {
        bad("Beelzebub", key("plague-knight", "standard-armour", "beelzebubs-axe") to 1)
        bad("Black Grail Shield", key("plague-knight", "standard-armour", "black-grail-shield") to 1)
        ok(key("bereaved", "putrid-shotgun") to 3)
        bad("limit 3", key("bereaved", "putrid-shotgun") to 4)
        bad("limit 3", key("bereaved", "viscera-cannon") to 4)
        bad("at most 2", key("grail-hound") to 3)
        bad("at most 2", key("herald-of-beelzebub") to 3)
        bad("cannot take", key("bereaved", "urn-of-bitter-ashes") to 1)
        bad("limit 1", key("plague-knight", "standard-armour", "broken-crown") to 2)
    }
}
