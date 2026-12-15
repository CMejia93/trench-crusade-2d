package tc.engine.roster

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * BUILDER-17 and BUILDER-18: what `Rosters.validate` warns about. A Court model's kit is checked against the Court's Armoury (Court p.7), so it never warns
 * that it is not; and a LEADER from the Troop Flag (Rulebook p.41: LEADER, HELD) counts as one (p.26: +1 DICE to Morale Checks), as in the game.
 */
class LeaderWarningTest {
    private val data = TestShared.data
    private fun texts(variant: String?, sev: Severity, vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("t", mapOf(*m), 900, variant, 6)).filter { it.severity == sev }.map { it.text }
    private fun warns(variant: String?, vararg m: Pair<String, Int>) = texts(variant, Severity.WARNING, *m)
    private fun noLeader(variant: String?, vararg m: Pair<String, Int>) = warns(variant, *m).filter { it.startsWith("No LEADER") }

    @Test fun `Court kit from the Court Armoury gives no kit warning and other kit an error - Court p7`() {
        val bought = Rosters.withKit(data, Rosters.bareKey(data, "hell-knight"), "heavy-flamethrower")
        assertTrue(warns(null, "praetor" to 1, bought to 1).none { "kit changed" in it })
        assertTrue(texts(null, Severity.ERROR, "praetor" to 1, bought to 1).none { "Armoury" in it })
        val foreign = data.weapons.values.first { w -> "ARMOURY:NA" in w.tags && !Rosters.listed(data, null, data.model("hell-knight"), w.id) }.id
        assertTrue(texts(null, Severity.ERROR, "praetor" to 1, "hell-knight+$foreign" to 1).any { "is not in the Court's Armoury" in it }, foreign)
    }

    @Test fun `no template warns that its kit is not checked`() {
        for (t in Templates.all(data)) assertTrue(Rosters.validate(data, t.roster()).none { "kit changed" in it.text }, t.id)
    }

    @Test fun `a House of Wisdom or Envy warband has no LEADER entry and is told of the Troop Flag - Sultanate p7 and p22`() {
        for ((f, v) in listOf("Sultanate" to "wisdom", "Court" to "envy")) assertTrue(!Rosters.leaderEntryAvailable(data, f, Variants.byId(v)), v)
        assertTrue(Rosters.leaderEntryAvailable(data, "Sultanate", null) && Rosters.leaderEntryAvailable(data, "Court", null))
        assertTrue("Troop Flag" in noLeader("wisdom", "jabirean-alchemist" to 1, "azeb-skirmisher" to 2).single())
        assertTrue("Troop Flag" in noLeader("envy", "hell-knight" to 2).single())
        // where a LEADER entry can be taken the warning stays as it was
        assertTrue("Troop Flag" !in noLeader(null, "azeb-skirmisher" to 2).single())
    }

    @Test fun `a Troop Flag is a LEADER for the Builder as in the game - Rulebook p26 and p41`() {
        val azeb = Rosters.withKit(data, Rosters.bareKey(data, "azeb-skirmisher"), "troop-flag")
        assertEquals(emptyList(), noLeader("wisdom", "jabirean-alchemist" to 1, azeb to 1))
        val yeoman = Rosters.withKit(data, Rosters.bareKey(data, "yeoman"), "troop-flag")
        assertEquals(emptyList(), noLeader(null, yeoman to 1))
        assertEquals(1, noLeader(null, "yeoman" to 1).size)
    }

    @Test fun `the game and the Builder agree on every template's LEADER`() {
        val b = Board(40, 4, List(160) { Terrain.OPEN }, null)
        for (t in Templates.all(data)) {
            val defs = Rosters.warband(data, t.roster(), "A").modelIds.map { data.model(it) }
            val g = GameState(data, b, defs.mapIndexed { i, d -> ModelState(i, 0, i, d, Pos(i, 1)) }, 1, TestShared.cache, ArrayList())
            assertEquals(g.models.none { g.isLeader(it) }, Rosters.validate(data, t.roster()).any { it.text.startsWith("No LEADER") }, t.id)
        }
    }
}
