package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-10 (docs/plans/2026-12-21-scenarios-10-dug-trenches.md; Christian, 2026-12-21): the trenches of the combat strip are dug 3" below the table,
 * with a flat floor and no fire step. Rulebook V1.1 p.31 (Trenches: a 2"-4" corridor whose sides are the ground level of the battlefield), p.19 (Trench
 * Walls up to 3" high are Open terrain; Cover), p.21 (Elevated Position: 3" or more above the target), p.93 (Trench Raider: a trench section).
 */
class DugTrenchTest {
    private val data = TestShared.data
    private val w = 20; private val h = 24
    /** The floor: rows 13-14, columns 3-16, 3" down. */
    private fun inTrench(p: Pos) = p.y in 13..14 && p.x in 3..16

    /** A 20" x 24" table with a 2" trench dug 3" deep, and a 6" tower cell at (10, 4) when [tower]. */
    private fun board(tower: Boolean = false): Board {
        val pos = { i: Int -> Pos(i % w, i / w) }
        return Board(w, h, List(w * h) { i -> if (inTrench(pos(i))) Terrain.TRENCH else Terrain.OPEN },
            List(w * h) { i -> when { inTrench(pos(i)) -> -3; tower && pos(i) == Pos(10, 4) -> 6; else -> 0 } })
    }

