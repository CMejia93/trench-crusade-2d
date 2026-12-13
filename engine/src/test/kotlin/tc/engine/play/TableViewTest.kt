package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Look
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The HD-2D table view's math: the mesh built from a board, the camera's projection, and turning taps into cells and models. */
class TableViewTest {
    private fun flat(w: Int, h: Int, heights: List<Int>? = null) = Board(w, h, List(w * h) { Terrain.OPEN }, heights)

    @Test
    fun flatBoardHasOneTopPerCellAndTheSlabEdge() {
        val m = TableMeshes.build(flat(3, 2))
        // 6 tops + 10 edge faces down to the slab, two triangles each
        assertEquals((6 + 10) * 2, m.triangleCount)
        assertEquals(m.vertexCount * 4, m.colors.size)
        assertEquals(m.vertexCount * 3, m.normals.size)
    }

    @Test
    fun raisedCellGetsCliffFacesAndItsHeight() {
        val heights = List(9) { if (it == 4) 3 else 0 }
        val m = TableMeshes.build(flat(3, 3, heights))
        val ys = (0 until m.vertexCount).map { m.positions[it * 3 + 1] }
        assertEquals(3f, ys.max())
        assertEquals(TableMeshes.BASE.toFloat(), ys.min())
        // 9 tops + 12 edge faces + 4 cliff faces round the raised cell
        assertEquals((9 + 12 + 4) * 2, m.triangleCount)
    }

