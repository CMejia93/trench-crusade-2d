package tc.engine.sim

import org.junit.jupiter.api.Tag
import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SIM-19 part 1: rules that remove markers take INFECTION MARKERS only where their text says so. Black Grail compendium p.6, Removing
 * Infection Markers: "Rules that allow a BLOOD MARKER to be removed from a model cannot be used to remove an INFECTION MARKER unless
 * specifically noted otherwise."
 */
class MarkerRemovalTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, activate: Int = 0): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); if (activate >= 0) g.beginActivation(models[activate])
        return g
    }
    private fun GameState.casts(spell: String, target: Int) = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == spell && it.targetId == target }
    private val success = ScriptedRng(List(20) { 4 })
    private val critical = ScriptedRng(List(20) { 6 })

    // ---- the helper -------------------------------------------------------------------------------------------------------------------------

    @Test fun `removeMarkers - Blood only, any mix with Infection first, or one kind, and a lock keeps only Blood Markers on`() {
        val g = game(Triple(0, m("yeoman"), p(5, 3)), Triple(1, m("yeoman"), p(25, 3)))
        val t = g.models[0]
        t.blood = 3; t.infection = 2
        assertEquals(MarkersRemoved(2, 0), g.removeMarkers(t, 2, MarkerKinds.BLOOD)); assertEquals(1, t.blood); assertEquals(2, t.infection)
        t.blood = 3; t.infection = 2
        assertEquals(MarkersRemoved(1, 2), g.removeMarkers(t, 3, MarkerKinds.MIX)); assertEquals(2, t.blood); assertEquals(0, t.infection)
        t.blood = 3; t.infection = 1
        assertEquals(MarkersRemoved(0, 1), g.removeMarkers(t, 3, MarkerKinds.ONE_KIND), "one kind: Infection when it has any")
        assertEquals(MarkersRemoved(3, 0), g.removeMarkers(t, 3, MarkerKinds.ONE_KIND), "then Blood")
        t.blood = 3; t.infection = 3
        assertEquals(MarkersRemoved(0, 1), g.removeMarkers(t, 2, MarkerKinds.ONE_KIND, infectionN = 1), "School of Medicine: 2 Blood or 1 Infection")
    }

    @Test fun `removeMarkers - Disturbing Presence stops Blood Markers only, as its text says (Heretic Legions, Goetic Warlock)`() {
        val g = game(Triple(0, m("yeoman"), p(5, 3)), Triple(1, m("goetic-warlock-legions"), p(6, 3)))
        val t = g.models[0]
        assertTrue(g.presenceBlocks(t))
        t.blood = 2; t.infection = 2
        assertEquals(MarkersRemoved(0, 2, locked = true), g.removeMarkers(t, 3, MarkerKinds.MIX))
        assertEquals(MarkersRemoved(0, 0, locked = true), g.removeMarkers(t, 1, MarkerKinds.BLOOD))
        assertEquals(2, t.blood)
    }

    // ---- texts that name INFECTION MARKERS ---------------------------------------------------------------------------------------------------

    @Test fun `Gift of the Sacrament - offered for Infection Markers alone, 1 off on a Success (Procession p20)`() {
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(0, m("leper-pilgrim"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val f = g.models[1]; f.infection = 2
        g.apply(g.casts("gift-of-the-sacrament", 1).single(), success)
        assertEquals(1, f.infection); assertEquals(0, f.blood)
    }

    @Test fun `Gift of the Sacrament - a Critical Success removes 3 of one kind, Infection Markers first (Procession p20)`() {
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(0, m("leper-pilgrim"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val f = g.models[1]; f.infection = 4; f.blood = 3
        g.apply(g.casts("gift-of-the-sacrament", 1).single(), critical)
        assertEquals(1, f.infection); assertEquals(3, f.blood, "3 BLOOD or 3 INFECTION: never a mix")
    }

    @Test fun `Arise and be Healed - up to D3 Blood and or Infection Markers, and a Tabot rewards an Infection removal (New Antioch p14 and p15)`() {
        val g = game(Triple(0, m("holy-warrior+tabot"), p(5, 2)), Triple(0, m("yeoman"), p(7, 2)), Triple(1, m("yeoman"), p(25, 2)))
        val holy = g.models[0]; val f = g.models[1]
        f.infection = 1
        val before = holy.blessing
        g.apply(g.casts("arise-and-be-healed", 1).single(), critical)
        assertEquals(0, f.infection)
        assertEquals(before + 1, holy.blessing, "Virtuous Rewards: BLOOD MARKERS and/or INFECTION MARKERS removed")
        // a mix: the D3 (a 6 is 3) takes 2 Infection Markers, then 1 Blood Marker
        val g2 = game(Triple(0, m("holy-warrior+tabot"), p(5, 2)), Triple(0, m("yeoman"), p(7, 2)), Triple(1, m("yeoman"), p(25, 2)))
        val f2 = g2.models[1]; f2.infection = 2; f2.blood = 3
        g2.apply(g2.casts("arise-and-be-healed", 1).single(), critical)
        assertEquals(0, f2.infection); assertEquals(2, f2.blood)
    }

    @Test fun `Arise and be Healed - next to a Goetic Warlock the Infection Markers still come off (Disturbing Presence says BLOOD)`() {
        val g = game(Triple(0, m("holy-warrior"), p(5, 2)), Triple(0, m("yeoman"), p(7, 2)), Triple(1, m("goetic-warlock-legions"), p(8, 2)))
        val f = g.models[1]; f.infection = 1; f.blood = 2
        g.apply(g.casts("arise-and-be-healed", 1).single(), critical)
        assertEquals(0, f.infection); assertEquals(2, f.blood)
    }

    @Test fun `School of Medicine - 1 Infection Marker instead of 2 Blood Markers (Sultanate p22)`() {
        val g = game(Triple(0, m("jabirean-alchemist+secret-medicine"), p(5, 3)), Triple(0, m("azeb-skirmisher"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 6)))
        val f = g.models[1]; f.infection = 2; f.blood = 3
        g.apply(g.casts("school-of-medicine", 1).single { it.cmd == "blood" }, critical)
        assertEquals(1, f.infection); assertEquals(3, f.blood)
        // Infection Markers alone are enough for the ACTION
        val g2 = game(Triple(0, m("jabirean-alchemist+secret-medicine"), p(5, 3)), Triple(0, m("azeb-skirmisher"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 6)))
        g2.models[1].infection = 1
        assertTrue(g2.casts("school-of-medicine", 1).any { it.cmd == "blood" })
    }

    @Test fun `Ilm al-Mizan - up to D3 Blood and or Infection Markers from an ARTIFICIAL friend (Sultanate p8)`() {
        val g = game(Triple(0, m("jabirean-alchemist+al-inbiq-kit"), p(5, 3)), Triple(0, m("lion-of-jabir"), p(9, 3)), Triple(1, m("azeb-skirmisher"), p(25, 6)))
        val lion = g.models[1]; lion.infection = 2; lion.blood = 2
        g.apply(g.casts("ilm-al-mizan", 1).single(), ScriptedRng(listOf(6, 6, 6)))
        assertEquals(0, lion.infection); assertEquals(1, lion.blood)
    }

    // ---- texts that say BLOOD only stay Blood only ------------------------------------------------------------------------------------------

    @Test fun `Laying on of Hands - Blood Markers only, never offered for Infection Markers (Trench Pilgrims, Black Grail p6)`() {
        val g = game(Triple(0, m("war-prophet"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val f = g.models[1]; f.infection = 2
        assertTrue(g.casts("laying-on-of-hands", 1).isEmpty())
        f.blood = 2
        g.apply(g.casts("laying-on-of-hands", 1).single(), success)
        assertEquals(1, f.blood); assertEquals(2, f.infection)
    }

    @Test fun `Treat - a Medi-kit removes a Blood Marker, never an Infection Marker (Rulebook Medi-kit, Black Grail p6)`() {
        val g = game(Triple(0, m("yeoman+medi-kit"), p(5, 3)), Triple(0, m("yeoman"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val f = g.models[1]; f.infection = 2
        assertTrue(g.casts("treat", 1).none { it.cmd == "blood" })
        f.blood = 1
        g.apply(g.casts("treat", 1).single { it.cmd == "blood" }, critical)
        assertEquals(0, f.blood); assertEquals(2, f.infection)
    }

    @Test fun `REGENERATE removes Blood Markers only (Rulebook p27)`() {
        val g = game(Triple(0, m("stigmatic-nun"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), activate = -1)
        val nun = g.models[0]; nun.blood = 2; nun.infection = 2
        g.beginActivation(nun)
        assertEquals(1, nun.blood); assertEquals(3, nun.infection, "the infection spreads, and REGENERATE leaves it")
    }

    @Test fun `Knightly Code removes a Blood Marker, never an Infection Marker (Procession p41)`() {
        val g = game(Triple(0, m("leper-knight"), p(3, 3)), Triple(0, m("procession-stigmatic-nun"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val f = g.models[1]; f.infection = 2
        g.procesionKill(g.models[0], g.models[2])
        assertEquals(2, f.infection)
        f.blood = 1
        g.procesionKill(g.models[0], g.models[2])
        assertEquals(0, f.blood); assertEquals(2, f.infection)
    }

    // ---- whole games ------------------------------------------------------------------------------------------------------------------------

    @Tag("slow")
    @Test fun `Black Grail against the Procession - whole games keep the marker invariants`() {
        val grail = Warband("grail", listOf("plague-knight+plague-blade", "plague-knight+plague-blade", "grail-thrall", "grail-thrall", "grail-thrall", "grail-thrall"))
        val procession = Warband("procession", listOf("lazarist-prophet", "leper-pilgrim", "leper-pilgrim", "leper-pilgrim", "leper-pilgrim", "leper-pilgrim"))
        var removed = 0
        for (i in 0 until 8) {
            val log = ArrayList<String>()
            Simulator.playOne(data, TestShared.cache, grail, procession, seed = 19, index = i, log = log, afterAction = { g ->
                assertEquals(emptyList(), g.invariantViolations(), "game $i")
            })
            removed += log.count { "Infection Marker" in it && "lays hands on" in it }
        }
        println("Gift of the Sacrament removed Infection Markers $removed time(s) in 8 games")
    }
}
