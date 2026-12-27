package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Kind
import tc.engine.rules.Explanation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-235: the odds of a route (Climb, Rulebook p.19; Dash) count every die its rolls add, and the explanation beside them shows the same dice. */
class RouteOddsTest {
    private val data = TestShared.data
    private val w = 20
    private fun m(id: String, vararg ability: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + ability) }
    private val climbers get() = listOf(
        m("trench-pilgrim"), m("trench-pilgrim", "agile"), m("trench-pilgrim+ragged-vestments"), m("trench-pilgrim+mountaineer-kit"),
        m("trench-pilgrim", "sappers-corps"), m("trench-pilgrim+boarding-axe"), m("trench-pilgrim", "frightening-speed"))

    /** A wall 3" high in the column x=6: the mover starts beside it, a Desecrated Saint (Leeching Presence) may touch it too. */
    private fun game(mover: ModelDef, saint: Boolean): GameState {
        val wall = { i: Int -> i % w == 6 }
        val board = Board(w, 8, List(w * 8) { if (wall(it)) Terrain.BLOCKER else Terrain.OPEN }, List(w * 8) { 0 },
            obstacles = List(w * 8) { if (wall(it)) 3 else 0 }, looks = List(w * 8) { if (wall(it)) Look.STONE_WALL else Look.NONE })
        val models = listOf(ModelState(0, 0, 0, mover, Pos(5, 4)), ModelState(1, 1, 0, if (saint) m("desecrated-saint", "leeching-presence") else m("yeoman"), Pos(5, 1)))
        val g = GameState(data, board, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0]); g.multiStepSide = 0
        return g
    }
    private fun Explanation.dice() = sections.flatMap { it.lines }.filter { it.kind == Kind.DICE }.sumOf { it.amount ?: 0 }

    @Test fun `the climb odds shown are those of the dice rolled, for every climb rule and beside a Leeching Saint`() {
        for (mover in climbers) for (saint in listOf(false, true)) {
            val id = "${mover.key} ${mover.abilities} saint=$saint"
            val g = game(mover, saint); val t = g.models[0]
            val plan = g.movePlanH(t, Pos(7, 4), budget = 900)!!
            val shown = g.routeTests(t, plan, dash = false).single().second
            val explained = g.explainTest(t, "RISKY CLIMB").dice()
            val events = ArrayList<RollEvent>(); g.rollListener = { events += it }
            g.applyAction(Action.Move(Pos(7, 4)), ScriptedRng(List(20) { 6 }))
            val rolled = events.first().steps.first().netDice
            assertEquals(rolled, explained, id)
            assertEquals(SuccessRoll.passChance(rolled).toDouble(), shown, 1e-9, id)
        }
    }

    /** MOVE-23, Rulebook p.20: ground 4" high with a gap 2" wide in it, as wide as a base of 25mm or 32mm. */
    private fun atGap(mover: ModelDef, saint: Boolean): GameState {
        val board = Board(w, 8, List(w * 8) { Terrain.OPEN }, List(w * 8) { if (it % w in 6..7) 0 else 4 })
        val models = listOf(ModelState(0, 0, 0, mover, Pos(5, 4)), ModelState(1, 1, 0, if (saint) m("desecrated-saint", "leeching-presence") else m("yeoman"), Pos(5, 1)))
        val g = GameState(data, board, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0]); g.multiStepSide = 0
        return g
    }

    @Test fun `p20 the odds of a Jump are listed, explained and rolled with the same dice, and none for a model that levitates`() {
        for (mover in climbers + m("trench-pilgrim", "athletic") + m("trench-pilgrim", "agile", "athletic")) for (saint in listOf(false, true)) {
            val id = "${mover.key} ${mover.abilities} saint=$saint"
            val g = atGap(mover, saint); val t = g.models[0]
            val (label, shown) = g.routeTests(t, g.movePlanH(t, Pos(8, 4), budget = 600)!!, dash = false).single()
            assertEquals("RISKY JUMP", label, id)
            val how = g.explainTest(t, "RISKY JUMP"); val explained = how.dice()
            val events = ArrayList<RollEvent>(); g.rollListener = { events += it }
            g.applyAction(Action.Move(Pos(8, 4)), ScriptedRng(List(20) { 6 }))
            val rolled = events.first().steps.first().netDice
            assertEquals(rolled, explained, id)
            assertEquals(SuccessRoll.passChance(rolled).toDouble(), shown, 1e-9, id)
            val card = events.first().explain!!.sections.flatMap { s -> s.lines.map { it.label } }
            assertTrue(how.sections.flatMap { it.lines }.filter { it.kind == Kind.DICE }.all { it.label in card }, "$id: the card says where the dice come from: $card")
        }
        val g = atGap(m("trench-pilgrim", "levitate"), false); val t = g.models[0]
        assertEquals(emptyList(), g.routeTests(t, g.movePlanH(t, Pos(8, 4), budget = 600)!!, dash = false))
    }

    @Test fun `a Leeching Saint takes one DICE off a climb`() {
        fun dice(saint: Boolean) = game(m("trench-pilgrim"), saint).let { g -> g.explainTest(g.models[0], "RISKY CLIMB").dice() }
        assertEquals(-1, dice(true) - dice(false))
    }

    @Test fun `the dash explanation lists Agile and Loping Dash too`() {
        for (mover in listOf(m("trench-pilgrim", "agile"), m("trench-pilgrim", "loping-dash"), m("trench-pilgrim", "frightening-speed", "agile"))) for (saint in listOf(false, true)) {
            val g = game(mover, saint); val t = g.models[0]
            val plan = g.movePlan(t, Pos(2, 4), false, g.dashBudget())!!
            val shown = g.routeTests(t, plan, dash = true).single().second
            assertEquals(SuccessRoll.passChance(g.explainTest(t, "RISKY DASH").dice()).toDouble(), shown, 1e-9, "${mover.abilities} saint=$saint")
        }
    }
}
