package tc.engine.rules

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Quickstart guide's tables come from the engine's own thresholds; these pin them to the printed Quickstart Rules (v1.1, pp.2-3). */
class QuickstartTest {
    @Test fun successTableMatchesTheQuickstart() {
        val t = Quickstart.successTable()
        assertEquals(listOf("2-6", "7-11", "12+"), t.rows.map { it[0] })
        assertEquals(listOf("Failure", "Success"), t.rows.take(2).map { it[1] })
        assertTrue(t.rows[2][1].startsWith("Critical Success"))
    }

    @Test fun injuryTableMatchesTheQuickstart() {
        val t = Quickstart.injuryTable()
        assertEquals(listOf("1 or less", "2-6", "7-8", "9+"), t.rows.map { it[0] })
        assertTrue(t.rows[1][1].startsWith("Minor Hit"))
        assertTrue(t.rows[2][1].startsWith("Down"))
        assertTrue(t.rows[3][1].startsWith("Out of Action"))
    }

    @Test fun sectionsAreWellFormed() {
        val s = Quickstart.sections
        assertEquals(s.size, s.map { it.id }.toSet().size, "section ids are unique")
        assertEquals(listOf("overview", "turn", "actions", "rolls", "ranged", "melee", "injury", "markers", "down", "morale", "principles"), s.map { it.id })
        s.forEach { sec ->
            assertTrue(sec.title.isNotBlank() && sec.blocks.isNotEmpty(), sec.id)
            sec.blocks.forEach { b ->
                when (b) {
                    is GuideBlock.Para -> assertTrue(b.text.isNotBlank())
                    is GuideBlock.InApp -> assertTrue(b.text.isNotBlank())
                    is GuideBlock.Bullets -> assertTrue(b.items.isNotEmpty() && b.items.all { it.isNotBlank() })
                    is GuideBlock.Table -> assertTrue(b.rows.all { it.size == b.header.size })
                }
            }
        }
    }

    @Test fun markerRulesStateTheRulebookNumbers() {
        val text = Quickstart.sections.first { it.id == "markers" }.blocks.filterIsInstance<GuideBlock.Para>().joinToString(" ") { it.text }
        assertTrue("at most 6" in text, "6-marker cap")
        val blood = text.substringBefore("Bloodbath.")
        assertTrue("+1 INJURY DICE" in blood && "-1 INJURY DICE" !in blood, "spent Blood Markers add +1 INJURY DICE (the booklet's -1 is a typo)")
        assertTrue("6 of its Blood Markers (only 3 if it is Down)" in text, "Bloodbath cost")
    }
}
