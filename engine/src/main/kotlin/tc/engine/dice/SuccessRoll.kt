package tc.engine.dice

import tc.engine.platform.Math
import tc.engine.platform.concurrentMap

enum class RollResult { FAILURE, SUCCESS, CRITICAL }

/**
 * Success Roll: base 2d6, +DICE and -DICE cancel 1-for-1 to a net N. Roll (2+|N|)d6 and keep the 2 highest
 * if N>0, the 2 lowest if N<0, both if N=0. 2-6 fails, 7-11 succeeds, 12+ is a critical success.
 */
object SuccessRoll {
    const val BASE = 2

    /** `critAt` is the roll that is a Critical Success (12 normally; Proud Standard and Pain Amplifier lower it). */
    fun classify(sum: Int, critAt: Int = 12): RollResult = when {
        sum >= critAt -> RollResult.CRITICAL
        sum >= 7 -> RollResult.SUCCESS
        else -> RollResult.FAILURE
    }

    fun roll(net: Int, rng: Rng, critAt: Int = 12): RollResult = classify(rollSum(net, rng), critAt)

    /** [sixes]: dice of the roll that are not rolled but count as a 6 (Piece of Silver). */
    fun rollDetailed(net: Int, rng: Rng, sixes: Int = 0): Pool.Rolled = Pool.rollDetailed(BASE + Math.abs(net), BASE, modeFor(net), rng, sixes, kind = RollKind.SUCCESS)

    fun rollSum(net: Int, rng: Rng): Int = Pool.roll(BASE + Math.abs(net), BASE, modeFor(net), rng, kind = RollKind.SUCCESS)

    fun sumDistribution(net: Int, sixes: Int = 0): Dist = Pool.distribution(BASE + Math.abs(net), BASE, modeFor(net), sixes)

    /** Exact probabilities of each [RollResult]. */
    fun probabilities(net: Int, critAt: Int = 12, sixes: Int = 0): Map<RollResult, Frac> {
        val d = sumDistribution(net, sixes)
        return RollResult.entries.associateWith { r -> d.probWhere { classify(it, critAt) == r } }
    }

    /** P(success or critical): the usual pass chance for Risky rolls, Dash, Morale, etc. */
    fun passChance(net: Int): Frac = passes.getOrPut(net) { probabilities(net).let { it.getValue(RollResult.SUCCESS) + it.getValue(RollResult.CRITICAL) } }
    private val passes = concurrentMap<Int, Frac>()   // APP-177: a pool has at most 14 dice, so only a few

    /** [passChance] with one die that counts as a 6 (Piece of Silver). */
    fun passWithSix(net: Int): Frac = sixPasses.getOrPut(net) { probabilities(net, sixes = 1).let { it.getValue(RollResult.SUCCESS) + it.getValue(RollResult.CRITICAL) } }
    private val sixPasses = concurrentMap<Int, Frac>()

    private fun modeFor(net: Int) = when {
        net > 0 -> Keep.HIGHEST
        net < 0 -> Keep.LOWEST
        else -> Keep.ALL
    }
}
