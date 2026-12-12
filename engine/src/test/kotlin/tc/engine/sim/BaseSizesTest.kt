package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Base sizes on the one-inch grid: contact, placement and charge landing follow the base, small bases stay on the plain grid. */
class BaseSizesTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>, sizes: Boolean = true): GameState {
        val b = Board(30, 9, List(270) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.baseSizes = sizes
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `clearance is the distance at which two bases touch, on the grid`() {
        assertEquals(1, Sizes.clearance(25, 25)); assertEquals(1, Sizes.clearance(32, 32)); assertEquals(1, Sizes.clearance(25, 32))
        assertEquals(2, Sizes.clearance(25, 50)); assertEquals(2, Sizes.clearance(40, 40)); assertEquals(2, Sizes.clearance(50, 50))
        assertEquals(2, Sizes.clearance(32, 60)); assertEquals(3, Sizes.clearance(60, 60))
        assertTrue(Sizes.covers(50, 1, 0) && !Sizes.covers(50, 1, 1) && !Sizes.covers(25, 1, 0))
    }

    @Test fun `small models keep the plain grid and a large base is reached from further away`() {
        val g = game(Triple(0, "janissary", p(5, 4)), Triple(1, "janissary", p(6, 4)), Triple(1, "janissary", p(8, 4)), Triple(1, "praetor", p(5, 6)))
        assertTrue(g.near(g.models[0], g.models[1])); assertFalse(g.near(g.models[0], g.models[2]))
        assertTrue(g.near(g.models[0], g.models[3]), "a 50mm Praetor two cells off touches a 32mm model")
        val off = game(Triple(0, "janissary", p(5, 4)), Triple(1, "praetor", p(5, 6)), sizes = false)
        assertFalse(off.near(off.models[0], off.models[1]), "with base sizes off it is a plain grid")
    }

    @Test fun `a base cannot overlap another and a large model charges to its own contact distance`() {
        val g = game(Triple(0, "janissary", p(2, 4)), Triple(1, "praetor", p(12, 4)))
        val big = g.models[1]; val small = g.models[0]
        assertTrue(g.crowded(p(11, 4), small) && g.crowded(p(13, 4), small) && !g.crowded(p(10, 4), small))
        assertFalse(g.crowded(p(13, 5), small), "on the diagonal cell a 32mm base finds a spot clear of the 50mm one (bases stand anywhere in their cell, P3)")
        val plan = g.chargePlan(small, big)!!
        assertEquals(2, cheb(plan.cells.last(), big.pos), "the charger stops where the bases touch")
        assertTrue(g.moveCells(small, 12).none { g.touch(it, small, big) }, "a Move cannot end within 1\" of an enemy (p.17), measured between the bases")
        assertTrue(g.moveCells(small, 12).contains(p(9, 4)))
    }

    @Test fun `deployment keeps bases apart and undeployed models take no room`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("praetor", "janissary")), Warband("b", listOf("janissary")), aOnLeft = true)
        val praetor = g.models[0]; val jan = g.models[1]
        val zone = Deployment.allowedCells(g, jan)
        assertTrue(p(0, 0) in zone, "a model still to be deployed (off the table at -1,-1) does not block the corner")
        praetor.pos = p(1, 4)
        val after = Deployment.allowedCells(g, jan)
        assertTrue(p(1, 5) !in after && p(2, 4) !in after && p(0, 4) !in after, "cells where a 32mm base would overlap the Praetor's are taken")
        assertTrue(p(1, 6) in after && p(0, 0) in after)
    }
}
