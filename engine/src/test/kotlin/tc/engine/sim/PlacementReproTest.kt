package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * SIM-27: models may share a 1" cell as long as their bases do not overlap, and what stands at a point goes by bases. MOVE-8: a base is set up and put back on the table clear of the table edge and of the other bases (Rulebook p.15, Model Placement: a model cannot be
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

    // SIM-26: a Janissary and a friendly Azeb stand 0.12" apart in cell 15,10; the check used to say one model per cell
    @Test
    fun `scenario I game 46 keeps its invariants`() {
        val a = Warband("a", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher"))
        val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "azeb-flamer", "lion-of-jabir"))
        val rng = SeededRng(11L * 1_000_003 + 46)
        val g = Simulator.newGame(data, cache, a, b, true, rng, scenario = Scenario.I)
        Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
    }

    private fun open(vararg ms: Pair<String, Pt>, sides: List<Int> = ms.indices.map { minOf(it, 1) }): GameState {
        val models = ms.mapIndexed { i, (id, at) -> ModelState(i, sides[i], i, data.model(id), at.cell) }
        return GameState(data, Board(20, 8, List(20 * 8) { Terrain.OPEN }), models, 5, cache, ArrayList()).also { g -> ms.forEachIndexed { i, (_, at) -> g.models[i].at = at } }
    }

    // Rulebook p.15, Model Placement: only overlapping bases are illegal
    @Test
    fun `two small bases may share a cell and overlapping bases are reported`() {
        val shared = open("azeb-skirmisher" to Pt(500, 300), "azeb-skirmisher" to Pt(575, 375))
        assertEquals(shared.models[0].pos, shared.models[1].pos)
        assertEquals(emptyList(), shared.invariantViolations())
        val lapped = open("azeb-skirmisher" to Pt(550, 350), "azeb-skirmisher" to Pt(628, 350))
        assertEquals(1, lapped.invariantViolations().size)
        assertTrue("overlap by 0.20" in lapped.invariantViolations().single(), lapped.invariantViolations().toString())
    }

    @Test
    fun `the model at a point is the one whose base is there`() {
        val g = open("brazen-bull" to Pt(550, 350), "azeb-skirmisher" to Pt(675, 350))   // their bases overlap, so a point can be on both
        assertSame(g.models[1], g.baseAt(Pt(665, 350)), "the nearer centre")
        assertSame(g.models[0], g.baseAt(Pt(450, 350)), "a big base reaches into the next cell")
        val h = open("azeb-skirmisher" to Pt(500, 300), "azeb-skirmisher" to Pt(599, 399))
        assertEquals(h.models[0].pos, h.models[1].pos)
        assertNull(h.baseAt(Pt(550, 350)), "between two bases in one cell")
    }

    // Rulebook p.15, Model Placement: a move through a friend ends on a spot clear of it when the cell has one (it took a slightly overlapping spot and was then undone)
    @Test
    fun `a move through a friend ends clear of it`() {
        val g = open("azeb-skirmisher" to Pt(350, 350), "yuzbasi" to Pt(450, 350), "azeb-skirmisher" to Pt(1950, 750), sides = listOf(0, 0, 1))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.walk(g.models[0], listOf(Pos(4, 3), Pos(5, 3)), SeededRng(1))
        assertEquals(Pos(5, 3), g.models[0].pos)
        assertEquals(emptyList(), g.invariantViolations())
    }

    // Rulebook p.36, Tormentor Chain, Dragged Forwards: the target is dragged as close as possible to the attacker, past a base that leaves it room
    @Test
    fun `dragged forwards goes through a cell whose other base leaves room`() {
        val g = open("hell-knight+tormentor-chain" to Pt(550, 350), "azeb-skirmisher" to Pt(1350, 350), "azeb-skirmisher" to Pt(900, 300), sides = listOf(0, 1, 1))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.apply(g.legalActions().first { it is Action.Shoot && it.weaponId == "tormentor-chain" && it.targetId == 1 }, ScriptedRng(List(40) { 6 }))
        assertTrue(g.log!!.any { "Dragged Forwards" in it }, g.log.toString())
        assertTrue(g.models[1].pos.x < 9, "stopped at ${g.models[1].at}: ${g.log}")
        assertEquals(emptyList(), g.invariantViolations())
    }
}
