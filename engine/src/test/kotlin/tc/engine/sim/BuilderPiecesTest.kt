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
        for ((id, new) in listOf("barrels" to "3x1in", "sandbag-emplacement" to "4x3", "corner-ruin-floor" to "6x6", "corner-ruin-long" to "7x5", "ruined-building" to "9x7")) {
            val old = entry(id).piece("1")!!
            if (entry(id).group == PieceGroup.RUINS) assertTrue(old.cells.keys.none { it.up == 1 } && old.maxHeight == 3, "$id: its floor is raised ground")
            else assertEquals(2, old.cells.values.maxOf { it.ob }, id)
            assertEquals(PieceRef(id, "1"), PieceCatalog.identify(old.with(ref = null)), id)
            assertTrue(entry(id).offered.none { it.key == "1" }, id); assertTrue(entry(id).offered.any { it.key == new }, id)
            val saved = PlayerMaps.done(MapEdit.place(PlayerMaps.empty, old, 8, 4))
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

    // ------------------------------------------------------------ P2: corner ruins

    /** Every offered corner ruin and the ruined building, by its name and its piece as it is made. */
    private val ruins = PieceCatalog.entries.filter { it.id.startsWith("corner-ruin") || it.id == "ruined-building" }.flatMap { e -> e.sizes.filter { it.key != "1" || e.id == "corner-ruin-stubs" }.map { "${e.id} ${it.key}" to e.piece(it.key)!! } }
    private val floored = ruins.filter { (_, p) -> p.cells.keys.any { it.up == 1 } }
    private fun game(b: Board, vararg ms: Pair<String, Pos>): GameState {
        val g = GameState(data, b, ms.mapIndexed { i, (id, at) -> ModelState(i, i % 2, i, data.model(id), at) }, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); return g
    }

    @Test fun theCornerRuinsComeInManyShapes() {
        assertEquals(listOf("5x5", "6x6", "8x6", "6x8"), entry("corner-ruin-floor").offered.map { it.key }); assertEquals("6x6", entry("corner-ruin-floor").first.key)
        assertEquals(4, ruins.count { it.first.startsWith("corner-ruin-tall") || it.first.startsWith("corner-ruin-low") })
        assertEquals(setOf("corner-ruin-floor", "corner-ruin-long", "ruined-building"), floored.map { it.first.substringBefore(" ") }.toSet())
    }

    @Test fun `p30 a ruin's floor rests on its walls with no raised ground under it`() {
        for ((name, p) in ruins) assertTrue(p.cells.none { (q, c) -> q.up == 0 && c.h != 0 }, "$name: no earth")
        for ((name, p) in floored) {
            val floor = p.cells.keys.filter { it.up == 1 }.toSet()
            fun wall(q: Pos) = p.cells[q]?.let { it.look == Look.MASONRY && it.ob >= 3 } == true
            fun touches(q: Pos) = wall(Pos(q.x - 1, q.y)) || wall(Pos(q.x, q.y - 1))
            for (q in floor) {
                val c = p.cells.getValue(q)
                assertEquals(3, c.h, "$name $q"); assertTrue(!c.post || touches(q), "$name $q: a post only by a wall")
                assertTrue(touches(q) || listOf(q.step(-1, 0), q.step(0, -1)).any { it in floor && touches(it) || it.step(-1, 0) in floor && touches(it.step(-1, 0)) }, "$name $q hangs on nothing")
            }
            assertEquals(listOf(Pos(floor.maxOf { it.x }, floor.maxOf { it.y }, 1)), p.cells.filterValues { it.ladder }.keys.toList(), name)
        }
    }

    @Test fun `p15 p19 p30 a model goes up the ladder without a Climb, stands on the floor and one stands under it`() {
        for ((name, p) in floored) {
            val b = bare(put(p, 3, 3)); val up = b.decks.keys; val ladder = b.ladders.single(); val foot = Pos(ladder.x + 1, ladder.y)
            for (id in listOf("wretched" to 25, "janissary" to 32, "sorcerer" to 50)) {
                val g = game(b, id.first to Pos(14, 14)); val m = g.models[0]
                assertEquals(id.second, g.baseMm(m), id.first)
                val on = up.filter { g.fits(it, m) && g.standAt(it, m) != null }
                assertTrue(on.isNotEmpty(), "$name: a ${id.second}mm base stands on it"); assertTrue(on.all { g.standing(it) == 3.0 }, name)
                val h = game(b, id.first to Pos(foot.x + 1, foot.y + 1)); val n = h.models[0]
                val plan = on.firstNotNullOfOrNull { h.movePlanH(n, it, budget = 1200)?.takeIf { r -> h.routeTests(n, r, dash = false).isEmpty() } }
                assertNotNull(plan, "$name: a ${id.second}mm base goes up its ladder with no roll")
            }
            val g = game(b, "janissary" to Pos(14, 14))
            assertTrue(up.any { g.fits(it.flat, g.models[0]) }, "$name: a model stands under it")
        }
    }

    @Test fun `p20 p30 a door is walked through, a window is seen through and its sill crossed`() {
        var doors = 0; var windows = 0
        for ((name, p) in ruins.filter { it.first.startsWith("corner-ruin") && !it.first.endsWith("-table") }) for (x in 1 until p.w - 1) {
            val c = p.cells[Pos(x, 0)] ?: continue
            val door = c.t == Terrain.OPEN && c.ob == 0; val window = c.look == Look.MASONRY && c.ob == 1
            if (!door && !window) continue
            val out = Pos(3 + x, 5); val within = Pos(3 + x, 7); val b = bare(put(p, 3, 6))
            assertTrue(b.obstacleAt(within) == 0 && b.at(within) != Terrain.WALL, "$name: something stands in the opening at $x")
            val g = game(b, "wretched" to out, "wretched" to Pos(14, 14)); val m = g.models[0]
            val plan = assertNotNull(g.movePlanH(m, within, budget = 600), "$name at $x")
            assertEquals(200, plan.len, "$name at $x: straight through"); assertEquals(emptyList(), g.routeTests(m, plan, dash = false), "$name at $x")
            val s = game(b, "janissary" to Pos(3 + x, 3), "janissary" to within)
            assertTrue(s.view(s.models[0], s.models[1]) != Sight.View.NONE, "$name: seen through the opening at $x")
            if (door) doors++ else windows++
        }
        assertTrue(doors >= 6 && windows >= 10, "$doors doors, $windows windows")
    }
}
