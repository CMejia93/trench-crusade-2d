package tc.engine.platform

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * BUILD-22: what the engine needs that Kotlin's common library lacks, one implementation per platform: the JVM's own classes (src/jvmMain) and, in the browser
 * (src/wasmJsMain), ones that give the same answers, so a seed plays the same game on both. Add to it only what common Kotlin cannot do.
 */

/** A text bundled with the engine, by its path from the resource root ("/data/v1.1/models.json"); null when there is none. */
expect fun resourceText(path: String): String?

/** A clock for measuring durations, in nanoseconds; only differences mean anything. */
expect fun nanoTime(): Long
/** A `-D` setting of the JVM (the test map's switch); always null in the browser. */
expect fun systemProperty(name: String): String?
/** A number for [a] as an object, equal for the same object only (as good as: see the JVM's identityHashCode). */
expect fun identityHash(a: Any?): Int

/** `String.format` with Locale.ROOT, for the patterns %d %s %c %f %% with flags `-`, `+`, `0`, a width and decimals ([formatCommon] is the browser's). */
expect fun String.formatted(vararg args: Any?): String
/** [s] with its accented letters split into letter and accent (Unicode NFD). */
expect fun nfd(s: String): String

internal expect fun addExactly(a: Long, b: Long): Long
internal expect fun multiplyExactly(a: Long, b: Long): Long

/** The functions of `java.lang.Math` the engine uses, under their own name so the formulas read as they always have: a file only imports this object. */
object Math {
    const val PI: Double = kotlin.math.PI
    fun abs(x: Int): Int = kotlin.math.abs(x)
    fun abs(x: Long): Long = kotlin.math.abs(x)
    fun abs(x: Float): Float = kotlin.math.abs(x)
    fun abs(x: Double): Double = kotlin.math.abs(x)
    fun floor(x: Double): Double = kotlin.math.floor(x)
    fun ceil(x: Double): Double = kotlin.math.ceil(x)
    fun sqrt(x: Double): Double = kotlin.math.sqrt(x)
    fun hypot(x: Double, y: Double): Double = kotlin.math.hypot(x, y)
    /** SIM-56: a whole power from 0 to 64 is multiplied out, since the JVM's own and the browser's differ in the last bit. */
    fun pow(x: Double, n: Double): Double {
        if (n < 0.0 || n > 64.0 || n != floor(n)) return x.pow(n)
        var r = 1.0
        repeat(n.toInt()) { r *= x }
        return r
    }
    fun toRadians(degrees: Double): Double = degrees * 0.017453292519943295
    /** Half up; NaN is 0 (Kotlin's own throws). */
    fun round(x: Double): Long = if (x.isNaN()) 0L else x.roundToLong()
    fun round(x: Float): Int = if (x.isNaN()) 0 else x.roundToInt()
    fun floorDiv(a: Int, b: Int): Int = a.floorDiv(b)
    fun floorMod(a: Int, b: Int): Int = a.mod(b)
    /** An overflow throws ArithmeticException. */
    fun addExact(a: Long, b: Long): Long = addExactly(a, b)
    fun multiplyExact(a: Long, b: Long): Long = multiplyExactly(a, b)
}

/** [n] bytes nobody can guess, and the SHA-256 of [bytes] (APP-107, FairDice). */
expect fun secureRandomBytes(n: Int): ByteArray
expect fun sha256(bytes: ByteArray): ByteArray

// ---------- collections ----------

