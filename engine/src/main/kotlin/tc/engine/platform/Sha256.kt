package tc.engine.platform

/** SHA-256 (FIPS 180-4) in plain Kotlin, for the browser, whose own is asynchronous; PlatformTest compares it with the JVM's. */
internal fun sha256Common(bytes: ByteArray): ByteArray {
    val h = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
    val padded = bytes.copyOf((bytes.size + 8) / 64 * 64 + 64)
    padded[bytes.size] = 0x80.toByte()
    for (i in 0 until 8) padded[padded.size - 1 - i] = ((bytes.size * 8L) ushr (8 * i)).toByte()
    val w = IntArray(64)
    for (block in padded.indices step 64) {
        for (i in 0 until 16) w[i] = (0 until 4).fold(0) { n, b -> (n shl 8) or (padded[block + 4 * i + b].toInt() and 0xff) }
        for (i in 16 until 64) {
            val a = w[i - 15]; val b = w[i - 2]
            w[i] = w[i - 16] + (a.rotateRight(7) xor a.rotateRight(18) xor (a ushr 3)) + w[i - 7] + (b.rotateRight(17) xor b.rotateRight(19) xor (b ushr 10))
        }
        val v = h.copyOf()
        for (i in 0 until 64) {
            val t1 = v[7] + (v[4].rotateRight(6) xor v[4].rotateRight(11) xor v[4].rotateRight(25)) + ((v[4] and v[5]) xor (v[4].inv() and v[6])) + K[i] + w[i]
            val t2 = (v[0].rotateRight(2) xor v[0].rotateRight(13) xor v[0].rotateRight(22)) + ((v[0] and v[1]) xor (v[0] and v[2]) xor (v[1] and v[2]))
            for (j in 7 downTo 1) v[j] = v[j - 1]
            v[4] += t1; v[0] = t1 + t2
        }
        for (i in 0 until 8) h[i] += v[i]
    }
    return ByteArray(32) { (h[it / 4] ushr (24 - 8 * (it % 4))).toByte() }
}

/** The first 32 bits of the fractional parts of the cube roots of the first 64 primes. */
private val K: IntArray = (
    "428a2f98 71374491 b5c0fbcf e9b5dba5 3956c25b 59f111f1 923f82a4 ab1c5ed5 d807aa98 12835b01 243185be 550c7dc3 72be5d74 80deb1fe 9bdc06a7 c19bf174 " +
    "e49b69c1 efbe4786 0fc19dc6 240ca1cc 2de92c6f 4a7484aa 5cb0a9dc 76f988da 983e5152 a831c66d b00327c8 bf597fc7 c6e00bf3 d5a79147 06ca6351 14292967 " +
    "27b70a85 2e1b2138 4d2c6dfc 53380d13 650a7354 766a0abb 81c2c92e 92722c85 a2bfe8a1 a81a664b c24b8b70 c76c51a3 d192e819 d6990624 f40e3585 106aa070 " +
    "19a4c116 1e376c08 2748774c 34b0bcb5 391c0cb3 4ed8aa4a 5b9cca4f 682e6ff3 748f82ee 78a5636f 84c87814 8cc70208 90befffa a4506ceb bef9a3f7 c67178f2").split(" ").map { it.toLong(16).toInt() }.toIntArray()
