package tc.engine.dice

/** Exact rational number (reduced, den > 0). Used so probabilities can be compared to hand math with no rounding. */
class Frac private constructor(val num: Long, val den: Long) : Comparable<Frac> {

    operator fun plus(o: Frac) = of(
        Math.addExact(Math.multiplyExact(num, o.den), Math.multiplyExact(o.num, den)),
        Math.multiplyExact(den, o.den),
    )

    operator fun minus(o: Frac) = this + (-o)
    operator fun unaryMinus() = Frac(-num, den)
    operator fun times(o: Frac) = of(Math.multiplyExact(num, o.num), Math.multiplyExact(den, o.den))
    operator fun div(o: Frac) = of(Math.multiplyExact(num, o.den), Math.multiplyExact(den, o.num))

    fun toDouble(): Double = num.toDouble() / den.toDouble()

    override fun compareTo(other: Frac): Int =
        Math.multiplyExact(num, other.den).compareTo(Math.multiplyExact(other.num, den))

    override fun equals(other: Any?) = other is Frac && num == other.num && den == other.den
    override fun hashCode() = 31 * num.hashCode() + den.hashCode()
    override fun toString() = if (den == 1L) "$num" else "$num/$den"

    companion object {
        val ZERO = Frac(0, 1)
        val ONE = Frac(1, 1)

        fun of(n: Long, d: Long = 1): Frac {
            require(d != 0L) { "zero denominator" }
            val g = gcd(Math.abs(n), Math.abs(d)).coerceAtLeast(1)
            val s = if (d < 0) -1 else 1
            return Frac(s * n / g, s * d / g)
        }

        /** Parses "7/12" or "1". */
        fun parse(s: String): Frac {
            val parts = s.trim().split("/")
            return when (parts.size) {
                1 -> of(parts[0].toLong())
                2 -> of(parts[0].toLong(), parts[1].toLong())
                else -> throw IllegalArgumentException("bad fraction: $s")
            }
        }

        private tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
    }
}

fun Iterable<Frac>.sumFrac(): Frac = fold(Frac.ZERO) { a, b -> a + b }
