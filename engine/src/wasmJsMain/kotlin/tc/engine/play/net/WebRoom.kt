@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.play.net

import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.platform.Inbox
import tc.engine.platform.SharedInbox
import tc.engine.platform.nanoTime
import tc.engine.play.InteractiveSession
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

/*
 * APP-109: a match over the network whose host is a web page. The engine and the [RoomHost] run in a Web Worker, as for a match against the AI
 * (WorkerTransport.kt); the page has the socket to the other player and passes the frames on. To the Worker, by the first letter: "l" a frame of the page's own
 * seat, "g<n> " one of the other player's from their line number n, "a<n>" that line is open, "x<n>" it is gone, "n" the next match, "o" the seal of a rematch, "c" claim the win,
 * "q" leave. From it: "line" a frame for the page's own seat, "guest" "<n> " and one for the other player, "save", "state" (away and claimable, "10"), "rematch" the other player's half of the seed,
 * "over" the match has ended and all has been sent.
 */
internal const val ROOM = "room "
internal const val CHECK = "check "

/** The page's end. [worker], [resources]: as for [WorkerTransport]. Everything is called on the page's thread; [close] ends the Worker and its match at once. */
class WebRoom(private val data: GameData, worker: String, resources: String, game: RoomGame, first: Transport?, private val events: Events) {
    interface Events : RoomHost.Events {
        /** The match, seen from the host's seat: at the start, and again for each [next]. */
        fun shown(s: RemoteSession)
        /** The match has ended, and what is left to say to the other player is on its way. */
        fun over()
        /** The Worker or the browser cannot go on. */
        fun failed(why: String)
    }
    var away = false; private set
    var claimable = false; private set
    private var closed = false
    private var line: Transport? = null
    private var number = 0

    private val own = object : Transport {
        override val local get() = true
        override var onMessage: ((ByteArray) -> Unit)? = null
        override var onClose: (() -> Unit)? = null
        override fun send(bytes: ByteArray) = say("l" + bytes.decodeToString())
        override fun close() {}
    }
    private val end: JsAny? = if (!isolated()) null else openWorker(worker, resources, ROOM + game.encode(), BOX_BYTES, ::received, ::failed)

    init {
        if (end == null) failed("the page is not cross-origin isolated")
        else { if (first != null) follow(first); sit(game) }
    }

    private fun say(s: String) { if (!closed && end != null) sendToWorker(end, s) }
    private fun failed(why: String) { if (closed) return; close(); events.failed(why) }
    private fun received(kind: String, text: String) {
        if (closed) return
        when (kind) {
            "line" -> own.onMessage?.invoke(text.encodeToByteArray())
            "guest" -> { val i = text.indexOf(' '); if (text.substring(0, i).toInt() == number) line?.send(text.substring(i + 1).encodeToByteArray()) }
            "save" -> events.saved(text)
            "state" -> { away = text[0] == '1'; claimable = text[1] == '1'; events.changed() }
            "rematch" -> events.rematch(text)
            "over" -> events.over()
        }
    }
    /** Passes on what comes over [t]. */
    private fun follow(t: Transport) {
        val n = number; line = t
        t.onClose = { say("x$n") }
        t.onMessage = { say("g$n " + it.decodeToString()) }
    }
    private fun sit(g: RoomGame) {
        val r = requireNotNull(MatchRecord.decode(g.record, data))
        RemoteSession.rejoin(data, own, RoomHost.ticket(r.papers, r.papers.names[r.humanSide], NOBODY), { failed(it) }) { events.shown(it) }
    }

    /** The other player's new line. */
    fun attach(t: Transport) { line?.let { it.onMessage = null; it.onClose = null }; number++; say("a$number"); follow(t) }
    fun next(g: RoomGame) { say("n" + g.encode()); sit(g) }
    fun offerRematch(commitment: String) = say("o$commitment")
    fun claim() = say("c")
    fun leave() = say("q")
    fun close() { if (closed) return; closed = true; if (end != null) endWorker(end) }

    private companion object { /** The host proves no dice to itself, so its ticket needs no list. */ val NOBODY = tc.engine.roster.Roster("", emptyMap()) }
}

