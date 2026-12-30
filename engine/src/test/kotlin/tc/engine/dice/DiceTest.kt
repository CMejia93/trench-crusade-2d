package tc.engine.dice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class DiceTest {
    @Test
    fun `fraction arithmetic is exact and reduced`() {
        assertEquals(Frac.of(7, 12), Frac.of(14, 24))
        assertEquals(Frac.of(1, 2), Frac.of(1, 3) + Frac.of(1, 6))
        assertEquals("7/12", Frac.parse("7/12").toString())
        assertEquals(Frac.ONE, Frac.parse("1"))
    }

    /** BUILDER-16 template report: an AI Injury estimate with 12 extra dice overflowed (num x den products past 6^24). (An arithmetic bug, not a rule: extra Injury dice are kept highest 2.) */
    @Test
    fun `a big injury pool sums without overflow`() {
        for (extra in 10..12) {
            val d = Injury.distribution(extra, 0)
            assertEquals(Frac.ONE, d.total(), "extra $extra")
            assertEquals(true, d.probWhere { it >= 7 } > Frac.of(9, 10), "extra $extra")
        }
    }

    @Test
    fun `every pool distribution sums to one`() {
        for (net in -3..3) {
            assertEquals(Frac.ONE, SuccessRoll.sumDistribution(net).total(), "net $net")
        }
        assertEquals(Frac.ONE, Pool.distribution(3, 3, Keep.ALL).total())
    }

    @Test
    fun `plain 2d6 odds match hand math`() {
        val p = SuccessRoll.probabilities(0)
        assertEquals(Frac.of(15, 36), p.getValue(RollResult.FAILURE))
        assertEquals(Frac.of(20, 36), p.getValue(RollResult.SUCCESS))
        assertEquals(Frac.of(1, 36), p.getValue(RollResult.CRITICAL))
        assertEquals(Frac.of(7, 12), SuccessRoll.passChance(0))
    }

    @Test
    fun `net dice shift the pass chance in the right direction`() {
        assertEquals(Frac.of(29, 36), SuccessRoll.passChance(1))
        assertEquals(Frac.of(131, 144), SuccessRoll.passChance(2))
        assertEquals(Frac.of(23, 72), SuccessRoll.passChance(-1))
        assertEquals(Frac.of(25, 144), SuccessRoll.passChance(-2))
    }

    @Test
    fun `same seed gives the same rolls and different seeds differ`() {
        fun rolls(seed: Long) = SeededRng(seed).let { r -> List(50) { r.d6() } }
        assertEquals(rolls(42), rolls(42))
        assertNotEquals(rolls(42), rolls(43))
    }

    @Test
    fun `skipping numbers leaves the dice where drawing them does`() {
        for (bound in listOf(6, 1000, 8, (1 shl 30) + 1)) for (n in listOf(0, 1, 7, 100)) {   // the last bound draws about every other number again
            val a = SeededRng(99); repeat(n) { a.nextInt(bound) }
            val b = SeededRng(99); b.skip(a.drawn)
            assertEquals(a.drawn, b.drawn); assertEquals(List(20) { a.nextInt(bound) }, List(20) { b.nextInt(bound) }, "bound $bound, $n numbers")
        }
    }

    @Test
    fun `scripted dice replay physical rolls`() {
        val rng = ScriptedRng(listOf(6, 6, 1))
        assertEquals(RollResult.CRITICAL, SuccessRoll.roll(0, rng))
        assertFailsWith<IllegalStateException> { repeat(2) { rng.d6() } }
    }

    @Test
    fun `sampled success rolls converge on exact odds`() {
        val rng = SeededRng(1)
        val n = 400_000
        for (net in listOf(-2, 0, 1)) {
            var pass = 0
            repeat(n) { if (SuccessRoll.roll(net, rng) != RollResult.FAILURE) pass++ }
            val exact = SuccessRoll.passChance(net).toDouble()
            assertEquals(exact, pass.toDouble() / n, 0.005, "net $net")
        }
    }

    @Test fun `APP-281 a pool draws as single dice do and says what it is for`() {
        val a = SeededRng(9); val b = SeededRng(9)
        assertEquals(List(5) { a.d6() }, b.dice(5, RollKind.D6, 5, Keep.ALL, 0).toList())
        val seen = ArrayList<RollKind>()
        val rng = object : Rng {
            override fun nextInt(bound: Int) = 0
            override fun dice(count: Int, kind: RollKind, keep: Int, mode: Keep, sixes: Int): IntArray { seen += kind; return IntArray(count) { 1 } }
        }
        SuccessRoll.rollDetailed(1, rng); Injury.rollDetailed(0, false, rng)
        assertEquals(listOf(RollKind.SUCCESS, RollKind.INJURY), seen)
    }
}
