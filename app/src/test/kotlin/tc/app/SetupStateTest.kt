package tc.app

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Templates
import tc.engine.sim.EditResult
import tc.engine.sim.MapEdit
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Personality
import tc.engine.sim.PieceCatalog
import tc.engine.sim.Scenario
import kotlin.random.Random

/** APP-113 (docs/plans/2026-12-18-app-110-menus-and-lobby.md): the remembered match setup, the random opponent, the edge, swap; APP-123: cached legality, the Faction and Warband drop-downs, the lineup. */
class SetupStateTest {
    private val data = Holder.data
    private val pool = Templates.rosters(data).filter { it.budget == 700 }
    private val mine = pool.first { factionOf(data, it) != "Court" }
    private val kept = SetupPick.ofHolder()

    @Before fun fresh() { SetupPick("I", null, 700, "balanced", true, 0, null, null, null).toHolder() }
    @After fun restore() { kept.toHolder() }

    @Test fun theSetupRoundTripsThroughThePreferences() {
        val p = SetupPick("XII", "villa", 800, "defensive", false, Edge.RANDOM.ordinal, "My list", RANDOM, "Court", two = true)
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

    // SCENARIOS-21: a saved setup that names a table removed from the collection plays the scenario's own table, with no crash
    @Test fun aSavedSetupNamingARemovedTableFallsBackToTheScenariosOwn() {
        SetupPick("XII", "shattered-abbey", 700, "balanced", true, 0, null, null, null).toHolder()
        val st = SetupState(data, pool)
        assertEquals("factory", st.shownMap.id)
        assertNull(st.picked)
        assertEquals(Scenario.XII.mapId, st.play.mapId)
        // SCENARIOS-29: The High Ground's plain table gave way to the Broken Fort
        SetupPick("XI", "five-summits", 700, "balanced", true, 0, null, null, null).toHolder()
        val high = SetupState(data, pool)
        assertEquals("broken-fort", high.shownMap.id); assertNull(high.picked); assertEquals("broken-fort", high.play.mapId)
    }

    /** SCENARIOS-21: the table list by group; every table is in it once, and each scenario's own is the first. */
    @Test fun theTablesAreListedByWhatTheyAreBuiltFor() = Tr.with(Lang.EN) {
        val st = SetupState(data, pool)
        fun groups(sc: Scenario): Map<String, List<String?>> { st.scenario = sc; return tableChoices(st).groupBy({ it.group!! }, { it.value }) }
        for (sc in Scenario.all) {
            val g = groups(sc); val all = g.values.flatten()
            assertEquals(sc.id, null, all.first()); assertEquals(sc.id, Maps.all.map { it.id }.toSet() - sc.mapId, all.drop(1).toSet()); assertEquals(sc.id, Maps.all.size, all.size)
            assertEquals(Maps.generated.map { it.id } - sc.mapId!!, g.getValue("Random ground"))   // III's own table is one of them
        }
        assertEquals(listOf(null, "villa", "gun-line"), groups(Scenario.I).getValue("Built for I - Claim No Man's Land"))
        assertEquals(listOf(null, "train-station", "mine-crater", "factory", "tank-graveyard"), groups(Scenario.SKIRMISH).getValue("Built for Elimination"))
        assertEquals(listOf(null, "tank-graveyard", "crossroads", "villa", "town-square", "train-station", "canal-docks", "gun-line", "command-post", "old-front-line", "broken-fort", "mine-crater"), groups(Scenario.XII).getValue("Built for XII - Great War"))
        // a place with no objective markers is greyed for I, with the reason; the random tables are starred for it
        st.scenario = Scenario.I
        val docks = tableChoices(st).single { it.value == "canal-docks" }
        assertEquals("Other places", docks.group); assertFalse(docks.enabled); assertNotNull(docks.reason)
        assertTrue(tableChoices(st).filter { it.group == "Random ground" }.all { it.enabled && it.text.startsWith("★") })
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

    /** APP-161: Pass and play: the second player picks a warband too (no random draw), and both sides are people in the match. */
    @Test fun passAndPlayHasTwoSeatsAndNoRandomOpponent() = Tr.with(Lang.EN) {
        val st = SetupState(data, pool)
        st.mineName = mine.name; st.theirName = RANDOM; st.edge = Edge.RIGHT
        assertEquals(setOf(1), st.match().seats)
        st.pickOpponent(true)
        assertNull(st.theirName); assertEquals("Pick player 2's warband", st.missing?.first)
        st.pickFaction(1, factionOf(data, mine)!!)
        assertTrue(st.warbandChoices(1).none { "Random" in it.text })
        st.theirName = mine.name
        val m = st.match()
        assertEquals(setOf(0, 1), m.seats); assertEquals(1, m.humanSide)
        val name = mine.name.removePrefix(Templates.PREFIX)
        assertEquals("the same list twice is told apart", "$name (1)" to "$name (2)", m.names)
        val s = m.session(data)
        assertEquals(setOf(0, 1), s.seats); assertEquals(listOf("$name (2)", "$name (1)"), s.warbands.map { it.name })
        st.pickOpponent(false)
        assertEquals("You" to "AI", st.match().names)
    }

    @Test fun swapChangesTheWarbandsButNotARandomOpponent() {
        val st = SetupState(data, pool)
        st.mineName = "A"; st.theirName = "B"
        st.swap(); assertEquals("B", st.mineName); assertEquals("A", st.theirName)
        st.theirName = RANDOM
        st.swap(); assertEquals("B", st.mineName); assertEquals(RANDOM, st.theirName)
    }

    /** APP-123 step 1: legality is worked out once per warband and format, not on every recomposition. */
    @Test fun legalityIsCachedPerFormat() {
        val st = SetupState(data, pool)
        val n0 = st.validations
        assertTrue(st.legalFor(mine.name)); assertTrue(st.legalFor(mine.name))
        assertEquals(n0 + 1, st.validations)
        // another format: checked again, and a 700 list does not fit 800
        st.ducats = 800
        assertFalse(st.legalFor(mine.name)); assertEquals(n0 + 2, st.validations)
        // back to 700: the first answer is reused
        st.ducats = 700
        assertTrue(st.legalFor(mine.name)); assertEquals(n0 + 2, st.validations)
        assertFalse(st.legalFor("not in the pool"))
    }

    /** APP-123 steps 3 and 7: the Warband drop-down: your own lists first, then the templates Elite before Horde; illegal ones greyed with the reason; the AI's starts with the random draws. */
    @Test fun theWarbandDropDownListsOwnListsFirstAndTheRandomDraws() = Tr.with(Lang.EN) {
        val faction = factionOf(data, mine)!!
        val own = mine.copy(name = "My list")
        val tooBig = mine.copy(name = "Too big", models = mine.models.mapValues { it.value * 4 })
        val st = SetupState(data, pool + own + tooBig)
        st.pickFaction(0, faction)
        val mineChoices = st.warbandChoices(0)
        assertEquals(listOf("My list", "Too big"), mineChoices.take(2).map { it.text })
        assertEquals("Your warbands", mineChoices.first().group)
        val groups = mineChoices.drop(2).map { it.group }
        assertEquals(groups.sortedBy { if (it == "Elite") 0 else 1 }, groups)
        val big = mineChoices[1]
        assertFalse(big.enabled); assertTrue(big.reason!!.startsWith("✖"))
        assertTrue(mineChoices.first().enabled)
        mineChoices.first().value()
        assertEquals("My list", st.mineName); assertTrue(st.warbandChoices(0).first().selected)
        // the AI's side: random of any faction, random of the faction shown, then the lists
        st.pickFaction(1, faction)
        val theirs = st.warbandChoices(1)
        assertEquals(listOf("🎲 Random, any faction", "🎲 Random ${factionName(faction)}"), theirs.take(2).map { it.text })
        theirs[1].value()
        assertTrue(st.random); assertEquals(faction, st.theirFaction)
        theirs[0].value()
        assertTrue(st.random); assertEquals(null, st.theirFaction)
        // only lists that fit the format
        st.ducats = 800
        assertTrue(st.listsOf(faction).none { it.budget == 700 })
    }

    /** APP-123: a Faction pick clears your warband when it is of another faction; a random opponent of one faction follows the faction. */
    @Test fun aFactionPickClearsAListOfAnotherFaction() {
        val other = pool.first { factionOf(data, it) != factionOf(data, mine) }
        val st = SetupState(data, pool)
        st.mineName = mine.name; st.pickFaction(0, factionOf(data, mine)!!)
        assertEquals(mine.name, st.mineName)
        st.pickFaction(0, factionOf(data, other)!!)
        assertNull(st.mineName); assertEquals(factionOf(data, other), st.mineFaction)
        st.theirName = RANDOM; st.theirFaction = "Court"
        st.pickFaction(1, factionOf(data, other)!!)
        assertEquals(factionOf(data, other), st.theirFaction)
        // swap carries the factions shown with the lists
        st.mineName = mine.name; st.mineFaction = factionOf(data, mine); st.theirName = other.name; st.theirShownFaction = factionOf(data, other)
        st.swap()
        assertEquals(other.name, st.mineName); assertEquals(factionOf(data, other), st.mineFaction); assertEquals(factionOf(data, mine), st.theirShownFaction)
    }

    /** APP-200: an own map is picked by its id and shown as named; one that cannot be played, does not fit or is gone leaves the scenario's own table. */
    @Test fun anOwnMapIsPickedAndAnUnplayableMisfitOrDeletedOneIsNot() = Tr.with(Lang.ES) {
        fun own(id: String, l: MapLayout, state: MapState?) = OwnMap(id, "My map", l.with(id = id, name = "My map"), state)
        val good = own("own-good", tc.engine.sim.Places.crossroads, MapState.READY)
        val blocked = own("own-blocked", tc.engine.sim.Places.crossroads, MapState.BLOCKED)
        val fresh = own("own-fresh", tc.engine.sim.Places.villa, null)
        // a map with something on the Midpoint, where Scenario I wants an objective
        val loose = (MapEdit.setMirror(MapEdit.empty("x", "x"), false) as EditResult.Done).layout
        val middle = PieceCatalog.palette.values.flatten().mapNotNull { it.piece() }
            .firstNotNullOf { p -> (MapEdit.place(loose, p, 16, 16) as? EditResult.Done)?.layout?.takeIf { Scenario.I.misfit(it) != null } }
        val bare = own("own-bare", middle, MapState.WARNINGS)
        val st = SetupState(data, pool, listOf(good, blocked, fresh, bare))
        st.mapId = "own-good"
        assertEquals(good.layout, st.shownMap)
        assertEquals("own-good", st.play.mapId)
        assertEquals("a name is never translated", "My map", mapName(st.shownMap))
        st.mapId = "own-blocked"
        assertNull(st.picked); assertEquals(st.ownMap, st.shownMap)
        // not checked by this version yet: not offered, and Start waits for the check
        st.mapId = "own-fresh"
        assertNull(st.picked)
        assertEquals(Tr.t("ui.maps.checking"), st.missing!!.first)
        st.checked(fresh, MapState.WARNINGS)
        assertEquals(fresh.layout, st.picked)
        assertTrue(st.unchecked.isEmpty())
        // a map the scenario does not fit
        st.scenario = Scenario.I; st.mapId = "own-bare"
        assertNull(st.picked)
        // deleted
        st.scenario = Scenario.I; st.mapId = "own-deleted"
        assertNull(st.picked); assertEquals(Scenario.I.mapId, st.play.mapId)
    }
}
