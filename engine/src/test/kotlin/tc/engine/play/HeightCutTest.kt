package tc.engine.play

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import tc.engine.sim.BattlefieldPieces
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.FeatureKind
import tc.engine.sim.Look
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Motion
import tc.engine.sim.Piece
import tc.engine.sim.PieceCatalog
import tc.engine.sim.PieceGroup
import tc.engine.sim.Placement
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces

/**
 * APP-246 (docs/plans/2026-12-26-app-246-terrain-by-height.md): the terrain up to 2" above a unit; APP-280 (docs/plans/2026-12-29-app-280-sliced-walls-only-in-buildings.md):
 * only for a unit inside a building. A screen-only feature: no rule of the books is involved. The tests of the ceiling's height count every cell as inside.
 */
class HeightCutTest {
    /** 20" x 20": ground of 1" at x 4, 3" at x 6 and 5" at x 8, a trench 2" deep at x 2, a 4" wall at x 12, a 3" deck over x 15 to 17, y 8 to 11, on 1" ground at y 11. */
    private val board = Board(20, 20, List(400) { i -> if (i % 20 == 12) Terrain.WALL else if (i % 20 == 2) Terrain.TRENCH else Terrain.OPEN },
        List(400) { i -> when (i % 20) { 2 -> -2; 4 -> 1; 6 -> 3; 8 -> 5; in 15..17 -> if (i / 20 == 11) 1 else 0; else -> 0 } },
        decks = (15..17).flatMap { x -> (8..11).map { y -> Pos(x, y, 1) to Deck(3) } }.toMap())
    private fun mv(id: Int, p: Pos) = ModelView(id, 'A', "m$id", id < 10, p, Status.ACTIVE, 0, 6, false, 10, atX = p.x + 0.5f, atY = p.y + 0.5f)
    private fun view(active: Int?, vararg m: ModelView) = ViewState(1, 4, "I", m.toList(), 0, 0, emptyList(), emptyList(), active)
    private val everywhere = (0 until 20).flatMap { x -> (0 until 20).flatMap { y -> listOf(Pos(x, y), Pos(x, y, 1)) } }.toSet()
    /** The cut as for a unit inside a building, wherever it stands. */
    private fun inside(v: ViewState, fx: Fx? = null, armedTarget: Int? = null, aimedCell: Pos? = null, previewId: Int? = null, byHand: Int? = null, on: Boolean = true, eye: Boolean = false) =
        HeightCut.of(v, board, fx, armedTarget, aimedCell, previewId, byHand, on, eye, indoors = everywhere)
    private fun on(p: Pos) = inside(view(1, mv(1, p)))
    private fun fx(m: Motion) = Fx(1, m, 1000, false, "")

    @Test fun `the ceiling is 2 inches over the unit, and over the ground for one in a dug trench`() {
        assertEquals(HeightCut(2), on(Pos(0, 5))); assertEquals(HeightCut(3), on(Pos(4, 5))); assertEquals(HeightCut(5), on(Pos(6, 5))); assertEquals(HeightCut(7), on(Pos(8, 5)))
        assertEquals(HeightCut(2), on(Pos(2, 5))); assertEquals(HeightCut(5), on(Pos(16, 9, 1)), "on a deck")
    }

    @Test fun `nothing selected, the Eye view or the option off cut nothing`() {
        val v = view(null, mv(1, Pos(0, 5)))
        assertEquals(HeightCut.NONE, inside(v)); assertEquals(HeightCut(2), inside(v, previewId = 1))
        val a = view(1, mv(1, Pos(0, 5)))
        assertEquals(HeightCut.NONE, inside(a, eye = true)); assertEquals(HeightCut.NONE, inside(a, on = false))
        assertEquals(HeightCut(5), inside(a, byHand = 5, on = false), "by hand it still works")
    }

    @Test fun `the higher of the attacker and the target counts, and of both ends of a climb`() {
        val v = view(1, mv(1, Pos(0, 5)), mv(11, Pos(6, 5)))
        assertEquals(HeightCut(5), inside(v, armedTarget = 11)); assertEquals(HeightCut(7), inside(v, aimedCell = Pos(8, 3)))
        assertEquals(HeightCut(5), inside(v, fx(Motion.Strike(1, 11, "Rifle", true, "MISS", Status.ACTIVE, StrikeFx.DEFAULT))))
        // one ceiling from start to end, wherever the view has the climber meanwhile
        val climb = fx(Motion.Travel(1, listOf(Pos(7, 5), Pos(8, 5)), "move"))
        for (at in listOf(Pos(7, 5), Pos(8, 5))) assertEquals(HeightCut(7), inside(view(1, mv(1, at)), climb))
        assertEquals(HeightCut(7), inside(v, climb, armedTarget = 11, previewId = 11, byHand = 2), "the action playing comes first")
    }

