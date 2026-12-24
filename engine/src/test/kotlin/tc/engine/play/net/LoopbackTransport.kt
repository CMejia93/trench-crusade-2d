package tc.engine.play.net

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** APP-106: both ends of a line inside one process, for tests: each end hands over what arrives on a thread of its own, in order, as a socket does. */
class LoopbackTransport private constructor(override val local: Boolean) : Transport {
    private val inbox = LinkedBlockingQueue<ByteArray>()
    private lateinit var peer: LoopbackTransport
    @Volatile private var closed = false
    private val ready = Object()
    override var onMessage: ((ByteArray) -> Unit)? = null
        set(v) { synchronized(ready) { field = v; ready.notifyAll() } }
    @Volatile override var onClose: (() -> Unit)? = null
    /** What this end has sent: the number of messages, all their bytes and the longest one. */
    val sent = AtomicInteger(); val bytes = AtomicLong(); @Volatile var longest = 0; private set

    /** Reads each message this end sends (APP-172). */
    @Volatile var tap: ((ByteArray) -> Unit)? = null

    private val thread = Thread({
        while (true) {
            val b = inbox.take()
            if (b === END) { onClose?.invoke(); break }
            val to = synchronized(ready) { while (onMessage == null) ready.wait(); onMessage!! }
            to(b)
        }
    }, "loopback").apply { isDaemon = true }

    override fun send(bytes: ByteArray) {
        if (closed) return
        sent.incrementAndGet(); this.bytes.addAndGet(bytes.size.toLong()); longest = maxOf(longest, bytes.size)
        tap?.invoke(bytes)
        peer.inbox.put(bytes)
    }
    override fun close() { if (closed) return; closed = true; peer.closed = true; peer.inbox.put(END); inbox.put(END) }

    companion object {
        private val END = ByteArray(0)
        fun pair(local: Boolean = false): Pair<LoopbackTransport, LoopbackTransport> {
            val a = LoopbackTransport(local); val b = LoopbackTransport(local)
            a.peer = b; b.peer = a
            a.thread.start(); b.thread.start()
            return a to b
        }
    }
}
