package tc.engine.play

import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import org.junit.jupiter.api.Tag
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-14 quick match (`docs/plans/2026-12-12-quick-match.md`): which warbands count, which sizes are offered, and what a roll gives. */
class QuickMatchTest {
    private val data = TestShared.data
    private val all = Templates.rosters(data)
    /** BUILDER-16 added 800 and 900 templates; the checks below are about 700, so they use the 700 ones. */
    private val samples = all.filter { it.budget == 700 }
    private val sultanate = samples.first { it.name.contains("Sultanate elite") }; private val court = samples.first { it.name.contains("Court infernal") }

    @Test fun theTemplatesOfferEveryFormat() {
        assertEquals(Format.entries.toList(), QuickMatch.formats(data, all))
        val flex = QuickMatch.eligible(data, all.filter { it.budget != 900 }, Format.F900)
        assertTrue(flex.size > 2, "flex templates that trade Glory for ducats count at 900: ${flex.size}")
    }

    @Test fun aFormatNeedsTwoEligibleWarbands() {
        assertNull(QuickMatch.roll(data, listOf(sultanate), Format.F700, Random(1)))
        assertTrue(Format.F700 !in QuickMatch.formats(data, listOf(sultanate)))
        assertTrue(Format.F700 in QuickMatch.formats(data, listOf(sultanate, court)))
    }

    @Test fun twoCopiesOfOneListCountOnce() {
        val copy = sultanate.copy(name = "My copy")
        assertEquals(1, QuickMatch.eligible(data, listOf(sultanate, copy), Format.F700).size)
        assertTrue(Format.F700 !in QuickMatch.formats(data, listOf(sultanate, copy)))
    }

    @Test fun aListBuiltForAnotherFormatDoesNotCount() {
        assertTrue(QuickMatch.eligible(data, samples, Format.F800).isEmpty(), "700 lists would be legal with more to spend but were not built for it")
        assertTrue(QuickMatch.eligible(data, samples, Format.F900).isEmpty())
    }

    @Test fun anIllegalListDoesNotCount() {
        val broken = Roster("Broken", mapOf("yoke-fiend" to 1), 700)   // no leader
        assertTrue(Rosters.validate(data, broken).isNotEmpty())
        assertTrue(QuickMatch.eligible(data, listOf(broken, sultanate), Format.F700).none { it.name == "Broken" })
    }

    /** APP-113: the match setup's random opponent: eligible lists only, of the picked faction, not your own list while another fits. */
    @Test fun aRandomOpponentIsEligibleAndNotYourList() {
        val fac = { r: Roster -> data.model(r.models.keys.first()).faction }
        val any = QuickMatch.opponents(data, samples, Format.F700, null, sultanate)
        assertTrue(any.isNotEmpty() && any.none { fac(it) == fac(sultanate) }, "another faction when there is one")
        assertTrue(any.all { it in QuickMatch.eligible(data, samples, Format.F700) })
        val courts = QuickMatch.opponents(data, samples, Format.F700, fac(court), court)
        assertTrue(courts.isNotEmpty() && courts.all { fac(it) == fac(court) } && courts.none { it.models == court.models && it.variant == court.variant })
        // only your own list fits: it is still drawn (a mirror) rather than nothing
        assertEquals(listOf(sultanate), QuickMatch.opponents(data, listOf(sultanate), Format.F700, null, sultanate))
        // nothing fits the format or the faction: no opponent, so the setup cannot start
        assertTrue(QuickMatch.opponents(data, samples, Format.F800, null, null).isEmpty())
        assertTrue(QuickMatch.opponents(data, listOf(sultanate), Format.F700, fac(court), null).isEmpty())
        repeat(10) { i -> assertTrue(QuickMatch.drawOpponent(data, samples, Format.F700, null, sultanate, Random(i)) in any) }
        assertNull(QuickMatch.drawOpponent(data, samples, Format.F800, null, null, Random(1)))
    }

    /** TEST-6: 40 draws in the quick suite, the same checks over 200 in the slow test. */
    @Test fun rollsNeverMirrorQuickSample() = rollsNeverMirror(40)

    @Tag("slow")
    @Test fun rollsNeverMirrorAndPickTwoFactionsWhenTheyCan() = rollsNeverMirror(200)

    private fun rollsNeverMirror(n: Int) {
        repeat(n) { i ->
            val m = assertNotNull(QuickMatch.roll(data, samples, Format.F700, Random(i)))
            assertNotEquals(m.mine.models to m.mine.variant, m.theirs.models to m.theirs.variant)
            assertNotEquals(data.model(m.mine.models.keys.first()).faction, data.model(m.theirs.models.keys.first()).faction)
        }
        // only one faction: a mirror of that faction, still two different lists
        val m = assertNotNull(QuickMatch.roll(data, samples.take(2), Format.F700, Random(3)))
        assertNotEquals(m.mine.name, m.theirs.name)
    }

