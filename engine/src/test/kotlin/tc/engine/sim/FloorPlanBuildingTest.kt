package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-20 P1: ruined buildings made from a floor plan (Rulebook p.30: up to 12" x 12", walls climbed, floors and stairs Open, rubble Difficult). */
class FloorPlanBuildingTest {
    private val data = TestShared.data
    private fun bare(p: Piece) = Maps.board(MapLayout("t", "T", 20, 20, listOf(Placement(p, 3, 3, single = true)), zone = 0))
    private fun game(b: Board, vararg ms: Pair<String, Pos>): GameState {
        val g = GameState(data, b, ms.mapIndexed { i, (id, at) -> ModelState(i, i % 2, i, data.model(id), at) }, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); return g
    }

    private val plan = listOf(
        "443144xxxx",
        "4....4xxxx",
        "3....3xxxx",
        "1....43.34",
        "4....r...3",
        "4..r.4...1",
        "44.4443334",
    )
    private val floors = listOf(
        "..........",
        ".ddd......",
        ".ddL......",
        "..........",
        ".......dd.",
        ".......Ld.",
        "..........",
    )
    private val house = TerrainPieces.building("House", plan, floors)

    @Test fun anLShapedPlanLeavesTheCellsOutsideItAlone() {
        assertEquals(10, house.w); assertEquals(7, house.h); assertEquals(FeatureKind.RUINED_BUILDING, house.featureKind)
        for (y in 0 until 7) for (x in 0 until 10) {
            val c = house.cells[Pos(x, y)]
            when (val ch = plan[y][x]) {
                'x' -> assertNull(c, "$x,$y")
                '.' -> assertEquals(Cell(Terrain.OPEN), c, "$x,$y")
                'r' -> assertEquals(Terrain.DIFFICULT, assertNotNull(c).t, "$x,$y")
                else -> { assertEquals(ch.digitToInt(), assertNotNull(c).ob, "$x,$y"); assertEquals(Look.MASONRY, c.look, "$x,$y") }
            }
        }
        val up = house.cells.filterKeys { it.up == 1 }
        assertEquals(10, up.size); assertTrue(up.values.all { it.h == 3 })
        assertEquals(setOf(Pos(3, 2, 1), Pos(7, 5, 1)), up.filterValues { it.ladder }.keys)
        assertTrue(up.getValue(Pos(1, 1, 1)).post && !up.getValue(Pos(2, 2, 1)).post, "a post only by a wall 3\" or higher")
    }

    private fun refused(why: String, plan: List<String>, floors: List<String> = emptyList()) {
        val e = assertFailsWith<IllegalArgumentException> { TerrainPieces.building("B", plan, floors) }
        assertTrue(why in e.message!!, "expected '$why', got '${e.message}'")
    }

    @Test fun `p30 a plan that breaks a building's rules is refused`() {
        val box = listOf("44.44", "4...4", "4...4", "4...4", "44.44")
        fun up(vararg r: String) = r.toList()
        TerrainPieces.building("B", box); TerrainPieces.building("B", box, up(".....", ".dL..", ".....", ".....", "....."))
        refused("more than 12", List(5) { "4...........4" }); refused("more than 12", List(13) { ".444." })
        refused("rests on no wall", listOf("22.22", "2...2", "2...2", "2...2", "22.22"), up(".....", ".dL..", ".....", ".....", "....."))
        refused("rests on no wall", box, up(".....", ".....", "..L..", ".....", "....."))
        refused("no ladder", box, up(".....", ".dd..", ".....", ".....", "....."))
        refused("no ladder", listOf("44.44", "4.3.4", "43..4", "4...4", "44.44"), up(".....", ".L...", ".....", ".....", "....."))
        refused("over a wall", box, up("d....", "dL...", ".....", ".....", "....."))
        refused("1 way in", listOf("44444", "4...4", "4...4", "4...4", "44.44"))
        refused("no 32 mm base", listOf("44.44444", "4...4..4", "4...4..4", "4...4..4", "44.44444"))
        refused("no part of a floor plan", listOf("4.?.4")); refused("all as long", listOf("4.4", "4.44"))
    }

    @Test fun `p30 walls are climbed, floors are Open and rubble is Difficult`() {
        val b = bare(house)
        val g = game(b, "janissary" to Pos(5, 14)); val m = g.models[0]
        val door = assertNotNull(g.movePlanH(m, Pos(5, 8), budget = 900), "in by the south door")
        assertEquals(600, door.len); assertEquals(emptyList(), g.routeTests(m, door, dash = false))
        assertTrue(b.isDifficult(Pos(8, 7)) && b.isDifficult(Pos(6, 8)) && !b.isDifficult(Pos(5, 7)))
        // a west wall 4" high, straight over: 1" to it, 4" up, 1" across
        val w = game(bare(TerrainPieces.building("Shed", listOf("44.44", "4...4", "4...4", "4...4", "44.44"))), "janissary" to Pos(2, 5)); val n = w.models[0]
        val over = assertNotNull(w.movePlanH(n, Pos(4, 5), budget = 600), "over the wall")
        assertEquals(listOf("RISKY CLIMB"), w.routeTests(n, over, dash = false).map { it.first })
    }

    @Test fun aWindowIsSeenThroughAndAWallIsNot() {
        val b = bare(house)
        val s = game(b, "janissary" to Pos(1, 6), "janissary" to Pos(5, 6)); assertTrue(s.view(s.models[0], s.models[1]) != Sight.View.NONE, "through the window")
        val t = game(b, "janissary" to Pos(1, 7), "janissary" to Pos(5, 7)); assertEquals(Sight.View.NONE, t.view(t.models[0], t.models[1]), "through the wall")
    }

    @Test fun `p19 a 32 mm base goes up each ladder without a Climb`() {
        val b = bare(house)
        for ((start, ladder) in listOf(Pos(7, 6) to Pos(6, 5, 1), Pos(9, 8) to Pos(10, 8, 1))) {
            val g = game(b, "janissary" to start); val m = g.models[0]
            assertEquals(32, g.baseMm(m))
            val deck = b.decks.keys.filter { cheb(it, ladder) <= 1 && it.up == 1 }
            assertTrue(deck.any { g.standAt(it, m) != null && g.movePlanH(m, it, budget = 1800)?.let { r -> g.routeTests(m, r, dash = false).isEmpty() } == true }, "up the ladder at $ladder")
        }
    }
}
