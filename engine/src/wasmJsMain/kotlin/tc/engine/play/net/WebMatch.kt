@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.play.net

import kotlinx.serialization.json.Json
import tc.engine.data.GameData
import tc.engine.roster.Roster
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/**
 * APP-117: a match against the AI in this browser, played by the engine in a Web Worker ([WorkerTransport]: [worker], [resources]). The match is kept in the
 * browser's storage after each answer, so that it can go on after the page was closed: [saved] is the one to offer, until it is over, left
 * ([RemoteSession.stop]) or another one begins. To go away without leaving it, just close the page.
 *
 * APP-249: with [keep] the browser's storage is left alone: [keep] is told of each record ([text]) and keeps it where it wants, for as long as it wants.
 */
class WebMatch(private val data: GameData, private val worker: String, private val resources: String, private val keep: (() -> Unit)? = null) {
    class Saved(val record: MatchRecord, val ticket: SeatTicket)

    /** [half]: as for [RemoteSession.join]. */
    fun play(setup: SoloSetup, name: String, roster: Roster, onError: (String) -> Unit, half: (String) -> String = { FairDice.secret() }, onStart: (RemoteSession) -> Unit) {
        forget(); text = null
        RemoteSession.join(data, line(setup, onError), name, roster, onError, half = half) { begin(it, onStart) }
    }
    /** What it returns gives up waiting for the match and ends its Worker. */
    fun resume(s: Saved, onError: (String) -> Unit, onStart: (RemoteSession) -> Unit): () -> Unit {
        text = null
        var line: Transport? = null; var begun = false
        val failed = { why: String -> if (!begun) line?.close(); onError(why) }
        val to = line(SoloSetup.of(s.record), failed)
        line = to
        RemoteSession.rejoin(data, to, s.ticket, failed) { begun = true; begin(it, onStart) }
        return { to.close(); forget() }
    }
    private fun line(setup: SoloSetup, onError: (String) -> Unit) =
        WorkerTransport(worker, resources, setup, { if (it == null) drop(RECORD) else { text = it; if (keep != null) keep.invoke() else store(RECORD, it) } }, onError)
    /** The last record the Worker has sent, also when the browser kept none and after the match has ended. */
    var text: String? = null
        private set
    private var papers = ""; private var known: String? = null
    /** APP-249: the id of the match played now ([SavedMatch.idOf]). Its record is read for it only once, and again when a Restart has given the match other papers. */
    val id: String? get() {
        val t = text ?: return null
        val p = t.substringAfter("\"papers\":").substringBefore("\"keys\":")
        if (p != papers) { papers = p; known = MatchRecord.decode(t, data)?.let { SavedMatch.idOf(it) } }
        return known
    }
    /** APP-211: the match played now, as far as its last answer; null before its first prompt. */
    fun current(s: RemoteSession): Saved? = text?.let { MatchRecord.decode(it, data) }?.let { Saved(it, s.ticket) }
    private fun begin(s: RemoteSession, onStart: (RemoteSession) -> Unit) {
        if (keep == null) store(TICKET, Json.encodeToString(SeatTicket.serializer(), s.ticket))
        s.onLeft = { forget() }
        onStart(s)
    }

    /** The match to go on with; null when there is none, or when it was saved by another version of the app or the rules. */
    fun saved(): Saved? {
        val r = stored(RECORD)?.let { MatchRecord.decode(it, data) } ?: return null
        val t = stored(TICKET)?.let { try { Json.decodeFromString(SeatTicket.serializer(), it) } catch (_: IllegalArgumentException) { null } } ?: return null
        return if (t.matchId == r.papers.matchId) Saved(r, t) else null
    }
    fun forget() { drop(RECORD); drop(TICKET) }

    private companion object { const val RECORD = "tc.match.record"; const val TICKET = "tc.match.ticket" }
}

// A browser may refuse its storage (a private window, a full disk): the match then goes on unsaved.
private fun store(key: String, text: String) { js("{ try { localStorage.setItem(key, text) } catch (e) { console.warn('the match was not saved: ' + e) } }") }
private fun stored(key: String): String? = js("{ try { return localStorage.getItem(key) } catch (e) { return null } }")
private fun drop(key: String) { js("{ try { localStorage.removeItem(key) } catch (e) {} }") }
