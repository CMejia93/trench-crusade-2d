package tc.engine.sim

import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-113 (`docs/plans/2026-12-18-app-110-menus-and-lobby.md`): the match setup's scenario brief is built from what the engine plays, in both languages; SCENARIOS-4: the deed rows. */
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
        // Scenario I: 4 Turns, Morale, objectives at 2 VP each per Turn, four deeds at 1 VP (Rulebook p.79: no Sniper in V1.1)
        val one = ScenarioBrief.lines(Scenario.I)
        assertEquals(listOf("4 Turns", "Morale Checks as usual"), one.take(2))
        assertTrue(one.any { it.startsWith("${Scenario.I.objectives.size} objectives: 2 VP") }, "$one")
        assertTrue(one.any { it.startsWith("Glorious Deeds:") && "Bloodletting 1 VP" in it && "Sniper" !in it }, "$one")
        // Scenario XII: 5 Turns, no Morale, VP for ducats taken Out of Action, no deeds
        val xii = ScenarioBrief.lines(Scenario.XII)
        assertEquals("5 Turns", xii[0])
        assertTrue(xii.any { it.startsWith("No Morale Checks") } && xii.any { it.startsWith("1 VP per 10 ducats") } && xii.none { "Deeds" in it }, "$xii")
        // Fields of Glory: deeds only, Trench Raider worth 3
        assertTrue(ScenarioBrief.lines(Scenario.IX).any { "Trench Raider 3 VP" in it })
        // Elimination (SCENARIOS-4): kill points as XII, deeds at 5 VP, said to be the app's own
        val elim = ScenarioBrief.lines(Scenario.SKIRMISH)
        assertTrue(elim.any { it.startsWith("1 VP per 10 ducats") } && elim.any { "Sharpshooter 5 VP" in it } && elim.any { "this app's own" in it }, "$elim")
    }

    @Test fun spanishReadsItsOwnWords() = Tr.with(Lang.ES) {
        assertTrue(ScenarioBrief.lines(Scenario.XII).any { it.startsWith("Sin chequeos de moral") })
        assertTrue(ScenarioBrief.lines(Scenario.I).any { "Derramamiento de sangre 1 PV" in it && "Bloodletting" !in it })
        assertTrue(ScenarioBrief.lines(Scenario.IX).any { "Asaltante de trincheras 3 PV" in it })
        assertEquals("Sin hazañas gloriosas en este escenario: victoria o muerte (Rulebook p.98)", ScenarioBrief.noDeedsLine(Scenario.XII))
    }

    /** SCENARIOS-4: the deeds table rows, from the book pages (Rulebook V1.1 p.79 I, p.80 II, p.88 VI, p.93 IX, p.98 XII). */
    @Test fun theDeedRowsFollowTheBookAndElimination() = Tr.with(Lang.EN) {
        val elim = ScenarioBrief.deeds(Scenario.SKIRMISH)
        assertEquals(listOf("Bloodletting", "Hold Your Ground", "Lord of War", "Resist and Bite", "Reaper", "Elite Hunter", "Sharpshooter", "The Other Dragon"), elim.map { it.name })
        assertTrue(elim.all { it.vp == 5 && it.scored }, "$elim")
        assertEquals("from II, Rulebook p.80", elim.single { it.name == "Sharpshooter" }.source)
        assertEquals("from VI, Rulebook p.88", elim.single { it.name == "The Other Dragon" }.source)
        // I: five scored deeds at 1 VP, Suicidal Bravery included (SIM-37, Rulebook p.79), none greyed
        val one = ScenarioBrief.deeds(Scenario.I)
        assertEquals(listOf("Bloodletting", "Hold Your Ground", "Lord of War", "Resist and Bite", "Suicidal Bravery"), one.map { it.name })
        assertEquals(listOf(1, 1, 1, 1, 1), one.map { it.vp })
        assertEquals(listOf(true, true, true, true, true), one.map { it.scored })
        assertTrue(one.all { it.source == "Rulebook p.79" })
        // IX: the book's eight, The Real Killer included, with p.93's values
        val nine = ScenarioBrief.deeds(Scenario.IX)
        assertEquals(mapOf("Death From Above" to 1, "Elite Hunter" to 2, "No Escape" to 1, "Personal Revenge" to 2, "Reaper" to 1, "Risk It All" to 2, "The Real Killer" to 1, "Trench Raider" to 3),
            nine.associate { it.name to it.vp })
        // XII: no deeds, one line instead (p.98), and no warband deed either
        assertEquals(emptyList(), ScenarioBrief.deeds(Scenario.XII, listOf("Petty Noble")))
        assertEquals("No Glorious Deeds in this scenario: victory or death (Rulebook p.98)", ScenarioBrief.noDeedsLine(Scenario.XII))
        assertEquals(null, ScenarioBrief.noDeedsLine(Scenario.IX))
        // a warband deed adds a row at 1 VP where the scenario has deeds
        val envy = ScenarioBrief.deeds(Scenario.IX, listOf("Petty Noble")).last()
        assertEquals("Petty Noble", envy.name); assertEquals(1, envy.vp); assertTrue("Hell Knight" in envy.how, envy.how)
    }

    @Test fun everyDeedHasItsHowInBothLanguages() {
        for (lang in Lang.entries) Tr.with(lang) {
            Tr.resetMisses()
            for (s in Scenario.all) for (r in ScenarioBrief.deeds(s, ScenarioBrief.warbandDeedVp.keys)) {
                assertTrue(r.how.isNotBlank() && !r.how.startsWith("deed.") && '{' !in r.how, "${s.id} ${r.name} in $lang: ${r.how}")
                assertTrue(r.source.isNotBlank() && '{' !in r.source, "${s.id} ${r.name} in $lang: ${r.source}")
            }
            assertEquals(emptySet(), Tr.misses.toSet(), "missing $lang text")
        }
    }

    @Test fun eliminationCanBeAskedForByName() {
        assertEquals(Scenario.SKIRMISH, Scenario.byId("elimination"))
        assertEquals(Scenario.SKIRMISH, Scenario.byId("skirmish"))
    }

    /** APP-126: the VP a completed deed adds to the summary: the scenario's own, a warband deed's, and 0 for a name nothing scores. */
    @Test fun aDeedsVpComesFromTheScenarioOrTheWarband() {
        assertEquals(Scenario.IX.deedVp.getValue("Reaper"), ScenarioBrief.vpOf(Scenario.IX, "Reaper"))
        assertEquals(1, ScenarioBrief.vpOf(Scenario.IX, "Petty Noble"))
        assertEquals(0, ScenarioBrief.vpOf(Scenario.XII, "Reaper"))
        assertEquals(1, ScenarioBrief.vpOf(Scenario.I, "Suicidal Bravery"))
    }
}
