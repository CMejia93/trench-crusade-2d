package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-285: the clock of a shot the camera follows: half speed from the end of its dice until it lands. */
class SlowShotTest {
    private fun mv(id: Int, x: Int, mine: Boolean) = ModelView(id, 'x', "m$id", mine, Pos(x, 5), Status.ACTIVE, 0, 6, false, 10)
    private val v = ViewState.EMPTY.copy(models = listOf(mv(0, 2, true), mv(1, 20, false)))
    private val open = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private val dice = listOf(RollBeat(1, listOf(StepBeat(100, 500)), 500))
    /** 500 ms of camera and dice, then 1,000 ms of action. */
    private val plain = Fx(1, Motion.Strike(0, 1, "w", true, "MINOR HIT", Status.ACTIVE, StrikeFx(AttackFx.RIFLE)), 1500, false, "", rollIds = listOf(1), diceMs = 400, startAt = 500f / 1500, beats = dice, leadMs = 100)

    @Test fun `half speed from the dice to the landing and normal speed around it`() {
        val f = plain.slowed(600)
        assertEquals(2100, f.ms)
        assertEquals(listOf(0L, 300, 500, 800, 1100, 1300, 1500), listOf(0L, 300, 500, 1100, 1700, 1900, 2100).map { f.played(it) })
        for (at in 0..1500 step 50) assertEquals(at.toLong(), f.played(f.realAt(at).toLong()), "at $at")
        for ((real, normal) in listOf(0f to 0f, 500f / 2100 to 500f / 1500, 1700f / 2100 to 1100f / 1500, 1f to 1f)) assertEquals(normal, f.part(real), 1e-4f)
    }

    @Test fun `the action keeps its own times`() {
        val f = plain.slowed(600)
        assertEquals(listOf(plain.waitMs, plain.actMs), listOf(f.waitMs, f.actMs)); assertEquals(plain.startAt, f.startAt)
        assertEquals(plain, f.atSpeed()); assertEquals(f, f.slowed(600), "never slowed twice")
        assertEquals(plain.ms + plain.actMs, plain.slowed(9_000).ms, "no longer than the action")
        assertEquals(plain, plain.slowed(0))
        for (at in listOf(0, 300, 700, 1500)) { assertEquals(at.toLong(), plain.played(at.toLong())); assertEquals(at, plain.realAt(at)) }
        assertEquals(0.3f, plain.part(0.3f))
    }

    @Test fun `the sounds of the shot are slowed with it and those of the dice are not`() {
        val land = Projectiles.followLand(plain.motion, null, v, open, plain.actMs, plain.id)!!
        val f = plain.slowed(land)
        fun at(x: Fx, name: String) = SoundCues.of(x, v, open).single { it.name == name }.atMs
        for (n in listOf("dice-roll", "dice-land")) assertEquals(at(plain, n), at(f, n), n)
        assertEquals(500 + land, at(plain, "wound")); assertEquals(500 + 2 * land, at(f, "wound"))
    }

    @Test fun `the effect of the hit pops at the slowed landing, and sooner when the rest goes on at normal speed`() {
        val f = plain.slowed(500); val pops = EffectPops()
        val hit = StatusEffect("blood", "x", StatusEffect.Kind.DEBUFF, 1)
        pops.see(v, null, null, 0)
        pops.see(v.copy(models = v.models.map { if (it.id == 1) it.copy(effects = listOf(hit)) else it }), f, 1000L, 1000)
        val at = 1000L + f.realAt(500 + (FxPose.impactAt((f.motion as Motion.Strike).fx) * 1000).toInt())
        assertEquals(0, pops.live(at - 1).size); assertEquals(1, pops.live(at).size)
        // skipped half way to it
        val now = 1000L + 700; val from = now - f.played(700)
        pops.retime(now) { from + f.played(it - 1000L) }
        val sooner = from + 500 + (FxPose.impactAt(f.motion.fx) * 1000).toInt()
        assertTrue(sooner < at); assertEquals(0, pops.live(sooner - 2).size); assertEquals(1, pops.live(sooner + 1).size)
    }
}
