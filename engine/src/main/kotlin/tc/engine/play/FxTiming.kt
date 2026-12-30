package tc.engine.play

import kotlinx.serialization.Serializable

/**
 * Timing of an action's animation as the app shows it (APP-18). An [Fx] has a start time in the app and lasts [Fx.ms]; a board that
 * appears while it plays (the 2D/3D switch, any recomposition that recreates the pane) resumes it where it is instead of replaying it,
 * and a finished one is never shown again.
 */
object FxTiming {
    /** Fraction of an animation of [ms] already played after [elapsed] ms, from 0 up to below 1; null once it has ended (nothing to play). */
    fun resume(ms: Int, elapsed: Long): Float? {
        if (ms <= 0) return null
        val e = elapsed.coerceAtLeast(0)
        return if (e >= ms) null else e.toFloat() / ms
    }

    /** APP-285: how many times slower a shot plays while the camera follows it ([Fx.slowMs]). */
    const val FOLLOW_SLOW = 2

    /** The camera swings to follow an action only when the board sees it from its first quarter; later it jumps to the end framing. */
    const val FOLLOW_UNTIL = 0.25f

    /**
     * APP-130 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): how long one dice step rolls on the roll strip (ms at pace 1): a base
     * plus [STEP_DIE_MS] a die, at most [STEP_MAX_MS], so a roll of many dice takes longer than one of two (the same for an attack, a Success
     * Roll and a loose roll). The results' own time ([RESULT_HOLD_MS]) comes on top.
     */
    fun stepMs(dice: Int): Int = minOf(STEP_BASE_MS + STEP_DIE_MS * dice, STEP_MAX_MS)
    const val STEP_BASE_MS = 300
    const val STEP_DIE_MS = 80
    const val STEP_MAX_MS = 900
    /** APP-93: when an action needs more than one roll, how long each result shows before the next roll, or the action, starts (ms at pace 1). */
    const val RESULT_HOLD_MS = 600
    /** APP-253: how long the dice, or the action, wait for the camera to arrive when there is something else to look at ([InteractiveSession.leadMs]). */
    const val LEAD_MS = 450
    /** APP-253: how long the camera glides within [LEAD_MS]: it starts a frame or two late and still stands before the first dice. */
    const val GLIDE_MS = 400
    /** APP-288: how long it takes when the view turns on the way; the dice wait for it to stand still. */
    const val TURN_MS = 700
    /** APP-288: the longest the dice, or the action, wait for one stop of the camera ([CameraStop]), whatever it does. */
    const val STAND_MS = 1_500

    /**
     * APP-93: one roll test after another. [rolls] are the rolls in order, each with the number of dice of each of its steps ([stepMs] times each).
     * A step starts only when the result of the one before has shown for [RESULT_HOLD_MS]; after the last of two or more the action waits as long
     * again, while a single step's action starts as it lands (APP-73). Empty when nothing rolls at this [pace].
     * APP-209: the steps already shown ([RollSpan.shown]) take no time: they are down when their roll's turn comes.
     * APP-253: the first step starts [from] ms in, once the camera is there.
     * APP-288: the pause before and after an Injury Roll ([RollSpan.injury]) is at least [lead] ms, in which the camera goes to the model that takes it and back.
     */
    fun sequence(rolls: List<RollSpan>, pace: Double, from: Int = 0, lead: Int = 0): List<RollBeat> {
        val real = if ((STEP_BASE_MS * pace).toInt() > 0) rolls.filter { it.dice.size > it.shown } else emptyList()
        val hold = if (real.sumOf { it.dice.size } > 1) (RESULT_HOLD_MS * pace).toInt() else 0
        val injury = real.flatMap { r -> (r.shown until r.dice.size).map { it in r.injury } }
        var at = from; var n = 0
        return real.map { r ->
            val steps = r.dice.mapIndexed { i, d ->
                if (i < r.shown) StepBeat(at, at)
                else StepBeat(at, at + (stepMs(d) * pace).toInt().coerceAtLeast(1)).also { b ->
                    at = b.land + if (injury[n] || injury.getOrElse(n + 1) { false }) maxOf(hold, lead) else hold
                    n++
                }
            }
            RollBeat(r.rollId, steps, at)
        }
    }

    /**
     * APP-130: where a tap [elapsed] ms into [beats] takes it: while any die is still to land, the landing of the last step of the last roll (every
     * die lands at once); while that result shows, the end of the sequence; null when all is over.
     */
    fun skipTo(beats: List<RollBeat>, elapsed: Long): Int? {
        val last = beats.lastOrNull()?.takeIf { it.steps.isNotEmpty() } ?: return null
        val land = last.steps.last().land
        return if (elapsed < land) land else if (elapsed < last.end) last.end else null
    }

    /**
     * APP-73: the progress of the action itself, 0 until its Success Roll has landed at [startAt] (a part of the whole animation), then up to 1 at
     * the end. Both views draw the action at this time, so the model stands still while the dice roll.
     */
    fun actionT(t: Float, startAt: Float): Float =
        if (startAt <= 0f) t else if (startAt >= 1f) (if (t >= 1f) 1f else 0f) else ((t - startAt) / (1f - startAt)).coerceIn(0f, 1f)
}

/** APP-93, APP-130: one roll of a sequence before it is timed: its id ([tc.engine.sim.RollEvent.id]) and the number of dice of each of its steps. APP-209: the first [shown] of them have been on screen before. APP-288: which of them are Injury Rolls ([injury]). */
data class RollSpan(val rollId: Int, val dice: List<Int>, val shown: Int = 0, val injury: Set<Int> = emptySet())
/** When one dice step starts rolling and when it lands (ms from the start of the sequence). */
@Serializable data class StepBeat(val start: Int, val land: Int)
/** APP-93: when each step of one roll rolls, and [end], when what follows it (the next roll or the action) starts ([FxTiming.sequence]). */
@Serializable data class RollBeat(val rollId: Int, val steps: List<StepBeat>, val end: Int)
