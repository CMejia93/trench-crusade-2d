package tc.engine.sim

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.TableMeshes

/**
 * MOVE-26: nothing goes up or down through a roof or a floor: not a climb (Rulebook p.19, Climbing and Moving through Openings), a jump (p.20) nor a flight
 * (p.25, FLYING: the path is measured through the air). A pillbox (6" x 5") stands at 8,8: a roof 3" up over x 9-12, y 9-11, a ladder at 10,11 over the back door
 * (10-11,12), a door in its east wall at 13,10 and firing slits at 10-11,8 and 8,10.
 */
class CeilingTest {
    private val data = TestShared.data
    private val box = alone(BattlefieldPieces.pillbox())
    private fun alone(p: Piece) = Maps.board(MapLayout("p", "P", p.w + 16, p.h + 16, listOf(Placement(p, 8, 8, single = true, id = "p")), zone = 0, mirror = false))
    private fun game(b: Board, id: String, at: Pos, foe: Pos = Pos(b.width - 1, b.height - 1)): GameState =
        GameState(data, b, listOf(ModelState(0, 0, 0, data.model(id), at), ModelState(1, 1, 0, data.model("yeoman"), foe)), 5, TestShared.cache, ArrayList())
    private fun roof(x: Int, y: Int) = Pos(x, y, 1)
    private val flier = data.models.values.first { "FLYING" in it.keywords && it.baseMm <= 40 && Geometry.bodyHeight(it.baseMm, it.heightMm) <= 2.7 }.id
    private fun walker(mm: Int) = data.models.values.first { it.baseMm == mm && "FLYING" !in it.keywords && Geometry.bodyHeight(it.baseMm, it.heightMm) <= 2.7 }.id
    private fun GameState.cost(to: Pos, inches: Int = 30): Int? = movePlanH(models[0], to, budget = inches * 100)?.len

    // ---------- A: flights (p.25) ----------
    @Test fun aFlightLeavesAPillboxByADoor() {
        val g = game(box, flier, Pos(9, 9))
        val slit = g.movePlanH(g.models[0], Pos(9, 6), budget = 3000)!!
        assertTrue(slit.len in 380..400 && slit.pts.size > 2 && slit.cells.any { it == Pos(10, 8) }, "by the firing slit, a window (p.19), not through the north wall: ${slit.len} ${slit.pts}")
        g.models[0].pos = Pos(12, 11); assertTrue(g.cost(Pos(12, 13)) in 275..295, "by the back door, not through the wall beside it"); g.models[0].pos = Pos(9, 9)
        val up = assertNotNull(g.cost(roof(9, 9))); assertTrue(up in 440..500, "out by the slit and up: $up")
        val door = g.movePlanH(g.models[0], roof(9, 9), budget = 3000)!!
        assertTrue(door.pts.any { it.cell == Pos(10, 7) }, "${door.pts}")
        assertEquals(door.pts, g.legLine(g.models[0], door.pts.last(), door), "the line drawn turns outside the slit")
    }

    @Test fun aFlightEntersAPillboxByADoor() {
        val g = game(box, flier, Pos(9, 6))
        val near = g.cost(Pos(9, 9)); g.models[0].pos = Pos(12, 13); val back = g.cost(Pos(12, 11))
        assertTrue(near in 380..400 && back in 270..330, "by the slit and by the back door, not 3\" and 2\" through the wall: $near $back")
        g.models[0].pos = Pos(9, 6)
        val r = game(box, flier, roof(12, 9))
        assertFalse(Pos(12, 9) in r.moveCells(r.models[0], 3)); assertTrue(assertNotNull(r.cost(Pos(12, 9))) in 400..700, "${r.cost(Pos(12, 9))}")
        // over a wall, or the whole pillbox, between two spots in the open: straight, as before
        assertEquals(300, r.cost(Pos(12, 6))); assertEquals(1000, g.cost(Pos(9, 16)))
        // and level along under the roof
        val u = game(box, flier, Pos(9, 9)); assertTrue(u.cost(Pos(12, 9)) in 270..310)
    }

