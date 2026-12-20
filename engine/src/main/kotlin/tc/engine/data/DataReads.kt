package tc.engine.data

import tc.engine.platform.concurrentSet
import tc.engine.platform.systemProperty
import kotlin.jvm.JvmField
import kotlin.jvm.JvmStatic


/**
 * BUILD-19: which data JSON entries a test class reads, for the test map (`gradlew :engine:testMap`, tools/quicktest.py). Off unless
 * the JVM has `-Dtc.testmap.data=true` (only testMap sets it): then [recording] wraps a map of entries so that a lookup by key records
 * that entry and anything that walks the map records the whole file, and the other JSON loaders record that their file was loaded.
 * Off, [recording] returns the map itself and nothing is kept, so the game and the app pay nothing for it.
 */
object DataReads {
    @JvmField val enabled: Boolean = systemProperty("tc.testmap.data") == "true"
    /** "file\tid"; id [ALL] for the whole file. */
    private val reads: MutableSet<String> = concurrentSet()
    const val ALL = "*"

    fun read(file: String, id: String) { if (enabled) note(file, id) }
    fun readAll(file: String) { if (enabled) note(file, ALL) }
    private fun note(file: String, id: String) { reads += "$file\t$id" }

    /** The reads since the last call, sorted, one "file\tid" each, and forgets them. tc.testmap.DumpPerClass calls it after each test class. */
    @JvmStatic fun drain(): List<String> {
        val out = reads.toList().sorted()
        reads.removeAll(out.toSet())
        return out
    }

    /** `map` as it is when recording is off; on, a read-only view that records the reads of `file`'s entries. */
    fun <V> recording(file: String, map: Map<String, V>): Map<String, V> = if (enabled) RecordingMap(file, map) else map

    /**
     * Made only when recording is on (the test map; internal for GameDataTest): a model key's base id and each added piece go through
     * these lookups, so they are recorded too. A miss is recorded as well: an entry added under that id later changes what the lookup gets.
     */
    internal class RecordingMap<V>(private val file: String, private val inner: Map<String, V>) : Map<String, V> {
        private fun readAll(file: String) = note(file, ALL)
        override fun get(key: String): V? { lookup(key); return inner[key] }
        override fun containsKey(key: String): Boolean { lookup(key); return inner.containsKey(key) }
        /** A model key with added pieces ("hell-knight+fear-upgrade") is no entry: the lookups that build it record its base id and pieces. */
        private fun lookup(key: String) { if ('+' !in key) note(file, key) }
        override fun containsValue(value: V): Boolean { readAll(file); return inner.containsValue(value) }
        override fun isEmpty(): Boolean { readAll(file); return inner.isEmpty() }
        override val size: Int get() { readAll(file); return inner.size }
        override val keys: Set<String> get() { readAll(file); return inner.keys }
        override val values: Collection<V> get() { readAll(file); return inner.values }
        override val entries: Set<Map.Entry<String, V>> get() { readAll(file); return inner.entries }
        override fun equals(other: Any?): Boolean { readAll(file); return inner == other }
        override fun hashCode(): Int { readAll(file); return inner.hashCode() }
        override fun toString(): String { readAll(file); return inner.toString() }
    }
}
