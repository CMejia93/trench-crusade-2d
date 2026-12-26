@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.play.net

import tc.engine.data.GameData
import tc.engine.i18n.Tr
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

/**
 * APP-241: does the page's [PageJob]s in one Web Worker, one after another. The Worker starts with the first job and ends when nothing waits and nobody holds it
 * ([hold]), as starting takes it a moment. [worker] and [resources]: as for [WorkerTransport].
 */
class WebDesk(private val worker: String, private val resources: String) {
    private class Ask(val job: String, var done: ((String?) -> Unit)?)
    private val waiting = ArrayDeque<Ask>()
    private var now: Ask? = null
    private var end: JsAny? = null
    /** The Worker has its data and takes jobs. */
    private var open = false
    private var holders = 0

    /** Keeps the Worker, once it has started, until what this returns is called. */
    fun hold(): () -> Unit {
        holders++
        var held = true
        return { if (held) { held = false; holders--; next() } }
    }

    /**
     * [done] gets the answer, or null when the Worker cannot give one. What this returns drops the job: it is not begun any more, and [done] is not called; one the
     * Worker is at runs to its end.
     */
    fun ask(job: PageJob, done: (String?) -> Unit): () -> Unit {
        val a = Ask(job.encode(), done)
        waiting += a; next()
        return { a.done = null; waiting.remove(a) }
    }

    private fun next() {
        if (now != null) return
        if (waiting.isEmpty()) { if (holders == 0) stop(); return }
        val e = end
        if (e == null) end = openDesk(worker, resources, ::said) { failed() }
        else if (open) now = waiting.removeFirst().also { sendJob(e, it.job) }
    }
    private fun said(kind: String, text: String) {
        when (kind) {
            "open" -> open = true
            "answer", "refused" -> { val a = now; now = null; a?.done?.invoke(text.takeIf { kind == "answer" }) }
            else -> return
        }
        next()
    }
    /** The job it was at has no answer; when it never came to work, none of them has. */
    private fun failed() {
        val lost = listOfNotNull(now) + if (open) emptyList() else waiting.toList()
        now = null; waiting.removeAll(lost); stop()
        lost.forEach { it.done?.invoke(null) }
        next()
    }
    private fun stop() { end?.let { endDesk(it) }; end = null; open = false }
}
internal const val DESK = "desk:"

/** The Worker's end: does each job as it comes, in between the turns of its event loop. */
internal fun serveDesk() {
    var data: GameData? = null
    onJob { text ->
        // a job that fails here is the page's to do
        val answer = runCatching { val job = PageJob.decode(text); Tr.lang = job.lang; job.run(data ?: GameData.loadBundled().also { data = it }) }
        post(if (answer.isSuccess) "answer" else "refused", answer.getOrElse { "$it" })
    }
    post("open", "")
}

private fun onJob(f: (String) -> Unit) { js("self.onmessage = e => f(e.data)") }
private fun sendJob(worker: JsAny, job: String) { js("worker.postMessage(job)") }
private fun openDesk(url: String, resources: String, on: (String, String) -> Unit, fail: () -> Unit): JsAny = js("""{
    const worker = new Worker(url, { type: 'module' });
    worker.onmessage = e => {
        if (e.data.t === 'ready') worker.postMessage({ box: null, resources: new URL(resources, location.href).href, setup: 'desk:' });
        else on(e.data.t, e.data.s); };
    worker.onerror = () => fail();
    return worker; }""")
private fun endDesk(worker: JsAny) { js("{ worker.onmessage = null; worker.onerror = null; worker.terminate(); }") }
