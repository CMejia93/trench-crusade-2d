package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.SpecialFx
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-244: which sounds an animation makes, and when. */
class SoundCuesTest {
    private fun mv(id: Int, x: Int, mine: Boolean, mm: Int = 25, flying: Boolean = false, status: Status = Status.ACTIVE) = ModelView(id, 'x', "m$id", mine, Pos(x, 5), status, 0, 6, false, 10, baseMm = mm, flying = flying)
    private val open = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private val near = ViewState.EMPTY.copy(models = listOf(mv(0, 2, true), mv(1, 3, false)))
    private val far = ViewState.EMPTY.copy(models = listOf(mv(0, 2, true), mv(1, 14, false), mv(2, 15, false), mv(3, 16, false)))
    private fun strike(fx: StrikeFx, result: String = "DOWN", target: Int = 1) = Motion.Strike(0, target, "w", fx.kind.ranged, result, Status.ACTIVE, fx)
    /** An animation whose action takes [act] ms after the dice of [rolls] (the number of dice of each step). */
    private fun fx(m: Motion, act: Int = 1500, rolls: List<List<Int>> = emptyList(), pace: Double = 1.0): Fx {
        val beats = FxTiming.sequence(rolls.mapIndexed { i, d -> RollSpan(i + 1, d) }, pace); val dice = beats.lastOrNull()?.end ?: 0
        return Fx(1, m, dice + act, false, "", rollIds = beats.map { it.rollId }, diceMs = dice, startAt = dice.toFloat() / (dice + act), beats = beats)
    }
    private fun cues(m: Motion, view: ViewState = far, act: Int = 1500) = SoundCues.of(fx(m, act), view, open)
    private fun List<Cue>.at(name: String) = filter { it.name == name }.map { it.atMs }

    @Test fun `every attack and every special ACTION has a sound`() {
        for (k in AttackFx.entries) {
            val c = cues(strike(StrikeFx(k)), if (k.ranged) far else near)
            assertTrue(c.any { it.name == SoundCues.name(k) }, "$k: $c"); assertTrue(c.all { it.name in SoundCues.NAMES }, "$k: $c")
        }
        for (k in SpecialFx.entries) assertTrue(cues(Motion.Special(0, "s", fx = k)).single().name in SoundCues.NAMES, "$k")
    }

    @Test fun `APP-290 a failed cast sounds like a miss, throws nothing and the camera stays on the caster`() {
        val ok = Motion.Special(0, "s", 1, tc.engine.sim.SpecialFx.GAZE); val bad = ok.copy(failed = true)
        assertEquals(listOf("curse"), cues(ok).map { it.name }); assertEquals(listOf("miss"), cues(bad).map { it.name })
        assertEquals(1, Projectiles.plan(ok, far, open, 1500, 1).size); assertTrue(Projectiles.plan(bad, far, open, 1500, 1).isEmpty())
        assertTrue(CameraDirector.turns(fx(ok)) && !CameraDirector.turns(fx(bad)))
        assertTrue(!assertNotNull(CameraDirector.forFx(fx(ok), far)).single && assertNotNull(CameraDirector.forFx(fx(bad), far)).single)
    }

    @Test fun `each result has its own sound when the picture shows it`() {
        for (k in listOf(AttackFx.RIFLE, AttackFx.SLASH)) {
            val f = StrikeFx(k); val v = if (k.ranged) far else near
            val hit = (FxPose.impactAt(f) * 1500).toInt(); val fell = (FxPose.resultAt(f) * 1500).toInt()
            val at = mapOf("MISS" to ("miss" to hit), "NO EFFECT" to ("armour" to hit), "MINOR HIT" to ("wound" to hit), "DOWN" to ("fall" to fell), "OUT OF ACTION" to ("death" to fell))
            for ((result, want) in at) {
                val c = cues(strike(f, result), v).filter { it.name != SoundCues.name(k) }
                assertEquals(listOf(want), c.map { it.name to it.atMs }, "$k $result")
            }
        }
    }

    @Test fun `the weapon sounds as it fires, or just before the blow lands`() {
        val shot = strike(StrikeFx(AttackFx.RIFLE))
        assertEquals(listOf(Projectiles.plan(shot, far, open, 1500, 1).single().launchMs), cues(shot).at("rifle"))
        val blow = StrikeFx(AttackFx.CLEAVE)
        assertEquals(listOf((FxPose.impactAt(blow) * 1500).toInt() - SoundCues.SWING_MS), cues(strike(blow), near).at("cleave"))
    }

    @Test fun `the dice roll and land before the action`() {
        val f = fx(strike(StrikeFx(AttackFx.RIFLE)), rolls = listOf(listOf(2, 3)))
        val c = SoundCues.of(f, far, open); val steps = f.beats.single().steps
        assertEquals(steps.map { it.start }, c.at("dice-roll")); assertEquals(steps.map { it.land }, c.at("dice-land"))
        assertTrue(c.at("rifle").single() >= f.waitMs && c.at("dice-land").last() <= f.waitMs)
        assertEquals(c.map { it.atMs }.sorted(), c.map { it.atMs })
    }