    @Test fun `the deck over the unit goes, whatever its height, and shows again when raised by hand`() {
        for (at in listOf(Pos(16, 9), Pos(16, 11))) {
            val c = on(at); assertEquals(board.decks.keys, c.under, "all of it"); assertFalse(c.deckShown(board, at)); assertEquals(board.heightAt(at).toDouble(), c.top(board, at.copy(up = 1)))
        }
        assertEquals(3, on(Pos(16, 11)).ceiling, "from 1\" ground the deck is not above the ceiling")
        val up = inside(view(1, mv(1, Pos(16, 11))), byHand = 5); assertTrue(up.deckShown(board, Pos(16, 9)))
        assertTrue(on(Pos(4, 5)).deckShown(board, Pos(16, 9)), "from beside it, as high as the ceiling"); assertFalse(on(Pos(0, 5)).deckShown(board, Pos(16, 9)))
    }

    @Test fun `what is cut lies on the slice`() {
        val c = HeightCut(2)
        assertTrue(c.isCut(board, Pos(6, 5))); assertTrue(c.isCut(board, Pos(12, 5))); assertTrue(c.isCut(board, Pos(16, 9, 1))); assertFalse(c.isCut(board, Pos(4, 5))); assertFalse(c.isCut(board, Pos(16, 9)))
        assertEquals(2.0, c.top(board, Pos(6, 5))); assertEquals(1.0, c.top(board, Pos(4, 5))); assertEquals(0.0, c.top(board, Pos(16, 9, 1)))
        assertEquals(3.0, HeightCut.NONE.top(board, Pos(6, 5))); assertFalse(HeightCut.NONE.isCut(board, Pos(12, 5)))
    }

    @Test fun `a tap on the slice raises the ceiling until the spot shows`() {
        val c = HeightCut(2)
        assertEquals(5, c.raisedTo(board, Pos(6, 5))); assertEquals(null, c.raisedTo(board, Pos(4, 5)))
        val wall = Pos(12, 5); val up = assertNotNull(c.raisedTo(board, wall)); assertTrue(up > 2 && !HeightCut(up).isCut(board, wall), "$up")
    }

    @Test fun `the steps go up by the heights a model can stand at`() {
        assertEquals(listOf(2, 3, HeightCut.ALL), HeightCut.steps(board), "2 over 0 and 1; nothing is higher than the 5 over the platform of 3")
        assertTrue(HeightCut.steps(Board.open(20, 20)).let { it.size == 1 && it.single() == HeightCut.ALL }, "a flat table has nothing to cut")
    }

    @Test fun `one step up and down goes to the next of the steps, and no further than they do`() {
        val all = HeightCut.steps(board)
        assertEquals(listOf(null, 3), listOf(HeightCut(2).step(all, false), HeightCut(2).step(all, true)))
        assertEquals(listOf<Int?>(2, HeightCut.ALL), listOf(HeightCut(3).step(all, false), HeightCut(3).step(all, true)))
        assertEquals(listOf(3, HeightCut.ALL), listOf(HeightCut(5).step(all, false), HeightCut(5).step(all, true)), "a ceiling between the steps")
        assertEquals(2, HeightCut.byHand(board, HeightCut.UNDER).step(listOf(HeightCut.UNDER, 2, HeightCut.ALL), true, byHand = HeightCut.UNDER), "from the ground under low decks")
        assertEquals(listOf(3, null), listOf(HeightCut.NONE.step(all, false), HeightCut.NONE.step(all, true)))
    }

    @Test fun `on every table a step shows the ground under each deck, for a model to be placed there`() {
        for (m in tc.engine.sim.Maps.all) {
            val b = tc.engine.sim.Maps.board(m); val low = HeightCut.steps(b).first()
            for (p in b.decks.keys.map { it.flat }) if (b.passable(p) && b.standableAt(p)) assertTrue(low != HeightCut.ALL && !HeightCut.byHand(b, low).deckShown(b, p), "${m.id} at $p: the deck at ${b.deckOver(p)!!.h} with $low")
        }
    }

    // ---------- APP-280: only for a unit in a building ----------

