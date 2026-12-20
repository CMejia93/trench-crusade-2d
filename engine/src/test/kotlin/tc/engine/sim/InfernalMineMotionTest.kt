package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.CameraDirector
import tc.engine.play.FocusSet
import tc.engine.play.Fx
import tc.engine.play.FxPose
import tc.engine.play.ModelView
import tc.engine.play.Projectiles
import tc.engine.play.ViewState

/**
 * APP-70: what an Infernal Mine (Naval Raiders p.34) sends to be drawn: one explosion at the marker when it goes off, and a bomb that comes down without
 * going off when it is left there (docs/plans/archive/2026-12-16-app-70-infernal-mine-pictures.md).
 */
class InfernalMineMotionTest {
    private val data = TestShared.data
    private class Says(val mine: Boolean) : BloodChooser by NoChoice {
        var asked = 0
        override fun leaveMine(g: GameState, hag: ModelState, at: Pos, foes: Int, friends: Int): Boolean { asked++; return mine }
    }
    private val strikes = ArrayList<Motion.Strike>()

    private fun game(chooser: BloodChooser, vararg foes: Pos): GameState {
        val ms = listOf(ModelState(0, 0, 0, data.model("sea-hag+infernal-mine"), Pos(3, 6))) +
            foes.mapIndexed { i, p -> ModelState(i + 1, 1, i, data.model("azeb-skirmisher"), p) }
        val g = GameState(data, Board(60, 12, List(720) { Terrain.OPEN }, null), ms, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        strikes.clear(); g.motion = { if (it is Motion.Strike) strikes += it }
        return g
    }
    private fun GameState.setOff() = apply(legalActions().filterIsInstance<Action.Cast>().single { it.spell == "detonate-infernal" }, SeededRng(3))

    @Test fun `a mine that catches two models is one explosion at the marker and they only react - Naval Raiders p34`() {
        val at = Pos(25, 6)
        val g = game(NoChoice, Pos(24, 6), Pos(26, 7), Pos(50, 6))
        g.infernalMarks += GameState.InfernalMark(0, at); g.setOff()
        val burst = strikes.first()
        assertTrue(burst.fx.burstOnly && burst.atPoint && burst.goesOff, "$burst"); assertEquals(at, burst.landedAt)
        assertEquals(1, strikes.count { it.fx.burstOnly })
        assertEquals(setOf(1, 2), strikes.drop(1).map { it.target }.toSet()); assertEquals(3, strikes.size)
        assertTrue(strikes.drop(1).all { it.fx.reactOnly && it.landedAt == at })
    }

    @Test fun `a mine that catches no one still goes off - Naval Raiders p34`() {
        val g = game(NoChoice, Pos(50, 6))
        g.infernalMarks += GameState.InfernalMark(0, Pos(25, 6)); g.setOff()
        assertTrue(strikes.single().fx.burstOnly); assertTrue(g.infernalMarks.isEmpty())
    }

    @Test fun `a bomb shot at a point and left there comes down without going off - Naval Raiders p34`() {
        for (hit in listOf(6, 1)) {
            val says = Says(true); val g = game(says, Pos(25, 6), Pos(50, 6))
            g.apply(Action.Shoot(-1, INFERNAL_BOMB, at = Pos(25, 8)), ScriptedRng(List(4) { hit } + List(60) { 2 }))
            val s = strikes.single()
            assertEquals("MINE", s.result); assertTrue(s.atPoint && !s.goesOff && s.missed)
            assertEquals(g.infernalMarks.single().pos, s.landedAt); assertEquals(1, says.asked)
        }
    }

    @Test fun `a bomb that scatters off its target and is left there comes down without going off - Naval Raiders p34`() {
        val says = Says(true); val g = game(says, Pos(25, 6), Pos(50, 6))
        g.apply(Action.Shoot(1, INFERNAL_BOMB), ScriptedRng(listOf(1, 1) + List(60) { 2 }))
        val s = strikes.single()
        assertEquals("MINE", s.result); assertEquals(1, s.target); assertFalse(s.goesOff)
        assertEquals(g.infernalMarks.single().pos, s.landedAt); assertEquals(1, says.asked, "asked once")
        assertNull(g.mineAnswer)
    }

    @Test fun `a bomb that is not left goes off as before - Naval Raiders p34`() {
        val says = Says(false); val g = game(says, Pos(25, 6), Pos(50, 6))
        g.apply(Action.Shoot(1, INFERNAL_BOMB), ScriptedRng(listOf(1, 1) + List(60) { 2 }))
        assertEquals("MISS", strikes.first().result); assertTrue(strikes.first().goesOff); assertTrue(g.infernalMarks.isEmpty())
        assertEquals(1, says.asked)
    }

    // ---------- the views' maths
    private val at = Pos(14, 5)
    private fun mv(id: Int, x: Int, y: Int, mine: Boolean) = ModelView(id, 'x', "m$id", mine, Pos(x, y), Status.ACTIVE, 0, 6, false, 10)
    private val view = ViewState.EMPTY.copy(models = listOf(mv(0, 2, 5, true), mv(1, 14, 4, false)))
    private val board = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private fun fx(burst: Boolean) = StrikeFx(AttackFx.GRENADE, blast = 3, burstOnly = burst)
    private val burst = Motion.Strike(0, Motion.Strike.POINT, "w", true, "HIT", Status.ACTIVE, fx(true), landedAt = at)

    @Test fun `nothing flies at a mine that goes off and its owner stands still`() {
        assertTrue(Projectiles.plan(burst, view, board, 1000).isEmpty()); assertNull(Projectiles.launchAt(burst, view, board, 1000))
        val hag = view.models[0]
        for (i in 0..10) assertEquals(hag.atX to hag.atY, FxPose.centre(hag, view, burst, i / 10f))
        val f = Fx(1, burst, 1000, byAi = false, text = "")
        assertEquals(listOf(14.5 to 5.5), FocusSet.of(view, board, f).points.map { it.x to it.z }, "the view looks at the mine, not at its owner")
        assertEquals(14.5 to 5.5, CameraDirector.forFx(f, view)!!.let { it.cx to it.cz })
    }

    @Test fun `a bomb left as a mine flies to where it lies and does not burst`() {
        for (target in listOf(Motion.Strike.POINT, 1)) {
            val s = Motion.Strike(0, target, "w", true, "MINE", Status.ACTIVE, fx(false), landedAt = at)
            val shot = Projectiles.plan(s, view, board, 1000).single()
            assertFalse(shot.hit); assertTrue(shot.launchMs < shot.landMs); assertEquals(14.5 to 5.5, shot.to.x to shot.to.z)
            val foe = view.models[1]; assertEquals(foe.atX to foe.atY, FxPose.centre(foe, view, s, 0.7f), "the model it missed is not shoved")
        }
    }
}