    private fun game(b: Board, id: String, at: Pos, enemy: Pos? = null, enemyId: String = "yeoman"): GameState {
        val ms = listOfNotNull(ModelState(0, 0, 0, data.model(id), at), enemy?.let { ModelState(1, 1, 1, data.model(enemyId), it) })
        val g = GameState(data, b, ms, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        return g
    }

    /** A table of [Maps.board] with one piece placed once at (x, y). */
    private fun table(p: Piece, x: Int, y: Int) = MapLayout("dug", "Dug", 36, 36, listOf(Placement(p, x, y, single = true, id = "t")))

    @Test fun `p31 the dug trench is a 2-4 inch corridor 3 inches down with its ends stepped up to the table`() {
        val p = TerrainPieces.dugTrench(10, 3)
        assertEquals(10 to 3, p.w to p.h)
        for (r in 0 until 3) assertEquals(listOf(-1, -2, -3, -3, -3, -3, -3, -3, -2, -1), (0 until 10).map { p.cells[Pos(it, r)]!!.h }, "row $r")
        assertTrue(p.cells.values.all { it.t == Terrain.TRENCH })
        assertEquals(FeatureKind.TRENCH_CORRIDOR, p.featureKind)
        assertTrue(p.isPointSymmetric, "it can be placed across the middle")
        assertEquals(1, p.sectionRow)
        val v = TerrainPieces.dugTrenchV(8, 2)
        assertEquals(2 to 8, v.w to v.h)
        assertEquals(listOf(-1, -2, -3, -3, -3, -3, -2, -1), (0 until 8).map { v.cells[Pos(0, it)]!!.h })
        assertEquals(1, v.sectionCol); assertEquals(null, v.sectionRow)
        val bend = TerrainPieces.dugBend(7, 5)
        assertEquals(-3, bend.cells[Pos(6, 0)]!!.h, "the corner is full depth")
        assertEquals(listOf(-1, -2), listOf(bend.cells[Pos(0, 0)]!!.h, bend.cells[Pos(1, 0)]!!.h), "the west end steps up")
        assertEquals(listOf(-1, -2), listOf(bend.cells[Pos(6, 5)]!!.h, bend.cells[Pos(6, 4)]!!.h), "the south end steps up")
    }

    @Test fun `p93 a north-south dug trench gives a Trench section down its middle column`() {
        val b = Maps.board(table(TerrainPieces.dugTrenchV(8, 2), 17, 10)).layoutView()
        assertTrue(b.trenchSections.any { s -> s == (10 until 18).map { Pos(18, it) } }, "${b.trenchSections}")
        val e = Maps.board(table(TerrainPieces.dugTrench(8, 2), 10, 17)).layoutView()
        assertTrue(e.trenchSections.any { s -> s == (10 until 18).map { Pos(it, 18) } }, "${e.trenchSections}")
        assertEquals(-3, b.groundAt(Pos(18, 13)), "Maps.board keeps the negative ground")
    }

    @Test fun `p19 a model steps in and out of a 3 inch dug trench as Open terrain`() {
        val g = game(board(), "yeoman", Pos(8, 12)); val m = g.models[0]
        val lip = Pos(8, 12); val floor = Pos(8, 13)
        assertEquals(-3, g.standHeight(floor, m))
        for ((a, c) in listOf(lip to floor, floor to lip)) {
            assertTrue(g.trenchWall(a, c, m), "$a -> $c is a trench wall")
            assertFalse(g.climbs(a, c, m), "no Climb $a -> $c"); assertFalse(g.falls(a, c, m), "no Fall $a -> $c")
        }
        // MOVE-23 (Christian, 2026-12-26): out of it costs the 3" of the wall, down into it only the length (p.20)
        assertEquals(Geometry.UNIT, g.movePlanH(m, floor, budget = 600)!!.len, "down")
        assertTrue(floor in g.moveCellsH(m, 300), "it walks in")
        val out = game(board(), "yeoman", floor)
        assertEquals(3 * Geometry.UNIT, out.movePlanH(out.models[0], lip, budget = 600)!!.len, "up")
    }

    @Test fun `p15 a 60mm base walks a 2 inch dug corridor as it walks one between raised banks`() {
        val dug = Maps.board(table(TerrainPieces.dugTrench(10, 2), 13, 17)).layoutView()
        val raised = Maps.board(table(TerrainPieces.trenchCorridor(10, 2, 2), 13, 15)).layoutView()
        val cd = dug.clearanceFor(60); val cr = raised.clearanceFor(60)
        for (x in 15..20) for (y in 17..18) {
            val c = Pos(x, y)
            assertEquals(cr.stopsIn(c), cd.stopsIn(c), "stops in $c"); assertEquals(cr.passesIn(c), cd.passesIn(c), "passes $c")
            assertEquals(cr.height(c) - 3, cd.height(c), "stands at $c")
            for (n in listOf(Pos(x + 1, y), Pos(x, y + 1))) assertEquals(cr.passesBetween(c, n), cd.passesBetween(c, n), "$c -> $n")
        }
        assertTrue((15..20).any { cd.passesIn(Pos(it, 17)) || cd.passesIn(Pos(it, 18)) }, "it gets along the corridor")
    }

    @Test fun `p19 a model on the floor is hidden from the table and from a tower`() {
        val t = Pos(10, 13)
        for (d in 2..12) {
            val g = game(board(), "yeoman", Pos(10, 13 - d), t)
            assertFalse(g.sees(g.models[0], g.models[1]), "hidden from the table ${d}\" away")
            assertFalse(g.sees(g.models[1], g.models[0]), "and it does not see out ${d}\" away")
        }
        val g = game(board(tower = true), "yeoman", Pos(10, 4), t)
        assertEquals(6, g.standHeight(Pos(10, 4), g.models[0]))
        assertFalse(g.sees(g.models[0], g.models[1]), "hidden from a 6\" tower 9\" away")
    }

    @Test fun `p19 p21 from the lip a shooter sees part of a model on the floor, in Cover, with Elevated Position`() {
        val b = board()
        val r = Geometry.radius(32)
        // the shooter at the lip, the target against the near wall of the 2" trench (one against the far wall is seen whole from there)
        val a = Pt.centreOf(Pos(10, 12)); val t = Pt(1050, 1300 + (r * 100).toInt() + 1)
        val v = Sight.view(b, a, 0.0, 32, t, -3.0, 32)
        val cover = Sight.cover(b, a, 0.0, 32, t, -3.0, 32)
        assertEquals(Sight.View.PARTIAL, v, "partly seen from the lip")
        assertTrue(cover, "in Cover from the trench wall")
        val g = game(b, "yeoman", Pos(10, 12), Pos(10, 14))
        val gun = data.weapon("flame-cannon")
        fun elevated(c: tc.engine.rules.AttackContext) = c.elevatedIgnored || c.hitParts.any { "levated" in it.first }
        assertTrue(elevated(g.attackContext(g.models[0], gun, g.models[1])), "Elevated Position (p.21): 3\" above the target")
        assertFalse(elevated(g.attackContext(g.models[1], gun, g.models[0])), "none from the floor up")
    }

    @Test fun `p31 the validator takes a dug trench in the strip and refuses a raised one there`() {
        val l = MapLayout("dug", "Dug", 36, 36, listOf(Placement(TerrainPieces.dugTrench(10, 2), 13, 10, id = "t")))
        val b = Maps.board(l)
        val r = MapValidator.validate(b, l.id, MapProfile.forLayout(l).copy(trenchCorridors = 1), l)
        for (f in b.features.filter { it.id.startsWith("t-") }) assertEquals(List(10) { 2 }, MapValidator.trenchWidths(b, f), f.id)
        assertTrue(r.checks.any { it.id == "trench-present" && it.passed }, r.summary())
        assertTrue(r.checks.any { it.id == "trench-dug" && it.passed }, r.summary())
        assertTrue(r.checks.none { it.id.startsWith("trench-width") && !it.passed }, r.summary())
        assertTrue(r.checks.none { it.id.startsWith("legacy-trench") }, r.summary())
        assertEquals(2 * 20, r.metrics.belowTableCells)
        val raised = MapLayout("raised", "Raised", 36, 36, listOf(Placement(TerrainPieces.trenchCorridor(10, 2, 2), 13, 10, id = "t")))
        val rr = MapValidator.validate(raised)
        assertTrue(rr.hardFailures.any { it.id == "trench-dug" }, rr.summary())
        assertTrue(rr.checks.none { it.id.startsWith("trench-width") && !it.passed }, "the raised form is still a 2\" corridor: ${rr.summary()}")
    }

    @Test fun `a dug trench keeps its depth through a map file and the text map`() {
        val l = table(TerrainPieces.dugTrench(10, 3), 13, 10)
        val b = Maps.board(l)
        val back = Maps.board(MapIo.fromJson(MapIo.toJson(l)))
        for (y in 0 until 36) for (x in 0 until 36) Pos(x, y).let { assertEquals(b.groundAt(it) to b.at(it), back.groundAt(it) to back.at(it), "$it") }
        val g = game(b, "yeoman", Pos(2, 1))
        val row = Render.board(g, 0).lines().first { it.startsWith("11  ") }
        assertEquals("= ", row.substring(4 + 2 * 17, 4 + 2 * 18), row)
    }
}
