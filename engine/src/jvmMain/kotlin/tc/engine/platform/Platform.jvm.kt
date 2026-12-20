package tc.engine.platform

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.stream.IntStream

private object Anchor
actual fun resourceText(path: String): String? = Anchor::class.java.getResourceAsStream(path)?.use { it.readBytes().toString(Charsets.UTF_8) }

actual fun nanoTime(): Long = System.nanoTime()
actual fun systemProperty(name: String): String? = System.getProperty(name)
actual fun identityHash(a: Any?): Int = System.identityHashCode(a)

actual fun String.formatted(vararg args: Any?): String = String.format(Locale.ROOT, this, *args)
actual fun nfd(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)

internal actual fun addExactly(a: Long, b: Long): Long = java.lang.Math.addExact(a, b)
internal actual fun multiplyExactly(a: Long, b: Long): Long = java.lang.Math.multiplyExact(a, b)

private val random = java.security.SecureRandom()
actual fun secureRandomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }
actual fun sha256(bytes: ByteArray): ByteArray = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)

actual typealias HashMap<K, V> = java.util.HashMap<K, V>
actual typealias HashSet<E> = java.util.HashSet<E>
actual typealias PriorityQueue<E> = java.util.PriorityQueue<E>

actual fun <E> readOnly(s: Set<E>): Set<E> = java.util.Collections.unmodifiableSet(s)
actual fun <K : Any, V> identityMap(): MutableMap<K, V> = java.util.IdentityHashMap()
actual fun <K : Any, V> weakMap(): MutableMap<K, V> = java.util.WeakHashMap()
actual fun <K : Any, V : Any> concurrentMap(): MutableMap<K, V> = ConcurrentHashMap()
actual fun <E : Any> concurrentSet(): MutableSet<E> = ConcurrentHashMap.newKeySet()
actual fun <E> synchronizedList(): MutableList<E> = java.util.Collections.synchronizedList(ArrayList())
actual fun <E> copyOnWriteList(): MutableList<E> = CopyOnWriteArrayList()

@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
private fun <K, V> java(m: MutableMap<K, V>) = m as java.util.Map<K, V>
actual fun <K : Any, V : Any> MutableMap<K, V>.merge(key: K, value: V, f: (V, V) -> V): V? = java(this).merge(key, value, f)
actual fun <K : Any, V : Any> MutableMap<K, V>.computeIfAbsent(key: K, make: (K) -> V): V = java(this).computeIfAbsent(key, make)
actual fun <K : Any, V : Any> MutableMap<K, V>.putIfAbsent(key: K, value: V): V? = java(this).putIfAbsent(key, value)

actual inline fun <T> synchronized(lock: Any, block: () -> T): T = kotlin.synchronized(lock, block)

@Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
actual class Monitor {
    actual fun await(ms: Long) = (this as Object).wait(ms)
    actual fun wakeAll() = (this as Object).notifyAll()
}
actual typealias InterruptedException = java.lang.InterruptedException
actual class PerThread<T : Any> {
    private val local = ThreadLocal<T?>()
    actual fun get(): T? = local.get()
    actual fun set(value: T?) = local.set(value)
}
actual class GameThread actual constructor(name: String, body: () -> Unit) {
    private val thread = Thread(body, name).apply { isDaemon = true }
    actual val isAlive: Boolean get() = thread.isAlive
    actual fun start() = thread.start()
    actual fun interrupt() = thread.interrupt()
    actual fun join(ms: Long) = thread.join(ms)
}
actual class Latch {
    private val latch = CountDownLatch(1)
    actual val isOpen: Boolean get() = latch.count == 0L
    actual fun open() = latch.countDown()
    actual fun await(ms: Long): Boolean = latch.await(ms, TimeUnit.MILLISECONDS)
}
actual class Mailbox<E : Any> {
    private val queue = LinkedBlockingQueue<E>()
    actual fun offer(element: E): Boolean = queue.offer(element)
    actual fun clear() = queue.clear()
    actual fun take(): E = queue.take()
}

actual fun <R : Any> mapIndices(n: Int, parallel: Boolean, f: (Int) -> R): List<R> =
    IntStream.range(0, n).let { if (parallel) it.parallel() else it }.mapToObj { f(it) }.toList()
