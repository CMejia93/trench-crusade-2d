package tc.engine.campaign

import tc.engine.campaign.Quartermaster.Act
import tc.engine.data.BookRefs
import tc.engine.data.ItemInfo
import tc.engine.roster.CampaignRules
import tc.engine.roster.Loadout
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.roster.Variants
import tc.engine.sim.TestShared
import kotlin.test.*

/** RULES-37: the Glory Items of the campaign tables (Rulebook pp.65-66) that the one-off Armouries do not sell. */
class GloryTablesTest {
    private val data = TestShared.data

    /** One row of a table: its price in Glory, its Limit, and who may have it (E: ELITE models, L: the LEADER, T: the Lord of Tumours). */
    private class Row(val id: String, val glory: Int, val limit: Int, val who: String = "")
    private val pilgrim = listOf(Row("armoured-sanctum", 7, 1), Row("donkeys-jawbone", 4, 1, "E"), Row("holy-grenade", 2, 3), Row("horn-of-joshua", 9, 1), Row("rocket-propelled-grenade", 2, 1),
        Row("trenchant-galero", 3, 1, "E"), Row("writ-of-absolution", 3, 1, "L"))
    private val heretic = listOf(Row("armour-of-cobar", 8, 1, "E"), Row("battlefield-title", 5, 1, "E"), Row("demonic-aura-grenade", 3, 1), Row("executioners-axe", 6, 1), Row("knighthood", 4, 1, "E"),
        Row("rocket-propelled-grenade", 2, 1), Row("sniper-scope", 2, 2), Row("mark-of-cain", 4, 1, "E"))
    private val grail = listOf(Row("armour-of-the-fly", 8, 1, "E"), Row("battlefield-title", 5, 1, "E"), Row("beelzebubs-embrace", 12, 1, "E"), Row("blessings-of-beelzebub", 9, 1, "T"),
        Row("cup-of-filth", 4, 1), Row("locust-spitter", 6, 1), Row("knighthood", 4, 1, "E"), Row("rocket-propelled-grenade", 2, 1))
    private val tables = mapOf("Trench Pilgrims" to pilgrim, "Procession" to pilgrim, "Heretic Legions" to heretic, "Heretic Naval Raiders" to heretic, "Black Grail" to grail)
    private fun tagsOf(id: String) = data.weapons[id]?.tags ?: data.rules.getValue(id).tags

    @Test fun `each table's items have the printed price, Limit and stipulation - Rulebook pp65-66`() {
        for ((faction, rows) in tables) {
            val listed = (data.weapons.values.map { it.id to it.tags } + data.rules.values.map { it.id to it.tags }).filter { "CAMPAIGN:${Rosters.factionTag(faction)}" in it.second }.map { it.first }
            assertEquals(rows.map { it.id }.sorted(), listed.sorted(), faction)
            for (r in rows) {
                assertEquals(r.glory, data.itemGlory(faction, r.id), r.id); assertEquals(0, data.itemCost(faction, r.id))
                assertEquals(r.limit, Loadout.limitOf(data, faction, r.id, null, true), "$faction ${r.id}")
                val models = data.models.values.filter { it.faction == faction && !Rosters.fullyFixed(it) && it.id !in Rosters.KIT_ENTRIES && Variants.all.none { v -> it.id in v.own } && "MERCENARY" !in it.keywords }
                for (m in models) {
                    val key = Rosters.bareKey(data, m.id); val o = Rosters.options(data, Roster("t", mapOf(key to 1), 100000, null, 1000), key, CampaignRules()).firstOrNull { it.id == r.id }
                    val may = when (r.who) { "E" -> "ELITE" in m.keywords; "L" -> "LEADER" in m.keywords; "T" -> m.id == "lord-of-tumours"; else -> true }
                    if (m.ranged == null && data.weapons[r.id]?.let { it.kind == tc.engine.data.WeaponKind.RANGED && "GRENADE" !in it.tags } == true) assertTrue(o?.allowed != true, "$faction: ${m.id} cannot shoot ${r.id}")
                    if (!may) assertTrue(o?.allowed != true, "$faction: ${m.id} may not have ${r.id}")
                }
                assertTrue(models.any { m -> val key = Rosters.bareKey(data, m.id); Rosters.options(data, Roster("t", mapOf(key to 1), 100000, null, 1000), key, CampaignRules()).any { it.id == r.id && it.allowed } }, "$faction: nobody can carry ${r.id}")
            }
        }
    }

    @Test fun `no one-off warband is offered a campaign item nor may carry it - Rulebook pp65-66`() {
        for ((faction, rows) in tables) for (m in data.models.values.filter { it.faction == faction && !Rosters.fullyFixed(it) && it.id !in Rosters.KIT_ENTRIES }) for (v in listOf(null) + Variants.forFaction(faction).map { it.id }) {
            val key = Rosters.bareKey(data, m.id); val r = Roster("t", mapOf(key to 1), 100000, v, 1000)
            val ids = Rosters.options(data, r, key).filter { it.allowed }.map { it.id }.toSet()
            for (row in rows) if (Rosters.campaignOnly(tagsOf(row.id))) assertFalse(row.id in ids, "${m.id} $v ${row.id}")
        }
        val leader = Rosters.bareKey(data, "war-prophet") + "+writ-of-absolution"
        assertTrue(Rosters.validate(data, Roster("t", mapOf(leader to 1), 700, null, 10)).any { "Writ of Absolution" in it.text })
    }

    @Test fun `the Quartermaster sells them to a warband with the discovery - Rulebook p64`() {
        val band = campaignWarband(data, Templates.all(data).first { it.category == 700 && it.faction == "Trench Pilgrims" && it.variant == null }.roster()).copy(glory = 20, perks = List(4) { "glory-12" })
        val stock = Quartermaster.stock(data, band)
        for (r in pilgrim) assertTrue(r.id in stock, r.id)
        fun buy(w: CampaignWarband, id: String) = Quartermaster.run(data, Quartermaster.Desk(w, 2), Act.Buy(id))
        val two = buy(buy(band, "holy-grenade").desk!!.band, "holy-grenade").desk!!.band
        assertEquals(16, two.glory)
        val horn = buy(band, "horn-of-joshua").let { assertNotNull(it.desk, it.why).band }
        assertNotNull(buy(horn.copy(glory = 20), "horn-of-joshua").why, "Limit 1")
    }

    @Test fun `each has its card in both languages and its page`() {
        for (r in tables.values.flatten().distinctBy { it.id }) {
            assertNotNull(ItemInfo.text(r.id), r.id); assertTrue(ItemInfo.rows(data, r.id).isNotEmpty())
            assertNotNull(BookRefs.item(r.id), r.id)
        }
    }
}
