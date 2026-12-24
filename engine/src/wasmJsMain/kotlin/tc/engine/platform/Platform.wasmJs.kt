@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.platform

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/** How a bundled text is read here: set it before anything of the engine is used (the page and the Worker fetch the files first, a test reads them from the disk). */
var resourceReader: (path: String) -> String? = { null }
actual fun resourceText(path: String): String? = resourceReader(path)

private fun nowMs(): Double = js("performance.now()")
actual fun nanoTime(): Long = (nowMs() * 1e6).toLong()
actual fun systemProperty(name: String): String? = null

/** The order in which objects were first asked about; a plain scan, as only a few definitions are. */
private val numbered = ArrayList<Any>()
actual fun identityHash(a: Any?): Int {
    if (a == null) return 0
    for (i in numbered.indices) if (numbered[i] === a) return i + 1
    numbered.add(a)
    return numbered.size
}

actual fun String.formatted(vararg args: Any?): String = formatCommon(this, args)
actual fun nfd(s: String): String = js("s.normalize('NFD')")

internal actual fun addExactly(a: Long, b: Long): Long {
    val r = a + b
    if (((a xor r) and (b xor r)) < 0) throw ArithmeticException("long overflow")
    return r
}
internal actual fun multiplyExactly(a: Long, b: Long): Long {
    val r = a * b
    if ((a != 0L && r / a != b) || (a == -1L && b == Long.MIN_VALUE)) throw ArithmeticException("long overflow")
    return r
}

private fun randomByte(): Int = js("crypto.getRandomValues(new Uint8Array(1))[0]")
actual fun secureRandomBytes(n: Int): ByteArray = ByteArray(n) { randomByte().toByte() }
actual fun sha256(bytes: ByteArray): ByteArray = sha256Common(bytes)

actual fun <E> readOnly(s: Set<E>): Set<E> = object : Set<E> by s {}
actual fun <K : Any, V> identityMap(): MutableMap<K, V> = IdentityMap()
actual fun <K : Any, V> weakMap(): MutableMap<K, V> = HashMap()
actual fun <K : Any, V : Any> concurrentMap(): MutableMap<K, V> = HashMap()
actual fun <E : Any> concurrentSet(): MutableSet<E> = HashSet()
actual fun <E> synchronizedList(): MutableList<E> = ArrayList()
actual fun <E> copyOnWriteList(): MutableList<E> = object : AbstractMutableList<E>() {
    private var items = emptyList<E>()
    override val size get() = items.size
    override fun get(index: Int) = items[index]
    override fun set(index: Int, element: E): E { val old = items[index]; items = items.toMutableList().also { it[index] = element }; return old }
    override fun add(index: Int, element: E) { items = items.toMutableList().also { it.add(index, element) } }
    override fun removeAt(index: Int): E { val old = items[index]; items = items.toMutableList().also { it.removeAt(index) }; return old }
    override fun iterator() = items.toMutableList().iterator()
}

actual fun <K : Any, V : Any> MutableMap<K, V>.merge(key: K, value: V, f: (V, V) -> V): V? { val old = this[key]; val new = if (old == null) value else f(old, value); this[key] = new; return new }
actual fun <K : Any, V : Any> MutableMap<K, V>.computeIfAbsent(key: K, make: (K) -> V): V = this[key] ?: make(key).also { this[key] = it }
actual fun <K : Any, V : Any> MutableMap<K, V>.putIfAbsent(key: K, value: V): V? { val old = this[key]; if (old == null) this[key] = value; return old }

actual inline fun <T> synchronized(lock: Any, block: () -> T): T = block()

actual fun <R : Any> mapIndices(n: Int, parallel: Boolean, f: (Int) -> R): List<R> = List(n) { f(it) }
