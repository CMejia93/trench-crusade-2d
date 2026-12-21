package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * SCENARIOS-6 P1 (docs/plans/2026-12-20-scenarios-6-terrain-pieces.md). Rulebook p.30, Ruined Buildings: "A ruined building's walls can be climbed using the
 * rules for climbing a sheer surface"; Linear Terrain: more than 1" high, it "must be climbed using the rules for climbing sheer surfaces"; Landmarks are
 * Impassable to all but FLYING models. Rulebook p.19, Climbing: a Risky Success Roll, and the climb costs its height in movement.
 * The walls of ruined buildings and corner ruins are masonry ([Look.MASONRY]): sight blockers up to [MAX_BLOCKER_HEIGHT], not stood on, climbed over
 * in one go (MOVE-13). A tower keeps its Impassable walls (they stand 7" round a 12" stair); a landmark stays Impassable.
 */
class MasonryWallTest {
    private val data = TestShared.data

    /** A 43 x 37 table with [piece] at (10, 10). */
    private fun board(piece: Piece) = Maps.board(MapLayout("t", "t", 43, 37, listOf(Placement(piece, 10, 10)))).battlefield()   // SCENARIOS-11: battlefield coordinates

    private fun game(b: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(models[0]) }
    }

    /** A straight masonry wall `high`" high in column 6 of a 16 x 9 table. */
    private fun wall(high: Int): Board {
        val w = 16; val h = 9
        val piece = { i: Int -> i % w == 6 }
        return Board(w, h, List(w * h) { i -> if (piece(i)) Terrain.BLOCKER else Terrain.OPEN },
            obstacles = List(w * h) { i -> if (piece(i)) high else 0 }, looks = List(w * h) { i -> if (piece(i)) Look.MASONRY else Look.NONE })
    }

    @Test fun `p30 the walls of ruined buildings and corner ruins are masonry that is climbed, not Impassable`() {
        val ruins = listOf(TerrainPieces.ruinedBuilding(), TerrainPieces.cornerRuin(), TerrainPieces.cornerRuin(variant = 1), TerrainPieces.cornerRuin(variant = 2),
            TerrainPieces.objectiveRuin(8, 6, 0), TerrainPieces.objectiveRuin(8, 6, 1), TerrainPieces.objectiveRuin(8, 6, 2), TerrainPieces.barracks())
        for (piece in ruins) {
            assertTrue(piece.cells.values.none { it.t == Terrain.WALL }, "${piece.name}: no Impassable cell left")
            val walls = piece.cells.values.filter { it.look == Look.MASONRY }
            assertTrue(walls.size >= 8, "${piece.name}: its walls are masonry")
            assertTrue(walls.all { it.t == Terrain.BLOCKER && it.ob in 1..4 }, "${piece.name}: 1\"-4\" sight blockers")
            // Christian, 2026-12-21: broken tops, and windows or gaps to shoot from
            assertTrue(walls.map { it.ob }.filter { it > 1 }.toSet().size >= 2, "${piece.name}: its top is broken, not level")
            assertTrue(walls.count { it.ob == 1 } >= 2, "${piece.name}: a window or gap to shoot from")
        }
        assertFalse(Look.MASONRY.standable, "nobody stands on a wall top")
        assertEquals(4, MAX_BLOCKER_HEIGHT)
    }

    @Test fun `p30 a ruined building is a ruined building whatever its name`() {
        for (name in listOf("Command post", "Cloister", "Weigh house", "Barn")) assertEquals(FeatureKind.RUINED_BUILDING, TerrainPieces.ruinedBuilding(name).featureKind, name)
        for (name in listOf("Farmhouse", "Transept")) assertEquals(FeatureKind.RUINED_CORNER, TerrainPieces.cornerRuin(name).featureKind, name)
    }

    @Test fun `p19 p30 a 4in masonry wall is climbed over in one move, one Risky roll, costing its height`() {
        val g = game(wall(4), Triple(0, "janissary", Pos(4, 4))); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(7, 4), budget = 900))
        assertEquals(listOf(Pos(5, 4), Pos(7, 4)), plan.cells, "over the top in one step")
        assertEquals(100 + 400 + 100, plan.len, "1\" to the wall, 4\" up, 1\" across; the way down is not counted")
        assertEquals(listOf("RISKY CLIMB"), g.routeTests(m, plan, dash = false).map { it.first })
        assertFalse(Pos(6, 4) in g.moveCellsH(m, 900), "no stopping on the wall top")
        assertFalse(Pos(7, 4) in g.moveCellsH(m, 599), "not enough movement to clear it")
    }

    @Test fun `p30 a ruined building's wall is climbed over the same way`() {
        // the north wall of the building runs along row 10 from column 10 to 18 (its door is at column 14); (16, 11) is bare floor inside
        val b = board(TerrainPieces.ruinedBuilding())
        assertEquals(Look.MASONRY, b.lookAt(Pos(16, 10)))
        val g = game(b, Triple(0, "janissary", Pos(16, 8))); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(16, 11), budget = 900), "over the wall into the building")
        assertTrue(plan.cells.zipWithNext().any { (a, c) -> cheb(a, c) == 2 }, "one step goes over the wall (here, where its top is broken lowest)")
        assertEquals(1, g.planHazards(m, plan).size, "one Risky roll, no Fall")
        g.multiStepSide = 0
        g.applyAction(Action.Move(Pos(16, 11)), ScriptedRng(listOf(6, 6)))
        assertEquals(Pos(16, 11), m.pos)
    }

    @Test fun `p30 a landmark is still Impassable, and a tower keeps its walls`() {
        val b = board(TerrainPieces.landmark(2))
        for (p in listOf(Pos(11, 11), Pos(12, 12))) { assertEquals(Terrain.WALL, b.at(p)); assertFalse(b.passable(p)) }
        val g = game(b, Triple(0, "janissary", Pos(11, 9))); val m = g.models[0]
        assertTrue(g.moveCellsH(m, 900).none { b.at(it) == Terrain.WALL }, "nobody climbs a landmark")
        assertTrue(TerrainPieces.tower().cells.values.count { it.t == Terrain.WALL } > 0, "a tower's 7\" walls stay Impassable")
    }

    @Test fun `p30 the wall still blocks sight and gives Cover to a model in contact behind it`() {
        val b = board(TerrainPieces.ruinedBuilding())
        val g = game(b, Triple(0, "azeb-skirmisher", Pos(16, 4)), Triple(1, "azeb-skirmisher", Pos(16, 11)))
        assertEquals(Sight.View.NONE, g.view(g.models[0], g.models[1]), "a 4\" wall hides a man on the floor behind it")
        assertTrue(b.targetInCover(Pos(16, 4), Pos(16, 11)), "in base contact with the wall: Cover")
        val low = wall(3)
        assertTrue(low.targetInCover(Pos(1, 4), Pos(7, 4)), "a 3\" masonry wall gives Cover too")
    }
}
