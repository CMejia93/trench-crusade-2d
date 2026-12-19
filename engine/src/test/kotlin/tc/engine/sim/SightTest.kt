package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Phase 4 of docs/tabletop-movement-v1.1.md: Line of Sight from a model's eyes to any part of the target's body (Rulebook V1.1 p.15, "Line of Sight",
 * "Partial Line of Sight", "Points on the battlefield"), Cover from a terrain piece the target touches that partially blocks it (p.19, "Cover"), and
 * BLAST hitting the models that see the point (p.24).
 */
class SightTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(board: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    /** A 20x11 table; `pieces` maps cells to (kind, obstacle height); `ground` raises cells. */
    private fun board(pieces: Map<Pos, Pair<Terrain, Int>> = emptyMap(), ground: Map<Pos, Int> = emptyMap(), smoke: Set<Pos> = emptySet()): Board {
        val w = 20; val h = 11
        fun at(i: Int) = Pos(i % w, i / w)
        return Board(w, h, List(w * h) { pieces[at(it)]?.first ?: Terrain.OPEN }, List(w * h) { ground[at(it)] ?: 0 },
            obstacles = List(w * h) { pieces[at(it)]?.second ?: 0 }, smoke = smoke)
    }

    /** A run of cells in column `x`, rows 4-6. */
    private fun column(x: Int, t: Terrain, height: Int) = (4..6).associate { Pos(x, it) to (t to height) }

    @Test fun `p15 in the open the whole body is seen`() {
        val g = game(board(), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertEquals(Sight.View.FULL, g.view(g.models[0], g.models[1]))
        assertFalse(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p19 a 1 inch barricade the target touches gives a partial Line of Sight and Cover`() {
        val g = game(board(column(9, Terrain.COVER, 1)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertEquals(Sight.View.PARTIAL, g.view(g.models[0], g.models[1]), "the legs are hidden, the head and shoulders are not")
        assertTrue(g.sees(g.models[0], g.models[1]))
        assertTrue(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p19 the same barricade two inches in front of the target hides its legs but gives no Cover`() {
        val g = game(board(column(7, Terrain.COVER, 1)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertEquals(Sight.View.PARTIAL, g.view(g.models[0], g.models[1]))
        assertFalse(g.inCover(g.models[0], g.models[1]), "the model is not in contact with the piece")
    }

    @Test fun `p19 a piece narrower than the base gives no Cover`() {
        val crate = mapOf(p(9, 5) to (Terrain.COVER to 1))
        val azeb = game(board(crate), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertTrue(azeb.inCover(azeb.models[0], azeb.models[1]), "a 1\" crate is as wide as a 25mm base")
        val lion = game(board(crate), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "lion-of-jabir", p(12, 5)))
        lion.models[1].at = Pt(1099, 550)    // base touching the crate
        assertFalse(lion.inCover(lion.models[0], lion.models[1]), "but not as wide as a 50mm one")
    }

    @Test fun `p19 a piece lower than half an inch gives no Cover`() {
        val g = game(board(column(9, Terrain.COVER, 0)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertFalse(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p15 a wall fragment taller than the model hides it, and a model 3 inches up sees over it`() {
        val wall = column(9, Terrain.BLOCKER, 2)
        val low = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(14, 5)))
        assertEquals(Sight.View.NONE, low.view(low.models[0], low.models[1]))
        assertFalse(low.sees(low.models[0], low.models[1]))
        val platform = (1..3).flatMap { x -> (3..7).map { y -> Pos(x, y) } }.associateWith { 3 }
        val high = game(board(wall, platform), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(14, 5)))
        assertTrue(high.sees(high.models[0], high.models[1]), "the eyes are 4.3\" up, the line clears the wall")
        assertFalse(high.inCover(high.models[0], high.models[1]), "the target does not touch the wall")
    }

    @Test fun `p15 a taller body shows over a wall that hides a smaller one`() {
        val wall = (2..8).associate { Pos(9, it) to (Terrain.BLOCKER to 2) }
        // RULES-14: bodies are the models' own heights (docs/model-heights-v1.1.md): the Azeb 34 mm, the Desecrated Saint 82 mm (the 50mm Lion of Jabir
        // that stood here was 2.25" tall from its base; it is 38 mm now and hides too)
        val g = game(board(wall), Triple(0, "lion-of-jabir", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 3)), Triple(1, "desecrated-saint", p(11, 7)))
        assertFalse(g.sees(g.models[0], g.models[1]), "a 1.34\" Azeb hides behind a 2\" wall")
        assertTrue(g.sees(g.models[0], g.models[2]), "a 3.23\" Desecrated Saint's head shows over it")
    }

    @Test fun `p15 smoke hides but is no Cover`() {
        val smoke = (4..6).map { Pos(9, it) }.toSet()
        val g = game(board(smoke = smoke), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)))
        assertFalse(g.sees(g.models[0], g.models[1]))
        assertFalse(g.inCover(g.models[0], g.models[1]))
    }

    @Test fun `p24 BLAST hits only the models that see the point`() {
        val wall = column(9, Terrain.BLOCKER, 3)
        val g = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(10, 5)), Triple(1, "azeb-skirmisher", p(7, 7)))
        assertFalse(g.pointSees(p(8, 5), g.models[1]), "behind the wall")
        assertTrue(g.pointSees(p(8, 5), g.models[2]), "in the open")
        val hit = g.blastHits(p(8, 5), 3, g.models[0]).map { it.first.id }
        assertTrue(2 in hit && 1 !in hit, "hit: $hit")
    }

    @Test fun `p15 a point on the ground behind a low wall is out of sight, one in front of it is not`() {
        val wall = column(9, Terrain.BLOCKER, 2)
        val g = game(board(wall), Triple(0, "azeb-skirmisher", p(2, 5)))
        assertFalse(g.seesPoint(g.models[0], p(10, 5)))
        assertTrue(g.seesPoint(g.models[0], p(8, 5)))
    }
}
