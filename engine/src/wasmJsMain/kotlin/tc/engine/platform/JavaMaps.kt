package tc.engine.platform

/**
 * `java.util.HashMap`'s order, step for step, so that a map is walked in the same order as on the JVM (SIM-55): buckets by h xor h>>>16, new entries at a
 * bucket's end, doubled at 3/4 full, and also doubled when a bucket of 8 gets another while there are under 64 buckets. From 64 buckets up such a bucket
 * becomes a red-black tree ([Tree]), whose root comes first and whose new entries follow their parent.
 * Two things the JVM itself does not settle: different keys with the same full hash are placed in a tree by their memory address, and [putAll] of exactly
 * 3, 6, 12, 24... entries on a map that never held any makes half the buckets from Java 19 on (this one does as Java 17; the engine copies with [copyOfMap]).
 *
 * [asked]: the buckets asked for while no entry was ever put in (0: none asked for, [putAll] may then choose fewer than 16), then -1.
 */
actual class HashMap<K, V> private constructor(buckets: Int, private var asked: Int) : AbstractMutableMap<K, V>(), MutableMap<K, V> {
    actual constructor() : this(16, 0)
    actual constructor(initialCapacity: Int) : this(tableSize(initialCapacity), tableSize(initialCapacity))

    private open class Node<K, V>(val hash: Int, override val key: K, override var value: V) : MutableMap.MutableEntry<K, V> {
        var next: Node<K, V>? = null
        override fun setValue(newValue: V): V { val old = value; value = newValue; return old }
        override fun hashCode() = key.hashCode() xor value.hashCode()
        override fun equals(other: Any?) = other is Map.Entry<*, *> && other.key == key && other.value == value
        override fun toString() = "$key=$value"
    }
    /** An entry of a tree bucket. The bucket is still walked and searched by [next]; the tree only decides where entries go in that list. */
    private class Tree<K, V>(hash: Int, key: K, value: V) : Node<K, V>(hash, key, value) {
        var up: Tree<K, V>? = null
        var left: Tree<K, V>? = null
        var right: Tree<K, V>? = null
        var red = false
        fun child(onLeft: Boolean) = if (onLeft) left else right
        fun setChild(onLeft: Boolean, c: Tree<K, V>?) { if (onLeft) left = c else right = c; c?.up = this }
        fun root(): Tree<K, V> { var n = this; while (true) n = n.up ?: return n }
        /** Puts [c] where this node hangs. */
        fun givePlaceTo(c: Tree<K, V>?) { val p = up; if (p == null) c?.up = null else p.setChild(p.left === this, c) }
        /** This node goes down to one side and its child of the other side comes up. */
        fun rotate(toLeft: Boolean) { val c = child(!toLeft)!!; givePlaceTo(c); setChild(!toLeft, c.child(toLeft)); c.setChild(toLeft, this) }
        fun goesBefore(o: Tree<K, V>): Boolean {
            if (hash != o.hash) return hash < o.hash
            val a: Any? = key; val b: Any? = o.key
            @Suppress("UNCHECKED_CAST") return if (a is Comparable<*> && b != null && a::class == b::class) (a as Comparable<Any>).compareTo(b) <= 0 else true
        }
        /** Hangs this node under the tree of [root] (null: it is the root) and gives back its parent. */
        fun plant(root: Tree<K, V>?): Tree<K, V>? {
            up = null; left = null; right = null; red = false
            var p = root ?: return null
            while (true) { val side = goesBefore(p); p = p.child(side) ?: run { p.setChild(side, this); null } ?: break }
            red = true
            var x = this
            while (true) {
                val parent = x.up
                if (parent == null) { x.red = false; break }
                val g = parent.up
                if (!parent.red || g == null) break
                val side = g.left === parent; val uncle = g.child(!side)
                if (uncle != null && uncle.red) { uncle.red = false; parent.red = false; g.red = true; x = g; continue }
                val top = if (parent.child(!side) === x) { parent.rotate(side); x } else parent
                top.red = false; g.red = true; g.rotate(!side)
                break
            }
            return p
        }
        /** Takes this node out of the tree. */
        fun uproot() {
            val l = left; val r = right
            if (l != null && r != null) {   // change places with the next one in order, which has no left child
                var s: Tree<K, V> = r; while (true) s = s.left ?: break
                val c = s.red; s.red = red; red = c
                val sUp = s.up!!; val sRight = s.right
                givePlaceTo(s); s.setChild(true, l)
                if (sUp === this) s.setChild(false, this) else { s.setChild(false, r); sUp.setChild(true, this) }
                left = null; right = null; setChild(false, sRight)
            }
            val only = left ?: right
            if (only != null) { givePlaceTo(only); if (!red) only.balance() } else { if (!red) balance(); givePlaceTo(null) }
        }
        /** The paths through this node have one black node too few. */
        private fun balance() {
            var x = this
            while (true) {
                val p = x.up
                if (p == null || x.red) { x.red = false; return }
                val side = p.left === x; var s = p.child(!side)
                if (s != null && s.red) { s.red = false; p.red = true; p.rotate(side); s = p.child(!side) }
                if (s == null) { x = p; continue }
                val near = s.child(side); val far = s.child(!side)
                if (far == null || !far.red) {
                    if (near == null || !near.red) { s.red = true; x = p; continue }
                    near.red = false; s.red = true; s.rotate(!side); s = near
                }
                s.red = p.red; s.child(!side)?.red = false; p.red = false; p.rotate(side)
                return
            }
        }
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
    actual override fun isEmpty(): Boolean = count == 0
    actual override fun get(key: K): V? = node(key)?.value
    actual override fun containsKey(key: K): Boolean = node(key) != null
    actual override fun containsValue(value: V): Boolean = entries.any { it.value == value }
    actual override fun put(key: K, value: V): V? {
        val h = hash(key); val i = h and (table.size - 1); val first = table[i]; var last: Node<K, V>? = null; var e = first; var before = 0
        while (e != null) { if (e.hash == h && e.key == key) return e.setValue(value); last = e; e = e.next; before++ }
        asked = -1
        if (first is Tree) {
            val new = Tree(h, key, value); val parent = new.plant(first.root())!!
            new.next = parent.next; parent.next = new
            rootFirst(table, i)
        } else {
            val new = Node(h, key, value)
            if (last == null) table[i] = new else last.next = new
            if (before >= 8) { if (table.size < 64) grow() else makeTree(table, i) }
        }
        if (++count > table.size * 3 / 4) grow()
        return null
    }
    private fun grow() {
        val old = table; val n = old.size; val bigger = arrayOfNulls<Node<K, V>>(n * 2)
        for (i in 0 until n) {
            val first = old[i] ?: continue
            var low: Node<K, V>? = null; var high: Node<K, V>? = null; var lows = 0; var highs = 0; var e: Node<K, V>? = first
            while (e != null) {
                val next = e.next; e.next = null
                if (e.hash and n == 0) { if (low == null) bigger[i] = e else low.next = e; low = e; lows++ }
                else { if (high == null) bigger[i + n] = e else high.next = e; high = e; highs++ }
                e = next
            }
            if (first is Tree) {   // 6 or fewer: a list again. A tree that stays whole stays as it is
                if (lows in 1..6) makeList(bigger, i) else if (lows > 0 && highs > 0) makeTree(bigger, i)
                if (highs in 1..6) makeList(bigger, i + n) else if (highs > 0 && lows > 0) makeTree(bigger, i + n)
            }
        }
        table = bigger
    }
    private inline fun remake(t: Array<Node<K, V>?>, i: Int, make: (Node<K, V>) -> Node<K, V>) {
        var e = t[i]; var last: Node<K, V>? = null
        while (e != null) { val new = make(e); if (last == null) t[i] = new else last.next = new; last = new; e = e.next }
        last?.next = null
    }
    private fun makeList(t: Array<Node<K, V>?>, i: Int) = remake(t, i) { Node(it.hash, it.key, it.value) }
    private fun makeTree(t: Array<Node<K, V>?>, i: Int) {
        var root: Tree<K, V>? = null
        remake(t, i) { old -> Tree(old.hash, old.key, old.value).also { it.plant(root); root = it.root() } }
        rootFirst(t, i)
    }
    private fun rootFirst(t: Array<Node<K, V>?>, i: Int) {
        val first = t[i] as Tree<K, V>; val root = first.root()
        if (root === first) return
        unlink(t, i, root); root.next = first; t[i] = root
    }
    private fun unlink(t: Array<Node<K, V>?>, i: Int, e: Node<K, V>) {
        var before = t[i]!!
        if (before === e) { t[i] = e.next; return }
        while (before.next !== e) before = before.next!!
        before.next = e.next
    }
    actual override fun putAll(from: Map<out K, V>) {
        val n = from.size
        if (n == 0) return
        if (asked >= 0) { val t = sizeFor(n); if (t > asked) { asked = t; if (table.size != t) table = arrayOfNulls(t) } }
        else while (n > table.size * 3 / 4) grow()
        for ((k, v) in from) put(k, v)
    }
    actual override fun remove(key: K): V? { val e = node(key) ?: return null; drop(e, true); return e.value }
    /** Java leaves a tree bucket's list alone ([tidy] false) when the entry is removed through an iterator. */
    private fun drop(e: Node<K, V>, tidy: Boolean) {
        val i = e.hash and (table.size - 1)
        count--
        if (e !is Tree) { unlink(table, i, e); return }
        val root = e.root()
        unlink(table, i, e)
        if (table[i] == null) return
        if (tidy && (root.right == null || root.left?.left == null)) { makeList(table, i); return }
        e.uproot()
        if (tidy) rootFirst(table, i)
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
            override fun remove() { val e = last ?: throw IllegalStateException(); last = null; drop(e, false) }
        }
    }
    private companion object {
        fun tableSize(capacity: Int): Int { var n = 1; while (n < capacity) n = n shl 1; return n }
        fun sizeFor(entries: Int) = tableSize((entries / 0.75f + 1f).toInt())
    }
}

actual class HashSet<E> private constructor(private val map: HashMap<E, Unit>) : AbstractMutableSet<E>(), MutableSet<E> {
    actual constructor() : this(HashMap<E, Unit>())
    actual constructor(initialCapacity: Int) : this(HashMap<E, Unit>(initialCapacity))
    actual override val size: Int get() = map.size
    actual override fun isEmpty(): Boolean = map.isEmpty()
    actual override fun contains(element: E): Boolean = map.containsKey(element)
    actual override fun containsAll(elements: Collection<E>): Boolean = elements.all { it in this }
    actual override fun add(element: E): Boolean = map.put(element, Unit) == null
    actual override fun remove(element: E): Boolean = map.remove(element) != null
    actual override fun addAll(elements: Collection<E>): Boolean { var any = false; for (e in elements) if (add(e)) any = true; return any }
    actual override fun removeAll(elements: Collection<E>): Boolean {
        val before = size
        if (before > elements.size) for (e in elements) remove(e) else { val i = iterator(); while (i.hasNext()) if (i.next() in elements) i.remove() }
        return size != before
    }
    actual override fun retainAll(elements: Collection<E>): Boolean { val before = size; val i = iterator(); while (i.hasNext()) if (i.next() !in elements) i.remove(); return size != before }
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
