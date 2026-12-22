package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SCENARIOS-7 P5: the AI's shooters make for a platform they would have a better shot from (Rulebook p.21, Elevated Position; p.29, raised levels), also when
 * it is more than one Move away; its fighters do not. The table: a 3" bank hides an enemy from everyone on the ground, a 5" platform with steps looks over it.
 */
class AiPlatformTest {
    private val data = TestShared.data
    private val w = 40; private val h = 24
    private val platform = Pos(12, 4)
    private val heights = List(w * h) { i ->
        val x = i % w; val y = i / w
        when { x == 19 -> 3; x in 11..14 && y in 3..6 -> 5; x in 11..14 && y in 7..10 -> 11 - y; else -> 0 }
    }
    private val shooter: ModelDef = data.model("azeb-skirmisher").copy(ranged = 1, melee = 0)

    /** Where the model ends after its first pick, or its start when the pick is not a Move or a Dash. */
    private fun firstMove(def: ModelDef, pull: Double, turn: Int = 1): Pos {
        val ms = listOf(ModelState(0, 0, 0, def, Pos(3, 14)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(26, 8)))
        val g = GameState(data, Board(w, h, List(w * h) { Terrain.OPEN }, heights), ms, 5, TestShared.cache)
        g.turn = turn - 1; g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        assertEquals(turn, g.turn)
        return when (val a = HeuristicAi(Personality.BALANCED, pull).pickAction(g, g.legalActions(), SeededRng(4))) { is Action.Move -> a.to; is Action.Dash -> a.to; else -> ms[0].pos }
    }

    @Test fun `the platform is one the AI looks at and the bank is not`() {
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, heights)
        assertTrue(b.platformSpots.isNotEmpty() && b.platformSpots.all { it.x in 11..14 && it.y in 3..6 }, "${b.platformSpots}")
    }

    @Test fun `a shooter heads for a platform it could shoot from`() {
        val with = firstMove(shooter, HEIGHT_PULL); val without = firstMove(shooter, 0.0)
        assertTrue(cheb(with, platform) < cheb(without, platform), "with $with, without $without")
    }

    @Test fun `a fighter and a shooter in the last Turn are not drawn to it`() {
        val fighter = shooter.copy(ranged = 0, melee = 1)
        assertEquals(firstMove(fighter, 0.0), firstMove(fighter, HEIGHT_PULL))
        assertEquals(firstMove(shooter, 0.0, turn = 5), firstMove(shooter, HEIGHT_PULL, turn = 5))
    }
}
