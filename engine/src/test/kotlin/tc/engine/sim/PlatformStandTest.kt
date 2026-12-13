package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * MOVE-4 (docs/plans/2026-12-13-movement-and-screen-fixes.md), Rulebook p.15, Model Placement: a model may stand with part of its base "in the air"
 * as long as more than half of the base is on the battlefield or in terrain. The Corner ruin's 3" floor is an L of three cells in the corner of two walls;
 * a 50 mm base (the Sorcerer) fits there only with its centre on the corner of the cells, three quarters of it on the floor.
 */
class PlatformStandTest {
    private val data = TestShared.data

    /** The Corner ruin of TerrainPieces, alone on a small table: walls along row 0 and column 0, the 3" floor at (1,1), (2,1), (1,2). */
    private fun cornerRuin(): Board {
        val w = 8; val h = 8
        val heights = mapOf(Pos(1, 1) to 3, Pos(2, 1) to 3, Pos(1, 2) to 3, Pos(3, 1) to 2, Pos(4, 1) to 1, Pos(1, 3) to 2, Pos(1, 4) to 1)
        return Board(w, h, List(w * h) { i -> if (i % w == 0 || i / w == 0) Terrain.WALL else Terrain.OPEN }, List(w * h) { i -> heights[Pos(i % w, i / w)] ?: 0 })
    }

    private fun game(b: Board, id: String, at: Pos): GameState {
        val m = ModelState(0, 0, 0, data.model(id), at)
        val g = GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1))
        return g
    }

    @Test fun `p15 a 50mm base stands on the Corner ruin floor with three quarters of it on the floor`() {
        val b = cornerRuin()
        val g = game(b, "sorcerer", Pos(5, 5))
        val m = g.models[0]
        assertTrue(g.fits(Pos(1, 1), m), "the Sorcerer can stand on the 3\" floor")
        val spot = assertNotNull(g.standAt(Pos(1, 1), m))
        assertEquals(Pos(1, 1), spot.cell, "its centre stays on the floor's cell, so it stands at 3\"")
        assertEquals(3.0, g.standing(spot.cell))
        val r = g.rad(m)
        assertTrue(spot.x / 100.0 - r >= 1.0 - Geometry.EPS && spot.y / 100.0 - r >= 1.0 - Geometry.EPS, "clear of both walls: $spot")
        assertTrue(Geometry.fractionIn(spot, r) { b.inBounds(it) && b.heightAt(it) >= 2 } > 0.5, "more than half of it on the floor")
    }

    @Test fun `p15 the edge spots are used only where no lattice spot fits`() {
        val b = cornerRuin()
        val g = game(b, "wretched", Pos(5, 5))
        val spot = assertNotNull(g.standAt(Pos(1, 1), g.models[0]))
        assertTrue(spot.x % Geometry.LATTICE == 0 && spot.y % Geometry.LATTICE == 0, "a 25 mm base keeps a lattice spot: $spot")
        val open = game(Board(5, 5, List(25) { Terrain.OPEN }), "sorcerer", Pos(2, 2))
        assertEquals(Pt.centreOf(Pos(2, 2)), open.standAt(Pos(2, 2), open.models[0]), "open ground: the cell centre, as before")
    }

    @Test fun `p15 beside a straight ledge the base stands on the ground, flush against the face`() {
        // a 3" platform on columns 0-2: along a straight edge, more than half of a base is on the platform only when its centre is, so a base in
        // column 3 stands on the ground at 0", touching the face (an edge spot 0.99" into its cell), never on the platform
        val w = 8; val h = 5
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> if (i % w <= 2) 3 else 0 })
        val g = game(b, "sorcerer", Pos(6, 2))
        val m = g.models[0]
        val ground = assertNotNull(g.standAt(Pos(3, 2), m), "it fits beside the face")
        assertEquals(0.0, g.standing(ground.cell))
        assertTrue(ground.x / 100.0 - g.rad(m) >= 3.0 - Geometry.EPS, "its base does not reach into the 3\" face: $ground")
        val top = assertNotNull(g.standAt(Pos(2, 2), m), "on the platform's edge cell it hangs over the drop and stands")
        assertEquals(3.0, g.standing(top.cell))
    }
}
