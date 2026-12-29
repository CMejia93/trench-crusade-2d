package tc.engine.play

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Motion
import tc.engine.sim.Placement
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces
import tc.engine.sim.TestShared
import tc.engine.sim.Warband

/** MOVE-17 P6: a table with decks as the 3D view and the player's prompts see it. */
class DeckViewTest {
    /** A bare 20" x 11" table with a 3" deck over x 8-13, y 4-6. */
    private val board = Board(20, 11, List(220) { Terrain.OPEN }, List(220) { 0 }, decks = (8..13).flatMap { x -> (4..6).map { y -> Pos(x, y, 1) to Deck(3, post = x == 8 || x == 13) } }.toMap())

    @Test fun theMeshHasTheSlabsUnlessHidden() {
        val with = TableMeshes.build(board); val without = TableMeshes.build(board, decks = false)
        fun ys(m: TableMesh) = m.positions.filterIndexed { i, _ -> i % 3 == 1 }.toSet()
        assertTrue(with.triangleCount > without.triangleCount)
        assertTrue(3f in ys(with) && 2.75f in ys(with), "a 1/4\" slab, its top at 3\"")
        assertFalse(3f in ys(without))
    }

    /** SCENARIOS-16: a walkway turned a quarter keeps its ladder at its end, not on its long side. */
    @Test fun aTurnedWalkwayKeepsItsLadderAtItsEnd() {
        for (piece in listOf(TerrainPieces.catwalk(6, 1, 3), TerrainPieces.catwalk(6, 2, 3), TerrainPieces.gantry(6))) for (turn in 0..3) {
            val p = piece.turned(turn)
            val b = Maps.board(MapLayout("t", "T", 20, 20, listOf(Placement(p, 6, 6, single = true)), zone = 3))
            val m = TableMeshes.build(b); val d = b.decks.keys
            val x0 = d.minOf { it.x }; val x1 = d.maxOf { it.x } + 1; val z0 = d.minOf { it.y }; val z1 = d.maxOf { it.y } + 1
            // the rungs and rails stand 0.07" proud of a face
            fun proud(at: Int, k: Int, out: Double) = (0 until m.vertexCount).count { abs(m.positions[3 * it + k] - (at + out)) < 0.001 && m.positions[3 * it + 1] > 2.9f }
            val ends = proud(x0, 0, -0.07) + proud(x1, 0, 0.07); val sides = proud(z0, 2, -0.07) + proud(z1, 2, 0.07)
            val (atEnd, along) = if (turn % 2 == 0) ends to sides else sides to ends
            assertTrue(atEnd > 0 && along == 0, "${piece.name} ${piece.w}x${piece.h} turned $turn: $atEnd at its ends, $along along it")
        }
    }

    /** SCENARIOS-18: a floor beside a masonry wall rests on it: no post on that side, its boards go on to the wall's face, a beam runs into the wall. */
    @Test fun aFloorRestsOnTheWallsOfItsRuin() {
        for (piece in listOf(TerrainPieces.cornerRuin("443.34", "43112", 2 to 2), TerrainPieces.ruinedBuilding(), TerrainPieces.barracks(deck = true), TerrainPieces.gantry(6))) for (turn in 0..3) {
            val p = piece.turned(turn); val name = "${piece.name} turned $turn"
            val b = Maps.board(MapLayout("t", "T", 20, 20, listOf(Placement(p, 5, 5, single = true)), zone = 0)); val m = TableMeshes.build(b)
            fun v(i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
            val tris = (0 until m.triangleCount).map { t -> (0 until 3).map { v(m.indices[t * 3 + it]) } }
            val boards = tris.filter { t -> t.all { abs(it.y - 3.0) < 1e-6 } }
            var sides = 0
            for (d in b.decks.keys) for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                val w = d.flat.step(dx, dy); if (d.step(dx, dy) in b.decks || b.lookAt(w) != tc.engine.sim.Look.MASONRY || b.heightAt(w) < 3) continue
                sides++
                val x = d.x + 0.5 + dx * 0.65; val z = d.y + 0.5 + dy * 0.65          // in the strip between the cell's edge and the wall
                assertTrue(boards.any { t -> val s = (0..2).map { i -> val a = t[i]; val c = t[(i + 1) % 3]; (c.x - a.x) * (z - a.z) - (c.z - a.z) * (x - a.x) }; s.all { it >= -1e-9 } || s.all { it <= 1e-9 } }, "$name: a gap between the boards of $d and the wall")
                // a post is 0.16" square, just inside the edge of its cell, from the ground to the boards
                val px = d.x + 0.5 + dx * 0.38; val pz = d.y + 0.5 + dy * 0.38
                assertTrue(tris.none { t -> t.all { abs(it.x - px) < 0.1 && abs(it.z - pz) < 0.1 } && t.maxOf { it.y } - t.minOf { it.y } > 2 }, "$name: a post on $d against the wall")
            }
            assertTrue(sides >= 3, name)
            assertTrue(tris.any { t -> t.all { abs(it.y - 2.57) < 1e-6 } }, "$name: a beam under the boards")
        }
    }

