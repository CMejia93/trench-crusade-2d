package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-3: the Mercenaries' rules (Mercenaries compendium V1.1). Batch 1: the Witchburner (p.10). */
class MercenariesSimTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, cells: List<Terrain> = List(240) { Terrain.OPEN }): GameState {
        val b = Board(30, 8, cells, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private val wb = "witchburner-antioch"

    @Test fun `Dignified Conduct - no Dash, no halved Movement when standing up, never a forced move`() {
        val g = game(Triple(0, m(wb), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertTrue(g.legalActions().none { it is Action.Dash })
        assertTrue(g.cannotBeMoved(g.models[0]))
        val down = game(Triple(1, m("azeb-skirmisher"), p(25, 3)), Triple(0, m(wb), p(3, 3)))
        down.models[1].status = Status.DOWN
        down.models[0].activated = true
        down.beginActivation(down.models[1])
        assertFalse(down.act.standingUp, "the Movement is not halved")
    }

    @Test fun `Divine Judgement - an 18 inch FIRE attack without Line of Sight that never takes a model Out of Action`() {
        val wall = List(240) { i -> if (i % 30 == 10) Terrain.WALL else Terrain.OPEN }
        val g = game(Triple(0, m(wb), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(15, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), cells = wall)
        assertFalse(g.sees(g.models[0], g.models[1]))
        val dj = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "divine-judgement" }
        assertEquals(listOf(1), dj.map { it.targetId }, "within 18 inches, out of sight")
        g.apply(dj.single(), ScriptedRng(List(60) { 6 }))
        assertEquals(Status.DOWN, g.models[1].status)
    }

    @Test fun `Found Guilty - a Gavel of Justice Injury Roll places 1 extra Blood Marker on a Fallen model`() {
        val g = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("heretic-trooper"), p(6, 3)))
        g.apply(g.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(3) { 4 } + List(30) { 1 }))
        val o = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        o.apply(o.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(3) { 4 } + List(30) { 1 }))
        assertEquals(o.models[1].blood + 1, g.models[1].blood)
    }

    @Test fun `Elitist - may Move away from non-ELITE enemies, not from ELITE ones`() {
        val g = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        assertTrue(g.legalActions().any { it is Action.Move })
        val e = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("yuzbasi"), p(6, 3)))
        assertTrue(e.legalActions().none { it is Action.Move })
    }
}
