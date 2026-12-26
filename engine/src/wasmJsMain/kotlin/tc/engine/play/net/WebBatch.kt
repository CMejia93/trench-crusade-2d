@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.play.net

import tc.engine.campaign.MatchReport
import tc.engine.campaign.RivalGame
import tc.engine.sim.BatchGame
import tc.engine.sim.BatchJob
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

/**
 * APP-118 part 3: plays a [BatchJob] in Web Workers, as many as the machine has cores to spare (at most [MOST]), each its share of the games. [worker] and
 * [resources]: as for [WorkerTransport]. [onProgress] hears how many games are over; [onDone] gets
 * them all, in no order, or [onFail] the reason; [close] ends the Workers and nothing is called any more.
 */
class WebBatch(worker: String, resources: String, job: BatchJob, onProgress: (Int) -> Unit, private val onFail: (String) -> Unit, private val onDone: (List<BatchGame>) -> Unit) {
    private val games = ArrayList<BatchGame>()
    private var closed = false
    private val ends: List<JsAny>

    init {
        val n = (cores() - 1).coerceIn(1, MOST).coerceAtMost(job.games)
        ends = List(n) { i ->
            openBatch(worker, resources, job.copy(worker = i, workers = n).encode(), { text ->
                if (!closed) {
                    games += BatchGame.decode(text)
                    if (games.size == job.games) { close(); onDone(games) } else onProgress(games.size)
                }
            }) { why -> if (!closed) { close(); onFail(why) } }
        }
    }

    fun close() { if (closed) return; closed = true; ends.forEach { endBatch(it) } }

    private companion object { const val MOST = 12 }
}

/** BUILD-1: plays [game] in a Web Worker of its own, as [WebBatch] does its games. */
class WebRivals(worker: String, resources: String, game: RivalGame, private val onFail: (String) -> Unit, private val onDone: (List<MatchReport>) -> Unit) {
    private var closed = false
    private val end: JsAny = openBatch(worker, resources, RIVALS + game.encode(), { if (!closed) { close(); onDone(RivalGame.reports(it)) } }) { if (!closed) { close(); onFail(it) } }
    fun close() { if (closed) return; closed = true; endBatch(end) }
}
internal const val RIVALS = "rivals:"

private fun cores(): Int = js("navigator.hardwareConcurrency || 2")
private fun openBatch(url: String, resources: String, setup: String, onGame: (String) -> Unit, fail: (String) -> Unit): JsAny = js("""{
    const worker = new Worker(url, { type: 'module' });
    worker.onmessage = e => {
        if (e.data.t === 'ready') worker.postMessage({ box: null, resources: new URL(resources, location.href).href, setup });
        else if (e.data.t === 'game') onGame(e.data.s); };
    worker.onerror = e => fail(e.message || 'the worker could not start');
    return worker; }""")
private fun endBatch(worker: JsAny) { js("{ worker.onmessage = null; worker.onerror = null; worker.terminate(); }") }
