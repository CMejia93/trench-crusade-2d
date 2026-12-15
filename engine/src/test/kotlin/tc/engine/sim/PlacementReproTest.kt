package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-8: a base is set up and put back on the table clear of the table edge and of the other bases (Rulebook p.15, Model Placement: a model cannot be
 * set up or moved with its base overlapping Impassable terrain or the base of another model).
 */
class PlacementReproTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    private fun overlaps(g: GameState): List<String> = g.models.flatMap { m ->
        g.models.filter { it.id > m.id && Geometry.gap(m.at, g.rad(m), it.at, g.rad(it)) < -Geometry.EPS }.map { "${g.name(m)} at ${m.at} overlaps ${g.name(it)} at ${it.at}" }
    }

    // game 33 of TerrainTest's Scenario XII run: the Brazen Bull was set up over the Azeb beside it, and a move that came back to its cell hung it off the table
    @Test
    fun `scenario XII game 33 keeps its invariants`() {
        val a = Warband("a", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher"))
        val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "azeb-flamer", "lion-of-jabir"))
        val rng = SeededRng(11L * 1_000_003 + 33)
        val g = Simulator.newGame(data, cache, a, b, false, rng, scenario = Scenario.XII)
        Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
    }

    // Rulebook p.15, Model Placement
    @Test
    fun `newGame sets every base up on the table and clear of the others`() {
        val w = Warband("w", listOf("brazen-bull", "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher"))
        val board = Board(14, 8, List(14 * 8) { Terrain.OPEN })
        for (seed in 0 until 200) {
            val g = Simulator.newGame(data, cache, w, w, seed % 2 == 0, SeededRng(seed.toLong()), board = board)
            for (m in g.models) assertTrue(g.standsClear(m), "seed $seed: ${g.name(m)} at ${m.at}")
            assertEquals(emptyList(), overlaps(g), "seed $seed")
        }
    }

    // Rulebook p.15, Model Placement: with no spot clear of both, the base stays on the table (the bases part the next time either moves)
    @Test
    fun `a base put back beside an ally stays on the table`() {
        val board = Board(14, 12, List(14 * 12) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 0, 0, data.model("brazen-bull"), Pos(1, 5)), ModelState(1, 0, 1, data.model("azeb-skirmisher"), Pos(2, 5)), ModelState(2, 1, 0, data.model("azeb-skirmisher"), Pos(13, 0)))
        val g = GameState(data, board, ms, 5, cache)
        val bull = g.models[0]
        bull.pos = Pos(1, 6)
        assertNull(g.standAt(Pos(1, 5), bull), "the ally should leave no clear spot in the cell")
        bull.pos = Pos(1, 5)
        assertEquals(Pos(1, 5), bull.pos)
        assertTrue(g.standsClear(bull), "the bull's base hangs off the table at ${bull.at}")
    }
}
