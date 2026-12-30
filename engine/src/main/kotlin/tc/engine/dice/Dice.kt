package tc.engine.dice

import tc.engine.platform.HashMap
import tc.engine.platform.merge

/** Which dice of a pool are summed. */
enum class Keep { HIGHEST, LOWEST, ALL }

/** Exact distribution of an integer outcome. */
class Dist(val probs: Map<Int, Frac>) {
    fun total(): Frac = probs.values.sumFrac()
    fun probWhere(pred: (Int) -> Boolean): Frac = probs.filterKeys(pred).values.sumFrac()
}

/**
 * The game's one dice mechanic: roll `count` d6, keep `keepCount` of them (highest, lowest, or all) and sum.
 * Rolling and exact enumeration share [keepSum], so sampling and probability math cannot drift apart.
 * `sixes` dice of the pool are put aside showing a 6 and not rolled (Melt Armour); they are kept or dropped like any other die.
 */
object Pool {
    fun keepSum(dice: IntArray, keepCount: Int, mode: Keep): Int {
        if (mode == Keep.ALL || keepCount >= dice.size) return dice.sum()
        val sorted = dice.sortedArray()
        return when (mode) {
            Keep.HIGHEST -> sorted.takeLast(keepCount).sum()
            Keep.LOWEST -> sorted.take(keepCount).sum()
            Keep.ALL -> error("unreachable")
        }
    }

    private fun throwDice(count: Int, keepCount: Int, mode: Keep, sixes: Int, rng: Rng, kind: RollKind): IntArray {
        val set = sixes.coerceIn(0, count)
        val thrown = rng.dice(count - set, kind, keepCount, mode, set)
        return IntArray(count) { if (it < set) 6 else thrown[it - set] }
    }

    /** Dragonslayer (campaign, Rulebook p.50): the lowest die is changed to a 6, which is never worse than changing another. */
    private fun slay(dice: IntArray) { dice.indices.minByOrNull { dice[it] }?.let { dice[it] = 6 } }

    fun roll(count: Int, keepCount: Int, mode: Keep, rng: Rng, sixes: Int = 0, slayer: Boolean = false, kind: RollKind = RollKind.D6): Int {
        val dice = throwDice(count, keepCount, mode, sixes, rng, kind)
        if (slayer) slay(dice)
        return keepSum(dice, keepCount, mode)
    }

    /** The dice as rolled, which of them count toward the total, and that total. Uses the RNG exactly like [roll]. */
    class Rolled(val dice: List<Int>, val kept: List<Boolean>, val sum: Int)

    fun rollDetailed(count: Int, keepCount: Int, mode: Keep, rng: Rng, sixes: Int = 0, slayer: Boolean = false, kind: RollKind = RollKind.D6): Rolled {
        val dice = throwDice(count, keepCount, mode, sixes, rng, kind)
        if (slayer) slay(dice)
        val kept = BooleanArray(count) { true }
        if (mode != Keep.ALL && keepCount < count) {
            val order = dice.indices.sortedBy { dice[it] }
            val dropped = if (mode == Keep.HIGHEST) order.take(count - keepCount) else order.takeLast(count - keepCount)
            dropped.forEach { kept[it] = false }
        }
        return Rolled(dice.toList(), kept.toList(), keepSum(dice, keepCount, mode))
    }

    /**
     * Exact distribution. Enumerates multisets of faces (at most C(n+5,5) = 2002 for 9 dice) weighted by the
     * multinomial coefficient, which gives the same counts as walking all 6^n ordered rolls but fast enough
     * for the AI to call inside its decision loop.
     */
    fun distribution(count: Int, keepCount: Int, mode: Keep, sixes: Int = 0, slayer: Boolean = false): Dist {
        require(count in 1..14) { "pool size out of range: $count" }
        require(sixes in 0..count) { "dice set aside out of range: $sixes" }
        val rolled = count - sixes
        val fact = LongArray(15).also { f -> f[0] = 1; for (i in 1..14) f[i] = f[i - 1] * i }
        val counts = HashMap<Int, Long>()
        val c = IntArray(7)   // c[1..6] = how many dice show each face
        fun kept(): Int {
            if (mode == Keep.ALL || keepCount >= count) { var t = 0; for (f in 1..6) t += f * c[f]; return t }
            var left = keepCount; var total = 0
            val faces = if (mode == Keep.HIGHEST) 6 downTo 1 else 1..6
            for (f in faces) { val take = minOf(left, c[f]); total += take * f; left -= take; if (left == 0) break }
            return total
        }
        fun rec(face: Int, remaining: Int) {
            if (face == 6) {
                c[6] = remaining
                var ways = fact[rolled]
                for (f in 1..6) ways /= fact[c[f]]
                c[6] += sixes
                val low = if (slayer) (1..6).first { c[it] > 0 } else 6
                c[low]--; c[6]++
                counts.merge(kept(), ways, Long::plus)
                c[6]--; c[low]++
                return
            }
            for (k in 0..remaining) { c[face] = k; rec(face + 1, remaining - k) }
        }
        rec(1, rolled)
        var den = 1L
        repeat(rolled) { den *= 6 }
        return Dist(counts.mapValues { Frac.of(it.value, den) })
    }
}
