package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.TableMeshes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SCENARIOS-18: the map builder's sandbag strips and corners, and barrels and an emplacement 1" high (Rulebook p.30: linear terrain up to 1" is crossed as Open). */
class BuilderPiecesTest {
    private val data = TestShared.data
    private fun entry(id: String) = PieceCatalog.entry(id)!!
    private fun put(p: Piece, x: Int, y: Int) = Placement(p, x, y, single = true)
    /** The pieces alone on a bare 16" x 16" table. */
    private fun bare(vararg ps: Placement) = Maps.board(MapLayout("t", "T", 16, 16, ps.toList(), zone = 0))
    private fun strip(n: Int, turn: Int = 0) = entry("sandbags").piece("$n", turn)!!
    /** The cells of [ps] as one piece. */
    private fun asOne(vararg ps: Placement) = put(Piece("Sandbags", 16, 16, ps.flatMap { p -> p.piece.cells.map { (q, c) -> Pos(p.x + q.x, p.y + q.y) to c } }.toMap(), kind = FeatureKind.LINEAR_COVER), 0, 0)

    private fun assertDrawnAsOne(vararg ps: Placement) {
        val a = TableMeshes.build(bare(*ps)); val b = TableMeshes.build(bare(asOne(*ps)))
        assertContentEquals(b.positions, a.positions); assertContentEquals(b.colors, a.colors); assertContentEquals(b.surfaces, a.surfaces)
    }

    @Test fun stripsLaidEndToEndAreDrawnAsOneLine() {
        assertDrawnAsOne(put(strip(2), 5, 4), put(strip(3), 5, 6))
        assertDrawnAsOne(put(strip(2, 1), 4, 5), put(strip(1), 6, 5), put(strip(3, 1), 7, 5))
        val five = bare(put(strip(2), 5, 4), put(strip(3), 5, 6))
        assertEquals(listOf(false, true, true, true, true), (4..8).map { five.lineGoesOn(Pos(5, it), 0, -1) })
    }

    @Test fun aCornerAndStripsMakeAClosedU() {
        val u = arrayOf(put(entry("sandbag-corner").piece("3x3")!!, 4, 4), put(strip(2, 1), 7, 4), put(strip(3), 9, 4))
        assertDrawnAsOne(*u)
        val b = bare(*u); val bags = b.features.flatMap { it.cells }
        val ends = bags.filter { p -> listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0).count { (dx, dy) -> b.lineGoesOn(p, dx, dy) } == 1 }
        assertEquals(setOf(Pos(4, 6), Pos(9, 6)), ends.toSet(), "only the two feet of the U are loose")
    }

    @Test fun aLoneCellFollowsTheLineItStandsIn() {
        for (turn in 0..1) {
            fun at(k: Int) = if (turn == 0) Pos(5, 4 + k) else Pos(4 + k, 5)
            val b = bare(put(strip(1), at(0).x, at(0).y), put(strip(1), at(1).x, at(1).y), put(strip(1), at(2).x, at(2).y))
            for (k in 0..2) assertEquals(turn == 0, b.runsNorthSouth(at(k)), "cell $k, turned $turn")
        }
    }

    @Test fun onlySandbagsOfOneHeightJoin() {
        val old = entry("sandbag-emplacement").piece("1")!!
        assertFalse(bare(put(old, 4, 4), put(strip(3), 6, 8)).lineGoesOn(Pos(6, 7), 0, 1), "2\" bags of a map saved before, beside a 1\" strip")
        val hedge = entry("hedge").piece("4")!!
        assertFalse(bare(put(hedge, 5, 4), put(hedge, 5, 8)).lineGoesOn(Pos(5, 7), 0, 1), "two hedges stay two")
    }

    @Test fun `p30 barrels and the emplacement are crossed as Open, give Cover and do not block sight`() {
        for ((id, row) in listOf("barrels" to 6, "sandbag-emplacement" to 7)) {
            val p = entry(id).piece()!!
            assertTrue(p.cells.values.all { it.ob == 1 && it.t == Terrain.COVER }, id)
            // the line of 1" cells at column 7, crossed from west to east
            val b = bare(put(p, 8 - p.w, 6)); val end = if (id == "barrels") Pos(8, row) else Pos(9, row)
            val ms = listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(4, row)), ModelState(1, 1, 1, data.model("janissary"), Pos(8, row)))
            val alone = GameState(data, b, ms.take(1), 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(ms[0]) }
            val plan = assertNotNull(alone.movePlanH(ms[0], end, budget = 900), id)
            assertEquals((end.x - 4) * 100, plan.len, "$id: straight over, no climb paid")
            assertEquals(emptyList(), alone.routeTests(ms[0], plan, dash = false), id)
            val g = GameState(data, b, ms, 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)) }
            assertTrue(g.view(ms[0], ms[1]) != Sight.View.NONE, "$id hides nobody")
            assertTrue(b.targetInCover(Pos(1, row), Pos(8, row)), "$id: Cover to a model in contact")
        }
    }

    /** A map holds its pieces' cells: one saved before keeps its old shapes, still known, and takes the new one by its size. */
    @Test fun aMapSavedBeforeKeepsItsOldPieces() {
        for ((id, new) in listOf("barrels" to "3x1in", "sandbag-emplacement" to "4x3")) {
            val old = entry(id).piece("1")!!
            assertEquals(2, old.cells.values.maxOf { it.ob }, id)
            assertEquals(PieceRef(id, "1"), PieceCatalog.identify(old.with(ref = null)), id)
            assertTrue(entry(id).offered.none { it.key == "1" }, id); assertEquals(new, entry(id).first.key)
            val saved = PlayerMaps.done(MapEdit.place(PlayerMaps.empty, old, 12, 12))
            val back = MapIo.fromJson(MapIo.toJson(saved.layout))
            assertEquals(old.cells, back.placements.single().piece.cells, id); assertEquals(PieceRef(id, "1"), back.placements.single().piece.ref)
            val now = PlayerMaps.done(MapEdit.resize(back, back.placements.single().id!!, new)).layout.placements.single().piece
            assertEquals(entry(id).piece(new)!!.cells, now.cells, id)
        }
    }

    @Test fun thePaletteStillPutsDownThreeInchesOfSandbagsFirst() {
        assertEquals("3", entry("sandbags").first.key); assertEquals(listOf("1", "2", "3", "4", "6", "8"), entry("sandbags").offered.map { it.key })
        assertEquals(listOf(0, 1, 2, 3), entry("sandbag-corner").turns("3x3"))
    }
}
