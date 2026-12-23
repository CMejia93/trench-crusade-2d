package tc.app

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.concurrent.Volatile
import tc.engine.platform.synchronized
import tc.engine.play.net.Transport

/*
 * APP-108 (docs/plans/2026-12-18-app-105-hosted-network-match.md): the line to the other player through the relay (relay/README.md). Only the socket itself
 * belongs to a platform ([Relay]).
 */

/** What a WebSocket tells, one call at a time and in order, on a thread of its own. [closed] comes once, also when it never opened. */
internal interface SocketEvents {
    /** The socket these are about, before anything else. */
    fun opened(socket: Socket)
    fun text(words: String)
    fun bytes(frame: ByteArray)
    fun closed()
}
internal interface Socket {
    /** Never blocks; ignored once closed. */
    fun send(frame: ByteArray)
    /** What was sent before still goes out. */
    fun close()
}

/** The relay as this platform reaches it ([Device.relay]). */
internal interface Relay {
    /** Asks for a new room; [done] gets its code, or null when the relay cannot be reached, on any thread. */
    fun newRoom(done: (String?) -> Unit)
    /** A WebSocket on [path] ("/room/ABC234"). */
    fun open(path: String, events: SocketEvents): Socket
    /** Waits [ms]; a web page's own timers slow down while nobody looks at it, and the line must not fall silent then. */
    suspend fun pause(ms: Long) = delay(ms)
    /** The rows of a QR code that holds [text], dark squares true; null where none can be made. */
    fun qr(text: String): List<BooleanArray>? = null
    /** What opens the camera to read a QR code and gives its text; null where there is none. */
    @Composable fun rememberScanner(onText: (String) -> Unit): (() -> Unit)? = null
}

/** A room's code: 6 characters without 0, O, 1 and I (relay/src/index.ts). */
internal object RoomCode {
    const val LENGTH = 6
    private const val LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val WHOLE = Regex("(?<![\\p{L}\\d])[$LETTERS]{$LENGTH}(?![\\p{L}\\d])")
    /** What was typed or scanned, as far as it can be a code; from a pasted message, the last word that is one. */
    fun of(text: String): String = text.uppercase().let { t -> WHOLE.findAll(t).lastOrNull()?.value ?: t.filter { it in LETTERS }.take(LENGTH) }
}

/** One WebSocket to the other player, as the engine's [Transport]. It also calls [onClose] when only the other player has gone: nobody hears what is sent then. */
internal class RelayLine : Transport {
    @Volatile var socket: Socket? = null
    private val lock = Any()
    private val inbox = ArrayDeque<ByteArray>()
    private var handing = false
    override var onMessage: ((ByteArray) -> Unit)? = null
        set(v) { synchronized(lock) { field = v }; hand() }
    override var onClose: (() -> Unit)? = null
    override fun send(bytes: ByteArray) { socket?.send(bytes) }
    override fun close() { socket?.close() }

    fun take(frame: ByteArray) { synchronized(lock) { inbox.addLast(frame) }; hand() }
    /** Hands over what has arrived, one at a time, to whoever listens when its turn comes. */
    private fun hand() {
        while (true) {
            val (to, frame) = synchronized(lock) {
                val to = onMessage
                if (handing || to == null || inbox.isEmpty()) return
                handing = true
                to to inbox.removeFirst()
            }
            try { to(frame) } finally { synchronized(lock) { handing = false } }
        }
    }
}

/**
 * This player's seat in room [code]: from [start] it opens the line and, when it breaks, opens it again until [close]. [token] takes the seat back; the relay gives it with the
 * first line. The callbacks come on the socket's thread, in order.
 */
internal class RelayLink(
    private val relay: Relay, val code: String, @Volatile var token: String?, private val scope: CoroutineScope, private val events: Events, private val waits: List<Long> = WAITS,
) {
    interface Events {
        /** A new line is open ([peer]: the other player is there); the one before it is gone. */
        fun line(line: RelayLine, peer: Boolean)
        /** The other player has come or gone. */
        fun peer(line: RelayLine, here: Boolean)
        /** The line is gone; another is on its way. */
        fun down()
        /** The relay does not let this player in ("no_room", "full", "bad_token"); the link has ended. */
        fun refused(reason: String)
    }
    private val lock = Any()
    private var current: RelayLine? = null
    private var closed = false
    private var tries = 0

    fun start() = open()

    private fun open() {
        val line = RelayLine()
        var greeted = false
        fun live() = synchronized(lock) { !closed && current === line }
        val listener = object : SocketEvents {
            override fun opened(socket: Socket) { line.socket = socket }
            override fun text(words: String) {
                if (!live()) return
                val o = runCatching { Json.parseToJsonElement(words).jsonObject }.getOrNull() ?: return
                fun word(k: String) = o[k]?.jsonPrimitive?.content
                when (word("type")) {
                    "seat" -> token = word("token")
                    "peer" -> {
                        val here = word("here") == "true"
                        if (!greeted) { greeted = true; synchronized(lock) { tries = 0 }; events.line(line, here) }
                        else { if (!here) line.onClose?.invoke(); events.peer(line, here) }
                    }
                    "refused" -> { synchronized(lock) { closed = true }; line.close(); events.refused(word("reason").orEmpty()) }
                }
            }
            override fun bytes(frame: ByteArray) { if (live()) line.take(frame) }
            override fun closed() {
                if (!live()) return
                line.onClose?.invoke()
                events.down()
                val wait = synchronized(lock) { waits[minOf(tries++, waits.size - 1)] }
                scope.launch { relay.pause(wait); if (live()) open() }
            }
        }
        synchronized(lock) { if (closed) return; current = line }
        line.socket = relay.open("/room/$code" + (token?.let { "?token=$it" } ?: ""), listener)
        if (synchronized(lock) { closed }) line.close()
    }

    /** Leaves the room; what was sent before still goes out. */
    fun close() { synchronized(lock) { closed = true; current }?.close() }

    companion object {
        /** How long to wait before each new try, in ms; the last one again and again. */
        val WAITS = listOf(500L, 1_000L, 2_000L, 5_000L, 10_000L)
    }
}
