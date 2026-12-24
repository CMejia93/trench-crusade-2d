package tc.engine

import tc.engine.dice.SeededRng
import tc.engine.platform.Math
import tc.engine.platform.formatCommon
import tc.engine.platform.sha256Common
import java.security.MessageDigest
import java.util.Locale
import java.util.SplittableRandom
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** BUILD-22: the engine's own versions of what the JVM brings are equal to the JVM's. */
class PlatformTest {
    @Test fun `seeded dice are SplittableRandom's`() {
        for (seed in listOf(0L, 1L, 42L, -9_000_000_000L, Long.MIN_VALUE)) {
            val ours = SeededRng(seed); val java = SplittableRandom(seed)
            for (i in 1..10_000) { val bound = when (i % 4) { 0 -> 6; 1 -> 64; 2 -> i * 31; else -> Int.MAX_VALUE - i }; assertEquals(java.nextInt(bound), ours.nextInt(bound), "seed $seed, draw $i of $bound") }
        }
    }

    @Test fun `numbers are written as Java writes them`() {
        val r = SplittableRandom(3)
        val some = listOf(0.0, -0.0, 0.05, 0.15, 0.25, 0.5, 1.005, 2.5, 33.35, 99.95, 99.995, -0.04, -2.5, 1e-7, 1e7, 1234567.891) + List(5_000) { r.nextDouble(-200.0, 200.0) } + List(2_000) { r.nextInt(-9999, 9999) / 100.0 }
        for (x in some) for (p in listOf("%.0f", "%.1f", "%.2f", "%+.1f", "%6.1f", "%-8.2f|", "%07.2f", "%f")) assertEquals(String.format(Locale.ROOT, p, x), formatCommon(p, arrayOf(x)), "$p of $x")
        for (n in listOf(0, 7, -7, 123456)) for (p in listOf("%d", "%+d", "%3d", "%-5d|", "%05d", "%s", "%4s", "%d%%")) assertEquals(String.format(Locale.ROOT, p, n), formatCommon(p, arrayOf(n)), "$p of $n")
    }

    /** SIM-56: whole powers are multiplied out (compared with the browser in Parity.kt); every other power is Java's. */
    @Test fun `powers are right at the ends and as Java's when they are not whole`() {
        assertEquals(1.0, Math.pow(0.0, 0.0)); assertEquals(0.0, Math.pow(0.0, 3.0)); assertEquals(1.0, Math.pow(1.0, 64.0)); assertEquals(0.25, Math.pow(0.5, 2.0))
        for (i in 0..36) for (n in 0..64) { val java = java.lang.Math.pow(i / 36.0, n.toDouble()); assertEquals(java, Math.pow(i / 36.0, n.toDouble()), java * 1e-13, "$i/36 to the power $n") }
        for (x in listOf(0.3, 0.5, 2.0)) for (n in listOf(0.5, 2.2, -1.0, -2.0, 65.0, 100.0)) assertEquals(java.lang.Math.pow(x, n), Math.pow(x, n), "$x to the power $n")
    }

    @Test fun `the hash is SHA-256`() {
        for (n in listOf(0, 1, 55, 56, 63, 64, 65, 119, 120, 1000)) { val b = ByteArray(n) { (it * 37).toByte() }; assertContentEquals(MessageDigest.getInstance("SHA-256").digest(b), sha256Common(b), "$n bytes") }
    }
}
