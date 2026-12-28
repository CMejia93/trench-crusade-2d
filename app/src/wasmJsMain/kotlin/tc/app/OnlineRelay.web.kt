@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import kotlinx.browser.window
import kotlinx.coroutines.suspendCancellableCoroutine
import tc.engine.i18n.Tr
import tc.engine.play.net.ClientFrame
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.RoomGame
import tc.engine.play.net.Transport
import tc.engine.play.net.WebRoom
import kotlin.coroutines.resume

// APP-109: Play online on the web page: the relay over the browser's own WebSocket, and the matches it hosts in a Worker.

private fun askRoom(url: String, done: (String?) -> Unit) { js("""{
    fetch(url, { method: 'POST' }).then(r => r.ok ? r.json() : null).then(a => done(a && a.code ? a.code : null), () => done(null));
}""") }

private fun askList(url: String, done: (String?) -> Unit) { js("""{
    fetch(url).then(r => r.ok ? r.text() : null).then(done, () => done(null));
}""") }

/** A frame is JSON, so it crosses into Kotlin as one string rather than byte by byte. */
private fun openSocket(url: String, opened: (JsAny) -> Unit, words: (String) -> Unit, frame: (String) -> Unit, closed: () -> Unit): JsAny = js("""{
    const ws = new WebSocket(url); ws.binaryType = 'arraybuffer';
    ws.onopen = () => opened(ws);
    ws.onmessage = e => typeof e.data === 'string' ? words(e.data) : frame(new TextDecoder().decode(e.data));
    ws.onclose = () => closed();
    return ws;
}""")
private fun sendOn(ws: JsAny, frame: String) { js("""{
    if (ws.readyState === 1) ws.send(new TextEncoder().encode(frame));
}""") }
private fun sayOn(ws: JsAny, words: String) { js("{ if (ws.readyState === 1) ws.send(words); }") }
private fun closeSocket(ws: JsAny) { js("ws.close(1000)") }

/** Calls [then] after [ms], counted in a Worker: the page's own timers go down to one a minute while it is hidden. */
private fun afterwards(ms: Int, then: () -> Unit) { js("""{
    const clock = globalThis.tcClock ??= (() => {
        const w = new Worker(URL.createObjectURL(new Blob(['onmessage = e => setTimeout(() => postMessage(e.data.id), e.data.ms)'], { type: 'text/javascript' })));
        const waiting = new Map(); let last = 0;
        w.onmessage = e => { const f = waiting.get(e.data); waiting.delete(e.data); f(); };
        return (ms, f) => { waiting.set(++last, f); w.postMessage({ id: last, ms }); };
    })();
    clock(ms, then);
}""") }

/** The relay at [url] ("https://.."), written with the site (`relayUrl` in gradle.properties). */
internal class WebRelay(private val url: String) : Relay {
    override fun newRoom(done: (String?) -> Unit) = askRoom("$url/room", done)
    override fun openRooms(done: (List<OpenRoom>?) -> Unit) = askList("$url/open") { done(OpenRoom.read(it)) }
    override fun open(path: String, events: SocketEvents): Socket =
        PageSocket(openSocket("ws" + url.removePrefix("http") + path, { events.opened(PageSocket(it)) }, { events.text(it) }, { events.bytes(it.encodeToByteArray()) }, { events.closed() }))
    override suspend fun pause(ms: Long) = suspendCancellableCoroutine { c -> afterwards(ms.toInt()) { if (c.isActive) c.resume(Unit) } }

    private class PageSocket(private val ws: JsAny) : Socket {
        override fun send(frame: ByteArray) = sendOn(ws, frame.decodeToString())
        override fun say(words: String) = sayOn(ws, words)
        override fun close() = closeSocket(ws)
    }
}

/** The host's matches in a Web Worker ([WebRoom]). */
internal class WorkerTable(private val events: HostTable.Events) : HostTable, WebRoom.Events {
    private var room: WebRoom? = null
    private var ended = false
    private var left: (() -> Unit)? = null

    override val away: Boolean get() = room?.away == true
    override val claimable: Boolean get() = room?.claimable == true

    private fun game(r: MatchRecord, join: ClientFrame.Join? = null) = RoomGame(r.encode(), join, Tr.lang, Settings.pace, Settings.endPauseMs, Settings.diceAnimation, Settings.leadMs)
    override fun begin(r: MatchRecord, line: Transport, join: ClientFrame.Join) { room = WebRoom(Holder.data, WORKER, RESOURCES, game(r, join), line, this) }
    override fun load(r: MatchRecord) { room = WebRoom(Holder.data, WORKER, RESOURCES, game(r), null, this) }
    override fun attach(line: Transport) { room?.attach(line) }
    override fun offerRematch(commitment: String) { room?.offerRematch(commitment) }
    override fun next(r: MatchRecord) { ended = false; room?.next(game(r)) }
    override fun tick() {}   // the Worker counts for itself
    override fun claim() { room?.claim() }
    override fun leave(done: () -> Unit) {
        val end = { left = null; done(); stop() }
        if (room == null || ended) { end(); return }
        left = end
        room?.leave()
        window.setTimeout({ left?.invoke(); null }, 3_000)   // a match still loading is not waited for
    }
    override fun stop() { room?.close() }

    override fun shown(s: RemoteSession) { Settings.applyPrompts(s); events.shown(s) }
    override fun saved(record: String) = events.saved(record)
    override fun changed() = events.changed()
    override fun rematch(nonce: String) = events.rematch(nonce)
    override fun over() { ended = true; left?.invoke() }
    override fun failed(why: String) { ended = true; events.failed(why); left?.invoke() }
}
