package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * APP-30 A0 (docs/plans/2026-12-12-3d-animations.md): the pose maths moved from the app's FxDraw into the engine, so 2D and 3D share it.
 * The fixed numbers below are the ones the 2D map used before the move.
 */
class FxPoseTest {
    private fun mv(id: Int, x: Int, y: Int, status: Status = Status.ACTIVE) = ModelView(id, 'A', "m$id", id == 1, Pos(x, y), status, 0, 6, false, 0)
    private fun view(vararg ms: ModelView) = ViewState.EMPTY.copy(models = ms.toList())
    private fun near(a: Float, b: Float, msg: String = "") = assertTrue(abs(a - b) < 1e-4f, "$msg: $a vs $b")

    @Test fun `the easing and path numbers are the old 2D ones`() {
        near(0.875f, FxPose.travelEase("dash", 0.5f), "dash")
        near(0.325f, FxPose.travelEase("charge", 0.5f), "charge")
        near(0.5f, FxPose.travelEase("retreat", 0.5f), "retreat")
        near(0.5f, FxPose.travelEase("move", 0.5f), "move")
        assertEquals(2f to 1f, FxPose.alongPath(listOf(Pos(0, 0), Pos(2, 0), Pos(2, 2)), 0.75f))
        near(0.5f, FxPose.swing(StrikeFx(AttackFx.STAB), 0.15f).first, "stab")
        near(0.18f, FxPose.swing(StrikeFx(AttackFx.SLASH), 0.3f).second, "slash sideways")
        near(0.4f, FxPose.impactAt(StrikeFx(AttackFx.RIFLE)), "rifle")
    }

    @Test fun `a mover starts on the first cell and ends on the last`() {
        val m = mv(1, 4, 0)
        val path = listOf(Pos(0, 0), Pos(1, 0), Pos(2, 0), Pos(3, 0), Pos(4, 0))
        for (kind in listOf("move", "dash", "charge", "retreat")) {
            val a = Motion.Travel(1, path, kind)
            assertEquals(0.5f to 0.5f, FxPose.centre(m, view(m), a, 0f), kind)
            assertEquals(4.5f to 0.5f, FxPose.centre(m, view(m), a, 1f), kind)
            assertEquals(0f, FxPose.pose(m, view(m), a, 1f).lift, "$kind: no bob at rest")
        }
        assertTrue(FxPose.pose(m, view(m), Motion.Travel(1, path, "move"), 0.4f).lift > 0f, "a walker bobs")
    }

    @Test fun `a thrown model is not walked - no bob, and a fast ease-out (APP-78)`() {
        val m = mv(1, 4, 0)
        val path = listOf(Pos(0, 0), Pos(1, 0), Pos(2, 0), Pos(3, 0), Pos(4, 0))
        for (kind in listOf("forced", "forced-down")) {
            val a = Motion.Travel(1, path, kind)
            assertEquals(0.5f to 0.5f, FxPose.centre(m, view(m), a, 0f), kind)
            assertEquals(4.5f to 0.5f, FxPose.centre(m, view(m), a, 1f), kind)
            for (t in listOf(0.1f, 0.4f, 0.7f)) assertEquals(0f, FxPose.pose(m, view(m), a, t).lift, "$kind at $t: no walking bob")
            near(0.875f, FxPose.travelEase(kind, 0.5f), kind)
            assertTrue(FxPose.travelEase(kind, 0.3f) > FxPose.travelEase("move", 0.3f), "$kind starts faster than a walk")
        }
    }

    @Test fun `a striker is forward when its blow lands and a missed ranged target stays put`() {
        val a = mv(1, 0, 0); val b = mv(2, 1, 0)
        for (k in AttackFx.entries.filter { !it.ranged }) {
            val s = Motion.Strike(1, 2, "w", false, "MINOR HIT", Status.ACTIVE, StrikeFx(k))
            assertTrue(FxPose.centre(a, view(a, b), s, FxPose.impactAt(s.fx)).first > a.atX, "$k lunges towards the target")
        }
        val miss = Motion.Strike(1, 2, "w", true, "MISS", Status.ACTIVE, StrikeFx(AttackFx.RIFLE))
        for (i in 0..10) assertEquals(b.atX to b.atY, FxPose.centre(b, view(a, b), miss, i / 10f))
        val hit = miss.copy(result = "MINOR HIT")
        assertTrue(FxPose.centre(b, view(a, b), hit, 0.5f).first > b.atX, "a hit shoves the target away from the shooter")
    }

    @Test fun `a target knocked Down falls after the blow and a Down model lies at rest`() {
        val a = mv(1, 0, 0); val b = mv(2, 3, 0, Status.DOWN)
        val s = Motion.Strike(1, 2, "w", true, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.RIFLE))
        assertEquals(0f, FxPose.pose(b, view(a, b), s, 0.3f).tilt, "still standing before the shot lands")
        assertEquals(Status.ACTIVE, FxPose.shownStatus(b, s, 0.3f))
        assertEquals(1f, FxPose.pose(b, view(a, b), s, 1f).tilt)
        assertEquals(1f, FxPose.pose(b, view(a, b), null, 0f).tilt)
        assertEquals(0f, FxPose.pose(a, view(a, b), null, 0f).tilt)
    }

    @Test fun `a target taken Out of Action fades once its result shows and is gone before the action ends`() {
        val a = mv(1, 0, 0); val b = mv(2, 3, 0, Status.OUT)
        for (fx in listOf(StrikeFx(AttackFx.RIFLE), StrikeFx(AttackFx.SLASH), StrikeFx(AttackFx.RIFLE).copy(hitAt = 0.4f, fallAt = 0.8f), StrikeFx(AttackFx.RIFLE).copy(hitAt = 0.5f, fallAt = 0.99f))) {
            val s = Motion.Strike(1, 2, "w", fx.kind.ranged, "OUT OF ACTION", Status.ACTIVE, fx)
            fun gone(t: Float) = FxPose.pose(b, view(a, b), s, t).gone
            assertEquals(0f, gone(FxPose.resultAt(fx)), "$fx: solid until the result shows")
            assertEquals(1f, gone(1f), "$fx: gone at the end")
            assertTrue((0..20).map { gone(it / 20f) }.zipWithNext().all { (x, y) -> y >= x }, "$fx: never comes back")
            assertEquals(0f, FxPose.pose(a, view(a, b), s, 1f).gone, "the striker stays")
        }
        val down = mv(2, 3, 0, Status.DOWN)
        assertEquals(0f, FxPose.pose(down, view(a, down), Motion.Strike(1, 2, "w", true, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.RIFLE)), 1f).gone)
    }
}