    /** SCENARIOS-18: doors and windows between walls at least 3" high carry a lintel over any head; other gaps do not. */
    @Test fun aDoorAndAWindowHaveALintel() {
        fun openings(p: tc.engine.sim.Piece): Map<Pos, Int> {
            val b = Maps.board(MapLayout("t", "T", 20, 20, listOf(Placement(p, 5, 5, single = true)), zone = 0))
            return b.features.single().cells.flatMap { q -> listOf(1 to 0, 0 to 1).map { (dx, dy) -> Pos(q.x - 5, q.y - 5) to b.opening(q, dx, dy).size } }.filter { it.second > 0 }.toMap()
        }
        assertEquals(mapOf(Pos(2, 0) to 1), openings(TerrainPieces.cornerRuin("443.34", "43112", 2 to 2)), "the door; the west wall's window ends in a 2\" stub")
        assertEquals(mapOf(Pos(1, 0) to 2, Pos(0, 2) to 2), openings(TerrainPieces.cornerRuin("441144", "44..4", null)))
        assertEquals(emptyMap(), openings(TerrainPieces.cornerRuin("221.2", "2112", null)), "low walls")
        for (l in Maps.all) { val b = Maps.board(l); val m = TableMeshes.build(b)
            // a pillbox's firing slits stop at 1.75" by design and stand beside its doors: only their own cells are left out, the doors are not
            val slits = b.features.filter { it.dress == tc.engine.sim.Dress.PILLBOX }.flatMap { f -> f.cells.filter { it.up == 0 && b.obstacleAt(it) in 1..2 } }
            fun atSlit(x: Float, z: Float) = slits.any { x >= it.x - 0.01f && x <= it.x + 1.01f && z >= it.y - 0.01f && z <= it.y + 1.01f }
            // what lies on the ground beside a door, under 0.6" high, does not hang over it (SCENARIOS-33)
            for (f in b.features) for (q in f.cells) for ((dx, dy) in listOf(1 to 0, 0 to 1)) for (o in b.opening(q, dx, dy)) {
                val low = (0 until m.vertexCount).filter { m.normals[it * 3 + 1] < -0.9f && abs(m.positions[it * 3] - o.x - 0.5f) < 1.6f && abs(m.positions[it * 3 + 2] - o.y - 0.5f) < 1.6f && !atSlit(m.positions[it * 3], m.positions[it * 3 + 2]) &&
                    m.positions[it * 3 + 1] > b.groundAt(o) + 0.6f }.minOf { m.positions[it * 3 + 1] }
                assertTrue(low >= 2.5f, "${l.id}: something hangs $low over the opening at $o")
            } }
    }

    @Test fun aTapFindsTheDeckOrTheGroundUnderIt() {
        val cam = TableCamera(20, 11); val w = 1000.0; val h = 700.0
        val on = assertNotNull(cam.project(V3(10.5, 3.0, 5.5), w, h))
        cam.pickSpot(on.x, on.y, w, h, board)!!.let { assertEquals(Pos(10, 5, 1), it.cell); assertTrue(abs(it.x - 10.5) < 0.1 && abs(it.z - 5.5) < 0.1) }
        val low = assertNotNull(cam.project(V3(10.5, 0.0, 5.5), w, h))
        cam.pickSpot(low.x, low.y, w, h, board, HeightCut.ground(board))!!.let { assertEquals(Pos(10, 5), it.cell) }
    }

    /** APP-246: a deck over the ceiling, or over the unit, is not there for the finger; one of two is left out alone. */
    @Test fun aTapGoesThroughADeckThatIsCutAway() {
        val cam = TableCamera(20, 11); val w = 1000.0; val h = 700.0
        val low = assertNotNull(cam.project(V3(10.5, 0.0, 5.5), w, h))
        assertEquals(Pos(10, 5), cam.pickSpot(low.x, low.y, w, h, board, HeightCut(2))!!.cell)
        assertEquals(Pos(10, 5), cam.pickSpot(low.x, low.y, w, h, board, HeightCut(5, board.decks.keys))!!.cell)
        val on = assertNotNull(cam.project(V3(10.5, 3.0, 5.5), w, h))
        assertEquals(Pos(10, 5, 1), cam.pickSpot(on.x, on.y, w, h, board, HeightCut(3))!!.cell)
        // the decks by themselves are all that the mesh without them lacks
        val decks = TableMeshes.decks(board); assertEquals(TableMeshes.build(board).triangleCount, TableMeshes.build(board, decks = false).triangleCount + decks.triangleCount)
        val part = TableMeshes.decks(board) { it.x < 10 }; assertTrue(part.triangleCount in 1 until decks.triangleCount)
    }

