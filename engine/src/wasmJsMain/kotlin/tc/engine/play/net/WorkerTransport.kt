@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.play.net

import tc.engine.campaign.RivalGame
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.platform.Inbox
import tc.engine.platform.SharedInbox
import tc.engine.platform.resourceReader
import tc.engine.play.InteractiveSession
import tc.engine.sim.BatchJob
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

/*
 * APP-117: the two ends of the line between a page and the engine in its Web Worker. To the Worker: the shared buffer SharedInbox reads, since a Worker that
 * plays a game never gets to its event loop. From it: postMessage, each an object {t, s}: t is "ready" (its code runs, it waits for the buffer), "read" (it has
 * taken a message, the next may be written), "line" (a message of the protocol) or "save" (the match as a record, empty when it is over).
 */

/**
 * The page's end. [worker]: the address of the Worker's script ([runWorkerHost]); [resources]: where the files of `engine/src/main/resources` are;
 * [onSave] gets what the host saves; [onFail] says that the Worker or the browser cannot go on. The page must be cross-origin isolated (headers
 * COOP `same-origin` and COEP `require-corp`). [close] ends the Worker and its match at once.
 */
class WorkerTransport(worker: String, resources: String, setup: SoloSetup, private val onSave: (String?) -> Unit, private val onFail: (String) -> Unit) : Transport {
    override val local get() = true
    private var closed = false
    private val waiting = ArrayDeque<ByteArray>()
    override var onMessage: ((ByteArray) -> Unit)? = null
        set(v) { field = v; while (field != null && waiting.isNotEmpty()) field?.invoke(waiting.removeFirst()) }
    override var onClose: (() -> Unit)? = null
    private val end: JsAny? = if (!isolated()) null else openWorker(worker, resources, setup.encode(), BOX_BYTES, ::received, ::failed)

    init { if (end == null) failed("the page is not cross-origin isolated") }

    private fun received(kind: String, text: String) {
        if (closed) return
        if (kind == "save") { onSave(text.ifEmpty { null }); return }
        val to = onMessage; val b = text.encodeToByteArray()
        if (to != null) to(b) else waiting.addLast(b)
    }
    private fun failed(why: String) { if (closed) return; close(); onFail(why) }
    override fun send(bytes: ByteArray) { if (!closed && end != null) sendToWorker(end, bytes.decodeToString()) }
    override fun close() { if (closed) return; closed = true; if (end != null) endWorker(end); onClose?.invoke() }

}
/** Room for the longest message to the host: a [ClientFrame.Join] with its warband, a few KB; a [RoomGame], some more. */
internal const val BOX_BYTES = 1 shl 20

internal fun isolated(): Boolean = js("globalThis.crossOriginIsolated === true")
internal fun openWorker(url: String, resources: String, setup: String, bytes: Int, on: (String, String) -> Unit, fail: (String) -> Unit): JsAny = js("""{
    const box = new SharedArrayBuffer(bytes), head = new Int32Array(box, 0, 3), room = new Uint8Array(box, 12), queue = [];
    const worker = new Worker(url, { type: 'module' });
    const next = () => {
        if (!queue.length || Atomics.load(head, 0) !== Atomics.load(head, 1)) return;
        const m = queue.shift(); room.set(m); head[2] = m.length; Atomics.add(head, 0, 1); Atomics.notify(head, 0); };
    worker.onmessage = e => {
        const t = e.data.t;
        if (t === 'ready') worker.postMessage({ box, resources: new URL(resources, location.href).href, setup });
        else if (t === 'read') next();
        else on(t, e.data.s); };
    worker.onerror = e => fail(e.message || 'the worker could not start');
    return { worker, send: s => {
        const m = new TextEncoder().encode(s);
        if (m.length > room.length) return fail('a message of ' + m.length + ' bytes');
        queue.push(m); next(); } }; }""")
