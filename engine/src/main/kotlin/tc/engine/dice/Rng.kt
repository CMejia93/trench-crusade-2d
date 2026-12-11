package tc.engine.dice

import java.util.SplittableRandom

/** Source of randomness. Every simulated game takes one so any run can be replayed from its seed. */
interface Rng {
    /** Uniform integer in [0, bound). */
    fun nextInt(bound: Int): Int

    /** One six-sided die, 1..6. */
    fun d6(): Int = nextInt(6) + 1
}

/** Deterministic, seedable RNG (SplittableRandom: fast and good enough for Monte Carlo). */
class SeededRng(seed: Long) : Rng {
    private val r = SplittableRandom(seed)
    override fun nextInt(bound: Int): Int = r.nextInt(bound)
}

/** Replays physical dice entered by the player (planned "real dice" mode); throws when it runs out. */
class ScriptedRng(private val values: List<Int>) : Rng {
    private var i = 0
    override fun nextInt(bound: Int): Int {
        check(i < values.size) { "scripted dice exhausted" }
        return values[i++] - 1
    }
}
