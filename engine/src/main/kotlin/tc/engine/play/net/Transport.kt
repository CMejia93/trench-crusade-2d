package tc.engine.play.net

/**
 * APP-106: a two-way line between a host and one client that carries whole messages, in order. Each side sets [onMessage] (and may replace it); what
 * arrives before one is set is kept for it. Both callbacks run on a thread of the transport's own, one at a time. [send] never blocks and is ignored once closed.
 */
interface Transport {
    var onMessage: ((ByteArray) -> Unit)?
    /** The line is gone, whichever side closed it. */
    var onClose: (() -> Unit)?
    /** APP-117: both ends are on this device: such a line never breaks and goes silent only while the other end thinks, so nobody listens for a sign of life. */
    val local: Boolean get() = false
    fun send(bytes: ByteArray)
    fun close()
}