internal fun sendToWorker(end: JsAny, s: String) { js("end.send(s)") }
internal fun endWorker(end: JsAny) { js("{ end.worker.onmessage = null; end.worker.onerror = null; end.worker.terminate(); }") }

/** The Worker's end: what it gets comes in with [arrived], while the game waits or between two games. */
private class HostEnd : Transport {
    override val local get() = true
    override var onMessage: ((ByteArray) -> Unit)? = null
    override var onClose: (() -> Unit)? = null
    fun arrived(s: String) { onMessage?.invoke(s.encodeToByteArray()) }
    override fun send(bytes: ByteArray) = post("line", bytes.decodeToString())
    override fun close() {}
}
internal fun post(t: String, s: String) { js("self.postMessage({ t, s })") }

/**
 * Calls [f] once with what the page sent: the shared buffer, the address of the data files and the set-up; and with the data files, all fetched at once (APP-232):
 * those that `index.json` names, by name, without any that could not be had (with no list, none). [f] never comes back, so it starts from a timer: an error
 * inside it reaches the page's `worker.onerror`, which it would not from a promise.
 */
private fun onStart(f: (JsAny?, String, String, JsAny) -> Unit) { js("""{
    const text = async url => { const r = await fetch(url); if (!r.ok) throw new Error(url); return r.text(); };
    self.onmessage = async e => {
        self.onmessage = null;
        const { box, resources, setup } = e.data, files = new Map();
        try {
            const names = JSON.parse(await text(resources + 'index.json'));
            await Promise.all(names.map(async n => { try { files.set(n, await text(resources + n)); } catch { } }));
        } catch { }
        setTimeout(() => f(box, resources, setup, files), 0); }; }""") }
private fun fetched(files: JsAny, name: String): String? = js("files.get(name) ?? null")

/**
 * What the Worker's script runs (src/workerhost): waits for the page's [SoloSetup] (or the match of a [WebRoom]; or, with no shared buffer, a [BatchJob] to play: [WebBatch], or dice to check: [checkInWorker], or the page's odd jobs: [WebDesk]), then plays and serves its match until the page ends the Worker. It never
 * comes back to the event loop; everything the page sends is read by [SharedInbox], mostly from inside the rules, where the game waits for an answer.
 */
fun runWorkerHost() {
    onStart { box, resources, setup, files ->
        resourceReader = { val name = it.removePrefix("/"); fetched(files, name) ?: readText(resources + name) }
        if (box == null) {
            if (setup.startsWith(RIVALS)) { post("game", RivalGame.encode(RivalGame.decode(setup.substring(RIVALS.length)).also { Tr.lang = it.lang }.play(GameData.loadBundled()))); return@onStart }
            if (setup == DESK) { serveDesk(); return@onStart }
            if (setup.startsWith(CHECK)) { checkHere(setup.substring(CHECK.length)); return@onStart }
            val job = BatchJob.decode(setup)
            Tr.lang = job.lang
            job.play(GameData.loadBundled()) { post("game", it.encode()) }
            return@onStart
        }
        if (setup.startsWith(ROOM)) { runRoom(box, RoomGame.decode(setup.substring(ROOM.length))); return@onStart }
        val s = SoloSetup.decode(setup)
        Tr.lang = s.lang
        val data = GameData.loadBundled()
        val line = HostEnd()
        val inbox = SharedInbox(box) { post("read", ""); line.arrived(it) }
        Inbox.current = inbox
        var next: InteractiveSession? = null
        SoloHost(data, line, s, save = { post("save", it ?: "") }) { next = it }
        while (true) { val g = next; if (g == null) inbox.await(-1) else { next = null; g.start() } }
    }
    post("ready", "")
}

/** The text at [url], or null when there is none. It holds its thread until the text is here: the Worker uses it only for a data file that it could not fetch beforehand. */
fun readText(url: String): String? = js("""{
    const r = new XMLHttpRequest(); r.open('GET', url, false); r.overrideMimeType('text/plain; charset=utf-8'); r.send();
    return r.status === 200 ? r.responseText : null; }""")
