package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tc.engine.roster.Roster

/** APP-115 (docs/plans/2026-12-18-app-110-menus-and-lobby.md): the Builder home groups and sorts the saved warbands. */
class BuilderListTest {
    private fun wb(name: String) = Roster(name = name, models = emptyMap(), budget = 700)
    private val faction = mapOf("Ash" to "Sultanate", "bone" to "Court", "Crow" to "Sultanate", "Dust" to null, "Elm" to "Court")
    private val cost = mapOf("Ash" to 500, "bone" to 700, "Crow" to 500, "Dust" to 100, "Elm" to 650)
    private val saved = listOf("Crow", "Dust", "Elm", "bone", "Ash").map(::wb)

    private fun group(s: WbSort) = groupWarbands(saved, s, { faction[it.name] }, { cost.getValue(it.name) })

    @Test fun factionGroupsAreSortedWithTheUnknownLastAndWarbandsByName() {
        val g = group(WbSort.FACTION)
        assertEquals(listOf("Court", "Sultanate", null), g.map { it.faction })
        assertEquals(listOf("bone", "Elm"), g[0].items.map { it.name })
        assertEquals(listOf("Ash", "Crow"), g[1].items.map { it.name })
        assertEquals(listOf("Dust"), g[2].items.map { it.name })
    }

    @Test fun nameSortIsOneBlockIgnoringCase() {
        val g = group(WbSort.NAME)
        assertEquals(1, g.size); assertNull(g[0].faction)
        assertEquals(listOf("Ash", "bone", "Crow", "Dust", "Elm"), g[0].items.map { it.name })
    }

    @Test fun costSortIsCheapestFirstThenByName() {
        assertEquals(listOf("Dust", "Ash", "Crow", "Elm", "bone"), group(WbSort.COST).single().items.map { it.name })
    }

    @Test fun headersFollowTheShownFactionName() {
        val g = groupWarbands(saved, WbSort.FACTION, { faction[it.name] }, { 0 }) { if (it == "Court") "Zzz" else it }
        assertEquals(listOf("Sultanate", "Court", null), g.map { it.faction })
    }

    @Test fun emptyListGivesNoGroupsWhenGroupedAndRowsSplitByColumns() {
        assertEquals(0, groupWarbands(emptyList(), WbSort.FACTION, { null }, { 0 }).size)
        assertEquals(listOf(listOf(1, 2), listOf(3)), rowsOf(listOf(1, 2, 3), 2))
        assertEquals(listOf(listOf(1), listOf(2)), rowsOf(listOf(1, 2), 0))
    }
}