    private fun table(vararg p: Pair<Piece, Int>): Board = Maps.board(MapLayout("t", "t", 24, 20, p.mapIndexed { i, (piece, x) -> Placement(piece, x, 4, single = true, id = "p$i") }, zone = 0, mirror = false))
    /** A house at x 2 to 7, y 4 to 8 (inside: x 3 to 6, y 5 to 7; doors at (2, 6) and (5, 8)) and a pillbox at x 12 to 17, y 4 to 8, with its roof 3" up. */
    private val town = table(TerrainPieces.building("House", listOf("444444", "4....4", ".....4", "4....4", "444.44")) to 2, BattlefieldPieces.pillbox(6) to 12)
    private val yard = Pos(1, 15); private val hall = Pos(4, 6); private val bunker = Pos(14, 6); private val roof = Pos(14, 6, 1)
    private fun at(p: Pos, fx: Fx? = null, armedTarget: Int? = null, aimedCell: Pos? = null, byHand: Int? = null, on: Boolean = true, eye: Boolean = false, route: List<Pos> = emptyList(), foe: Pos = Pos(20, 15)) =
        HeightCut.of(view(1, mv(1, p), mv(11, foe)), town, fx, armedTarget, aimedCell, byHand = byHand, on = on, eye = eye, route = route)
    private fun sliced(c: HeightCut) { assertEquals(2, c.ceiling, "$c") }

    @Test fun `inside is the floor within the four walls, and no doorway`() {
        assertEquals((3..6).flatMap { x -> (5..7).map { Pos(x, it) } }.toSet(), town.indoors.keys.filter { it.x < 10 }.toSet())
        assertTrue(bunker in town.indoors && roof !in town.indoors)
        assertFalse(Pos(2, 6) in town.indoors); assertFalse(Pos(5, 8) in town.indoors); assertFalse(yard in town.indoors)
    }

    @Test fun `every building of the palette has an inside, and no wall, corner or gantry has one`() {
        val missing = ArrayList<String>(); val extra = ArrayList<String>()
        for (e in PieceCatalog.entries.filter { it.group in listOf(PieceGroup.RUINS, PieceGroup.WALLS_AND_COVER, PieceGroup.RAISED_GROUND, PieceGroup.TRENCHES) }) for (size in e.offered) for (turn in 0..3) {
            val piece = size.piece.turned(turn)
            val b = runCatching { Maps.board(MapLayout("p", "p", piece.w + 16, piece.h + 16, listOf(Placement(piece, 8, 8, single = true, id = "p")), zone = 0, mirror = false)) }.getOrElse { throw AssertionError("${e.id} ${size.key} turn $turn: ${it.message}") }
            val id = "${e.id} ${size.key} turn $turn"
            val house = e.id.startsWith("hall-") || e.id.startsWith("barracks") || e.id in listOf("ruined-building", "tower", "pillbox")
            val none = e.id.startsWith("corner-ruin") || e.group != PieceGroup.RUINS && e.group != PieceGroup.RAISED_GROUND || e.id == "scaffold-tower" || e.id == "rock-stack"
            if (house && b.indoors.isEmpty()) missing += id
            if (none && b.indoors.isNotEmpty()) extra += id
        }
        assertTrue(missing.isEmpty(), "no inside: $missing"); assertTrue(extra.isEmpty(), "an inside: $extra")
        val gantry = table(TerrainPieces.gantry() to 2); assertTrue(gantry.indoors.isEmpty(), "a gantry has no wall on one side")
    }

    /** The ready-made tables: every ruined building and tower with walls has an inside; the fort's keep is solid stonework, and a gantry has one wall. */
    @Test fun `on every table the buildings have an inside`() {
        val bare = Maps.all.flatMap { l -> Maps.board(l).let { b -> b.features.filter { (it.kind == FeatureKind.RUINED_BUILDING || it.kind == FeatureKind.TOWER) && "Gantry" !in it.name && it.cells.any { p -> p.up == 0 && (b.lookAt(p) == Look.MASONRY || b.at(p) == Terrain.WALL) } && b.indoors.values.none { f -> f === it } }.map { "${l.id}: ${it.name}" } } }
        assertTrue(bare.isEmpty(), "${bare.size}: ${bare.distinctBy { it.substringAfter(": ") }}")
    }

    @Test fun `a unit is sliced for only inside a building`() {
        assertEquals(HeightCut.NONE, at(yard)); sliced(at(hall)); sliced(at(bunker)); assertEquals(HeightCut.NONE, at(roof))
        assertEquals(HeightCut.NONE, at(hall, on = false)); assertEquals(HeightCut.NONE, at(hall, eye = true))
        assertEquals(HeightCut.NONE, at(yard, armedTarget = 11, foe = hall), "an enemy inside, aimed at from outside")
        sliced(at(hall, armedTarget = 11))
    }

