package tc.app

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Templates
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import kotlin.random.Random

/** APP-113 (docs/plans/2026-12-18-app-110-menus-and-lobby.md): the remembered match setup, the random opponent, the edge, swap, the portrait's first open section. */
class SetupStateTest {
    private val data = Holder.data
    private val pool = Templates.rosters(data).filter { it.budget == 700 }
    private val mine = pool.first { factionOf(data, it) != "Court" }
    private val kept = SetupPick.ofHolder()

    @Before fun fresh() { SetupPick("I", null, 700, "balanced", true, 0, null, null, null).toHolder() }
    @After fun restore() { kept.toHolder() }

    @Test fun theSetupRoundTripsThroughThePreferences() {
        val p = SetupPick("XII", "highlands", 800, "defensive", false, Edge.RANDOM.ordinal, "My list", RANDOM, "Court")
        assertEquals(p, SetupPick.fromPrefs(p.toPrefs()))
        p.toHolder()
        assertEquals(Scenario.XII, Holder.setupScenario)
        assertEquals(Personality.DEFENSIVE, Holder.setupStyle)
        assertEquals(Edge.RANDOM, Holder.setupEdge)
        assertEquals(p, SetupPick.ofHolder())
        // nothing stored: nothing to put back
        assertNull(SetupPick.fromPrefs(emptyMap<String, Any>()))
        // a scenario, style or format that is gone keeps what the setup has; an edge out of range is the left
        SetupPick("gone", null, 123, "gone", true, 9, null, null, null).toHolder()
        assertEquals(Scenario.XII, Holder.setupScenario); assertEquals(800, Holder.setupDucats); assertEquals(Personality.DEFENSIVE, Holder.setupStyle); assertEquals(Edge.LEFT, Holder.setupEdge)
        // the preference keys are the ones Settings clears before writing
        assertTrue(SetupPick.KEYS.containsAll(p.toPrefs().keys))
    }

    @Test fun aRandomOpponentIsReadyWhenAWarbandFitsTheFormat() = Tr.with(Lang.EN) {
        val st = SetupState(data, pool)
        st.mineName = mine.name; st.theirName = RANDOM
        assertTrue(st.random && st.theirsChosen && st.ready)
        assertEquals("🎲 Random, any faction", st.theirLabel)
        // of one faction: drawn from that faction only
        st.theirFaction = "Court"
        assertTrue(st.ready)
        assertEquals("🎲 Random ${factionName("Court")}", st.theirLabel)
        repeat(10) { i -> val (opp, _) = st.drawn(Random(i)); assertEquals("Court", factionOf(data, opp)); assertTrue(opp in st.randomPool) }
        // no warband of that faction in the pool: not ready, and the bar says why, on the opponent's side
        val alone = SetupState(data, listOf(mine))
        alone.mineName = mine.name; alone.theirName = RANDOM; alone.theirFaction = "Court"
        assertFalse(alone.ready || alone.theirsChosen)
        assertEquals(1, alone.missing?.second)
        assertTrue(alone.missing!!.first.startsWith("No warband"))
    }

    @Test fun theEdgeIsLeftRightOrRolledAtStart() {
        val st = SetupState(data, pool)
        st.mineName = mine.name; st.theirName = pool.last().name
        st.edge = Edge.LEFT; assertEquals(0, st.drawn(Random(1)).second)
        st.edge = Edge.RIGHT; assertEquals(1, st.drawn(Random(1)).second)
        st.edge = Edge.RANDOM; assertEquals(setOf(0, 1), (0 until 20).map { st.drawn(Random(it)).second }.toSet())
        assertEquals(pool.last(), st.drawn(Random(2)).first)
    }

    @Test fun swapChangesTheWarbandsButNotARandomOpponent() {
        val st = SetupState(data, pool)
        st.mineName = "A"; st.theirName = "B"
        st.swap(); assertEquals("B", st.mineName); assertEquals("A", st.theirName)
        st.theirName = RANDOM
        st.swap(); assertEquals("B", st.mineName); assertEquals(RANDOM, st.theirName)
    }

    @Test fun thePortraitOpensTheFirstSectionStillToChoose() {
        assertEquals(SetupSection.MINE, firstOpenSection(0))
        assertEquals(SetupSection.THEIRS, firstOpenSection(1))
        assertEquals(SetupSection.MATCH, firstOpenSection(null))
    }
}
