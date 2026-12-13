package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-6: the LEADER Keyword adds +1 DICE to Morale Checks (Rulebook, Keyword Glossary), and the Troop Flag is Equipment with the LEADER Keyword
 * (Rulebook, Troop Flag). A Shaken warband's Success Rolls stay normal: the V1.1 Rulebook's Shaken Warbands text drops the Quickstart's "treated as
 * Risky" sentence (BloodTest pins it).
 */
class TroopFlagLeaderTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    @Test fun `a Troop Flag bearer is a LEADER for the Morale Check`() {
        val flag = withFlag()
        val g = game(Triple(0, flag, p(2, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertTrue(g.isLeader(g.models[0]))
        assertEquals(1, g.moraleDice(0))
        g.models[0].status = Status.DOWN
        assertEquals(0, g.moraleDice(0), "a Down bearer gives no bonus")
        val plain = game(Triple(0, m("azeb-skirmisher"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertEquals(0, plain.moraleDice(0))
    }

    private fun withFlag(): ModelDef = data.model(tc.engine.roster.Rosters.withKit(data, tc.engine.roster.Rosters.bareKey(data, "azeb-skirmisher"), "troop-flag"))
}
