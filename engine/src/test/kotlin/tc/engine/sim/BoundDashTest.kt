package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * MOVE-10. Rulebook p.26, PILGRIM (and Envious, Court p.28, in the same words): a Dash "must end the move as close as possible to an enemy model that was
 * visible to this model at the start of the move". Any one visible enemy, the player's choice, measured in inches between the bases.
 */
class BoundDashTest {
    private val data = TestShared.data
    private val pilgrim = data.model("trench-pilgrim")
    private val fiend = data.model("yoke-fiend").let { it.copy(abilities = it.abilities + "envious") }
    private val home = Pos(20, 20)

    private fun game(def: ModelDef, vararg enemies: Pos, wall: Set<Pos> = emptySet()): GameState {
        val b = Board(48, 48, List(48 * 48) { if (Pos(it % 48, it / 48) in wall) Terrain.WALL else Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, def, home)) + enemies.mapIndexed { i, p -> ModelState(i + 1, 1, i, data.model("azeb-skirmisher"), p) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList(), Scenario.SKIRMISH)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun GameState.dashes() = legalActions().filterIsInstance<Action.Dash>().map { it.to }.toSet()
    private fun GameState.gapAt(p: Pt, e: ModelState) = Geometry.edgeDistance(p, rad(models[0]), standing(p.cell), e.at, rad(e), standing(e.pos))

    @Test fun `Rulebook p26 and Court p28 - a bound Dash may head for the farther of two visible enemies`() {
        for (def in listOf(pilgrim, fiend)) {
            val g = game(def, Pos(30, 20), Pos(20, 34))
            assertEquals(setOf(Pos(26, 20), Pos(20, 26)), g.dashes(), def.id)
        }
    }

    @Test fun `Rulebook p26 - of the cells as many whole cells away, only the nearest in inches is kept`() {
        val g = game(pilgrim, Pos(30, 25))
        // (26, 20) and (25, 23) are both 5 cells from the enemy, but the second ends an inch nearer
        assertTrue(listOf(Pos(26, 20), Pos(25, 23)).all { it in g.moveCells(g.models[0], 6) && cheb(it, Pos(30, 25)) == 5 })
        assertEquals(setOf(Pos(25, 23)), g.dashes())
    }

    @Test fun `Rulebook p26 - an enemy out of sight does not count`() {
        val g = game(pilgrim, Pos(30, 20), Pos(20, 34), wall = (10..30).map { Pos(it, 30) }.toSet())
        assertFalse(g.sees(g.models[0], g.models[2]))
        assertEquals(setOf(Pos(26, 20)), g.dashes())
    }

    @Test fun `Rulebook p26 - the Dash field keeps the points nearest each visible enemy, and only those are legal`() {
        for (def in listOf(pilgrim, fiend)) {
            val g = game(def, Pos(30, 20), Pos(20, 34)); val m = g.models[0]
            val free = g.reachField(m, m.at, g.dashBudgetH(), MoveMode.MOVE).points().keys
            val ends = g.reachField(m, m.at, g.dashBudgetH(), MoveMode.DASH).points().keys
            val best = g.models.drop(1).map { e -> free.minOf { g.gapAt(it, e) } }
            val want = free.filter { p -> g.models.drop(1).indices.any { i -> g.gapAt(p, g.models[i + 1]) <= best[i] + Geometry.EPS } }.toSet()
            assertEquals(want, ends, def.id)
            assertTrue(ends.any { it.cell.x >= 25 } && ends.any { it.cell.y >= 25 }, "$ends")
            for (p in free) assertEquals(p in ends, g.pointMoveLegal(m, Action.Dash(p.cell, p)), "${def.id} $p")
            val end = ends.maxBy { it.y }
            assertFalse(g.pointMoveLegal(m, Action.Dash(end.cell, end, listOf(Pt(2100, 2100)))), "a bound Dash takes no ghosts")
            g.apply(Action.Dash(end.cell, end), ScriptedRng(listOf(6, 6)))
            assertEquals(end, m.at, def.id)
        }
    }
}
