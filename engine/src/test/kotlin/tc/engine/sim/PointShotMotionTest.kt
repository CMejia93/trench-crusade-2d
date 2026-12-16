package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.CameraDirector
import tc.engine.play.FocusSet
import tc.engine.play.Fx
import tc.engine.play.FxPose
import tc.engine.play.ModelView
import tc.engine.play.Projectiles
import tc.engine.play.SpriteRows
import tc.engine.play.V3
import tc.engine.play.ViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * APP-62: a shot at a point (Rulebook p.24 BLAST "a visible point on the battlefield") sends one motion of its own, also when it catches no one, and
 * the models a BLAST catches only react: the shell is drawn once (docs/plans/2026-12-15-app-62-point-shot-motion.md). SCATTER: Rulebook p.27.
 */
class PointShotMotionTest {
    private val data = TestShared.data

    private class Played(val strikes: List<Motion.Strike>, val flights: List<ShotFlight>, val log: List<String>) {
        val shots get() = strikes.filter { !it.fx.reactOnly }
        val reactions get() = strikes.filter { it.fx.reactOnly }
    }

    private fun play(action: Action, dice: List<Int>, vararg ms: Triple<Int, ModelDef, Pos>): Played {
        val log = ArrayList<String>(); val strikes = ArrayList<Motion.Strike>(); val flights = ArrayList<ShotFlight>()
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, Board(30, 12, List(360) { Terrain.OPEN }, null), models, 5, TestShared.cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        g.flightListener = { flights += it }
        g.motion = { if (it is Motion.Strike) { if (it.atPoint) assertEquals(1, flights.size, "the follow camera knows the shot when it plays"); strikes += it } }
        g.apply(action, ScriptedRng(dice + List(60) { 1 }))
        return Played(strikes, flights, log)
    }
    private val launcher get() = Triple(0, data.model("feldkaplan+grenade-launcher"), Pos(2, 5))
    private val bull get() = Triple(0, data.model("brazen-bull+murad-bombard"), Pos(2, 5))
    private fun foe(x: Int, y: Int) = Triple(1, data.model("janissary"), Pos(x, y))
    private val at = Pos(14, 5)

    @Test fun `a point shot that catches no one is still drawn once, to the point - Rulebook p24`() {
        val p = play(Action.Shoot(-1, "grenade-launcher", at = at), List(4) { 6 }, launcher, foe(27, 10))
        val s = p.strikes.single()
        assertTrue(s.atPoint && s.ranged && !s.fx.reactOnly && s.goesOff, "$s")
        assertEquals("HIT", s.result); assertEquals(at, s.landedAt); assertEquals("grenade-launcher", s.weaponId)
    }

    @Test fun `a point shot that catches three models is drawn once and they only react - Rulebook p24`() {
        val p = play(Action.Shoot(-1, "grenade-launcher", at = at), List(4) { 6 }, launcher, foe(14, 4), foe(14, 6), foe(15, 5))
        assertTrue(p.strikes.first().atPoint, "the shot comes before the models it catches")
        assertEquals(at, p.shots.single().landedAt)
        assertEquals(setOf(1, 2, 3), p.reactions.map { it.target }.toSet()); assertEquals(3, p.reactions.size)
        assertTrue(p.reactions.all { it.landedAt == at })
    }

    @Test fun `a point shot that misses without SCATTER is drawn to the point and does not go off - Rulebook p24`() {
        val s = play(Action.Shoot(-1, "grenade-launcher", at = at), List(4) { 1 }, launcher, foe(14, 4)).strikes.single()
        assertEquals("MISS", s.result); assertEquals(at, s.landedAt); assertTrue(s.atPoint && !s.goesOff)
    }

    @Test fun `a point shot that scatters is drawn once, to where it came down - Rulebook p27`() {
        val p = play(Action.Shoot(-1, "murad-bombard", at = Pos(16, 5)), List(4) { 1 }, bull, foe(14, 5), foe(20, 8))
        val s = p.shots.single()
        assertEquals("SCATTER", s.result); assertTrue(s.atPoint && s.goesOff)
        assertEquals(assertNotNull(p.flights.single().landing), s.landedAt)
    }

