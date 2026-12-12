package tc.engine.sim

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AllyMovementTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)

    /** A one-cell-wide corridor 14 long: the only way past a model is through it. */
    private fun corridor(): Board {
        // 2" wide: a 32mm base (1.26") cannot stop in a 1" corridor (Rulebook p.15, Model Placement)
        val w = 14; val h = 4
        return Board(w, h, List(w * h) { i -> if (i / w in 1..2) Terrain.OPEN else Terrain.WALL })
    }

    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, corridor(), models, 4, cache)
    }

    @Test fun aModelMovesThroughAFriendButCannotStopOnIt() {
        val g = game(Triple(0, "janissary", Pos(1, 1)), Triple(0, "janissary", Pos(4, 1)))
        val cells = g.moveCells(g.models[0], 8)
        assertTrue(Pos(8, 1) in cells, "reaches the far side of the ally")
        assertFalse(Pos(4, 1) in cells, "cannot stop on the ally")
        assertFalse(Pos(3, 1) in cells && Pos(4, 1) in cells)
        val plan = assertNotNull(g.movePlan(g.models[0], Pos(8, 1), budget = 8))
        assertTrue(Pos(4, 1) in plan.cells, "the route passes over the ally's cell")
        assertEquals(7, plan.cost)
    }

    @Test fun anEnemyStillBlocksTheWay() {
        val g = game(Triple(0, "janissary", Pos(1, 1)), Triple(1, "azeb-skirmisher", Pos(7, 1)))
        val cells = g.moveCells(g.models[0], 12)
        assertFalse(cells.any { it.x >= 6 }, "nothing at or beyond the enemy, or within 1\" of it: $cells")
    }

    @Test fun aChargeCanRunPastAFriendToTheEnemyBehindIt() {
        val g = game(Triple(0, "janissary", Pos(1, 1)), Triple(0, "azeb-skirmisher", Pos(4, 1)), Triple(1, "azeb-skirmisher", Pos(8, 1)))
        val plan = assertNotNull(g.chargePlan(g.models[0], g.models[2]), "no charge route past the ally")
        assertTrue(Pos(4, 1) in plan.cells)
        assertTrue(plan.cells.last() != Pos(4, 1))
        assertTrue(g.touch(plan.cells.last(), g.models[0], g.models[2]))
    }

    @Test fun aRetreatCanAlsoPassAFriend() {
        val g = game(Triple(0, "janissary", Pos(5, 1)), Triple(1, "azeb-skirmisher", Pos(6, 1)), Triple(0, "azeb-skirmisher", Pos(3, 1)))
        val cells = g.retreatCells(g.models[0], 6)
        assertTrue(cells.any { it.x < 3 }, "retreats past the friend: $cells")
        assertFalse(Pos(3, 1) in cells)
    }

    @Test fun aMoveThatStopsPartWayNeverEndsOnAFriend() {
        // a sheer 2" step straight after the friend: a failed Risky climb stops the move where it stands, which must not be the friend's cell
        val w = 14; val h = 4
        val board = Board(w, h, List(w * h) { i -> if (i / w !in 1..2) Terrain.WALL else Terrain.OPEN }, List(w * h) { i -> if (i / w in 1..2 && i % w in 5..9) 2 else 0 })
        var stopped = 0
        for (seed in 1L..80L) {
            val models = listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(1, 1)), ModelState(1, 0, 1, data.model("janissary"), Pos(4, 1)))
            val g = GameState(data, board, models, 4, cache)
            val rng = tc.engine.dice.SeededRng(seed)
            g.startTurn(rng); g.beginActivation(models[0], rng)
            g.apply(Action.Move(Pos(5, 1)), rng)
            if (models[0].pos != Pos(5, 1)) stopped++
            assertTrue(g.invariantViolations().isEmpty(), "seed $seed: ${g.invariantViolations()} (model at ${models[0].pos})")
        }
        assertTrue(stopped > 0, "the climb never failed in 80 tries, so the case was not exercised")
    }
}
