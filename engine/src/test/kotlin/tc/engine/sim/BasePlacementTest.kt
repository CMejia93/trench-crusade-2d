package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * P3a of docs/tabletop-movement-v1.1.md: a base never stops where it would reach into Impassable terrain or a sheer surface above it (Rulebook p.15,
 * Model Placement), and passes only through openings at least half its base wide (p.19). This is what kept large models out of walls in the HD-2D view.
 */
class BasePlacementTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(board: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private fun board(w: Int = 20, h: Int = 11, walls: Set<Pos> = emptySet(), heights: Map<Pos, Int> = emptyMap()): Board =
        Board(w, h, List(w * h) { i -> if (Pos(i % w, i / w) in walls) Terrain.WALL else Terrain.OPEN }, List(w * h) { i -> heights[Pos(i % w, i / w)] ?: 0 })

    /** A wall along column 10. */
    private val wall = (0 until 11).map { Pos(10, it) }.toSet()

    @Test fun `p15 a 50mm Praetor stands flush against a wall, never in it`() {
        val g = game(board(walls = wall), Triple(0, "praetor", p(5, 5)), Triple(0, "wretched", p(5, 8)))
        val praetor = g.models[0]
        val cells = g.moveCells(praetor, 6)
        assertTrue(p(9, 5) in cells && p(8, 5) in cells)
        val spot = assertNotNull(g.standAt(p(9, 5), praetor), "it stands flush against the wall")
        assertTrue(spot.x / 100.0 + g.rad(praetor) <= 10.0 + Geometry.EPS, "its base does not reach into the wall: $spot")
        assertNull(g.standAt(p(9, 5), praetor)?.takeIf { it.x > 900 }, "no spot further right fits")
        assertTrue(g.fits(p(9, 8), g.models[1]), "a 25mm base fits on the cell beside the wall")
    }

    @Test fun `p15 a big base cannot stop against a sheer surface above it`() {
        val cliff = (0 until 11).associate { Pos(10, it) to 3 }
        val g = game(board(heights = cliff), Triple(0, "brazen-bull", p(5, 5)))
        assertFalse(g.fits(p(9, 5), g.models[0]), "a 60mm base reaches 0.68\" into a 3\" cliff")
        assertTrue(g.fits(p(8, 5), g.models[0]))
    }

    @Test fun `p19 a 1 inch corridor lets a 50mm base through but not a 60mm one, and neither can stop in it`() {
        // two walls with a one-cell gap at row 5
        val walls = (0 until 11).filter { it != 5 }.map { Pos(10, it) }.toSet()
        val b = board(walls = walls)
        val praetor = game(b, Triple(0, "praetor", p(5, 5)))
        val reach = praetor.moveCells(praetor.models[0], 12)
        assertTrue(reach.any { it.x >= 12 }, "half of a 50mm base (0.98\") fits through a 1\" opening")
        assertFalse(p(10, 5) in reach, "but it cannot finish in an opening narrower than its base")
        val bull = game(b, Triple(0, "brazen-bull", p(5, 5)))
        assertTrue(bull.moveCells(bull.models[0], 12).none { it.x >= 10 }, "half of a 60mm base (1.18\") does not")
    }

    @Test fun `p15 a charge never lands a big base inside a wall`() {
        val g = game(board(walls = wall), Triple(0, "praetor", p(4, 5)), Triple(1, "wretched", p(9, 5)))
        val plan = g.chargePlan(g.models[0], g.models[1])
        if (plan != null) assertTrue(plan.cells.all { g.squeezes(it, g.models[0]) } && g.fits(plan.cells.last(), g.models[0]))
    }

    @Test fun `p77 models deploy wholly within their Deployment Zone`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("brazen-bull")), Warband("b", listOf("janissary")), true, Scenario.SKIRMISH, ArrayList())
        val bull = g.models.first { it.side == 0 }
        val zone = Deployment.zoneCells(g, 0).toSet()
        val cells = Deployment.allowedCells(g, bull)
        assertTrue(cells.isNotEmpty())
        assertTrue(cells.filter { it in zone }.all { g.whollyIn(it, bull, zone) && g.fits(it, bull) })
    }
}