    @Test fun `a BLAST at a model that scatters is drawn once and the models it catches only react - Rulebook p27`() {
        val p = play(Action.Shoot(1, "murad-bombard"), List(4) { 1 }, bull, foe(14, 5), foe(20, 8))
        val s = p.shots.single()
        assertEquals("MISS", s.result); assertEquals(1, s.target); assertTrue(s.goesOff)
        assertEquals(p.flights.single().landing, s.landedAt)
    }

    @Test fun `a BLAST that hits its model is drawn once and the others it catches only react - Rulebook p24`() {
        val p = play(Action.Shoot(1, "grenade-launcher"), List(4) { 6 }, launcher, foe(14, 5), foe(14, 6), foe(15, 5))
        assertEquals(1, p.shots.single().target)
        assertEquals(setOf(2, 3), p.reactions.map { it.target }.toSet())
    }

    // ---------- the views' maths

    private fun mv(id: Int, x: Int, y: Int, mine: Boolean) = ModelView(id, 'x', "m$id", mine, Pos(x, y), Status.ACTIVE, 0, 6, false, 10)
    private val view = ViewState.EMPTY.copy(models = listOf(mv(0, 2, 5, true), mv(1, 14, 4, false)))
    private val board = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private fun shot(result: String, reactOnly: Boolean = false, target: Int = Motion.Strike.POINT) =
        Motion.Strike(0, target, "w", true, result, Status.ACTIVE, StrikeFx(AttackFx.SHELL, blast = 3, reactOnly = reactOnly), landedAt = at)

    @Test fun `the shell of a point shot flies to its landing point, goes off unless it missed, and the camera lands with it`() {
        for (r in listOf("HIT", "SCATTER", "MISS")) {
            val s = Projectiles.plan(shot(r), view, board, 1000, 3).single()
            assertEquals(V3(14.5, 0.0, 5.5), s.to, r); assertEquals(r != "MISS", s.hit, r)
            assertEquals(s.to, Projectiles.offTarget(shot(r), view, board, 1000, 3), r)
            val f = ShotFlight(1, 0, at, at.takeIf { r != "MISS" }, r == "SCATTER", emptyList(), true, 1)
            assertEquals(maxOf(Projectiles.FOLLOW_MIN_MS, s.landMs), Projectiles.followMs(f, shot(r), view, board, 1000, 3, 0), r)
        }
        val fx = Fx(1, shot("HIT"), 1000, false, "")
        assertEquals(8.5, assertNotNull(CameraDirector.forFx(fx, view)).cx, 1e-9)
        assertEquals(2, FocusSet.of(view, board, fx).points.size)
    }

    @Test fun `a model caught by the shot reacts while nothing flies and the shooter stays still`() {
        val m = shot("DOWN", reactOnly = true, target = 1)
        assertTrue(Projectiles.plan(m, view, board, 1000).isEmpty()); assertNull(Projectiles.launchAt(m, view, board, 1000))
        val (shooter, target) = view.models
        for (i in 0..20) assertEquals(shooter.atX to shooter.atY, FxPose.centre(shooter, view, m, i / 20f))
        assertTrue((0..20).any { FxPose.centre(target, view, m, it / 20f) != target.atX to target.atY }, "the target recoils")
        assertTrue((0..20).any { FxPose.centre(shooter, view, shot("HIT"), it / 20f) != shooter.atX to shooter.atY }, "the shot itself kicks")
        val at = { id: Int -> view.models.firstOrNull { it.id == id }?.let { it.atX to it.atY } }
        assertNull(SpriteRows.heading(m, 0, at)); assertNotNull(SpriteRows.heading(shot("HIT"), 0, at))
        // the follow camera of a scattered BLAST at a model arrives with the reaction, as it did with the replayed shell
        val f = ShotFlight(1, 0, Pos(10, 5), this.at, true, listOf(1), true, 1)
        assertEquals(2600, Projectiles.followMs(f, m, view, board, 4000, 1, 0))
    }
}
