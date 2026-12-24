package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-44: a model that shoots better than it fights also counts, a little, the shots its gun cannot take yet; a fighter does not. */
class AiGunPullTest {
    private val data = TestShared.data
    private val rifle = "yeoman+bolt-action-rifle"
    private val w = 60; private val h = 24

    /** The table is open, or has a wall from the top down to y = 15 at x = 20. */
    private fun game(key: String, at: Pos, foe: Pos, wall: Boolean = false, turn: Int = 1): GameState {
        val ms = listOf(ModelState(0, 0, 0, data.model(key), at), ModelState(1, 1, 0, data.model("yeoman"), foe))
        val g = GameState(data, Board(w, h, List(w * h) { if (wall && it % w == 20 && it / w <= 15) Terrain.WALL else Terrain.OPEN }), ms, 5, TestShared.cache, ArrayList())
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.turn = turn; g.beginActivation(g.models[0])
        return g
    }
    private fun ai(pull: Double = GUN_PULL) = HeuristicAi(Personality.BALANCED, gunPull = pull)
    /** Where the first pick ends, or null when it is not a Move or a Dash. */
    private fun pick(g: GameState, pull: Double): Pos? = when (val a = ai(pull).pickAction(g, g.legalActions(), SeededRng(4))) { is Action.Move -> a.to; is Action.Dash -> a.to; else -> null }

    @Test fun `a rifleman shoots best and a model with no gun, or a great sword beside its gun, does not`() {
        val at = Pos(4, 12); val foe = Pos(50, 12)
        assertTrue(ai().shootsBest(game(rifle, at, foe), game(rifle, at, foe).models[0]))
        for (key in listOf("war-wolf", "heretic-priest+great-sword-axe+shotgun")) game(key, at, foe).let { assertFalse(ai().shootsBest(it, it.models[0]), key) }
    }
    @Test fun `a rifleman out of range walks toward the enemy, and did not without it`() {
        val foe = Pos(50, 12)
        for (at in listOf(Pos(4, 12), Pos(10, 4), Pos(14, 8))) for (wall in listOf(false, true)) {
            val with = pick(game(rifle, at, foe, wall), GUN_PULL); val without = pick(game(rifle, at, foe, wall), 0.0)
            assertTrue(with != null && cheb(with, foe) < cheb(at, foe), "$at $wall: $with")
            assertTrue(without == null || cheb(without, foe) > cheb(with, foe), "$at $wall: $without")
        }
    }
    @Test fun `so does a model with a HEAVY gun, which cannot fire in the Activation it moves in (p26)`() {
        val key = "yeoman+machine-gun"; val foe = Pos(50, 12)
        for (at in listOf(Pos(4, 12), Pos(10, 4))) {
            val with = pick(game(key, at, foe), GUN_PULL); val without = pick(game(key, at, foe), 0.0)
            assertTrue(with != null && cheb(with, foe) < cheb(at, foe), "$at: $with")
            assertTrue(without == null || cheb(without, foe) > cheb(with, foe), "$at: $without")
        }
    }
    @Test fun `a fighter chooses the same with and without it`() {
        for (key in listOf("war-wolf", "heretic-priest+great-sword-axe+shotgun")) assertEquals(pick(game(key, Pos(4, 12), Pos(50, 12)), 0.0), pick(game(key, Pos(4, 12), Pos(50, 12)), GUN_PULL), key)
    }
}
