package tc.app

import org.junit.Assert.assertEquals
import org.junit.Test
import tc.engine.play.ModelView
import tc.engine.play.Prompt
import tc.engine.sim.Pos
import tc.engine.sim.Status

/** SIM-27: two small bases may stand in one cell, so a tap goes by the base under the finger. */
class TappedModelTest {
    private fun mv(id: Int, x: Float, y: Float) = ModelView(id, 'a', "m$id", true, Pos(x.toInt(), y.toInt()), Status.ACTIVE, 0, 6, false, 30, atX = x, atY = y)

    @Test fun aTapPicksTheBaseUnderTheFinger() {
        val a = mv(1, 5.0f, 3.0f); val b = mv(2, 5.75f, 3.75f); val cell = Pos(5, 3)
        assertEquals(1, tapped(listOf(a, b), cell, 1)?.id)
        assertEquals(2, tapped(listOf(a, b), cell, 2)?.id)
        assertEquals("no base under the finger: the one nearest the cell's centre", 2, tapped(listOf(a, b), cell, null)?.id)
        assertEquals("the finger is on a model that is not a choice", null, tapped(listOf(b), cell, 1)?.id)
    }

    /** APP-99: Options > Follow the shot decides for a long shot as it does for one at a point. */
    @Test fun theFollowSettingDecidesForALongShot() {
        assertEquals("always: both sides", listOf(true, true), listOf(followsLong(2, true, false), followsLong(2, false, false)))
        assertEquals("from the Eye view: only yours fired from it", listOf(true, false, false), listOf(followsLong(1, true, true), followsLong(1, true, false), followsLong(1, false, true)))
        assertEquals("off", false, followsLong(0, true, true))
    }

    /** APP-285: a shot is slowed until it lands exactly when the camera follows it: the 3D table shows, no look is open, and the setting says so. */
    @Test fun onlyAFollowedShotIsSlowed() {
        fun at(id: Int, x: Int, mine: Boolean) = mv(id, x + 0.5f, 5.5f).copy(mine = mine)
        val v = tc.engine.play.ViewState.EMPTY.copy(models = listOf(at(1, 2, true), at(2, 20, false), at(3, 8, false)))
        val b = tc.engine.sim.Board(30, 10, List(300) { tc.engine.sim.Terrain.OPEN }, List(300) { 0 })
        fun shot(from: Int, to: Int) = tc.engine.play.Fx(1, tc.engine.sim.Motion.Strike(from, to, "w", true, "DOWN", Status.ACTIVE, tc.engine.sim.StrikeFx(tc.engine.sim.AttackFx.RIFLE)), 2000, false, "", diceMs = 500, startAt = 0.25f)
        fun slow(f: tc.engine.play.Fx, shows: Boolean = true, setting: Int = 2, fromEye: Boolean = false, view: tc.engine.play.ViewState = v, done: Int = 0) = slowedShot(f, view, b, shows, done, setting, fromEye).slowMs
        val mine = shot(1, 2); val land = tc.engine.play.Projectiles.followLand(mine.motion, null, v, b, 1500, 1)!!
        assertEquals("always: both sides", listOf(land, land), listOf(slow(mine), slow(shot(2, 1))))
        assertEquals("from the Eye view: only yours fired from it", listOf(land, 0, 0), listOf(slow(mine, setting = 1, fromEye = true), slow(mine, setting = 1), slow(shot(2, 1), setting = 1, fromEye = true)))
        assertEquals("off, in 2D or with a look open, and a target within 12 inches", listOf(0, 0, 0), listOf(slow(mine, setting = 0, fromEye = true), slow(mine, shows = false), slow(shot(1, 3))))
        // a shot at a point: yours, once
        val spot = Pos(10, 5); val m = (mine.motion as tc.engine.sim.Motion.Strike).copy(target = tc.engine.sim.Motion.Strike.POINT, landedAt = spot)
        val pv = v.copy(flights = listOf(tc.engine.sim.ShotFlight(4, 1, spot, spot, false, emptyList(), false, 1)))
        assertEquals("at a point", listOf(true, false), listOf(slow(mine.copy(motion = m), view = pv) > 0, slow(mine.copy(motion = m), view = pv, done = 4) > 0))
    }

    /** APP-101: a tap on a model centres the camera on it, unless it is a target of what is being aimed. */
    @Test fun aTappedModelIsCentredOnUnlessItIsTargeted() {
        assertEquals("the ground", false, centresOn(null, false, emptySet(), false))
        assertEquals("a model, nothing aimed", true, centresOn(1, false, setOf(1), false))
        assertEquals("a target while aiming", false, centresOn(1, true, setOf(1, 2), false))
        assertEquals("another model while aiming", true, centresOn(3, true, setOf(1, 2), false))
        assertEquals("the tap armed an attack", false, centresOn(1, false, setOf(1), true))
    }

    /** APP-197, APP-282: never while an action plays, before the match, or where a tap on a unit answers. */
    @Test fun theSmallPanelHasAPlaceAtAnyChoice() {
        assertEquals("the opponent's turn", true, statFits(Prompt.Watching, quiet = true))
        assertEquals("a question", true, statFits(Prompt.SoundRetreat(0), quiet = true))
        assertEquals("an action plays", false, statFits(Prompt.Watching, quiet = false))
        assertEquals("no match", listOf(false, false), listOf(statFits(Prompt.Starting, true), statFits(null, true)))
    }
}
