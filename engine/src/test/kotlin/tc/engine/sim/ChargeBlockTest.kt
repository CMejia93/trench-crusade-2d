package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-286: why an enemy in sight within 12" cannot be Charged ([chargeBlocks]), one case for each reason. */
class ChargeBlockTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, setUp: (GameState) -> Unit = {}): GameState {
        val b = Board(30, 7, List(210) { Terrain.OPEN })
        val g = GameState(data, b, ms.mapIndexed { i, (s, d, at) -> ModelState(i, s, i, d, at) }, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); setUp(g); g.beginActivation(g.models[0])
        return g
    }
    private fun m(id: String) = data.model(id)
    private val raider = m("anointed-heretic-raider")
    private fun GameState.charges() = legalActions().filterIsInstance<Action.Charge>().map { it.targetId }.toSet()

    @Test fun `a Move uses up the Charge, a Dash does not (Rulebook p17)`() {
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(1, raider, p(13, 3)))
        assertEquals(setOf(1), g.charges()); assertTrue(g.chargeBlocks().isEmpty())
        g.apply(Action.Dash(p(5, 3)), ScriptedRng(List(8) { 6 }))
        assertEquals(setOf(1), g.charges(), "still legal after the Dash"); assertTrue(g.chargeBlocks().isEmpty())
        g.apply(Action.Move(p(6, 3)), SeededRng(1))
        assertEquals(mapOf(1 to ChargeBlock.MOVED), g.chargeBlocks())
    }

    @Test fun `a shot with a weapon that is not ASSAULT rules out the Charge (Rulebook p17)`() {
        val g = game(Triple(0, m("lazarist-prophet+bolt-action-rifle"), p(3, 3)), Triple(1, raider, p(13, 3)))
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first(), ScriptedRng(List(20) { 1 }))
        assertEquals(mapOf(1 to ChargeBlock.SHOT), g.chargeBlocks())
    }

    @Test fun `a model within 1 inch of an enemy may not Charge another (Rulebook p17)`() {
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(1, raider, p(4, 3)), Triple(1, raider, p(10, 3)))
        assertTrue(g.charges().isEmpty()); assertEquals(ChargeBlock.ENGAGED, g.chargeBlocks()[2])
    }

    @Test fun `an enemy on the way is the one to Charge (Rulebook p18)`() {
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(1, raider, p(8, 3)), Triple(1, m("anointed-heretic-raider"), p(12, 4)))
        assertEquals(setOf(1), g.charges()); assertEquals(mapOf(2 to ChargeBlock.IN_THE_WAY), g.chargeBlocks())
    }

    @Test fun `no clear way at all and the climb over 12 inches (Rulebook p18, p19)`() {
        val b = Board(30, 7, List(210) { Terrain.OPEN }, List(210) { if (it % 30 >= 13) 4 else 0 })
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, m("lazarist-prophet"), p(3, 3)), ModelState(1, 1, 0, raider, p(13, 3))), 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        assertTrue(g.charges().isEmpty()); assertEquals(mapOf(1 to ChargeBlock.NO_WAY), g.chargeBlocks())
    }

    @Test fun `Maw of Comparison stops the Charge at an enemy with a friend beside it (Court p29)`() {
        val saint = m("desecrated-saint").let { it.copy(abilities = it.abilities + "maw-of-comparison") }
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(1, saint, p(8, 3)), Triple(1, raider, p(9, 5)))
        assertTrue(g.envyBlocks(g.models[0], g.models[1]), "the case holds")
        assertEquals(ChargeBlock.RULE, g.chargeBlocks()[1])
    }

    @Test fun `nothing after a Charge, nor for an enemy that is hidden or over 12 inches away`() {
        val far = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(1, raider, p(20, 3)))
        assertTrue(far.chargeBlocks().isEmpty())
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(1, raider, p(9, 3)), Triple(1, raider, p(14, 1)))
        g.models[2].hidden = true
        g.act.movedOrCharged = true
        assertEquals(setOf(1), g.chargeBlocks().keys)
        g.act.charged = true
        assertTrue(g.chargeBlocks().isEmpty())
    }
}
