package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * APP-50 (docs/plans/2026-12-13-app-50-see-through-terrain.md): the models the 3D view keeps clear of terrain, and only where terrain hides them.
 * A screen-only feature: no rule of the books is involved.
 */
class FocusSetTest {
    /** A 20 x 20 table with a wall row (4" tall as the 3D table draws it) across z = 5, from x = 0 to 19. */
    private val board = Board(20, 20, List(400) { i -> if (i / 20 == 5) Terrain.WALL else Terrain.OPEN })
    private val open = Board(20, 20, List(400) { Terrain.OPEN })
    private fun mv(id: Int, x: Int, y: Int, baseMm: Int = 25) =
        ModelView(id, 'A', "m$id", id < 10, Pos(x, y), Status.ACTIVE, 0, 6, false, 10, baseMm = baseMm, atX = x + 0.5f, atY = y + 0.5f)
    private val view = ViewState(1, 4, "I", listOf(mv(1, 10, 10), mv(2, 4, 12, baseMm = 50), mv(11, 10, 2)), 0, 0, emptyList(), emptyList(), 1)
    private fun fx(m: Motion) = Fx(1, m, 1000, false, "")

    @Test fun `an attack keeps its attacker and its target`() {
        val f = FocusSet.of(view, board, fx(Motion.Strike(1, 11, "Rifle", true, "MISS", Status.ACTIVE, StrikeFx.DEFAULT)))
        assertEquals(Focus.Why.ACTION, f.why)
        assertEquals(listOf(1, 11), f.points.map { it.id })
        assertEquals(10.5, f.points[0].x); assertEquals(10.5, f.points[0].z); assertEquals(0.0, f.points[0].y)
        assertEquals(FocusSet.MIN_R, f.points[0].r)
        assertTrue(f.busy)
    }

    @Test fun `a BLAST keeps the area round its centre as wide as the blast, up to the cap`() {
        val f = FocusSet.of(view, board, fx(Motion.Strike(1, 11, "Grenade", true, "MISS", Status.ACTIVE, StrikeFx(tc.engine.sim.AttackFx.RIFLE, blast = 2))))
        assertEquals(2.0, f.points.single { it.id == 11 }.r)
        val big = FocusSet.of(view, board, fx(Motion.Strike(1, 11, "Bombard", true, "MISS", Status.ACTIVE, StrikeFx(tc.engine.sim.AttackFx.RIFLE, blast = 6))))
        assertEquals(FocusSet.MAX_R, big.points.single { it.id == 11 }.r)
    }

    @Test fun `a move keeps the mover, a self ACTION only the model`() {
        assertEquals(listOf(1), FocusSet.of(view, board, fx(Motion.Travel(1, listOf(Pos(8, 10), Pos(10, 10)), "move"))).points.map { it.id })
        assertEquals(listOf(1), FocusSet.of(view, board, fx(Motion.Special(1, "Aim"))).points.map { it.id })
        assertEquals(listOf(1, 2), FocusSet.of(view, board, fx(Motion.Special(1, "Heal", target = 2))).points.map { it.id })
    }

    @Test fun `aiming keeps the active model and the target or the aimed cell`() {
        val a = FocusSet.of(view, board, null, armedTarget = 11)
        assertEquals(Focus.Why.AIM, a.why); assertEquals(listOf(1, 11), a.points.map { it.id })
        val c = FocusSet.of(view, board, null, aimedCell = Pos(3, 3))
        assertEquals(listOf(1, -1), c.points.map { it.id }); assertEquals(3.5, c.points[1].x); assertEquals(3.5, c.points[1].z)
        assertEquals(setOf(1), c.ids)
    }

    @Test fun `a previewed unit is kept on its own, and nothing otherwise`() {
        val p = FocusSet.of(view, board, null, previewId = 2)
        assertEquals(Focus.Why.PREVIEW, p.why); assertEquals(listOf(2), p.points.map { it.id }); assertFalse(p.busy)
        assertEquals(Focus.NONE, FocusSet.of(view, board, null))
    }

    @Test fun `the action playing wins over an aim, and the Eye view turns it all off`() {
        val f = FocusSet.of(view, board, fx(Motion.Activate(2)), armedTarget = 11, previewId = 1)
        assertEquals(Focus.Why.ACTION, f.why); assertEquals(listOf(2), f.points.map { it.id })
        assertEquals(Focus.NONE, FocusSet.of(view, board, fx(Motion.Activate(2)), armedTarget = 11, eye = true))
    }

    @Test fun `a model not on the table gives no point`() {
        assertEquals(Focus.NONE, FocusSet.of(view, board, fx(Motion.Activate(99))))
        val off = view.copy(models = view.models + mv(12, -1, -1))
        assertEquals(listOf(1), FocusSet.of(off, board, fx(Motion.Strike(1, 12, "Rifle", true, "MISS", Status.ACTIVE, StrikeFx.DEFAULT))).points.map { it.id })
    }

