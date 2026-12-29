package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-3 (docs/plans/2026-12-12-obstacle-placement-and-squeezing.md). Rulebook V1.1 p.19: terrain up to 1" high is crossed as Open terrain, the players
 * decide which surfaces can be stood on (sandbags, hedges, low walls and solid objects: no; rubble and rocks: yes), and a model passes an opening only if
 * half its base fits, along the way as well as at the cells. p.15, Model Placement: a base may not overlap terrain it cannot stand in.
 */
class ObstacleSqueezeTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private val w = 20; private val h = 11

    private fun game(board: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    /** A 1" high line of `look` down column 10. */
    private fun line(look: Look, cells: Set<Pos> = (0 until h).map { p(10, it) }.toSet()): Board {
        val at = { i: Int -> Pos(i % w, i / w) in cells }
        return Board(w, h, List(w * h) { if (at(it)) Terrain.COVER else Terrain.OPEN }, obstacles = List(w * h) { if (at(it)) 1 else 0 },
            looks = List(w * h) { if (at(it)) look else Look.NONE })
    }

    private fun walls(cells: Set<Pos>): Board = Board(w, h, List(w * h) { if (Pos(it % w, it / w) in cells) Terrain.WALL else Terrain.OPEN })

    @Test fun `p19 a model crosses a sandbag line in one move but cannot stop on it`() {
        val g = game(line(Look.SANDBAGS), Triple(0, "azeb-skirmisher", p(7, 5)))
        val m = g.models[0]
        val cells = g.moveCells(m, 6)
        assertFalse(p(10, 5) in cells, "no stopping on top of the bags")
        assertFalse(g.fits(p(10, 5), m), "nor deploying there")
        assertTrue(p(11, 5) in cells && p(9, 5) in cells, "it crosses the 1\" line and stands in contact on either side")
        val spot = assertNotNull(g.standAt(p(9, 5), m))
        assertTrue(spot.x / 100.0 + g.rad(m) <= 10.0 + Geometry.EPS, "its base touches the bags without reaching into them: $spot")
    }

    @Test fun `p19 hedges, low walls, barrels and crates cannot be stood on either`() {
        for (look in listOf(Look.HEDGE, Look.STONE_WALL, Look.BARREL, Look.CRATES)) {
            val g = game(line(look), Triple(0, "azeb-skirmisher", p(7, 5)))
            assertFalse(g.fits(p(10, 5), g.models[0]), "$look")
            assertTrue(p(11, 5) in g.moveCells(g.models[0], 6), "$look is still crossed")
        }
    }

    @Test fun `p19 rubble and rocks stay standable, and give no Cover to a model on top in plain view`() {
        for (look in listOf(Look.DEBRIS, Look.ROCKS)) {
            val g = game(line(look), Triple(0, "azeb-skirmisher", p(7, 5)), Triple(1, "azeb-skirmisher", p(3, 5)))
            assertTrue(p(10, 5) in g.moveCells(g.models[0], 6), "$look")
            assertFalse(g.inCover(g.models[1], g.models[0], tPos = p(10, 5)), "$look")
        }
    }

    @Test fun `p15 a 40mm base cannot stand overlapping a barrel`() {
        val g = game(line(Look.BARREL, setOf(p(10, 5))), Triple(0, "mech-infantry", p(5, 5)))
        val m = g.models[0]
        assertFalse(Geometry.place(g.board, Pt.centreOf(p(9, 5)), g.rad(m)).ok, "centred beside the barrel it would reach 0.29\" into it")
        val spot = assertNotNull(g.standAt(p(9, 5), m), "a spot further from the barrel fits")
        assertTrue(spot.x / 100.0 + g.rad(m) <= 10.0 + Geometry.EPS, "$spot")
    }

    @Test fun `p19 no slipping diagonally between two walls that meet at a corner`() {
        // the top-left pocket is closed by column 10 (rows 0-5) and row 6 (columns 0-9); only the corner between (10,6) and (9,5) would let it out
        val pocket = walls((0..5).map { p(10, it) }.toSet() + (0..9).map { p(it, 6) }.toSet())
        for (id in listOf("azeb-skirmisher", "janissary", "mech-infantry", "brazen-bull")) {
            val g = game(pocket, Triple(0, id, p(5, 3)))
            val reach = g.moveCells(g.models[0], 12)
            assertTrue(reach.isNotEmpty(), "$id moves inside the pocket")
            assertTrue(reach.none { it.x >= 10 || it.y >= 6 }, "$id squeezed out through a zero-width corner: ${reach.filter { it.x >= 10 || it.y >= 6 }}")
        }
    }

    @Test fun `p19 a charge does not cut through a wall corner either`() {
        val pocket = walls((0..5).map { p(10, it) }.toSet() + (0..9).map { p(it, 6) }.toSet())
        val g = game(pocket, Triple(0, "azeb-skirmisher", p(8, 4)), Triple(1, "azeb-skirmisher", p(12, 8)))
        assertNull(g.chargePlan(g.models[0], g.models[1]), "the only way to the target is through the corner")
    }

    @Test fun `p19 the any-angle shortcut keeps half the base clear along the line`() {
        val g = game(walls(setOf(p(10, 5))), Triple(0, "azeb-skirmisher", p(5, 5)))
        val cm = g.board.clearanceFor(25)
        assertFalse(cm.lineClear(Pt.centreOf(p(9, 4)), Pt.centreOf(p(11, 6))), "the line runs over the wall's corner")
        assertTrue(cm.lineClear(Pt.centreOf(p(9, 3)), Pt.centreOf(p(11, 3))), "a line clear of it")
        assertTrue(cm.passesBetween(p(9, 4), p(10, 4)) && !cm.passesBetween(p(9, 5), p(10, 5)))
    }
}