/** The Worker's end: serves the matches of one room until the page ends the Worker. */
internal fun runRoom(box: JsAny, first: RoomGame) {
    Tr.lang = first.lang
    val data = GameData.loadBundled()
    /** A line whose other end is on the page; what comes before anyone listens is kept. */
    class Line(override val local: Boolean, val out: (String) -> Unit) : Transport {
        private val waiting = ArrayDeque<ByteArray>()
        override var onMessage: ((ByteArray) -> Unit)? = null
            set(v) { field = v; while (field != null && waiting.isNotEmpty()) field?.invoke(waiting.removeFirst()) }
        override var onClose: (() -> Unit)? = null
        fun arrived(s: String) { val b = s.encodeToByteArray(); onMessage?.invoke(b) ?: waiting.addLast(b) }
        override fun send(bytes: ByteArray) = out(bytes.decodeToString())
        override fun close() {}
    }
    fun guestLine(n: Int) = Line(false) { post("guest", "$n $it") }
    val own = Line(true) { post("line", it) }
    var number = 0
    var guest = guestLine(0)
    var next: InteractiveSession? = null
    var told = "00"
    lateinit var host: RoomHost
    fun state() { val s = (if (host.away) "1" else "0") + (if (host.claimable) "1" else "0"); if (s != told) { told = s; post("state", s) } }
    host = RoomHost(data, own, object : RoomHost.Events {
        override fun saved(record: String) = post("save", record)
        override fun changed() = state()
        override fun rematch(nonce: String) = post("rematch", nonce)
    }) { next = it }
    val inbox = SharedInbox(box) { m ->
        post("read", "")
        val rest = m.substring(1)
        when (m[0]) {
            'l' -> own.arrived(rest)
            'g' -> { val i = rest.indexOf(' '); if (rest.substring(0, i).toInt() == number) guest.arrived(rest.substring(i + 1)) }
            'a' -> { number = rest.toInt(); guest = guestLine(number); host.attach(guest) }
            'x' -> if (rest.toInt() == number) guest.onClose?.invoke()
            'n' -> { val g = RoomGame.decode(rest); Tr.lang = g.lang; host.next(g); state() }
            'o' -> host.offerRematch(rest)
            'c' -> host.claim()
            'q' -> host.leave()
        }
    }
    // The page's own timers slow down when nobody looks at it, so the Worker counts the seconds itself, between the messages.
    var due = nanoTime() + SECOND
    Inbox.current = Inbox { ms ->
        val left = (due - nanoTime()).coerceAtLeast(0) / 1_000_000 + 1
        val came = inbox.await(if (ms < 0) left else minOf(ms, left))
        val ticked = nanoTime() >= due
        if (ticked) { due = nanoTime() + SECOND; host.tick(); state() }
        came || ticked || ms < 0
    }
    host.play(first, if (first.join != null) guest else null)
    while (true) { val g = next; if (g == null) Inbox.current!!.await(-1) else { next = null; g.start(); post("over", "") } }
}
private const val SECOND = 1_000_000_000L

/** Plays [record] again in a Worker of its own ([MatchRecord.outcome]) and gives what came out, null when it cannot be told ([RemoteSession.checkDice]). */
fun checkInWorker(worker: String, resources: String, record: MatchRecord, done: (String?) -> Unit) {
    var end: JsAny? = null
    end = openChecker(worker, resources, CHECK + record.encode()) { s -> end?.let { endChecker(it) }; done(s.ifEmpty { null }) }
}
internal fun checkHere(record: String) {
    val data = GameData.loadBundled()
    post("checked", MatchRecord.decode(record, data)?.outcome(data) ?: "")
}
private fun openChecker(url: String, resources: String, setup: String, on: (String) -> Unit): JsAny = js("""{
    const worker = new Worker(url, { type: 'module' });
    worker.onmessage = e => {
        if (e.data.t === 'ready') worker.postMessage({ box: null, resources: new URL(resources, location.href).href, setup });
        else if (e.data.t === 'checked') on(e.data.s); };
    worker.onerror = () => on('');
    return worker; }""")
private fun endChecker(worker: JsAny) { js("{ worker.onmessage = null; worker.onerror = null; worker.terminate(); }") }
