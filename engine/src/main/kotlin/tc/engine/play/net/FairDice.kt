package tc.engine.play.net

import tc.engine.platform.secureRandomBytes
import tc.engine.platform.sha256


/**
 * APP-107: a seed neither player can choose. The host makes up a secret and first shows only its [commitment]; each player on another device then sends a
 * number of its own; the [seed] comes from all of them. After the match the host shows the secret: it must fit the commitment, and the match played again
 * from the seed must be the one that was seen ([RemoteSession.checkDice]).
 */
object FairDice {
    /** 32 random bytes as text: a host's secret, a player's nonce, a seat's key. */
    fun secret(): String = hex(secureRandomBytes(32))
    fun commitment(secret: String): String = hex(sha256(secret))
    /** [nonces] by side. */
    fun seed(secret: String, nonces: Map<Int, String>): Long =
        sha256((listOf(secret) + nonces.entries.sortedBy { it.key }.map { "${it.key}=${it.value}" }).joinToString(":")).take(8).fold(0L) { n, b -> (n shl 8) or (b.toLong() and 0xff) }

    /** APP-211: a short mark of [text], to see that two are the same. */
    internal fun digest(text: String): String = hex(sha256(text)).take(16)

    private fun sha256(s: String): ByteArray = sha256(s.encodeToByteArray())
    private fun hex(b: ByteArray) = b.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
