package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * BUILDER-16 T1 (docs/plans/2026-12-12-warband-templates-and-faction-names.md, section E): every template loads, is legal for its category and spends
 * its budget. Categories: 700 with no Glory, 800 with 6 Glory (Rulebook p.76), 900 flexible at 30 ducats a Glory (p.62); Threshold Values p.52.
 */
class TemplatesTest {
    private val data = TestShared.data
    private val all = Templates.all(data)

    @Test fun `every template loads with unique ids and names and a known faction, category and style`() {
        assertTrue(all.size >= 12, "${all.size}")
        assertEquals(all.size, all.map { it.id }.toSet().size, "ids")
        assertEquals(all.size, all.map { it.name }.toSet().size, "names")
        assertEquals(all.map { it.id }.sorted(), all.map { it.id }, "kept sorted by id")
        for (t in all) {
            assertTrue(t.faction in WarbandRules.factionKeys, "${t.id}: ${t.faction}")
            assertTrue(t.category in Templates.CATEGORIES, t.id)
            assertTrue(t.style == "elite" || t.style == "horde", t.id)
            assertTrue(if (t.category == 900) t.swap in -5..5 else t.swap == 0, t.id)
            assertTrue(t.variant == null || Variants.byId(t.variant) != null, "${t.id}: ${t.variant}")
            assertTrue(t.note.isNotBlank() && t.source.isNotBlank(), t.id)
            for (k in t.models.keys) assertEquals(t.faction, data.model(k).faction.takeIf { "MERCENARY" !in data.model(k).keywords } ?: t.faction, "${t.id}: $k")
        }
    }

    @Test fun `every template is legal and spends at least 98 percent of its ducats and its Glory`() {
        for (t in all) {
            val r = t.roster()
            val errors = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }
            assertEquals(emptyList(), errors, t.id)
            val budget = r.budget + (Variants.byId(t.variant)?.budgetAdjust ?: 0)
            val cost = Rosters.cost(data, r)
            assertTrue(cost <= budget && cost * 100 >= budget * 98, "${t.id}: $cost of $budget ducats")
            val glory = r.glory + (Variants.byId(t.variant)?.gloryBonus ?: 0)
            val spent = Rosters.gloryCost(data, r)
            assertTrue(spent <= glory && spent >= glory - 1, "${t.id}: $spent of $glory Glory")
            if (t.category == 700) assertEquals(0, t.glory, t.id)
        }
    }

    @Test fun `a template's warband carries its category's ducats and Glory`() {
        val t = all.first()
        assertEquals(Templates.PREFIX + t.name, t.roster().name)
        assertEquals(t, Templates.named(data, t.roster().name))
        assertEquals(1020 to 4, t.copy(category = 900, swap = 4).let { it.ducats to it.glory }, "900 flex: 1,020 ducats and 4 Glory")
        assertEquals(750 to 13, t.copy(category = 900, swap = -5).let { it.ducats to it.glory })
        assertEquals(800 to 6, t.copy(category = 800).let { it.ducats to it.glory })
        assertTrue(900 in Rosters.BUDGETS, "the 900 game size is offered")
    }

    @Test fun `the printed sample lists keep their printed totals`() {
        fun cost(id: String) = Rosters.cost(data, all.first { it.id == id }.roster())
        assertEquals(698, cost("na-prussia-700-elite-oblique"), "Free State of Prussia, Oblique Order")
        assertEquals(692, cost("na-prussia-700-elite-blitz"), "698 printed, less the Feldkaplan's Pistol that breaks the hands limit (Rulebook p.33)")
        for (id in listOf("procession-700-elite-gods-chosen", "procession-700-elite-purge", "naval-700-elite-beachhead", "naval-700-elite-assassination"))
            assertEquals(700, cost(id), id)
    }
}