    @Test fun aFlyingChargeGoesInByADoor() {
        val g = game(box, flier, Pos(9, 5), foe = Pos(9, 10)); val (m, t) = g.models
        val p = g.chargePlan(m, t)
        assertTrue(p != null && p.pts.size > 2 && p.len > 412 && Pos(9, 8) !in p.cells, "${p?.len} ${p?.cells}: not through the north wall")
        m.pos = Pos(10, 15); val back = assertNotNull(g.chargePlan(m, t)); assertTrue(back.len in 300..500, "in by the back door: ${back.len}")
        m.pos = Pos(5, 5); t.pos = Pos(5, 9); assertEquals(300, assertNotNull(g.chargePlan(m, t)).len, "in the open as before")
    }

    // ---------- B: the opening half a base needs (p.19) ----------
    @Test fun aWideBaseDoesNotRiseThroughANarrowHole() {
        // two floors 5" up with a slot 1" wide between them, at x 7
        val b = Board(16, 12, List(16 * 12) { Terrain.OPEN }, List(16 * 12) { 0 }, decks = (4..10).filter { it != 7 }.flatMap { x -> (3..8).map { Pos(x, it, 1) to Deck(5, post = true) } }.toMap())
        for (mm in listOf(25, 32, 40)) { val g = game(b, walker(mm), Pos(7, 5)); assertFalse(g.deckBars(Pos(7, 5), Pos(6, 5, 1), g.models[0]), "$mm mm") }
        val g = game(b, data.models.values.first { it.baseMm == 60 && "FLYING" !in it.keywords }.id, Pos(7, 5)); val m = g.models[0]
        assertTrue(g.deckBars(Pos(7, 5), Pos(6, 5, 1), m), "1\" is less than half of 60 mm"); assertTrue(g.deckBars(Pos(6, 5, 1), Pos(7, 5), m), "nor down")
        // beside one straight edge, and in a floor's corner, there is room to stand clear of it
        assertFalse(g.deckBars(Pos(3, 5), Pos(4, 5, 1), m)); assertFalse(g.deckBars(Pos(3, 2), Pos(4, 3, 1), m))
    }

    // ---------- C: jumps (p.20) ----------
    @Test fun noJumpUpFromUnderADeck() {
        // a floor 3" up over x 2-4, a trench 3" deep at x 5, a platform 3" high from x 6
        fun table(decks: Set<Int>) = Board(12, 5, List(60) { Terrain.OPEN }, List(60) { if (it % 12 == 5) -3 else if (it % 12 >= 6) 3 else 0 }, decks = decks.flatMap { x -> (0..4).map { Pos(x, it, 1) to Deck(3) } }.toMap())
        fun lands(b: Board) = game(b, "yeoman", Pos(4, 2)).let { g -> g.jumpsFrom(g.models[0], Pos(4, 2), 0, 600) { _, _ -> true }.any { it.to == Pos(6, 2) } }
        assertTrue(lands(table(emptySet())), "in the open it jumps up 3\"")
        assertFalse(lands(table(setOf(2, 3, 4))), "not through the floor over it"); assertFalse(lands(table(setOf(5))), "nor through one over the gap")
    }

    // ---------- D: the stone over a door ----------
    @Test fun theLadderStandsInTheOpen() {
        for (w in 5..6) for (t in 0..3) { val b = alone(BattlefieldPieces.pillbox(w).turned(t))
            for (mm in listOf(25, 32, 40)) for (l in b.decks.keys.filter { it in b.ladders }) {
                val foot = b.neighbors(l.flat).filter { it.up == 0 && b.deckOver(it) == null && b.obstacleAt(it) == 0 && (it.x == l.x || it.y == l.y) }
                assertTrue(foot.any { f -> val g = game(b, walker(mm), f); g.movePlanH(g.models[0], l, budget = 600)?.let { p -> p.len <= 330 && g.routeTests(g.models[0], p, false).isEmpty() } == true }, "$mm mm up the ladder of a pillbox $w\" wide turned $t")
            } }
        assertFalse(stoneOver(11.0, 12.5), "no stone over the back door, where the ladder goes up"); assertTrue(stoneOver(13.5, 10.5), "the side door keeps its own")
    }
    /** Something faces down over the spot [x], [z], between 2.3" and 3" up. */
    private fun stoneOver(x: Double, z: Double): Boolean {
        val m = TableMeshes.build(box)
        return (0 until m.triangleCount).any { t ->
            val v = (0..2).map { m.indices[t * 3 + it] }; fun p(i: Int, k: Int) = m.positions[v[i] * 3 + k].toDouble()
            v.all { m.normals[it * 3 + 1] < -0.9f } && (0..2).all { p(it, 1) in 2.3..3.0 } &&
                (0..2).map { i -> val j = (i + 1) % 3; (p(j, 0) - p(i, 0)) * (z - p(i, 2)) - (p(j, 2) - p(i, 2)) * (x - p(i, 0)) }.let { s -> s.all { it >= 0 } || s.all { it <= 0 } }
        }
    }