    @Test fun `dice shown before a question do not sound again`() {
        val beats = FxTiming.sequence(listOf(RollSpan(7, listOf(2, 2), shown = 1)), 1.0)
        val f = Fx(1, strike(StrikeFx(AttackFx.SLASH)), 3000, false, "", rollIds = listOf(7), diceMs = beats.last().end, startAt = beats.last().end / 3000f, beats = beats)
        assertEquals(1, SoundCues.of(f, near, open).at("dice-roll").size)
    }

    @Test fun `a BLAST on three models is one shot, one explosion and three results`() {
        val f = StrikeFx(AttackFx.SHELL, heavy = true, blast = 3, area = 3)
        val point = strike(f, "HIT", Motion.Strike.POINT).copy(landedAt = Pos(15, 5))
        val c = cues(point) + (1..3).flatMap { cues(strike(f.copy(reactOnly = true), "OUT OF ACTION", it)) }
        assertEquals(1, c.at("cannon").size); assertEquals(1, c.at("explosion").size); assertEquals(3, c.at("death").size); assertEquals(5, c.size)
    }

    @Test fun `a shot that scatters goes off, a clean miss and a bomb left as a mine do not`() {
        val f = StrikeFx(AttackFx.GRENADE, blast = 2, gas = true)
        val scatter = cues(strike(f, "MISS").copy(landedAt = Pos(12, 5)))
        assertEquals(1, scatter.at("explosion").size); assertEquals(1, scatter.at("gas").size); assertEquals(0, scatter.at("miss").size)
        assertEquals(listOf("throw", "miss"), cues(strike(f, "MISS")).map { it.name })
        assertEquals(listOf("throw"), cues(strike(f, "MINE", Motion.Strike.POINT).copy(landedAt = Pos(12, 5))).map { it.name })
    }

    @Test fun `a mine that goes off is an explosion and its result`() {
        val c = cues(strike(StrikeFx(AttackFx.GRENADE, blast = 2, burstOnly = true), "DOWN").copy(landedAt = Pos(14, 5)))
        assertEquals(listOf("explosion", "fall"), c.map { it.name })
    }

    @Test fun `a shotgun is heard once and a burst at most every 60 ms`() {
        assertEquals(1, cues(strike(StrikeFx(AttackFx.SHOTGUN))).at("shotgun").size)
        assertEquals(1, cues(strike(StrikeFx(AttackFx.FLAME))).at("flame").size)
        val rounds = cues(strike(StrikeFx(AttackFx.BURST, shots = 6))).at("burst")
        assertTrue(rounds.size > 1, "$rounds"); assertTrue(rounds.zipWithNext().all { (a, b) -> b - a >= SoundCues.ROUND_GAP_MS }, "$rounds")
    }

    private fun walk(kind: String, cells: Int) = Motion.Travel(0, (0..cells).map { Pos(2 + it, 5) }, kind)

    @Test fun `a walk is a step every inch and a half and never a drum roll`() {
        val c = cues(walk("move", 6), act = 2000)
        assertEquals(4, c.at("step").size, "$c")
        for (kind in listOf("move", "dash", "charge", "retreat", "evade")) for (ms in listOf(400, 700, 1100)) {
            val steps = cues(walk(kind, 12), act = ms).at("step")
            assertTrue(steps.isNotEmpty() && steps.zipWithNext().all { (a, b) -> b - a >= SoundCues.STEP_GAP_MS }, "$kind $ms: $steps")
        }
        assertEquals(1, cues(walk("move", 1), act = 300).size, "one short step is still heard")
        assertEquals(emptyList(), cues(Motion.Travel(0, listOf(Pos(2, 5)), "move")), "nobody moved")
    }

    @Test fun `large bases tread heavily, wings beat, and what is thrown or lies Down does not walk`() {
        fun of(m: ModelView, kind: String) = cues(walk(kind, 6), ViewState.EMPTY.copy(models = listOf(m))).map { it.name }.distinct()
        assertEquals(listOf("step-heavy"), of(mv(0, 2, true, mm = 40), "move")); assertEquals(listOf("step"), of(mv(0, 2, true, mm = 32), "move"))
        assertEquals(listOf("charge", "step"), of(mv(0, 2, true), "charge")); assertEquals(listOf("wings"), of(mv(0, 2, true, flying = true), "move"))
        assertEquals(listOf("shoved"), of(mv(0, 2, true), "forced")); assertEquals(listOf("shoved"), of(mv(0, 2, true, status = Status.DOWN), "forced-down"))
        assertEquals(emptyList(), of(mv(0, 2, true, status = Status.DOWN), "move"))
    }

    @Test fun `every sound lies within its animation at every pace`() {
        val moves = AttackFx.entries.map { strike(StrikeFx(it, blast = 2, gas = true, shots = 5)) } + SpecialFx.entries.map { Motion.Special(0, "s", fx = it) } + listOf("move", "dash", "charge", "forced").map { walk(it, 12) }
        for (m in moves) for (pace in listOf(1.0, 0.5)) {
            val f = fx(m, (1300 * pace).toInt(), listOf(listOf(2, 2)), pace)
            for (c in SoundCues.of(f, far, open)) assertTrue(c.atMs in 0..f.ms && c.volume in 0f..1f, "$m $pace: $c of ${f.ms}")
        }
        assertEquals(emptyList(), cues(Motion.Activate(0)))
    }
}
