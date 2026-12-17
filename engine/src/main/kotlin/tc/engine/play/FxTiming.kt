package tc.engine.play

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

    /** The camera swings to follow an action only when the board sees it from its first quarter; later it jumps to the end framing. */
    const val FOLLOW_UNTIL = 0.25f

    /**
     * APP-51 (docs/plans/2026-12-13-app-51-dice-animation.md): how long an attack's dice roll on the roll strip, shared evenly by its steps (ms at
     * pace 1): hit dice for 1 s, then injury dice for 1 s. The results' own time ([RESULT_HOLD_MS]) comes on top.
     */
    const val DICE_MS = 2000
    /** APP-93: when an action needs more than one roll, how long each result shows before the next roll, or the action, starts (ms at pace 1). */
    const val RESULT_HOLD_MS = 1000
    /** APP-75: the Success Roll of an ACTION rolls a second longer than an attack's dice, and the action plays only once it has landed (APP-73). */
    const val SUCCESS_DICE_MS = DICE_MS + 1000
    /** A roll that belongs to no animation (a test at a prompt, a Blood Marker roll) rolls this long (ms at pace 1). */
    const val LOOSE_ROLL_MS = 800

    /**
     * APP-93: one roll test after another. [rolls] are the rolls in order, each with its number of dice steps and how long its dice roll in all
     * (ms at pace 1). A step starts only when the result of the one before has shown for [RESULT_HOLD_MS]; after the last of two or more
     * the action waits as long again, while a single step's action starts as it lands (APP-73). Empty when nothing rolls at this [pace].
     */
    fun sequence(rolls: List<RollSpan>, pace: Double): List<RollBeat> {
        val real = rolls.filter { it.steps > 0 && (it.ms * pace).toInt() > 0 }
        val hold = if (real.sumOf { it.steps } > 1) (RESULT_HOLD_MS * pace).toInt() else 0
        var at = 0
        return real.map { r ->
            val each = ((r.ms * pace).toInt() / r.steps).coerceAtLeast(1)
            val steps = (0 until r.steps).map { StepBeat(at, at + each).also { b -> at = b.land + hold } }
            RollBeat(r.rollId, steps, at)
        }
    }

    /** APP-93: where a tap [elapsed] ms into [beats] takes it: the landing of the dice rolling now, or the end of the result showing now; null when all is over. */
    fun tapTo(beats: List<RollBeat>, elapsed: Long): Int? =
        beats.flatMap { b -> b.steps.flatMap { listOf(it.start, it.land) } + b.end }.filter { it > elapsed }.minOrNull()

    /**
     * APP-73: the progress of the action itself, 0 until its Success Roll has landed at [startAt] (a part of the whole animation), then up to 1 at
     * the end. Both views draw the action at this time, so the model stands still while the dice roll.
     */
    fun actionT(t: Float, startAt: Float): Float =
        if (startAt <= 0f) t else if (startAt >= 1f) (if (t >= 1f) 1f else 0f) else ((t - startAt) / (1f - startAt)).coerceIn(0f, 1f)
}

/** APP-93: one roll of a sequence before it is timed: its id ([tc.engine.sim.RollEvent.id]), its dice steps and how long its dice roll (ms at pace 1). */
data class RollSpan(val rollId: Int, val steps: Int, val ms: Int)
/** When one dice step starts rolling and when it lands (ms from the start of the sequence). */
data class StepBeat(val start: Int, val land: Int)
/** APP-93: when each step of one roll rolls, and [end], when what follows it (the next roll or the action) starts ([FxTiming.sequence]). */
data class RollBeat(val rollId: Int, val steps: List<StepBeat>, val end: Int)
