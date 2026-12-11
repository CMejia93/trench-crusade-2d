package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Black Heart cast ahead of a Dash: the odds shown for the route include its +1 DICE, on the first roll only. */
class BlackHeartRouteTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)

    private fun game(id: String, sin: Int): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 0, 0, data.model(id), Pos(2, 2)), ModelState(1, 1, 1, data.model("yeoman"), Pos(25, 2)))
        val g = GameState(data, b, ms, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0]); ms[0].sin = sin
        return g
    }

    @Test fun `the dash odds rise by one die when Black Heart is cast ahead`() {
        val g = game("praetor+black-heart", 2); val m = g.models[0]
        val plan = g.movePlan(m, Pos(8, 2), false, g.dashBudget())!!
        val plain = g.routeTests(m, plan, dash = true)
        val heart = g.routeTests(m, plan, dash = true, heart = true)
        assertEquals("RISKY DASH", plain.single().first)
        val dice = g.dashDice(m) + g.agile(m)
        assertEquals(SuccessRoll.passChance(dice).toDouble(), plain.single().second, 1e-9)
        assertEquals(SuccessRoll.passChance(dice + 1).toDouble(), heart.single().second, 1e-9)
        assertTrue(heart.single().second > plain.single().second)
    }

    @Test fun `no Sin Marker or no Black Heart means no change`() {
        val none = game("praetor+black-heart", 0); val m0 = none.models[0]
        val p0 = none.movePlan(m0, Pos(8, 2), false, none.dashBudget())!!
        assertEquals(none.routeTests(m0, p0, true), none.routeTests(m0, p0, true, heart = true), "nothing to pay with")
        val plain = game("praetor", 2); val m1 = plain.models[0]
        val p1 = plain.movePlan(m1, Pos(8, 2), false, plain.dashBudget())!!
        assertEquals(plain.routeTests(m1, p1, true), plain.routeTests(m1, p1, true, heart = true), "no Black Heart")
    }
}
