package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SIM-58: a model that stands up has its Movement Characteristic halved for the rest of the Activation (Rulebook p.11, p.23), and the half inch is kept (p.15, Fractions). */
class StandUpMovementTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(id: String, move: Int? = null, vararg ability: String): ModelDef = data.model(id).let { it.copy(move = move ?: it.move, abilities = it.abilities + ability) }

    /** [mover] (side 0) at [at], Down before its Activation unless [up]; the enemy far away or at [enemyAt]. */
    private fun game(mover: ModelDef, at: Pos = p(5, 5), enemy: String = "azeb-skirmisher", enemyAt: Pos = p(38, 5), up: Boolean = false,
                     board: Board = Board(40, 11, List(40 * 11) { Terrain.OPEN })): GameState {
        val models = listOf(ModelState(0, 0, 0, mover, at), ModelState(1, 1, 0, data.model(enemy), enemyAt))
        val g = GameState(data, board, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); if (!up) models[0].status = Status.DOWN
        g.beginActivation(models[0])
        return g
    }

    @Test fun `a Movement of 5 inches halved is 2 and a half, for a Move and a Dash (Rulebook p11, p15)`() {
        val g = game(m("grail-thrall")); val t = g.models[0]
        assertEquals(5, t.def.move); assertTrue(g.act.standingUp)
        assertEquals(250, g.moveBudgetH()); assertEquals(250, g.dashBudgetH())
        assertEquals(250, g.reachAt(t, Pt(t.at.x + 250, t.at.y), g.moveBudgetH()), "2.5\" away")
        assertNull(g.reachAt(t, Pt(t.at.x + 275, t.at.y), g.moveBudgetH()), "2.75\" away")
        val moves = g.legalActions().filterIsInstance<Action.Move>().map { it.to }.toSet()
        assertTrue(p(7, 6) in moves, "2\" and a diagonal step, 2.41\""); assertFalse(p(8, 5) in moves, "3\" away")
        assertEquals(moves, g.legalActions().filterIsInstance<Action.Dash>().map { it.to }.toSet(), "the Dash has the same 2.5\"")
        val whole = game(m("grail-thrall"), up = true)
        assertEquals(500, whole.moveBudgetH(), "not halved when it was Standing")
    }

    @Test fun `a Retreat after standing up has the half inch too (Rulebook p18)`() {
        val g = game(m("grail-thrall"), enemyAt = p(4, 5))
        val ends = g.legalActions().filterIsInstance<Action.Retreat>().map { it.to }.toSet()
        assertTrue(p(7, 6) in ends, "2.41\": $ends"); assertFalse(p(8, 5) in ends)
    }

    @Test fun `an even Movement halves to whole inches as before`() {
        val g = game(m("janissary"))
        assertEquals(300, g.moveBudgetH()); assertEquals(300, g.dashBudgetH())
    }

    @Test fun `Relentless (Court p15) and Dignified Conduct (Mercenaries) are not halved`() {
        assertEquals(500, game(m("desecrated-saint", 5)).moveBudgetH())
        assertEquals(500, game(m("witchburner-antioch", 5)).moveBudgetH())
    }

    @Test fun `Frightening Speed - the Grail Hound stands up at its full Movement, the Corpse Guard does not (Black Grail p15)`() {
        val g = game(m("grail-hound")); val hound = g.models[0]
        assertTrue(g.act.standingUp)
        assertEquals(hound.def.move * 100, g.moveBudgetH())
        assertEquals(g.chargeReachH(hound, 3, standing = false), g.chargeReachH(hound, 3, standing = true))
        val guard = game(m("corpse-guard"))
        assertEquals(guard.models[0].def.move * 50, guard.moveBudgetH())
    }

    @Test fun `Slow caps the Dash at 3 inches after the half (Mercenaries p11)`() {
        assertEquals(250, game(m("scripture-guardian", 5)).dashBudgetH())
        val fast = game(m("scripture-guardian", 8))
        assertEquals(400, fast.moveBudgetH()); assertEquals(300, fast.dashBudgetH())
        assertNotNull(fast.dashLimit(fast.models[0], standing = true)); assertNull(fast.dashLimit(m0(5), standing = true))
    }
    private fun m0(move: Int) = ModelState(9, 0, 9, m("scripture-guardian", move), p(1, 1))

    /** Ground 4" high with a gap of 2", 4" deep, one cell ahead of the model at (4, 3) (as in [JumpTest]). */
    private val gap = Board(20, 7, List(20 * 7) { Terrain.OPEN }, List(20 * 7) { if (it % 20 in 5..6) 0 else 4 })

    @Test fun `a 2 inch gap is wider than half of a halved Movement of 6 (Rulebook p20)`() {
        fun crosses(up: Boolean) = game(m("janissary"), p(4, 3), enemyAt = p(19, 0), up = up, board = gap).let { g -> g.legalActions().any { it is Action.Move && it.to == p(7, 3) } }
        assertTrue(crosses(up = true), "2\" is no more than 3\""); assertFalse(crosses(up = false), "2\" is more than 1.5\"")
    }

    @Test fun `the jumps shown for a Down model before it is chosen are those it will have (Rulebook p20)`() {
        val g = game(m("janissary"), p(4, 3), enemyAt = p(19, 0), up = true, board = gap)
        val t = g.models[0]; g.active = null; t.status = Status.DOWN
        assertTrue(g.standsUp(t)); assertFalse(p(7, 3) in g.moveCellsH(t, g.moveAllowanceH(t, g.standsUp(t))))
        t.status = Status.ACTIVE; assertTrue(p(7, 3) in g.moveCellsH(t, g.moveAllowanceH(t, g.standsUp(t))))
    }

    /** A Bull with an Iron Wall Kalkan in contact with an enemy straight to its right. */
    private fun push(up: Boolean, move: Int = 6, wallAt: Int? = null): GameState {
        val cells = List(40 * 11) { if (it % 40 == wallAt) Terrain.WALL else Terrain.OPEN }
        val bull = data.model("brazen-bull+iron-wall-kalkan").copy(move = move)
        val at = game(bull, p(4, 5), "janissary", p(7, 5)).let { g -> g.ring(g.models[1].pos, 3).first { g.contact(it, g.models[0], g.models[1]) && it.y == 5 && it.x < 7 } }
        return game(bull, at, "janissary", p(7, 5), up, Board(40, 11, cells))
    }
    private fun GameState.pushed(): Int { apply(legalActions().filterIsInstance<Action.Cast>().single { it.spell == "othismos" }, ScriptedRng(List(40) { 1 })); return models[1].pos.x - 7 }

    @Test fun `Othismos pushes up to the Movement Characteristic, halved after standing up (Sultanate p20)`() {
        assertEquals(6, push(up = true).pushed()); assertEquals(3, push(up = false).pushed())
        assertEquals(2, push(up = false, move = 5).pushed(), "2.5\": two whole steps")
    }

    @Test fun `the AI's Othismos ends where the push does`() {
        // terrain 4" ahead of the enemy: only the whole Movement crushes it
        for ((up, end) in listOf(true to OthismosEnd.CRUSHED, false to OthismosEnd.SPENT)) {
            val g = push(up, wallAt = 12)
            assertEquals(end, g.othismosEnd(g.models[0], g.models[1]))
            val moved = g.pushed()
            assertEquals(end == OthismosEnd.CRUSHED, g.log!!.any { "crushed" in it }, g.log.toString())
            assertEquals(if (up) 4 else 3, moved)
        }
    }
}
