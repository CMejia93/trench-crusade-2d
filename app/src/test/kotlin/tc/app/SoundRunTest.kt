package tc.app

import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tc.engine.play.Fx
import tc.engine.play.FxTiming
import tc.engine.play.ModelView
import tc.engine.play.RollSpan
import tc.engine.play.SoundCues
import tc.engine.play.ViewState
import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain

/** Writes down what would sound. */
internal class FakeSounds : SoundOut {
    class Played(file: String, val volume: Float, val rate: Float) { val file = file; val cue = file.substringBeforeLast('-') }
    val played = ArrayList<Played>()
    override fun play(name: String, volume: Float, rate: Float) { played += Played(name, volume, rate) }
    override fun quiet() {}
    val cues get() = played.map { it.cue }
}

/** APP-244: the sounds of an animation, each once and at its moment. */
class SoundRunTest {
    private val out = FakeSounds()
    /** A clock that goes only when told to, and what sleeps on it. */
    private var now = 10_000L
    private val asleep = ArrayList<Pair<Long, Continuation<Unit>>>()
    private val run = SoundRun(CoroutineScope(Dispatchers.Unconfined), { now }) { ms ->
        suspendCancellableCoroutine { c -> val e = now + ms to (c as Continuation<Unit>); asleep += e; c.invokeOnCancellation { asleep.remove(e) } }
    }
    private fun pass(ms: Long) {
        val end = now + ms
        while (true) { val e = asleep.minByOrNull { it.first }?.takeIf { it.first <= end } ?: break; asleep.remove(e); now = maxOf(now, e.first); e.second.resume(Unit) }
        now = end
    }

    @Before fun on() { Sounds.out = out; Settings.setUnitSound(2); Settings.setUiSound(2) }
    @After fun off() { Sounds.out = null; Settings.setUnitSound(2); Settings.setUiSound(2) }

    private val board = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private val view = ViewState.EMPTY.copy(models = listOf(ModelView(0, 'x', "a", true, Pos(2, 5), Status.ACTIVE, 0, 6, false, 10), ModelView(1, 'x', "b", false, Pos(3, 5), Status.DOWN, 0, 6, false, 10)))
    private val walk = Fx(2, Motion.Travel(0, (0..6).map { Pos(2 + it, 5) }, "move"), 2000, false, "")
    private fun blow(id: Int = 1): Fx {
        val beats = FxTiming.sequence(listOf(RollSpan(5, listOf(2, 2))), 1.0); val dice = beats.last().end
        return Fx(id, Motion.Strike(0, 1, "w", false, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.SLASH)), dice + 1000, false, "", rollIds = listOf(5), diceMs = dice, startAt = dice / (dice + 1000f), beats = beats)
    }

    @Test fun `every sound is heard once, in order`() {
        run.play(blow(), now, view, board); pass(60_000)
        assertEquals(listOf("dice-roll", "dice-land", "dice-roll", "dice-land", "slash", "fall"), out.cues)
        assertTrue(out.played.all { it.rate in 0.94f..1.06f && it.volume == 0.6f })
    }

    @Test fun `a tap that lands the dice repeats nothing`() {
        val f = blow(); val start = now
        run.play(f, start, view, board); pass(200)
        assertEquals(listOf("dice-roll"), out.cues)
        val to = FxTiming.skipTo(f.beats, now - start)!!
        run.play(f, now - to, view, board); pass(60_000)
        assertEquals("the dice land together", listOf("dice-roll", "dice-land", "slash", "fall"), out.cues)
    }

    @Test fun `a sound that comes too late is dropped`() {
        run.play(walk, now - 1000, view, board); pass(60_000)
        assertEquals(SoundCues.of(walk, view, board).count { it.atMs >= 1000 - SoundRun.LATE_MS }, out.played.size)
        assertTrue(out.played.size in 1..3)
    }

    @Test fun `the steps go on when the screen lets go of the animation, and end with the next one`() {
        // the screen drops its animation without telling: nothing stops the run but another one, or stop
        run.play(walk, now, view, board); pass(60_000)
        assertEquals(4, out.cues.count { it == "step" })
        out.played.clear()
        run.play(walk.copy(id = 3), now, view, board); pass(600); val heard = out.played.size
        run.play(blow(4), now, view, board); pass(60_000)
        assertEquals("no step after the next action began", heard, out.cues.count { it == "step" })
        out.played.clear()
        run.play(walk.copy(id = 5), now, view, board); run.stop(); pass(60_000)
        assertTrue(out.played.size <= 1)
    }

    @Test fun `dice with no animation sound on their own clock, once`() {
        val c = DiceClock(now, FxTiming.sequence(listOf(RollSpan(9, listOf(2))), 1.0).single())
        run.dice(c); run.dice(c); pass(100)
        c.start = now - c.beat.steps.last().land   // a tap
        pass(5_000)
        assertEquals(listOf("dice-roll", "dice-land"), out.cues)
        val known = DiceClock(now, c.beat); run.known(known); run.dice(known); pass(5_000)
        assertEquals("those of an animation are in its own sounds", 2, out.played.size)
        run.dice(DiceClock(now - 60_000, c.beat)); pass(5_000)
        assertEquals("landed long ago", 2, out.played.size)
    }

    @Test fun `off plays nothing, and each group has its own volume`() {
        Settings.setUnitSound(0)
        run.play(blow(), now, view, board); pass(60_000)
        assertEquals(emptyList<String>(), out.cues)
        Settings.setUnitSound(1); Sounds.unit("death"); assertEquals(0.3f, out.played.single().volume)
    }

    @Test fun `the same variant never sounds twice running`() {
        repeat(40) { Sounds.unit("rifle") }
        assertTrue(out.played.zipWithNext().all { (a, b) -> a.file != b.file }); assertEquals(3, out.played.map { it.file }.distinct().size)
        assertTrue(out.played.all { it.file in Sounds.FILES })
    }
}