    // SCENARIOS-21: a scenario whose table id is gone from the collection (a removed table) plays the Town Square, with no crash
    @Test fun aScenarioNamingARemovedTableFallsBackToACollectionTable() {
        for (gone in listOf("highlands", "shattered-abbey")) assertEquals(null, tc.engine.sim.Maps.byId(gone))
        assertEquals("factory", QuickMatch.tables(Scenario.XII).first().id)
        assertEquals("town-square", QuickMatch.tables(Scenario.XII.withMap(tc.engine.sim.MapLayout("highlands", "Gone", 36, 36, emptyList()))).first().id)
    }

    @Test fun theTableSuitsTheScenarioQuickSample() = tableSuits(40)

    @Tag("slow")
    @Test fun theTableAlwaysSuitsTheScenario() = tableSuits(200)

    private fun tableSuits(n: Int) {
        repeat(n) { i ->
            val m = assertNotNull(QuickMatch.roll(data, samples, Format.F700, Random(i)))
            assertNull(m.scenario.misfit(m.map), "${m.scenario.id} on ${m.map.id}")
            assertTrue(m.map in QuickMatch.tables(m.scenario))
        }
    }

    /** APP-114: Keep my warband: the kept list is yours on every roll, the opponent is eligible and a different list. */
    @Test fun keepMineKeepsYourWarbandAndDrawsAnEligibleOpponent() {
        val el = QuickMatch.eligible(data, samples, Format.F700)
        repeat(40) { i ->
            val m = assertNotNull(QuickMatch.roll(data, samples, Format.F700, Random(i), keepMine = court))
            assertEquals(court, m.mine)
            assertTrue(m.theirs in el)
            assertNotEquals(court.models to court.variant, m.theirs.models to m.theirs.variant)
            assertNull(m.scenario.misfit(m.map))
        }
        assertEquals(setOf(0, 1), List(40) { assertNotNull(QuickMatch.roll(data, samples, Format.F700, Random(it), keepMine = court)).humanSide }.toSet())
        // a list that is not eligible in the format is ignored: an ordinary roll
        val m = assertNotNull(QuickMatch.roll(data, samples, Format.F700, Random(5), keepMine = court.copy(models = mapOf("yoke-fiend" to 1))))
        assertEquals(QuickMatch.roll(data, samples, Format.F700, Random(5)), m)
    }

    @Test fun theSameSeedGivesTheSameMatch() =
        assertEquals(QuickMatch.roll(data, samples, Format.F700, Random(42)), QuickMatch.roll(data, samples, Format.F700, Random(42)))

    private fun rolls(n: Int): List<QuickMatchSetup> { val rng = Random(7); return List(n) { assertNotNull(QuickMatch.roll(data, samples, Format.F700, rng)) } }

    /** TEST-6: quick sample of 300 rolls checks both sides come up and every roll is a known scenario; the full coverage of 2000 rolls is the slow test. */
    @Test fun rollsComeUpOnBothSidesQuickSample() {
        val rolls = rolls(300)
        assertTrue(Scenario.all.map { it.id }.toSet().containsAll(rolls.map { it.scenario.id }.toSet()))
        assertEquals(setOf(0, 1), rolls.map { it.humanSide }.toSet())
    }

    @Tag("slow")
    @Test fun everyScenarioBothEdgesAndBothSidesComeUp() {
        // TEST-7: same Random(7) sequence as before, but stop once every case has come up (cap 2000 rolls; the cap is a failure as before)
        val rng = Random(7)
        val rolls = ArrayList<QuickMatchSetup>()
        val ids = Scenario.all.map { it.id }.toSet()
        fun covered() = rolls.map { it.scenario.id }.toSet() == ids && rolls.map { it.humanSide }.toSet() == setOf(0, 1) &&
            samples.all { s -> rolls.any { it.mine.name == s.name } && rolls.any { it.theirs.name == s.name } }
        while (rolls.size < 2000 && !covered()) rolls.add(assertNotNull(QuickMatch.roll(data, samples, Format.F700, rng)))
        println("TEST-7 everyScenarioBothEdgesAndBothSidesComeUp: ${rolls.size} rolls")
        assertEquals(ids, rolls.map { it.scenario.id }.toSet())
        assertEquals(setOf(0, 1), rolls.map { it.humanSide }.toSet())
        // neither side is favoured: each sample turns up as the player's and as the AI's
        for (s in samples) { assertTrue(rolls.any { it.mine.name == s.name }); assertTrue(rolls.any { it.theirs.name == s.name }) }
    }
}
