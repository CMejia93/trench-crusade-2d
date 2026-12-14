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
     * APP-51 (docs/plans/2026-12-13-app-51-dice-animation.md): how long the dice of an action roll on the roll strip before the last of them
     * settles (ms at pace 1), and how long the action plays on after that so the result can be read. An action whose animation carries
     * rolls lasts at least [DICE_MS] + [REVEAL_MS] (both scaled by the pace); one without rolls keeps its own length.
     */
    const val DICE_MS = 2000
    const val REVEAL_MS = 600
    /** A roll that belongs to no animation (a test at a prompt, a Blood Marker roll) rolls this long (ms at pace 1). */
    const val LOOSE_ROLL_MS = 800

    /** The moment step [step] (0-based) of [steps] dice steps lands, as a part of the dice time: evenly spread, the last at 1. */
    fun settleAt(step: Int, steps: Int): Float = if (steps <= 1) 1f else ((step.coerceIn(0, steps - 1) + 1).toFloat() / steps)

    /** The dice time of an action at [pace] (0 when nothing rolls or the dice animation is off). */
    fun diceMs(pace: Double, rolls: Boolean, on: Boolean = true): Int = if (rolls && on) (DICE_MS * pace).toInt().coerceAtLeast(0) else 0

    /** The length of an action that would last [ms] on its own, when its dice roll for [diceMs]: at least [diceMs] plus the reveal. */
    fun withDice(ms: Int, diceMs: Int, pace: Double): Int = if (diceMs <= 0) ms else maxOf(ms, diceMs + (REVEAL_MS * pace).toInt())

    /**
     * Where the hit and the fall of an attack sit in an animation of [ms] whose dice roll for [diceMs] with [steps] dice steps: the blow lands
     * when the first step settles, the target falls when the last one does. Null when no dice roll with it.
     */
    fun strikeBeats(ms: Int, diceMs: Int, steps: Int): Pair<Float, Float>? {
        if (diceMs <= 0 || steps <= 0 || ms <= 0) return null
        val hit = settleAt(0, steps) * diceMs / ms
        val fall = settleAt(steps - 1, steps) * diceMs / ms
        return hit.coerceIn(0f, 0.98f) to fall.coerceIn(0f, 0.98f)
    }
}