    @Test fun nobodyClimbsThroughTheStoneOverADoor() {
        val g = game(box, "yeoman", Pos(13, 10)); val m = g.models[0]
        assertTrue(g.deckBars(Pos(13, 10), roof(12, 9), m), "up from the side door"); assertTrue(g.deckBars(roof(12, 9), Pos(13, 10), m), "or down into it")
        assertTrue(g.deckBars(Pos(13, 10), Pos(13, 9), m), "nor onto the wall beside it"); assertTrue(g.deckBars(Pos(10, 8), roof(9, 9), m), "nor out of a firing slit")
        assertFalse(g.deckBars(Pos(13, 10), Pos(14, 10), m)); assertFalse(g.deckBars(Pos(10, 12), roof(10, 11), m), "the ladder")
    }

    // ---------- forced moves, dives ----------
    @Test fun aBlowKeepsAModelUnderItsRoof() {
        val g = game(box, "yeoman", Pos(10, 9), foe = Pos(10, 11)); val (t, e) = g.models
        g.blowBack(t, e, 3, ScriptedRng(listOf(4, 4, 4, 4))); assertEquals(0, t.pos.up); assertTrue(t.pos.y in 8..9, "${t.pos}")
        t.pos = Pos(12, 9); e.pos = Pos(9, 9); g.blowBack(t, e, 3, ScriptedRng(emptyList())); assertEquals(Pos(12, 9), t.pos, "the wall stops it")
    }

    @Test fun aDiveFromTheRoofStaysOutside() {
        val g = game(box, "yeoman", roof(12, 9), foe = Pos(12, 10)); val (m, t) = g.models
        g.chargePlan(m, t, dive = true)?.let { p -> assertFalse(box.covered(p.cells.last()), "over the wall and down before the door, not through the roof: ${p.cells}") }
        t.pos = Pos(10, 14); m.pos = roof(10, 11)
        g.chargePlan(m, t, dive = true)?.let { p -> assertTrue(p.cells.last().up == 0 && box.deckOver(p.cells.last()) == null, "${p.cells}") }
        m.pos = roof(12, 11); g.blowBack(m, Pt(1150, 1050), 3, 1, SeededRng(3)); assertTrue(m.pos.up == 1 || box.deckOver(m.pos) == null, "${m.pos}")
    }

    /** Every upper floor and roof a 32 mm base has room on is still walked or climbed to, on every piece and table with decks. */
    @Test fun everyDeckIsStillReached() {
        val man = data.model(walker(32))
        fun lost(b: Board): List<Pos> {
            val g = GameState(data, b, listOf(ModelState(0, 0, 0, man, Pos(b.fieldLeft + 1, 1))), 5, TestShared.cache, ArrayList()); val m = g.models[0]
            val got = g.moveSearch(m, 20000).cost
            return b.decks.keys.filter { g.fits(it, m) && it !in got }
        }
        val bad = ArrayList<String>()
        for (e in PieceCatalog.entries) for (s in e.sizes) if (s.piece.featureKind in listOf(FeatureKind.RUINED_BUILDING, FeatureKind.RUINED_CORNER)) lost(alone(s.piece)).let { if (it.isNotEmpty()) bad += "${e.id} ${s.key}: ${it.take(3)}" }
        for (l in Maps.all) lost(Maps.board(l)).let { if (it.isNotEmpty()) bad += "${l.id}: ${it.take(3)}" }
        assertEquals(emptyList<String>(), bad)
    }
}
