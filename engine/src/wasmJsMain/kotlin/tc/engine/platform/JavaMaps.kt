package tc.engine.platform

/** `java.util.HashMap` step for step (buckets by h xor h>>>16, new entries at a bucket's end, doubled at 3/4 full), so it is walked in the same order. Java's red-black buckets keep that order too. */
actual class HashMap<K, V> private constructor(buckets: Int, @Suppress("UNUSED_PARAMETER") tag: Unit) : AbstractMutableMap<K, V>(), MutableMap<K, V> {
    actual constructor() : this(16, Unit)
    actual constructor(initialCapacity: Int) : this(tableSize(initialCapacity), Unit)
    actual constructor(original: Map<out K, V>) : this(tableSize((original.size / 0.75f + 1f).toInt()), Unit) { putAll(original) }

    private class Node<K, V>(val hash: Int, override val key: K, override var value: V) : MutableMap.MutableEntry<K, V> {
        var next: Node<K, V>? = null
        override fun setValue(newValue: V): V { val old = value; value = newValue; return old }
        override fun hashCode() = key.hashCode() xor value.hashCode()
        override fun equals(other: Any?) = other is Map.Entry<*, *> && other.key == key && other.value == value
        override fun toString() = "$key=$value"
    }
    private var table: Array<Node<K, V>?> = arrayOfNulls(buckets)
    private var count = 0
    actual override val size: Int get() = count
    private fun hash(k: Any?) = k.hashCode().let { it xor (it ushr 16) }
    private fun node(k: K): Node<K, V>? {
        val h = hash(k); var e = table[h and (table.size - 1)]
        while (e != null) { if (e.hash == h && e.key == k) return e; e = e.next }
        return null
    }
    private fun append(t: Array<Node<K, V>?>, e: Node<K, V>) {
        val i = e.hash and (t.size - 1); var last = t[i]
        if (last == null) { t[i] = e; return }
        while (true) last = last!!.next ?: break
        last!!.next = e
    }
    actual override fun isEmpty(): Boolean = count == 0
    actual override fun get(key: K): V? = node(key)?.value
    actual override fun containsKey(key: K): Boolean = node(key) != null
    actual override fun containsValue(value: V): Boolean = entries.any { it.value == value }
    actual override fun put(key: K, value: V): V? {
        val h = hash(key); val i = h and (table.size - 1); var last: Node<K, V>? = null; var e = table[i]
        while (e != null) { if (e.hash == h && e.key == key) return e.setValue(value); last = e; e = e.next }
        val new = Node(h, key, value)
        if (last == null) table[i] = new else last.next = new
        if (++count > table.size * 3 / 4) grow()
        return null
    }
    private fun grow() {
        val bigger = arrayOfNulls<Node<K, V>>(table.size * 2)
        for (first in table) { var e = first; while (e != null) { val next = e.next; e.next = null; append(bigger, e); e = next } }
        table = bigger
    }
    actual override fun putAll(from: Map<out K, V>) { for ((k, v) in from) put(k, v) }
    actual override fun remove(key: K): V? {
        val h = hash(key); val i = h and (table.size - 1); var before: Node<K, V>? = null; var e = table[i]
        while (e != null) {
            if (e.hash == h && e.key == key) { if (before == null) table[i] = e.next else before.next = e.next; count--; return e.value }
            before = e; e = e.next
        }
        return null
    }
    actual override fun clear() { table.fill(null); count = 0 }
    actual override val keys: MutableSet<K> get() = super.keys
    actual override val values: MutableCollection<V> get() = super.values
    actual override val entries: MutableSet<MutableMap.MutableEntry<K, V>> = object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
        override val size get() = count
        override fun add(element: MutableMap.MutableEntry<K, V>): Boolean = throw UnsupportedOperationException()
        override fun iterator() = object : MutableIterator<MutableMap.MutableEntry<K, V>> {
            private var bucket = 0
            private var next: Node<K, V>? = null
            private var last: Node<K, V>? = null
            init { seek() }
            private fun seek() { while (next == null && bucket < table.size) next = table[bucket++] }
            override fun hasNext() = next != null
            override fun next(): MutableMap.MutableEntry<K, V> { val e = next ?: throw NoSuchElementException(); last = e; next = e.next; seek(); return e }
            override fun remove() { val e = last ?: throw IllegalStateException(); last = null; this@HashMap.remove(e.key) }
        }
    }
    private companion object { fun tableSize(capacity: Int): Int { var n = 1; while (n < capacity) n = n shl 1; return n } }
}