/** `java.util.HashMap`. In the browser a copy that is walked in the same order: Kotlin's own there keeps insertion order, and a game that walks a map would go another way. To copy one: [copyOfMap]. */
expect class HashMap<K, V> : MutableMap<K, V> {
    constructor()
    constructor(initialCapacity: Int)
    override val size: Int
    override fun isEmpty(): Boolean
    override fun containsKey(key: K): Boolean
    override fun containsValue(value: V): Boolean
    override operator fun get(key: K): V?
    override fun put(key: K, value: V): V?
    override fun remove(key: K): V?
    override fun putAll(from: Map<out K, V>)
    override fun clear()
    override val keys: MutableSet<K>
    override val values: MutableCollection<V>
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
}
/** `java.util.HashSet`, with its order: see [HashMap]. To copy one: [copyOfSet]. */
expect class HashSet<E> : MutableSet<E> {
    constructor()
    constructor(initialCapacity: Int)
    override val size: Int
    override fun isEmpty(): Boolean
    override fun contains(element: E): Boolean
    override fun containsAll(elements: Collection<E>): Boolean
    override fun iterator(): MutableIterator<E>
    override fun add(element: E): Boolean
    override fun remove(element: E): Boolean
    override fun addAll(elements: Collection<E>): Boolean
    override fun removeAll(elements: Collection<E>): Boolean
    override fun retainAll(elements: Collection<E>): Boolean
    override fun clear()
}
/**
 * SIM-55: a copy of [m] that is walked in the same order on every Java. Java's own copy constructors (left out of [HashMap] and [HashSet]) give a map of
 * exactly 3, 6, 12, 24... entries half the buckets from Java 19 on, and a game that walked one went another way; this asks for the buckets Java 17 gave.
 */
fun <K, V> copyOfMap(m: Map<K, V>): HashMap<K, V> = if (m.isEmpty()) HashMap() else HashMap<K, V>((m.size / 0.75f + 1f).toInt()).also { it.putAll(m) }
/** [copyOfMap] for a set. */
fun <E> copyOfSet(c: Collection<E>): HashSet<E> = HashSet<E>(maxOf((c.size / 0.75f).toInt() + 1, 16)).also { it.addAll(c) }
/** `java.util.PriorityQueue`: among equal elements the same one comes out first on every platform. */
expect class PriorityQueue<E : Any>(comparator: Comparator<in E>) {
    fun add(element: E): Boolean
    fun poll(): E?
}

/** [s], which whoever gets it cannot change. */
expect fun <E> readOnly(s: Set<E>): Set<E>
/** A map that compares its keys with `===`. */
expect fun <K : Any, V> identityMap(): MutableMap<K, V>
/** A map that does not keep its keys alive (in the browser it does). */
expect fun <K : Any, V> weakMap(): MutableMap<K, V>
/** A map, a set and a list several threads may use at once. */
expect fun <K : Any, V : Any> concurrentMap(): MutableMap<K, V>
expect fun <E : Any> concurrentSet(): MutableSet<E>
expect fun <E> synchronizedList(): MutableList<E>
/** A list whose iterators walk it as it was when they were made. */
expect fun <E> copyOnWriteList(): MutableList<E>

/** Java's methods of these names; on a [concurrentMap] each is one step for the other threads. */
expect fun <K : Any, V : Any> MutableMap<K, V>.merge(key: K, value: V, f: (V, V) -> V): V?
expect fun <K : Any, V : Any> MutableMap<K, V>.computeIfAbsent(key: K, make: (K) -> V): V
expect fun <K : Any, V : Any> MutableMap<K, V>.putIfAbsent(key: K, value: V): V?

// ---------- threads ----------

expect inline fun <T> synchronized(lock: Any, block: () -> T): T

/** A lock to wait on; both calls only inside `synchronized` on it. */
expect class Monitor() {
    fun await(ms: Long)
    fun wakeAll()
}
/** Thrown in a game thread that is told to stop while it waits. */
expect class InterruptedException : Exception
/** A value of each thread's own; null until set. */
expect class PerThread<T : Any>() {
    fun get(): T?
    fun set(value: T?)
}
/** The thread a session plays on. In the browser it is the Worker's own: [start] runs [body] and returns when it ends. */
expect class GameThread(name: String, body: () -> Unit) {
    val isAlive: Boolean
    fun start()
    fun interrupt()
    fun join(ms: Long)
}
/** Opened once; [await] returns true when it is open, false when [ms] ran out first. */
expect class Latch() {
    val isOpen: Boolean
    fun open()
    fun await(ms: Long): Boolean
}
/** A queue whose reader waits for the next element. */
expect class Mailbox<E : Any>() {
    fun offer(element: E): Boolean
    fun clear()
    fun take(): E
}

/** [f] of 0 until [n], in order; with [parallel] on several threads where there are any. */
expect fun <R : Any> mapIndices(n: Int, parallel: Boolean, f: (Int) -> R): List<R>
