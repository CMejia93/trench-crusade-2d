package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Cult of the Black Grail Compendium V1.1 (pp.6-16): the faction, its Armoury and Battlekit, its seven entries and the Sin Eater. The book has no
 * sample lists: a full legal warband at the printed prices, and illegal warbands per Limit and restriction. Audit: docs/black-grail-audit-v1.1.md.
 */
class BlackGrailV11Test {
    private val data = GameData.loadBundled()
    private val F = "Black Grail"
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val lord = key("lord-of-tumours", "great-sword-axe")
    private fun errs(vararg m: Pair<String, Int>, lead: String? = lord, budget: Int = 2000) =
        Rosters.validate(data, Roster("t", (if (lead != null) mapOf(lead to 1) else emptyMap()) + mapOf(*m), budget, null, 30)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(vararg m: Pair<String, Int>, lead: String? = lord) = assertEquals(emptyList(), errs(*m, lead = lead))
    private fun bad(text: String, vararg m: Pair<String, Int>, lead: String? = lord, budget: Int = 2000) { val e = errs(*m, lead = lead, budget = budget); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun price(k: String) = data.totalCost(data.model(k))
    private fun glory(k: String) = data.gloryCost(data.model(k))
    private val knight = key("plague-knight", "standard-armour", "sword-axe")

    @Test fun `the faction is Fallen BLACK GRAIL with its entries at their printed prices (pp10-16)`() {
        assertTrue(WarbandRules.faction(F)!!.rules.isNotEmpty())
        val ids = listOf("lord-of-tumours", "plague-knight", "corpse-guard", "grail-thrall", "herald-of-beelzebub", "grail-hound", "amalgam")
        assertEquals(listOf(130, 60, 55, 25, 50, 55, 150), ids.map { price(key(it)) })
        assertEquals(listOf(1, 3, 3, null, 4, 3, 1), ids.map { data.models.getValue(it).max })
        for (id in ids) assertTrue("BLACK GRAIL" in data.models.getValue(id).keywords, id)
        assertTrue("gluttonous-arsenal" in data.models.getValue("amalgam").weapons && "gluttonous-arsenal-ranged" in data.models.getValue("amalgam").weapons)
        assertEquals(F, data.models.getValue("sin-eater-grail").faction)
    }

    @Test fun `a full legal warband at the printed prices`() {
        val list = listOf(
            key("lord-of-tumours", "beelzebubs-axe", "black-grail-shield", "grail-devotee", "grail-devotee-glory") to (130 + 30 + 20 + 15),
            key("plague-knight", "reinforced-armour", "plague-blade", "pistol", "knight-companion-melee") to (60 + 40 + 7 + 6 + 5),
            key("plague-knight", "standard-armour", "viscera-cannon", "knight-rotten-cross", "hellblade") to (60 + 15 + 50 + 5 + 15),
            key("corpse-guard", "putrid-shotgun", "compound-eyes-helmet", "grail-devotee") to (55 + 20 + 10 + 15),
            key("grail-thrall", "leech-grip") to (25 + 7),
            key("grail-thrall", "hellfly-host") to 25,
            key("herald-of-beelzebub", "infested-rifle", "compound-eyes-helmet", "maddening-buzzing") to (50 + 15 + 10 + 10),
            key("grail-hound", "infested-carcasses") to (55 + 5),
            key("amalgam", "bombardment-horde") to (150 + 20),
        )
        for ((k, p) in list) assertEquals(p, price(k), k)
        assertEquals(2, glory(list[0].first))
        assertEquals(emptyList(), Rosters.validate(data, Roster("t", list.associate { it.first to 1 }, 1500, null, 10)).filter { it.severity == Severity.ERROR }.map { it.text })
        val horde = data.model(list[8].first); assertEquals(1, horde.ranged); assertEquals(0, horde.melee)
        val fly = data.model(list[5].first); assertTrue("FLYING" in fly.keywords); assertFalse("undead-fortitude" in fly.abilities); assertEquals(6, fly.move)
    }

    @Test fun `the Order of the Fly - a Lord with up to 2 Plague Knights, or 1-3 Plague Knights (pp10-11)`() {
        ok(knight to 2)
        bad("up to 2 Plague Knights", knight to 3)
        ok(knight to 3, lead = null)
        bad("Lord of Tumours or 1-3 Plague Knights", key("corpse-guard") to 1, lead = null)
        bad("must have a suit of Armour", key("plague-knight", "sword-axe") to 1)
        bad("only one Plague Knight Rank", key("plague-knight", "standard-armour", "knight-companion-melee", "plague-almoner") to 1)
        bad("limit 1", key("plague-knight", "standard-armour", "knight-rotten-cross") to 2)
    }

    @Test fun `Knight of the Rotten Cross - 1 Weapon from the New Antioch or Heretic Legions Armoury (p11)`() {
        ok(key("plague-knight", "standard-armour", "knight-rotten-cross", "hellblade") to 1)
        bad("not in the Cult of the Black Grail", key("plague-knight", "standard-armour", "automatic-pistol") to 1)
        bad("only 1 Weapon", key("plague-knight", "standard-armour", "knight-rotten-cross", "automatic-pistol", "hellblade") to 1)
        bad("not in the Cult of the Black Grail", key("plague-knight", "standard-armour", "knight-rotten-cross", "medi-kit") to 1)
    }

    @Test fun `Armoury and Battlekit stipulations (pp7-9)`() {
        bad("limit 1", key("corpse-guard", "beelzebubs-axe") to 2)
        bad("limit 3", key("corpse-guard", "plague-blade") to 3, key("plague-knight", "standard-armour", "plague-blade") to 1)
        bad("limit 2", key("corpse-guard", "viscera-cannon") to 3)
        bad("limit 2", key("corpse-guard", "corruption-belcher") to 3)
        bad("limit 2", key("corpse-guard", "putrid-shotgun") to 3)
        bad("limit 3", key("corpse-guard", "compound-eyes-helmet") to 3, key("herald-of-beelzebub", "compound-eyes-helmet") to 1)
        bad("cannot take", key("herald-of-beelzebub", "black-grail-shield") to 1)
        bad("at most 2 models", key("corpse-guard", "grail-devotee") to 3)
        assertEquals(40, data.itemCost(F, "reinforced-armour"))
        assertEquals(2, glory(key("corpse-guard", "field-shrine")))
        bad("not in the Cult of the Black Grail", key("corpse-guard", "frag-grenade") to 1)
    }

    @Test fun `entry Battlekit sentences (pp13-16)`() {
        bad("cannot have any Battlekit", key("grail-thrall", "sword-axe") to 1)
        bad("cannot have any Battlekit", key("grail-hound", "combat-helmet") to 1)
        bad("cannot have any Battlekit", key("amalgam", "combat-helmet") to 1)
        bad("only Ranged Weapons and a Compound Eyes Helmet", key("herald-of-beelzebub", "sword-axe") to 1)
        bad("at most 1 Grail Strain", key("grail-thrall", "leech-grip", "tapeworm-throng") to 1, budget = 700)
        assertTrue(errs(key("grail-thrall", "leech-grip", "tapeworm-throng") to 1, budget = 1000).none { "Grail Strain" in it })
        bad("only Grail Thralls", key("corpse-guard", "leech-grip") to 1)
        bad("limit 1", key("herald-of-beelzebub", "maddening-buzzing") to 2)
    }

    @Test fun `the Sin Eater can be hired`() {
        ok(key("sin-eater-grail") to 1)
    }
}