    @Test
    fun everyTriangleFacesItsNormal() {
        val cells = List(16) { if (it == 5) Terrain.WALL else if (it == 10) Terrain.COVER else Terrain.OPEN }
        val obst = List(16) { if (it == 10) 1 else 0 }
        val looks = List(16) { if (it == 10) Look.BARREL else Look.NONE }
        val m = TableMeshes.build(Board(4, 4, cells, List(16) { if (it < 4) 2 else 0 }, obstacles = obst, looks = looks))
        fun v(i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
        for (t in 0 until m.triangleCount) {
            val a = m.indices[t * 3]; val b = m.indices[t * 3 + 1]; val c = m.indices[t * 3 + 2]
            val face = (v(b) - v(a)) cross (v(c) - v(a))
            if (face.length < 1e-9) continue
            val n = V3(m.normals[a * 3].toDouble(), m.normals[a * 3 + 1].toDouble(), m.normals[a * 3 + 2].toDouble())
            assertTrue((face.unit() dot n) > 0.5, "triangle $t winds away from its normal")
        }
    }

    @Test
    fun wallStandsAboveTheGroundAndIsWhatATapHits() {
        val cells = List(25) { if (it == 12) Terrain.WALL else Terrain.OPEN }
        val b = Board(5, 5, cells)
        assertTrue(TableMeshes.solidTop(b, Pos(2, 2)) >= 3.0)
        assertEquals(0.0, TableMeshes.solidTop(b, Pos(1, 1)))
    }

    @Test
    fun targetProjectsToTheMiddleOfTheScreen() {
        for (turn in 0 until TableCamera.STEPS) {
            val cam = TableCamera(10, 8, turn = turn)
            val p = assertNotNull(cam.project(cam.target, 1600.0, 1000.0))
            assertTrue(abs(p.x - 800) < 1e-6 && abs(p.y - 500) < 1e-6)
        }
    }

    @Test
    fun rayThroughAProjectedPointGoesBackToIt() {
        val cam = TableCamera(20, 20, targetX = 7.0, targetZ = 12.0, turn = 1, zoom = 2.0)
        val pt = V3(9.3, 1.5, 10.2)
        val s = assertNotNull(cam.project(pt, 1200.0, 800.0))
        val d = cam.ray(s.x, s.y, 1200.0, 800.0)
        val toPt = (pt - cam.eye).unit()
        assertTrue((d dot toPt) > 0.999999)
    }

    @Test
    fun tapInTheMiddlePicksTheCellUnderTheTarget() {
        val b = flat(5, 5)
        for (turn in 0 until TableCamera.STEPS) {
            val cam = TableCamera(5, 5, targetX = 2.5, targetZ = 2.5, turn = turn)
            assertEquals(Pos(2, 2), cam.pick(500.0, 400.0, 1000.0, 800.0, b))
        }
    }

    @Test
    fun aTallColumnInFrontHidesTheCellBehindIt() {
        // turn 0 looks from the +x +z corner: cell (2,2) stands between the eye and cell (1,1)
        val heights = List(25) { if (it == 12) 6 else 0 }
        val b = flat(5, 5, heights)
        val cam = TableCamera(5, 5, targetX = 1.5, targetZ = 1.5, turn = 0, zoom = 3.0)
        assertEquals(Pos(2, 2), cam.pick(500.0, 400.0, 1000.0, 800.0, b))
        // seen from the opposite corner, (1,1) is in plain view
        val back = TableCamera(5, 5, targetX = 1.5, targetZ = 1.5, turn = 4, zoom = 3.0)
        assertEquals(Pos(1, 1), back.pick(500.0, 400.0, 1000.0, 800.0, b))
    }

    @Test
    fun panningFollowsTheFingerAndStaysOnTheTable() {
        val cam = TableCamera(30, 30, turn = 0, zoom = 2.0)
        val before = assertNotNull(cam.project(V3(15.0, 0.0, 15.0), 1000.0, 800.0))
        val moved = cam.panned(100.0, 0.0, 800.0)
        val after = assertNotNull(moved.project(V3(15.0, 0.0, 15.0), 1000.0, 800.0))
        assertTrue(abs(after.x - before.x - 100) < 2.0, "dragged 100 px right, the table moved ${after.x - before.x}")
        val far = cam.panned(1e6, 1e6, 800.0)
        assertTrue(far.targetX in 0.0..30.0 && far.targetZ in 0.0..30.0)
    }

    @Test
    fun tapOnAModelsPicturePicksIt() {
        val b = flat(6, 6)
        val cam = TableCamera(6, 6, targetX = 3.5, targetZ = 3.5, zoom = 3.0)
        val s = TableSprites.standee(7, b, Pos(3, 3), 25)
        val mid = assertNotNull(cam.project(s.foot + TableCamera.UP * (s.height / 2), 1000.0, 800.0))
        assertEquals(7, TableSprites.pick(cam, mid.x, mid.y, 1000.0, 800.0, listOf(s))?.id)
        assertEquals(null, TableSprites.pick(cam, 10.0, 10.0, 1000.0, 800.0, listOf(s)))
    }

    @Test
    fun aFingerOnTheTablePicksThePointUnderIt() {
        val b = flat(6, 6)
        val cam = TableCamera(6, 6, targetX = 3.0, targetZ = 3.0, zoom = 2.0)
        val sp = assertNotNull(cam.project(V3(2.3, 0.0, 3.7), 1000.0, 800.0))
        val (x, z) = assertNotNull(cam.pickPoint(sp.x, sp.y, 1000.0, 800.0, b))
        assertEquals(2.3, x, 0.02); assertEquals(3.7, z, 0.02)
    }

    @Test
    fun aPictureStandsWhereTheEngineStandsTheModelNotOnTheCellCentre() {
        // P5 of docs/tabletop-movement-v1.1.md: a 50mm base flush against a wall stands off its cell centre; the picture follows it
        val b = flat(6, 6)
        val s = TableSprites.standee(7, b, 3.98, 2.25, 50)
        assertEquals(3.98, s.foot.x, 1e-9); assertEquals(2.25, s.foot.z, 1e-9)
        assertEquals(TableSprites.standee(7, b, Pos(3, 2), 50).foot.y, s.foot.y, 1e-9)
    }

    @Test
    fun aStepStartsWhereTheViewWasAndEndsAnEighthRound() {
        val cam = TableCamera(10, 10)
        val turning = cam.turned(1)
        assertTrue(abs(turning.yaw - cam.yaw) < 1e-9)
        assertTrue(abs(turning.copy(spinDeg = 0.0).yaw - cam.yaw - Math.PI / 4) < 1e-9)
        assertEquals(0, cam.turned(-1).copy(spinDeg = 0.0).turned(1).turn)
    }

    @Test
    fun eightStepsComeBackToTheStart() {
        var cam = TableCamera(10, 10)
        repeat(TableCamera.STEPS) { cam = cam.turned(1).copy(spinDeg = 0.0) }
        assertEquals(0, cam.turn)
        assertTrue(abs(cam.yaw - TableCamera(10, 10).yaw) < 1e-9)
    }

    @Test
    fun oddStepsLookStraightAlongATableAxis() {
        for (turn in 1 until TableCamera.STEPS step 2) {
            val cam = TableCamera(10, 10, turn = turn)
            val e = cam.eye; val t = cam.target
            assertTrue(abs(e.x - t.x) < 1e-9 || abs(e.z - t.z) < 1e-9, "turn $turn: eye $e target $t")
        }
    }

    @Test
    fun homeTurnsBackTheShorterWay() {
        assertEquals(0, TableCamera(10, 10, turn = 3).home().turn)
        assertEquals(135.0, TableCamera(10, 10, turn = 3).home().spinDeg, 1e-9)
        assertEquals(-135.0, TableCamera(10, 10, turn = 5).home().spinDeg, 1e-9)
    }

    @Test
    fun anEdgeOnViewSeesATallColumnHideTheCellBehindIt() {
        // turn 1: yaw 90°, the eye is straight out along +x: cell (2,1) stands between the eye and cell (1,1)
        val heights = List(25) { if (it == 1 * 5 + 2) 6 else 0 }
        val b = flat(5, 5, heights)
        val cam = TableCamera(5, 5, targetX = 1.5, targetZ = 1.5, turn = 1, zoom = 3.0)
        assertEquals(Pos(2, 1), cam.pick(500.0, 400.0, 1000.0, 800.0, b))
        // from the other edge (turn 5) the same cell is in plain view
        assertEquals(Pos(1, 1), cam.copy(turn = 5).pick(500.0, 400.0, 1000.0, 800.0, b))
    }
}
