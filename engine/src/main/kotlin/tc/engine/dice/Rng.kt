package tc.engine.dice


/** APP-281: what a throw of dice is for. */
enum class RollKind { SUCCESS, INJURY, D6 }

/** Source of randomness. Every simulated game takes one so any run can be replayed from its seed. */
interface Rng {
    /** Uniform integer in [0, bound). */
    fun nextInt(bound: Int): Int

    /** One six-sided die, 1..6. */
    fun d6(): Int = nextInt(6) + 1

    /**
     * APP-281: the [count] dice of a pool that are thrown ([sixes] more are set aside as a 6); [keep] of all of them count, by [mode].
     * The same draws as [count] calls of [d6]; a match with developer dice overrides it to let the player choose them.
     */
    fun dice(count: Int, kind: RollKind, keep: Int, mode: Keep, sixes: Int): IntArray = IntArray(count) { d6() }
}

/**
 * Deterministic, seedable RNG: SplitMix64, with exactly the numbers of `java.util.SplittableRandom` (PlatformTest), written out so that a seed gives
 * the same dice in the browser (BUILD-22) and a match between a phone and a browser can be checked (APP-107).
 */
class SeededRng(private var seed: Long) : Rng {
    /** APP-223: how many numbers have been drawn, those drawn again for an even roll included. */
    var drawn: Long = 0
        private set
    /** APP-223: moves on as if [n] numbers had been drawn. */
    fun skip(n: Long) { require(n >= 0) { "cannot draw $n numbers" }; seed += GAMMA * n; drawn += n }

    private fun next(): Int {
        seed += GAMMA; drawn++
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

    private companion object { const val GAMMA = -0x61c8864680b583ebL }   // the golden gamma, 0x9e3779b97f4a7c15
}

/** Replays physical dice entered by the player (planned "real dice" mode); throws when it runs out. */
class ScriptedRng(private val values: List<Int>) : Rng {
    private var i = 0
    override fun nextInt(bound: Int): Int {
        check(i < values.size) { "scripted dice exhausted" }
        return values[i++] - 1
    }
}