    @Test fun theEyeMeetsThePlanks() {
        fun hit(eye: V3, to: V3) = EyeCamera(eye, 0.0, 0.0).hit(board, to - eye)
        assertEquals(Pos(10, 5, 1), (hit(V3(3.5, 7.0, 5.5), V3(10.5, 3.0, 5.5)) as EyeCamera.Hit.Point).cell, "from above, its top")
        assertEquals(Pos(10, 5), (hit(V3(3.5, 1.2, 5.8), V3(10.5, 0.0, 5.8)) as EyeCamera.Hit.Point).cell, "under it, the ground")
        assertTrue(hit(V3(3.5, 1.2, 5.5), V3(10.5, 0.0, 5.5)) is EyeCamera.Hit.Blocked, "SIM-70: its post in the way")
        assertTrue(hit(V3(3.5, 1.2, 5.5), V3(10.5, 3.1, 5.5)) is EyeCamera.Hit.Blocked, "from below, its underside")
    }

    @Test fun picturesAndRangesLieAtTheirLevel() {
        assertEquals(3.0, TableSprites.standee(1, board, Pos(10, 5, 1), 25).foot.y); assertEquals(0.0, TableSprites.standee(1, board, Pos(10, 5), 25).foot.y)
        fun square(up: Int) = listOf(Pt(900, 450, up), Pt(1100, 450, up), Pt(1100, 550, up), Pt(900, 550, up))
        val f = RangeShape.fill(listOf(square(0), square(1))) { TableMeshes.solidTop(board, it) }
        assertEquals(setOf(0.0, 3.0), f.filterIndexed { i, _ -> i % 5 == 4 }.toSet())
        // up a ladder at the west end, then along the deck
        val m = Motion.Travel(1, listOf(Pos(6, 5), Pos(7, 5), Pos(8, 5, 1), Pos(9, 5, 1)), "move", listOf(Pt(650, 550), Pt(750, 550), Pt(850, 550, 1), Pt(950, 550, 1)))
        assertEquals(0f, FxPose.travelHeight(board, m, 0.1f)); assertEquals(3f, FxPose.travelHeight(board, m, 0.9f))
    }

    @Test fun aModelIsPlacedOnADeckAndWalksAlongIt() {
        val layout = MapLayout("deck-view", "Deck view", 36, 36, listOf(Placement(TerrainPieces.catwalk(8, 2, 3), 1, 8, id = "zone")), zone = 6)
        val s = InteractiveSession(TestShared.data, Warband("me", listOf("yeoman")), Warband("ai", listOf("yeoman")), Scenario.I.withMap(layout), 3L, 0, manualDeploy = true).noPause()
        val done = CountDownLatch(1); var failure: Throwable? = null; var sent: Pt? = null
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.Deploy -> {
                        val m = p.remaining.first(); val c = p.zoneOf(m).filter { it.up == 1 }.minWith(compareBy({ it.x }, { it.y }))
                        assertEquals(1, s.deploySnap(m, c.x + 0.5f, c.y + 0.5f, up = 1)!!.to.up); assertEquals(0, s.deploySnap(m, c.x + 0.5f, c.y + 0.5f, up = 0)!!.to.up)
                        s.deploy(m, c)
                    }
                    is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                    is Prompt.PickAction -> {
                        val m = p.active
                        if (sent == null) {
                            assertEquals(1, m.level)
                            assertTrue(RangeShape.on(p.reach.move, 1).isNotEmpty() && RangeShape.on(p.reach.move, 0).isNotEmpty(), "a range on each level")
                            val v = s.pathPreview(listOf(Pt(m.at.x + 200, m.at.y, 1)))!!
                            assertEquals(1, v.points.single().up); assertEquals(200, v.total)
                            sent = v.points.single(); s.act(v.action as Action.Move)
                        } else { assertEquals(sent, m.at); assertTrue(s.state.invariantViolations().isEmpty()); done.countDown(); s.endActivation() }
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    else -> {}
                }
            } catch (t: Throwable) { failure = t; done.countDown() }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS)); s.stop()
        failure?.let { throw it }
    }
}