    @Test fun `a route in, through or ending inside slices, and one past it does not`() {
        sliced(at(yard, route = listOf(Pos(1, 6), Pos(2, 6), hall))); sliced(at(hall, route = listOf(Pos(2, 6), yard)))
        sliced(at(yard, route = listOf(Pos(2, 6), hall, Pos(5, 8), Pos(5, 9))))
        assertEquals(HeightCut.NONE, at(yard, route = listOf(Pos(1, 12), Pos(1, 9))))
    }

    @Test fun `a move or a shot that plays is sliced from its first frame to its last`() {
        fun walk(vararg p: Pos) = fx(Motion.Travel(11, p.toList(), "move"))
        for (p in listOf(walk(yard, Pos(2, 6), hall), walk(hall, Pos(2, 6), yard), walk(yard, hall, Pos(5, 9)))) sliced(at(yard, p))
        assertEquals(HeightCut.NONE, at(yard, walk(Pos(20, 15), Pos(20, 12))))
        sliced(at(hall, walk(Pos(20, 15), Pos(20, 12))))
        fun shot(who: Int, whom: Int) = fx(Motion.Strike(who, whom, "Rifle", true, "MISS", Status.ACTIVE, StrikeFx.DEFAULT))
        sliced(at(hall, shot(1, 11))); assertEquals(HeightCut.NONE, at(yard, shot(1, 11), foe = hall))
        assertEquals(HeightCut(5), at(yard, walk(Pos(20, 15), Pos(20, 12)), byHand = 5), "in the open the choice by hand holds")
    }

    @Test fun `by hand before and after`() {
        assertEquals(HeightCut(5), at(yard, byHand = 5)); assertEquals(HeightCut.NONE, at(hall, byHand = HeightCut.ALL)); assertEquals(HeightCut(5), at(hall, byHand = 5))
    }

    @Test fun `under a catwalk in the open only that deck goes, and a climb onto it shows it`() {
        val under = Pos(16, 9)
        assertEquals(HeightCut(null, board.decks.keys), HeightCut.of(view(1, mv(1, under)), board, null))
        assertEquals(HeightCut.NONE, HeightCut.of(view(1, mv(1, under)), board, fx(Motion.Travel(1, listOf(under, Pos(16, 8, 1)), "move"))))
        assertEquals(HeightCut.NONE, HeightCut.of(view(1, mv(1, under)), board, null, route = listOf(Pos(16, 8, 1))))
        assertEquals(HeightCut(3), HeightCut.of(view(1, mv(1, under)), board, null, byHand = 3), "by hand")
    }

    @Test fun `a tap on a wall opens a building the move can get into`() {
        val wall = Pos(2, 4)
        assertEquals(2, HeightCut.opens(town, wall, setOf(yard, hall)))
        assertEquals(null, HeightCut.opens(town, wall, setOf(yard)), "the move cannot get inside")
        assertEquals(null, HeightCut.opens(town, hall, setOf(yard, hall)), "the move ends there")
        assertEquals(null, HeightCut.opens(town, Pos(9, 9), setOf(yard, hall)), "no building")
    }

    private fun faces(m: TableMesh): List<List<V3>> = (0 until m.triangleCount).map { t -> (0..2).map { i -> val k = m.indices[t * 3 + i] * 3; V3(m.positions[k].toDouble(), m.positions[k + 1].toDouble(), m.positions[k + 2].toDouble()) } }

    /** How high triangle [t] is over the point (x, z), or null beside it. */
    private fun heightOver(t: List<V3>, x: Double, z: Double): Double? {
        val (a, b, c) = t; val d = (b.z - c.z) * (a.x - c.x) + (c.x - b.x) * (a.z - c.z); if (abs(d) < 1e-9) return null
        val u = ((b.z - c.z) * (x - c.x) + (c.x - b.x) * (z - c.z)) / d; val v = ((c.z - a.z) * (x - c.x) + (a.x - c.x) * (z - c.z)) / d
        return if (u < 0 || v < 0 || u + v > 1) null else u * a.y + v * b.y + (1 - u - v) * c.y
    }
    /** What is drawn in the middle of cell [p] at its highest. */
    private fun drawnTop(faces: List<List<V3>>, p: Pos): Double = faces.maxOf { t -> listOf(0.3, 0.5, 0.7).flatMap { x -> listOf(0.3, 0.5, 0.7).mapNotNull { z -> heightOver(t, p.x + x, p.y + z) } }.maxOrNull() ?: 0.0 }