    @Test fun `the capsule is a little wider than the base`() {
        assertEquals(FocusSet.MIN_R, FocusSet.radius(25))
        assertEquals(60 / 25.4 / 2 + FocusSet.MARGIN, FocusSet.radius(60), 1e-9)
        assertEquals(FocusSet.MAX_R, FocusSet.radius(160))
        assertEquals(FocusSet.radius(50), FocusSet.of(view, board, null, previewId = 2).points.single().r)
    }

    /** APP-100: the opening is 1.6 times as wide as before, and what counts as hidden still goes by the model, not by the opening. */
    @Test fun `a wider opening does not change what counts as hidden`() {
        assertEquals(1.92, FocusSet.MIN_R, 1e-9); assertEquals(0.8, FocusSet.MARGIN, 1e-9)
        // right behind the wall: the opening's radius reaches past the wall, the model is hidden all the same
        val close = FocusSet.of(view.copy(models = listOf(mv(1, 10, 6))), board, null, previewId = 1)
        assertTrue(FocusSet.isHidden(close.points.single(), board, V3(10.5, 6.0, -10.0)))
        val shell = FocusSet.flying(V3(10.5, 1.0, 8.0))
        assertEquals(-1, shell.id); assertTrue(FocusSet.isHidden(shell, board, V3(10.5, 1.4, 2.0))); assertFalse(FocusSet.isHidden(shell, open, V3(10.5, 1.4, 2.0)))
    }

    @Test fun `only points that terrain hides from the camera are kept`() {
        // the camera south of the wall (z < 5), 12" up: the wall hides model 1 (z 10.5) behind it, not model 11 in front of it (z 2.5)
        val eye = V3(10.0, 12.0, -10.0)
        val f = FocusSet.of(view, board, fx(Motion.Strike(11, 1, "Rifle", true, "MISS", Status.ACTIVE, StrikeFx.DEFAULT)))
        assertEquals(listOf(1), FocusSet.hidden(f, board, eye).points.map { it.id })
        // the same with no wall: nothing to cut
        assertEquals(Focus.NONE, FocusSet.hidden(FocusSet.of(view, open, fx(Motion.Activate(1))), open, eye))
        // seen from high above, the wall hides nothing
        assertEquals(Focus.NONE, FocusSet.hidden(f, board, V3(10.0, 40.0, -10.0)))
        // a model right behind a wall, the camera on its other side: the wall behind it hides nothing
        val behind = view.copy(models = listOf(mv(1, 10, 4)))
        assertEquals(Focus.NONE, FocusSet.hidden(FocusSet.of(behind, board, fx(Motion.Activate(1))), board, eye))
    }

    @Test fun `the table camera behind a wall cuts it, in every quarter turn`() {
        // model 1 stands 1.5" north of the wall: the 42° camera looking from the south side sees only its head over the wall; from the north
        // the wall is behind it and nothing is cut
        val near = view.copy(models = listOf(mv(1, 10, 7)))
        val f = FocusSet.of(near, board, null, previewId = 1)
        val hiddenIn = (0 until TableCamera.STEPS).filter { turn ->
            val eye = TableCamera(20, 20, 10.5, 7.5, turn = turn, zoom = 3.0).eye
            val kept = FocusSet.hidden(f, board, eye).points.isNotEmpty()
            assertEquals(FocusSet.isHidden(f.points.single(), board, eye), kept, "turn $turn")
            kept
        }
        // the eye is south of the wall (z < 5) exactly when it looks from the south-east, south or south-west
        val south = (0 until TableCamera.STEPS).filter { TableCamera(20, 20, 10.5, 7.5, turn = it, zoom = 3.0).eye.z < 5.0 }
        assertTrue(south.isNotEmpty())
        assertEquals(south, hiddenIn)
    }

    /** APP-246: a wall that is sliced under the line of view hides nothing, nor does a deck that is not drawn. */
    @Test fun `terrain that is cut away hides no model`() {
        val p = FocusSet.of(view, board, null, previewId = 11).points.single(); val eye = V3(10.5, 14.0, 18.0)       // over the 4" wall at z 5 to the model at z 2
        assertTrue(FocusSet.isHidden(p, board, eye)); assertFalse(FocusSet.isHidden(p, board, eye, HeightCut(0)))
        val roof = Board(20, 20, List(400) { Terrain.OPEN }, decks = (8..12).flatMap { x -> (0..4).map { y -> Pos(x, y, 1) to tc.engine.sim.Deck(3) } }.toMap())
        assertTrue(FocusSet.isHidden(p, roof, eye)); assertFalse(FocusSet.isHidden(p, roof, eye, HeightCut(2))); assertFalse(FocusSet.isHidden(p, roof, eye, HeightCut(3, roof.decks.keys)))
    }
}
