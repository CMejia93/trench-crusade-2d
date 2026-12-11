package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 700 ducats is the smallest warband value: a new warband has 700 ducats to spend (Rulebook p.42, "Starting a Warband"), the first
 * Threshold Value of the Warband Threshold Table is 700 (p.52), and 700 is the recommended one-off size (p.76).
 */
class MinimumBudgetTest {
    private val data = GameData.loadBundled()

    @Test fun `the app's warband values start at 700 ducats, Rulebook p42`() {
        assertEquals(700, Rosters.MIN_BUDGET)
        assertEquals(700, Rosters.BUDGETS.first())
        assertTrue(Rosters.BUDGETS.all { it >= Rosters.MIN_BUDGET }, Rosters.BUDGETS.toString())
        assertEquals(Rosters.BUDGETS.sorted(), Rosters.BUDGETS)
        assertTrue(1000 in Rosters.BUDGETS, "1,000 ducats stays offered (Threshold table p.52)")
        assertEquals(700, Roster("new", mapOf("praetor" to 1)).budget, "a new roster starts at 700")
    }

    @Test fun `a roster saved below 700 keeps its models and is read back at 700`() {
        val saved = """[{"name":"old 500","models":{"praetor":1,"yoke-fiend":3},"budget":500},{"name":"old 1000","models":{"praetor":1},"budget":1000}]"""
        val back = Rosters.fromJson(saved)
        assertEquals(listOf(700, 1000), back.map { it.budget })
        assertEquals(mapOf("praetor" to 1, "yoke-fiend" to 3), back[0].models)
        assertEquals(emptyList(), Rosters.validate(data, back[0]).filter { it.severity == Severity.ERROR }.map { it.text })
    }

    @Test fun `a Trench Companion export rated below 700 is imported at 700`() {
        val text = javaClass.getResource("/trench-companion-wrath.txt")!!.readText()
            .replace(Regex("\"ducat-rating\":\\s*700"), "\"ducat-rating\": 500")
        assertTrue("\"ducat-rating\": 500" in text)
        val r = assertNotNull(TrenchCompanion.import(data, text).roster)
        assertEquals(700, r.budget)
    }

    @Test fun `the third Trench Mole still needs the 1000 ducat threshold, New Antioch compendium`() {
        val moles = mapOf("lieutenant" to 1, "yeoman+trench-mole" to 3)
        fun moleErrors(budget: Int) = Rosters.validate(data, Roster("t", moles, budget)).map { it.text }.filter { "Trench Mole" in it }
        assertTrue(moleErrors(700).isNotEmpty(), "3 Moles at 700 must be refused")
        assertEquals(emptyList(), moleErrors(1000))
    }
}