    /** Every ready-made table at every height a unit can have on it. */
    @Test fun `every cut cell has its face on the slice, and nothing else does`() {
        val open = ArrayList<String>()
        for (l in Maps.all) {
            val b = Maps.board(l); val ground = TableMeshes.build(b, decks = false)
            for (c in HeightCut.steps(b).filter { it != HeightCut.ALL }) {
                val cut = HeightCut(c); val decks = TableMeshes.decks(b) { cut.deckShown(b, it) }
                val caps = faces(TableMeshes.caps(b, listOf(ground.solids, decks.solids), c))
                assertTrue(caps.all { t -> t.all { abs(it.y - c) < 0.02 } }, "${l.id} at $c: a face off the slice")
                val marked = HashSet<Pos>()
                for (t in caps) for (z in t.minOf { it.z }.toInt()..t.maxOf { it.z }.toInt()) for (x in t.minOf { it.x }.toInt()..t.maxOf { it.x }.toInt()) marked += Pos(x, z)
                val bare = (0 until b.height).flatMap { y -> (0 until b.width).map { x -> Pos(x, y) } }.filter { cut.isCut(b, it) && it !in marked && b.lookAt(it) != Look.WAGON }          // a wagon on its side is hollow (APP-299): a cut shows what lies in it
                    .let { l -> if (l.isEmpty()) l else (faces(ground) + faces(decks)).let { all -> l.filter { p -> drawnTop(all, p) > c + 0.05 } } }   // parts of a tank are drawn lower than its cells are
                bare.mapTo(open) { p -> "${l.id} at $c: $p ${b.lookAt(p)} ${b.groundAt(p)}+${b.obstacleAt(p)} ${b.featureAt(p)?.name} ${drawnTop(faces(ground), p)}" }
            }
            val high = (0 until ground.vertexCount).maxOf { ground.positions[it * 3 + 1] }.toInt() + 1
            assertEquals(0, TableMeshes.caps(b, listOf(ground.solids), high).vertexCount, "${l.id}: nothing is cut")
        }
        assertTrue(open.isEmpty(), "${open.size} cut cells with no face: ${open.take(20)}")
    }

    @Test fun `a sloping top is cut where it goes through the ceiling`() {
        // from 1" to 3" over 4": the ceiling at 2" meets it half way
        val bar = Solids(floatArrayOf(2f, 5f, 6f, 5f, 0.5f, 0f, 0f, 1f, 3f), FloatArray(0)); val open = Board.open(20, 20)
        val m = TableMeshes.caps(open, listOf(bar), 2); val xs = faces(m).flatten().map { it.x }
        assertEquals(4.0, xs.min(), 1e-5); assertEquals(6.0, xs.max(), 1e-5)
        assertEquals(0, TableMeshes.caps(open, listOf(bar), 3).vertexCount)
    }

    @Test fun `a finger reaches the ground behind a cut wall, and is told of a slice`() {
        val cam = TableCamera(20, 20, turn = 2); val w = 1000.0; val h = 700.0            // straight along the table, over the wall
        val at = V3(if (cam.eye.x > 12) 10.5 else 14.5, 0.0, 5.5); val s = assertNotNull(cam.project(at, w, h))
        val whole = cam.pickSpot(s.x, s.y, w, h, board)!!; val cut = cam.pickSpot(s.x, s.y, w, h, board, HeightCut(1))!!
        assertEquals(12, whole.cell.x, "the wall is in the way"); assertFalse(whole.slice); assertEquals(Pos(at.x.toInt(), 5), cut.cell); assertFalse(cut.slice)
        val on = assertNotNull(cam.project(V3(6.5, 2.0, 5.5), w, h)); val slice = cam.pickSpot(on.x, on.y, w, h, board, HeightCut(2))!!
        assertEquals(Pos(6, 5), slice.cell); assertTrue(slice.slice)
    }

    @Test fun `with no cut the table and the finger are as they were`() {
        val l = Maps.all.first { Maps.board(it).decks.isNotEmpty() }; val b = Maps.board(l); val cam = TableCamera(b.width, b.height)
        val m = TableMeshes.build(b); assertContentEquals(m.positions, TableMeshes.build(b).positions)
        for (y in 0 until b.height) for (x in 0 until b.width) { val p = Pos(x, y); assertEquals(TableMeshes.solidTop(b, p), HeightCut.NONE.top(b, p)); assertEquals(b.deckOver(p) != null, HeightCut.NONE.deckShown(b, p)) }
        for (sx in 0..900 step 90) for (sy in 0..600 step 60) {
            val a = cam.pickSpot(sx + 0.5, sy + 0.5, 900.0, 600.0, b); val c = cam.pickSpot(sx + 0.5, sy + 0.5, 900.0, 600.0, b, HeightCut(99))
            assertEquals(a?.cell, c?.cell); assertEquals(a?.x, c?.x)
        }
    }
}
