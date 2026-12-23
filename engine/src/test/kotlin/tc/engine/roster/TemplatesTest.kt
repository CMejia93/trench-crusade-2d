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

    @Test fun `no generated template strips a model of its only Melee Weapon`() {
        // Rulebook p.21: "In order to make a Melee Attack, a model must have a Melee Weapon". The printed sample lists and the hand-made rabble (Arquebus Wretched) keep theirs as written.
        val bad = all.filter { it.source == "built" && it.id != "court-700-horde-rabble" }.flatMap { t -> t.models.keys.filter { strippedOfMelee(data, it) }.map { "${t.id}: $it" } }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test fun `no generated template has a model without any weapon`() {
        // Entries such as the Leper-Knight or the Stigmatic Nun start bare: without a bought weapon they can neither shoot nor fight (Rulebook p.21).
        val bad = all.filter { it.source == "built" }.flatMap { t -> t.models.keys.filter { weaponless(data, it, t.variant) }.map { "${t.id}: $it" } }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    /** BUILDER-25: a gun's hit roll takes the RANGED DICE of the model that fires it (Rulebook p.21), so a gun belongs to the best shot that may carry it. */
    @Test fun `no template gives a gun to a poor shot while a better one goes without`() {
        val bad = all.flatMap { t -> misplacedGuns(data, t.roster()).map { "${t.id}: $it" } }
        assertTrue(bad.isEmpty(), "${bad.size} guns\n" + bad.joinToString("\n"))
    }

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
        val bad = ArrayList<String>()
        for (t in all) {
            val r = t.roster()
            val errors = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }
            if (errors.isNotEmpty()) bad += "${t.id}: $errors"
            val budget = r.budget + (Variants.byId(t.variant)?.budgetAdjust ?: 0)
            val cost = Rosters.cost(data, r)
            if (!(cost <= budget && cost * 100 >= budget * 98)) bad += "${t.id}: $cost of $budget ducats"
            val glory = r.glory + (Variants.byId(t.variant)?.gloryBonus ?: 0)
            val spent = Rosters.gloryCost(data, r)
            if (!(spent <= glory && spent >= glory - 1)) bad += "${t.id}: $spent of $glory Glory"
            if (t.category == 700) assertEquals(0, t.glory, t.id)
        }
        assertEquals(emptyList(), bad)
    }

    /** Every subfaction (each faction's standard list and each variant, 32 in all) has an elite and a horde template at 700, 800 and 900 (plan decision 4). */
    @Test fun `every subfaction has an elite and a horde template in every category`() {
        val subs = WarbandRules.factionKeys.map { it to null as String? } + Variants.all.map { it.faction to it.id }
        assertEquals(32, subs.size)
        val missing = subs.flatMap { (f, v) -> Templates.CATEGORIES.flatMap { c -> listOf("elite", "horde").map { s -> Triple(c, s, Unit) }.filter { (c2, s2) -> all.none { it.faction == f && it.variant == v && it.category == c2 && it.style == s2 } }.map { "$f/${v ?: "-"} ${it.first} ${it.second}" } } }
        assertEquals(emptyList(), missing)
    }

    /** Only "not simulated" warnings, named in the note (plan B1); a warband with no LEADER entry to take (Envy has no Praetor or Sorcerer, Court p.28) may warn so. */
    @Test fun `every template warns only about rules the simulator does not apply`() {
        val failures = ArrayList<String>()
        for (t in all) {
            val v = Variants.byId(t.variant)
            val noLeader = !Rosters.leaderEntryAvailable(data, t.faction, v)
            val warns = Rosters.validate(data, t.roster()).filter { it.severity == Severity.WARNING }.map { it.text }
            val bad = warns.filterNot { "not simulated" in it || "not fully simulated" in it || "no effect in the simulator" in it || (noLeader && it.startsWith("No LEADER")) }
            if (bad.isNotEmpty()) failures += "${t.id}: $bad"
            if (warns.any { "not simulated" in it || "no effect in the simulator" in it } && t.source == "built" && "Not simulated" !in t.note) failures += "${t.id}: the note does not name what is not simulated: $warns"
        }
        assertEquals(emptyList(), failures)
    }

    /** SIM-25: "added to the Armoury as a gun battery" (Sultanate p.21); within the Limit of 2 it shares with a carried cannon (p.19). */
    @Test fun `the Iron Wall templates bring a gun battery`() {
        val wall = all.filter { it.variant == "ironwall" }
        assertEquals(6, wall.size)
        for (t in wall) {
            val n = if (t.category == 700 && t.style == "horde") 0 else 1     // two bodies are worth more to the smallest horde
            assertEquals(n, t.roster().armoury["grand-cannon"] ?: 0, t.id); assertEquals(n, Rosters.warband(data, t.roster(), "A").batteries, t.id)
        }
        assertTrue(all.filter { it.variant != "ironwall" }.all { it.roster().armoury.isEmpty() })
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
