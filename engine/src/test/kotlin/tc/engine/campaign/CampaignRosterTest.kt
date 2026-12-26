package tc.engine.campaign

import tc.engine.sim.TestShared
import tc.engine.roster.CampaignRules
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Templates
import tc.engine.roster.Variants
import kotlin.test.*

/** BUILD-1 C1: a warband as the campaign keeps it, and the save. */
class CampaignRosterTest {
    private val data = TestShared.data

    @Test fun `every template goes to a campaign warband and back at the same cost`() {
        for (t in Templates.all(data)) {
            val r = t.roster()
            val w = campaignWarband(data, r)
            val v = Variants.byId(r.variant)
            // Cold Steel takes half of a Mercenary's INNATE Melee Weapon off, which cost nothing: the one template with one is off by that
            val cold = v?.coldSteel == true && r.models.keys.any { "MERCENARY" in data.model(it).keywords }
            if (!cold) assertEquals(Rosters.cost(data, r), w.models.sumOf { it.value } + w.arsenal.sumOf { it.paidDucats }, t.id)
            assertEquals(Rosters.gloryCost(data, r), w.models.sumOf { it.valueGlory } + w.arsenal.sumOf { it.paidGlory }, t.id)
            assertEquals(emptyList(), w.models.filter { m -> m.paidDucats < 0 || m.kit.any { it.paidDucats < 0 } }, t.id)
            // a Field Hospital goes to the Arsenal, where no model of the match has it
            val stored = w.arsenal.any { it.id in data.rules && "ARSENAL" in data.rule(it.id).tags }
            fun shape(ids: List<String>) = ids.map { k -> data.model(k).let { d -> listOf(d.id, d.weapons.sorted(), d.gear.sorted(), d.abilities.sorted(), d.keywords.sorted(), d.kitSource) } }
            if (!stored) assertEquals(shape(r.modelIds(data)), shape(w.toWarband(data).modelIds), t.id)
            if (!cold && !stored) assertEquals(Rosters.modelCosts(data, r), w.toWarband(data).costs, t.id)
            assertEquals(emptyList(), w.problems(data, t.ducats).map { it.text }, t.id)
            assertEquals(r.budget + (v?.budgetAdjust ?: 0) - Rosters.cost(data, r), w.strongbox, t.id)
        }
    }

    private fun yuzbasi(n: Int = 3) = campaignWarband(data, Roster("t", mapOf(Rosters.bareKey(data, "yuzbasi") to 1, Rosters.bareKey(data, "janissary") to n), 700))

    @Test fun `a promoted Troop is ELITE in the match - Rulebook p55`() {
        val w = yuzbasi()
        val j = w.models.first { it.base == "janissary" }
        assertFalse(j.isElite(data, null))
        val up = w.copy(models = w.models.map { if (it.id == j.id) it.copy(promoted = true) else it })
        assertTrue(up.models.first { it.id == j.id }.isElite(data, null))
        assertEquals(1, up.toWarband(data).modelIds.count { "promoted" in it.split('+') })
        assertEquals(emptyList(), up.problems(data).map { it.text })
    }

    @Test fun `a promotion breaks no warband rule in any faction - Rulebook p55`() {
        for (t in Templates.all(data).filter { it.category == 700 }) {
            val w = campaignWarband(data, t.roster())
            val m = w.models.firstOrNull { !it.isElite(data, w.variant) && "unseen-advance" !in it.key(data) } ?: continue
            val up = w.copy(models = w.models.map { if (it.id == m.id) it.copy(promoted = true) else it })
            assertEquals(emptyList(), up.problems(data).map { it.text }.filter { "ELITE" !in it }, t.id + " " + m.base)
        }
    }

    @Test fun `a leader lost in the campaign need not be replaced but there is never a second - Rulebook p44`() {
        fun errs(r: Roster, c: CampaignRules?) = Rosters.validate(data, r, c).filter { it.severity == Severity.ERROR }.map { it.text }
        for (t in Templates.all(data).filter { it.category == 700 && it.variant == null }) {
            val r = t.roster()
            val lead = r.models.keys.firstOrNull { "LEADER" in data.model(it).keywords } ?: continue
            assertEquals(emptyList(), errs(r.copy(models = r.models - lead), CampaignRules()), t.id)
        }
        val two = Roster("t", mapOf(Rosters.bareKey(data, "yuzbasi") to 2), 700)
        assertTrue(errs(two, CampaignRules()).isNotEmpty())
        assertTrue(errs(Roster("t", mapOf(Rosters.bareKey(data, "janissary") to 1), 700), null).isNotEmpty())
    }

    @Test fun `a campaign warband may cost more than the Threshold and its limits can be raised - Rulebook pp47, 52, 57`() {
        fun errs(r: Roster, c: CampaignRules?) = Rosters.validate(data, r, c).filter { it.severity == Severity.ERROR }.map { it.text }
        val many = Roster("t", mapOf(Rosters.bareKey(data, "yuzbasi") to 1, Rosters.bareKey(data, "janissary") to 20), 700)
        assertTrue(errs(many, null).isNotEmpty())
        val max = data.models.getValue("janissary").max
        if (max == null) assertEquals(emptyList(), errs(many, CampaignRules()))
        val limited = data.models.values.first { it.faction == "Sultanate" && it.max != null && "ELITE" !in it.keywords && "MERCENARY" !in it.keywords && it.baseMm < 50 && Variants.all.none { v -> it.id in v.own } }
        val over = Roster("t", mapOf(Rosters.bareKey(data, "yuzbasi") to 1, Rosters.bareKey(data, limited.id) to limited.max!! + 1), 700)
        assertEquals(1, errs(over, CampaignRules()).size, limited.id)
        assertEquals(emptyList(), errs(over, CampaignRules(moreTroops = true)))
    }

    @Test fun `a warband starts with 700 ducats, what is left in the Strongbox and no bought Glory - Rulebook p42`() {
        val r = Roster("t", mapOf(Rosters.bareKey(data, "yuzbasi") to 1), 700)
        assertEquals(700 - Rosters.cost(data, r), campaignWarband(data, r).strongbox)
        assertTrue(startProblems(data, Templates.all(data).first { it.category == 900 && it.ducats > 700 && it.variant == null }.roster()).isNotEmpty())
        assertEquals(emptyList(), startProblems(data, r))
    }

    @Test fun `a campaign saved and opened again is the same and rolls the same dice`() {
        val w = yuzbasi()
        var c = Campaign("c1", 42L, players = listOf(CampaignPlayer("Me", true, w, cvp = 15), CampaignPlayer("AI", false, w)), length = 6)
        val rng = Campaigns.rng(c); repeat(5) { rng.d6() }
        c = c.copy(rolls = rng.drawn)
        val back = Campaigns.fromJson(Campaigns.toJson(c))
        assertEquals(c, back)
        assertEquals(List(10) { rng.d6() }, Campaigns.rng(back!!).let { r -> List(10) { r.d6() } })
        assertNull(Campaigns.fromJson("nonsense"))
        assertNull(Campaigns.fromJson(Campaigns.toJson(c).replace("\"version\":1", "\"version\":99")))
    }

    @Test fun `the Threshold table is the book's - Rulebook p52`() {
        assertEquals(listOf(700, 1200, 1800), listOf(1, 6, 12).map { Threshold.value(it) })
        assertEquals(listOf(10, 15, 22), listOf(1, 6, 12).map { Threshold.fieldStrength(it) })
    }
}
