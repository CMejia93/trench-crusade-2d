package tc.engine.play

import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-32: one set of framing rules for both views; the numbers are the 2D map's (Board.kt before APP-32), and the 3D camera fits the box. */
class CameraDirectorTest {
    private fun mv(id: Int, x: Int, y: Int) = ModelView(id, 'A', "m$id", id < 10, Pos(x, y), Status.ACTIVE, 0, 6, false, 10, atX = x + 0.5f, atY = y + 0.5f)
    private val view = ViewState(1, 4, "I", listOf(mv(1, 4, 5), mv(11, 12, 9)), 0, 0, false, emptyList(), emptyList(), 1)
    private fun fx(m: Motion) = Fx(1, m, 1000, false, "")

    @Test fun aMoveFramesStartAndEndCentredOnTheEnd() {
        val s = assertNotNull(CameraDirector.forFx(fx(Motion.Travel(1, listOf(Pos(4, 5), Pos(5, 5), Pos(7, 6)), "move")), view))
        assertEquals(7.5, s.cx); assertEquals(6.5, s.cz)
        assertEquals(3 + 2.5, s.halfW); assertEquals(1 + 2.5, s.halfH)
        assertEquals(450, s.ms)
    }

    @Test fun anAttackFramesBothModels() {
        val s = assertNotNull(CameraDirector.forFx(fx(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT)), view))
        assertEquals(8.5, s.cx); assertEquals(7.5, s.cz)
        assertEquals(4 + 2.5, s.halfW); assertEquals(2 + 2.5, s.halfH)
    }

    @Test fun aSelfActionFramesTheModel() {
        val s = assertNotNull(CameraDirector.forFx(fx(Motion.Special(1, "Aim")), view))
        assertTrue(s.single); assertEquals(4.5, s.cx); assertEquals(5.5, s.cz)
    }

    @Test fun aMissingModelGivesNoShot() = assertNull(CameraDirector.forFx(fx(Motion.Activate(99)), view))

    @Test fun aPreviewFramesEveryPoint() {
        val s = assertNotNull(CameraDirector.forPreview(listOf(Pos(2, 2), Pos(10, 4), Pos(6, 8))))
        assertEquals(6.5, s.cx); assertEquals(5.5, s.cz); assertEquals(4 + 2.5, s.halfW); assertEquals(3 + 2.5, s.halfH)
        assertNull(CameraDirector.forPreview(emptyList()))
    }

    @Test fun theFramingKeepsTheBoxOnScreenInEveryView() {
        val shot = Shot(10.0, 12.0, 4.0, 3.0, 300)
        for (turn in 0 until TableCamera.STEPS) {
            val c = TableCamera(30, 30, turn = turn).framing(shot, 1600.0, 900.0)
            assertEquals(turn, c.turn)
            for (sx in listOf(-1.0, 1.0)) for (sz in listOf(-1.0, 1.0)) {
                val p = assertNotNull(c.project(tc.engine.play.V3(shot.cx + sx * shot.halfW, 0.0, shot.cz + sz * shot.halfH), 1600.0, 900.0))
                assertTrue(p.x in 0.0..1600.0 && p.y in 0.0..900.0, "turn $turn corner $sx,$sz at $p")
            }
        }
    }

    @Test fun aSmallerBoxIsShownCloser() {
        val cam = TableCamera(30, 30)
        val wide = cam.framing(Shot(15.0, 15.0, 8.0, 8.0, 0), 1600.0, 900.0)
        val tight = cam.framing(Shot(15.0, 15.0, 2.5, 2.5, 0), 1600.0, 900.0)
        assertTrue(tight.zoom > wide.zoom, "${tight.zoom} > ${wide.zoom}")
        assertTrue(tight.zoom <= TableCamera.MAX_ZOOM)
    }

    /** APP-49: with the HUD's bands as insets, the framed attacker and target land in the free part of the view, in every turn of the view. */
    @Test fun insetsKeepTheFramedModelsInTheFreePartOfTheView() {
        val w = 1600.0; val h = 720.0
        // the HUD on an 800 x 360 dp phone at 2 px per dp: top 110 dp (☰ row, camera bar, calc bars), bottom 70 dp (action bar), right 50 dp (rail)
        val insets = ViewInsets.of(800.0, 360.0, 0.0, 110.0, 50.0, 70.0)
        val free = insets.free(w, h)
        val shots = listOf(
            assertNotNull(CameraDirector.forFx(fx(Motion.Strike(1, 11, "Rifle", true, "hit", Status.ACTIVE, StrikeFx.DEFAULT)), view)),
            CameraDirector.forAim(mv(1, 10, 14), mv(11, 16, 12)),
            assertNotNull(CameraDirector.forFx(fx(Motion.Special(1, "Aim")), view)),
        )
        for (shot in shots) for (turn in 0 until TableCamera.STEPS) {
            val c = TableCamera(30, 30, turn = turn).framing(shot, w, h, insets)
            for (sx in listOf(-1.0, 1.0)) for (sz in listOf(-1.0, 1.0)) for (y in listOf(0.0, TableCamera.FRAME_HEIGHT)) {
                val p = assertNotNull(c.project(V3(shot.cx + sx * shot.halfW, y, shot.cz + sz * shot.halfH), w, h))
                assertTrue(p.x in free.left..free.right && p.y in free.top..free.bottom, "turn $turn shot $shot corner $sx,$sz,$y at $p, free $free")
            }
            // and the middle of the shot is near the middle of the free part, not of the whole view
            val m = assertNotNull(c.project(V3(shot.cx, 0.0, shot.cz), w, h))
            assertTrue(Math.abs(m.y - (free.top + free.bottom) / 2) < h * 0.08, "turn $turn: centre at ${m.y}, free centre ${(free.top + free.bottom) / 2}")
        }
    }

    @Test fun noInsetsFrameAsBefore() {
        val shot = Shot(10.0, 12.0, 4.0, 3.0, 300)
        assertEquals(TableCamera(30, 30).framing(shot, 1600.0, 900.0), TableCamera(30, 30).framing(shot, 1600.0, 900.0, ViewInsets.NONE))
        assertEquals(ScreenRect(0.0, 0.0, 1600.0, 900.0), ViewInsets.NONE.free(1600.0, 900.0))
    }
}
