package tc.engine.dice


/** Source of randomness. Every simulated game takes one so any run can be replayed from its seed. */
interface Rng {
    /** Uniform integer in [0, bound). */
    fun nextInt(bound: Int): Int

    /** One six-sided die, 1..6. */
    fun d6(): Int = nextInt(6) + 1
}

/**
 * Deterministic, seedable RNG: SplitMix64, with exactly the numbers of `java.util.SplittableRandom` (PlatformTest), written out so that a seed gives
 * the same dice in the browser (BUILD-22) and a match between a phone and a browser can be checked (APP-107).
 */
class SeededRng(private var seed: Long) : Rng {
    private fun next(): Int {
        seed += -0x61c8864680b583ebL   // the golden gamma, 0x9e3779b97f4a7c15
        var z = seed
        z = (z xor (z ushr 33)) * 0x62a9d9ed799705f5L
        z = (z xor (z ushr 28)) * -0x34db2f5a3773ca4dL   // 0xcb24d0a5c88c35b3
        return (z ushr 32).toInt()
    }
    override fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        var r = next(); val m = bound - 1
        if (bound and m == 0) return r and m
        var u = r ushr 1
        while (true) { r = u % bound; if (u + m - r >= 0) return r; u = next() ushr 1 }   // the last, uneven stretch is drawn again
    }
}

/** Replays physical dice entered by the player (planned "real dice" mode); throws when it runs out. */
class ScriptedRng(private val values: List<Int>) : Rng {
    private var i = 0
    override fun nextInt(bound: Int): Int {
        check(i < values.size) { "scripted dice exhausted" }
        return values[i++] - 1
    }
}
