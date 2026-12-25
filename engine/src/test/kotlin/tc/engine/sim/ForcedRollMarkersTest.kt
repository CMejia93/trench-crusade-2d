package tc.engine.sim

import tc.engine.dice.ScriptedRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-33, Rulebook V1.1 p.15: when an ability forces an enemy to do something that needs a Success Roll, no markers may be spent to add -DICE to it. */
class ForcedRollMarkersTest {
    private val asked = ArrayList<String>()
    private inner class Asked : BloodChooser by NoChoice {
        override fun spendOnTest(g: GameState, m: ModelState, dice: Int, what: String): Int { asked += what; return 1 }
    }

    /** The cells with x up to 6 are 2" up and those at x = 5 are Dangerous; model 0 moves model 1, which has 3 Blood Markers. */
    private fun game(moverSide: Int, active: Int = 0, ability: String? = null): GameState {
        asked.clear()
        val b = Board(40, 11, List(440) { if (it % 40 == 5) Terrain.DANGEROUS else Terrain.OPEN }, heights = List(440) { if (it % 40 <= 6) 2 else 0 })
        val ms = listOf(ModelState(0, moverSide, 0, TestShared.data.model("heretic-priest").let { it.copy(abilities = it.abilities + listOfNotNull(ability)) }, Pos(20, 5)), ModelState(1, 1, 1, TestShared.data.model("yeoman"), Pos(8, 5)),
            ModelState(2, 1 - moverSide, 2, TestShared.data.model("yeoman"), Pos(38, 1)))
        val g = GameState(TestShared.data, b, ms, 5, TestShared.cache, ArrayList())
        g.choosers[0] = Asked(); g.choosers[1] = Asked()
        g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(g.models[active])
        g.models[1].blood = 3
        return g
    }
    private fun fours() = ScriptedRng(List(60) { 4 })
    private val path = listOf(Pos(7, 5), Pos(6, 5), Pos(5, 5))

    @Test fun `an enemy's ability moves it up a step and into wire - its Blood Markers cannot be spent (Rulebook p15)`() {
        val g = game(moverSide = 0)
        g.forcedPath(g.models[1], path, by = 0, fours())
        assertEquals(Pos(5, 5), g.models[1].pos)
        assertEquals(emptyList(), asked)
        assertEquals(3, g.models[1].blood)
    }

    @Test fun `Overindulgence spends none either (Rulebook p15)`() {
        val g = game(moverSide = 0, ability = "overindulgence")
        assertTrue(g.sideHas(0, "overindulgence"))
        g.forcedPath(g.models[1], path, by = 0, fours())
        assertEquals(3, g.models[1].blood)
    }

    @Test fun `a friend's ability is not an enemy's - the opponent is asked (Rulebook p15)`() {
        val g = game(moverSide = 1)
        g.forcedPath(g.models[1], path, by = 1, fours())
        assertEquals(listOf("RISKY CLIMB", "DANGEROUS TERRAIN"), asked)
        assertEquals(1, g.models[1].blood)
    }

    @Test fun `the same climb in its own Move is rolled with the markers (Rulebook p14)`() {
        val g = game(moverSide = 0, active = 1)
        g.apply(Action.Move(Pos(6, 5)), fours())
        assertTrue("RISKY CLIMB" in asked, asked.toString())
    }
}
