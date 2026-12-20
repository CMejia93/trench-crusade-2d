package tc.engine

import tc.engine.dice.SeededRng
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

    @Test fun `the hash is SHA-256`() {
        for (n in listOf(0, 1, 55, 56, 63, 64, 65, 119, 120, 1000)) { val b = ByteArray(n) { (it * 37).toByte() }; assertContentEquals(MessageDigest.getInstance("SHA-256").digest(b), sha256Common(b), "$n bytes") }
    }
}
