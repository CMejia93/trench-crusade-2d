package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-31, XII Great War (Rulebook V1.1 p.98): a model Out of Action scores its ducats divided by 10, rounded up, and 3 Victory Points for each Glory Point, worked out apart. */
class GreatWarGloryTest {
    private val data = TestShared.data

    /** Model 0 (side A, a Yeoman) beside model 1 (side B, a Goetic Warlock: 4 Glory, no ducats) on ground 3" up, and model 2 (side B, a Yeoman). */
    private fun game(sc: Scenario = Scenario.XII, second: String = "goetic-warlock"): GameState {
        val b = Board(30, 12, List(360) { Terrain.OPEN }, heights = List(360) { if (it % 30 <= 10) 6 else 0 })
        val ms = listOf("yeoman" to Pos(8, 5), second to Pos(9, 5), "yeoman" to Pos(25, 5), "yeoman" to Pos(27, 5))
        val g = GameState(data, b, ms.mapIndexed { i, (key, at) -> ModelState(i, if (i == 0) 0 else 1, i, data.model(key), at) }, 5, TestShared.cache, ArrayList(), sc)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun sixes() = ScriptedRng(List(80) { 6 })

    @Test fun `100 ducats and 6 Glory give 28 Victory Points (Rulebook p98)`() {
        val g = game()
        g.warbandCosts[1] = List(4) { 100 }; g.warbandGlory[1] = List(4) { 6 }
        assertEquals(28, g.takenVp(g.models[1]))
        g.warbandCosts[1] = List(4) { 91 }; g.warbandGlory[1] = List(4) { 0 }
        assertEquals(10, g.takenVp(g.models[1]), "rounded up")
    }

    @Test fun `a Mercenary paid in Glory scores by an attack, and a model without Glory its ducats alone (Rulebook p98)`() {
        val g = game()
        assertEquals(0, g.cost(g.models[1]))
        g.models[1].blood = 6
        g.resolveAttack(g.models[0], g.fightWeapons(g.models[0]).first(), g.models[1], sixes())
        assertEquals(Status.OUT, g.models[1].status); assertEquals(12, g.vp[0]); assertEquals(0, g.vp[1])
        g.applyHazardInjury(g.models[2], 3, sixes(), "test")
        assertEquals(Status.OUT, g.models[2].status)
        assertEquals(12 + (data.totalCost(g.models[2].def) + 9) / 10, g.vp[0])
    }

    @Test fun `it scores by a Fall and by Unsummon too (Rulebook p98)`() {
        val fall = game()
        fall.fallInjury(fall.models[1], 6, sixes())
        assertEquals(Status.OUT, fall.models[1].status); assertEquals(12, fall.vp[0])
        val rope = game(second = "hell-knight+iscariots-rope")
        rope.unsummon(rope.models[1])
        val m = rope.models[1]
        assertTrue(data.gloryCost(m.def) >= 2)
        assertEquals((data.totalCost(m.def) + 9) / 10 + 3 * data.gloryCost(m.def), rope.vp[0])
    }

    @Test fun `Scenario I scores nothing for a model Out of Action (Rulebook p79)`() {
        val g = game(Scenario.I)
        g.fallInjury(g.models[1], 6, sixes())
        assertEquals(Status.OUT, g.models[1].status); assertEquals(0, g.vp[0])
    }
}
