package tc.engine.sim

import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-113 (`docs/plans/2026-12-18-app-110-menus-and-lobby.md`): the match setup's scenario brief is built from what the engine plays, in both languages. */
class ScenarioBriefTest {
    @Test fun everyScenarioHasItsLinesInBothLanguagesWithNoMissingText() {
        for (lang in Lang.entries) Tr.with(lang) {
            Tr.resetMisses()
            for (s in Scenario.all) {
                val lines = ScenarioBrief.lines(s)
                assertTrue(lines.size >= 2, "${s.id} in $lang: $lines")
                assertTrue(lines.none { '{' in it || it.startsWith("scenario.") }, "${s.id} in $lang: $lines")
            }
            assertEquals(emptySet(), Tr.misses.toSet(), "missing $lang text")
        }
    }

    @Test fun theLinesFollowTheScenarioFields() = Tr.with(Lang.EN) {
        // Scenario I: 4 Turns, Morale, objectives at 2 VP each per Turn, five deeds at 1 VP
        val one = ScenarioBrief.lines(Scenario.I)
        assertEquals(listOf("4 Turns", "Morale Checks as usual"), one.take(2))
        assertTrue(one.any { it.startsWith("${Scenario.I.objectives.size} objectives: 2 VP") }, "$one")
        assertTrue(one.any { it.startsWith("Glorious Deeds:") && "Sniper 1 VP" in it }, "$one")
        // Scenario XII: 5 Turns, no Morale, VP for ducats taken Out of Action, no deeds
        val xii = ScenarioBrief.lines(Scenario.XII)
        assertEquals("5 Turns", xii[0])
        assertTrue(xii.any { it.startsWith("No Morale Checks") } && xii.any { it.startsWith("1 VP per 10 ducats") } && xii.none { "Deeds" in it }, "$xii")
        // Fields of Glory: deeds only, Trench Raider worth 3
        assertTrue(ScenarioBrief.lines(Scenario.IX).any { "Trench Raider 3 VP" in it })
        // the prototype skirmish counts ducats taken, no VP
        assertTrue(ScenarioBrief.lines(Scenario.SKIRMISH).any { it.startsWith("No Victory Points") })
    }

    @Test fun spanishReadsItsOwnWords() = Tr.with(Lang.ES) {
        assertTrue(ScenarioBrief.lines(Scenario.XII).any { it.startsWith("Sin chequeos de moral") })
        assertTrue(ScenarioBrief.lines(Scenario.I).any { "Sniper 1 PV" in it })
    }
}