actual class HashSet<E> private constructor(private val map: HashMap<E, Unit>) : AbstractMutableSet<E>(), MutableSet<E> {
    actual constructor() : this(HashMap<E, Unit>())
    actual constructor(initialCapacity: Int) : this(HashMap<E, Unit>(initialCapacity))
    actual constructor(elements: Collection<E>) : this(HashMap<E, Unit>(maxOf((elements.size / .75f).toInt() + 1, 16))) { addAll(elements) }
    actual override val size: Int get() = map.size
    actual override fun isEmpty(): Boolean = map.isEmpty()
    actual override fun contains(element: E): Boolean = map.containsKey(element)
    actual override fun containsAll(elements: Collection<E>): Boolean = elements.all { it in this }
    actual override fun add(element: E): Boolean = map.put(element, Unit) == null
    actual override fun remove(element: E): Boolean = map.remove(element) != null
    actual override fun addAll(elements: Collection<E>): Boolean { var any = false; for (e in elements) if (add(e)) any = true; return any }
    actual override fun removeAll(elements: Collection<E>): Boolean { var any = false; for (e in elements) if (remove(e)) any = true; return any }
    actual override fun retainAll(elements: Collection<E>): Boolean { val out = filter { it !in elements }; for (e in out) remove(e); return out.isNotEmpty() }
    actual override fun clear() = map.clear()
    actual override fun iterator(): MutableIterator<E> {
        val entries = map.entries.iterator()
        return object : MutableIterator<E> {
            override fun hasNext() = entries.hasNext()
            override fun next() = entries.next().key
            override fun remove() = entries.remove()
        }
    }
}

/** The JDK's binary heap, step for step. */
actual class PriorityQueue<E : Any> actual constructor(private val comparator: Comparator<in E>) {
    private val heap = ArrayList<E>()
    actual fun add(element: E): Boolean {
        heap.add(element)
        var k = heap.size - 1
        while (k > 0) { val parent = (k - 1) ushr 1; val e = heap[parent]; if (comparator.compare(element, e) >= 0) break; heap[k] = e; k = parent }
        heap[k] = element
        return true
    }
    actual fun poll(): E? {
        if (heap.isEmpty()) return null
        val first = heap[0]; val moved = heap.removeAt(heap.size - 1)
        if (heap.isEmpty()) return first
        var k = 0; val n = heap.size; val half = n ushr 1
        while (k < half) {
            var child = 2 * k + 1; var e = heap[child]
            if (child + 1 < n && comparator.compare(e, heap[child + 1]) > 0) { child++; e = heap[child] }
            if (comparator.compare(moved, e) <= 0) break
            heap[k] = e; k = child
        }
        heap[k] = moved
        return first
    }
}

/** Keys compared with `===`, one after another: the engine keeps a handful of model definitions in one. */
internal class IdentityMap<K, V> : AbstractMutableMap<K, V>() {
    private class Node<K, V>(override val key: K, override var value: V) : MutableMap.MutableEntry<K, V> {
        override fun setValue(newValue: V): V { val old = value; value = newValue; return old }
    }
    private val nodes = ArrayList<Node<K, V>>()
    private fun node(k: K): Node<K, V>? { for (i in nodes.indices) if (nodes[i].key === k) return nodes[i]; return null }
    override val size get() = nodes.size
    override fun get(key: K): V? = node(key)?.value
    override fun containsKey(key: K) = node(key) != null
    override fun put(key: K, value: V): V? { node(key)?.let { return it.setValue(value) }; nodes.add(Node(key, value)); return null }
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> get() = nodes.toMutableSet()
}
