package tc.engine.play.net

import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.play.InteractiveSession
import tc.engine.play.RollLook
import tc.engine.play.Prompt
import tc.engine.play.Query
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.sim.Board
import tc.engine.sim.Warband
import tc.engine.platform.nanoTime
import tc.engine.platform.synchronized
import kotlin.concurrent.Volatile

/**
 * APP-106: waits on [transport] for a client. It answers a [ClientFrame.Hi] with the [commitment] to the host's secret (APP-107) and calls [onJoin] with each
 * [ClientFrame.Join] and its warband, when its protocol and rules are this app's and [Rosters.validate] finds no error in its list (again when a player whose
 * line broke before the match joins anew: the last one counts). Anything else is refused in words. The host then makes the session and a [HostSeat] on the same transport.
 * APP-108: [check] may refuse a list for a reason of this match (in the joiner's language); [lobby] is sent to a client whose list is taken.
 */
class JoinDesk(
    private val data: GameData, private val transport: Transport, private val commitment: String, private val lobby: HostFrame.Lobby? = null, private val check: (Roster) -> String? = { null },
    private val onJoin: (ClientFrame.Join, Warband) -> Unit,
) {
    private val wire = Wire { null }
    init { transport.onMessage = { read(it) } }

    private fun read(b: ByteArray) {
        when (val f = wire.client(b)) {
            is ClientFrame.Hi -> {
                val bad = otherApp(data, f.version, f.rules, f.lang)
                send(if (bad != null) HostFrame.Error(bad, fatal = true) else HostFrame.Offer(PROTOCOL, data.rulesVersion, commitment))
            }
            is ClientFrame.Join -> {
                val bad = otherApp(data, f.version, f.rules, f.lang) ?: Tr.readAs(f.lang) {
                    runCatching { Rosters.validate(data, f.roster).firstOrNull { it.severity == Severity.ERROR }?.text ?: check(f.roster) }.getOrElse { Tr.t("net.unreadable_list") }
                        ?.let { Tr.t("net.list_refused", "problem" to it) }
                }
                if (bad != null) send(HostFrame.Error(bad, fatal = true)) else { lobby?.let { send(it) }; onJoin(f, Rosters.warband(data, f.roster, f.name.take(40))) }
            }
            else -> {}
        }
    }
    private fun send(f: HostFrame) = transport.send(wire.encode(HostMessage(0, f)))
}

/** Why a client with this protocol [version] and these [rules] cannot play here, in words; null when it can. */
private fun otherApp(data: GameData, version: Int, rules: String, lang: Lang): String? = Tr.readAs(lang) {
    if (version != PROTOCOL) Tr.t("net.other_version") else if (rules != data.rulesVersion) Tr.t("net.other_rules", "host" to data.rulesVersion, "guest" to rules) else null
}

/**
 * APP-106: serves [seat] of [session] to the client at the other end of a line: sends what that seat sees (its views, prompts, animations and notes) and
 * gives the session its answers. The session stays the only judge of an answer; one for a prompt that has closed is dropped.
 *
 * APP-107: the client may go [away] and come back, on the same line (a relay) or on one given to [attach]. The match waits at that seat's next choice, and
 * whoever comes back with the seat's key gets the table and the open prompt as they are, not the animations it missed. [tick] must be called about once a second.
 *
 * [join]: the client's, for its language; make the seat before the session starts or while it waits at a prompt. Null for a match that goes on from a
 * [MatchRecord]: the seat's player is away until they come back. [here] without it: the player of another seat of this line, whose session this one follows ([SoloHost]).
 */
class HostSeat(
    val session: InteractiveSession, override val seat: Int, transport: Transport, val papers: MatchPapers, join: ClientFrame.Join? = null,
    private val here: Boolean = join != null,
    /** APP-108: the match before this one on the line ([rematch]): a client that has not heard of this one yet comes back with that one's key. */
    private val before: MatchPapers? = null,
    private val clock: () -> Long = { nanoTime() / 1_000_000 },
) : InteractiveSession.Watcher {
    val name: String get() = papers.names[seat]
    /** The client left the match and so lost it; called once, on the transport's thread. */
    @Volatile var onLeft: (() -> Unit)? = null
    /** The client is away (its line closed or went silent), and back; on the thread that noticed. */
    @Volatile var onAway: (() -> Unit)? = null
    @Volatile var onBack: (() -> Unit)? = null
    /** APP-117: the player asks for an Undo or a new start of a match against the AI; null: not offered. On the transport's thread. */
    @Volatile var onUndo: (() -> Unit)? = null
    @Volatile var onRestart: (() -> Unit)? = null
    /** APP-108: the client wants the same match again, once this one is over: with the empty text it offers one, else it has agreed to [offerRematch], and this is its half of the new seed. On the transport's thread. */
    @Volatile var onRematch: ((nonce: String) -> Unit)? = null
    /** The seal of the new match's secret, once the host has offered one. */
    private var offered: String? = null
    private val solo: Boolean get() = session.seats.size == 1
    /** The last message the client says has arrived. */
    @Volatile var acked = 0; private set
    /** How long a player may be away before [claim] is offered. */
    @Volatile var claimMs = CLAIM_MS

    private val wire = Wire { id -> session.state.models.firstOrNull { it.id == id } }
    private val lock = Any()
    private var line = transport
    private var seq = 0
    private var sentBoard: Board? = null
    private var sentLog = 0; private var sentHistory = 0; private var sentRoll = 0
    /** The next view is the first one after the client was away: check what it holds. */
    private var catchUp = false
    private var gone = false
    private var sentAt = clock()
    @Volatile private var heardAt = clock()
    @Volatile private var awaySince: Long? = null
    /** Who is on [line] has shown the seat's key (or has just joined). */
    private var known = here

    val away: Boolean get() = awaySince != null

    init {
        synchronized(lock) {
            if (here) {
                if (join != null) session.options(seat).lang = join.lang
                greet()
                session.watch(this)
                if (session.prompt !== Prompt.Starting) asked()
            } else { awaySince = clock(); raw(HostFrame.Back(papers.matchId)) }
        }
        listen(transport)
    }

    private fun listen(t: Transport) {
        t.onClose = { if (synchronized(lock) { line === t }) lost() }
        t.onMessage = { b -> if (synchronized(lock) { line === t }) wire.client(b)?.let { read(it) } }
    }
    /** The host's own line was lost: goes on over [transport], on which the client says it is back. */
    fun attach(transport: Transport) {
        synchronized(lock) {
            if (gone) return
            line.onClose = null; line.close()
            line = transport; known = false
        }
        lost()
        synchronized(lock) { raw(HostFrame.Back(papers.matchId)) }
        listen(transport)
    }

    /** Sends [f] whoever is on the line. */
    private fun raw(f: HostFrame) { sentAt = clock(); line.send(wire.encode(HostMessage(++seq, f))) }
    private fun send(f: HostFrame) { synchronized(lock) { if (!gone && awaySince == null) raw(f) } }

    private fun greet() {
        val b = session.startBoard
        send(HostFrame.Hello(PROTOCOL, session.data.rulesVersion, papers.matchId, seat, session.seats, session.warbands, ScenarioDto(session.scenario), BoardDto.of(b), session.state.leftSide, papers.keys.getValue(seat)))
        sentBoard = b
    }

    private fun sendView() {
        val v = session.viewFor(seat)
        val logTo = v.logFrom + v.log.size
        var lastRoll = v.rolls.lastOrNull { !it.open }?.id ?: 0
        var restart = false
        if (catchUp) {
            catchUp = false
            // the client holds more than has happened: the host's last answers were not saved
            if (sentLog > logTo || sentHistory > v.history.size || sentRoll > lastRoll) { restart = true; sentLog = 0; sentHistory = 0; sentRoll = 0 }
        }
        lastRoll = maxOf(lastRoll, sentRoll)
        val log = v.log.drop(maxOf(0, sentLog - v.logFrom))
        var history = v.history.drop(sentHistory)
        var rolls = if (lastRoll > sentRoll) session.rollHistory(seat, after = sentRoll).filter { !it.open && it.id <= lastRoll } else emptyList()
        sentLog = maxOf(sentLog, logTo); sentHistory = maxOf(sentHistory, v.history.size); sentRoll = lastRoll
        // much was missed: in pieces, so that no message is too long for the relay
        while (history.size > PIECE || rolls.size > PIECE) {
            send(HostFrame.Past(News(emptyList(), history.take(PIECE), rolls.take(PIECE), historyTo = sentHistory - maxOf(0, history.size - PIECE), restart = restart)))
            history = history.drop(PIECE); rolls = rolls.drop(PIECE); restart = false
        }
        val b = session.shownBoard.takeIf { it !== sentBoard }
        if (b != null) sentBoard = b
        send(HostFrame.View(v.copy(log = emptyList(), history = emptyList(), rolls = emptyList()), News(log, history, rolls, sentLog, sentHistory, restart, v.rolls.filter { it.open }), session.shownDeeds, b?.let { BoardDto.of(it) }))
    }
    private val watching: Boolean get() = session.promptFor(seat) === Prompt.Watching

    override fun asked() {
        synchronized(lock) {
            if (awaySince != null) return
            sendView()
            val o = session.options(seat); val p = session.promptFor(seat)
            if (p is Prompt.GameOver && !solo) send(HostFrame.Proof(papers.secret, papers.nonces, Played(session)))
            send(HostFrame.Asked(session.promptId, p, o.blessNext, o.blackHeartNext, o.silverNext, onUndo != null && session.canUndo, o.autoSuccess, o.pickDice))
        }
    }
    override fun fx(fx: Fx) { synchronized(lock) { if (awaySince == null) { sendView(); send(HostFrame.FxEvent(fx, watching)) } } }
    override fun ended(note: EndNote) { synchronized(lock) { if (awaySince == null) { sendView(); send(HostFrame.EndNoteEvent(note, watching)) } } }
    override fun look(look: RollLook) { synchronized(lock) { if (awaySince == null) send(HostFrame.LookEvent(look)) else session.diceDone(seat) } }
    override fun dice() { synchronized(lock) { if (awaySince == null) { sendView(); send(HostFrame.DiceEvent) } } }

    private fun read(f: ClientFrame) {
        heardAt = clock()
        if (f is ClientFrame.Resume) { resume(f); return }
        if (f is ClientFrame.Hi) {
            // APP-108: the match began just as the client's line broke, and it knows nothing of it: it joins again, and shows who it is with its half of the seed
            if (acked == 0 && papers.secret.isNotEmpty()) synchronized(lock) { if (!gone) raw(HostFrame.Offer(PROTOCOL, session.data.rulesVersion, FairDice.commitment(papers.secret))) }
            else refuse(Tr.readAs(f.lang) { Tr.t("net.unknown_match") })
            return
        }
        if (f is ClientFrame.Join) {
            if (acked == 0 && f.nonce.isNotEmpty() && f.nonce == papers.nonces[seat]) resume(ClientFrame.Resume(f.version, f.rules, papers.matchId, papers.keys.getValue(seat), 0, null, null, f.lang))
            else refuse(Tr.readAs(f.lang) { Tr.t("net.unknown_match") })
            return
        }
        if (!synchronized(lock) { known && !gone }) return
        if (away) back()   // it was only silent, on a line that held
        when (f) {
            is ClientFrame.Answer -> session.fromStep(f.answer.toStep())?.let { session.answerTo(f.promptId, it, seat) }
            is ClientFrame.Options -> allowed(f.options).applyTo(session.options(seat))
            // read on this thread while the seat's own prompt is open: the game waits for an answer, which comes on this thread too
            is ClientFrame.Ask -> send(HostFrame.QueryReply(f.id, if (session.promptSeat == seat || session.prompt is Prompt.GameOver && f.query is Query.Report) runCatching { session.reply(f.query, seat) }.getOrNull() else null))
            is ClientFrame.FxDone -> session.fxDone(f.fxId, seat)
            is ClientFrame.FxHold -> session.holdFx(f.fxId, f.ms.coerceIn(0, HOLD_MAX_MS))
            is ClientFrame.NoteDone -> session.pauseDone(f.noteId, seat)
            ClientFrame.DiceDone -> session.diceDone(seat)
            is ClientFrame.Pause -> if (solo) session.paused = f.on
            ClientFrame.Undo -> if (solo) onUndo?.invoke()
            ClientFrame.Restart -> if (solo) onRestart?.invoke()
            is ClientFrame.Pace -> if (if (solo) onUndo != null else line.local) { session.pace = f.pace.coerceIn(0.0, 4.0); session.endPauseMs = f.endPauseMs.coerceIn(0, 10_000); session.diceAnimation = f.diceAnimation; session.leadMs = f.leadMs.coerceIn(0, 2_000) }
            is ClientFrame.Ack -> acked = maxOf(acked, minOf(f.seq, synchronized(lock) { seq }))
            ClientFrame.Concede -> session.concede(seat)   // the line stays: the end comes over it
            is ClientFrame.Rematch -> if (session.prompt is Prompt.GameOver && (f.nonce.isEmpty() || synchronized(lock) { offered } != null)) onRematch?.invoke(f.nonce)
            ClientFrame.Leave -> { session.concede(seat, left = true); if (end()) onLeft?.invoke() }
            ClientFrame.Ping, is ClientFrame.Join, is ClientFrame.Hi, is ClientFrame.Resume -> {}
        }
    }
    private fun refuse(why: String) { synchronized(lock) { if (!gone) raw(HostFrame.Error(why, fatal = true)) } }

    private fun resume(f: ClientFrame.Resume) {
        val bad = otherApp(session.data, f.version, f.rules, f.lang) ?: if (!opens(papers, f) && !opens(before, f)) Tr.readAs(f.lang) { Tr.t("net.unknown_match") } else null
        if (bad != null) { refuse(bad); return }
        val last = !opens(papers, f)
        synchronized(lock) {
            if (gone) return
            known = true
            val o = session.options(seat)
            o.lang = f.lang
            f.options?.let { allowed(it) }?.copy(blessNext = o.blessNext, blackHeartNext = o.blackHeartNext, silverNext = o.silverNext)?.applyTo(o)   // what was set aside for a roll may have been used meanwhile
            seq = maxOf(seq, f.seq)
        }
        back(if (last) f.copy(have = null) else f)
    }
    /** APP-281: developer dice are never taken from the other side of a match over a network. */
    private fun allowed(o: OptionsDto) = if (session.seats.size == 2) o.copy(autoSuccess = false, pickDice = false) else o
    private fun opens(p: MatchPapers?, f: ClientFrame.Resume) = p != null && f.matchId == p.matchId && f.key == p.keys[seat]
    /** The client is here again; [f]: what it says it holds (null: all that was sent). */
    private fun back(f: ClientFrame.Resume? = null) {
        synchronized(lock) {
            if (gone) return
            awaySince = null
            if (f != null) {
                if (f.have == null) greet() else sentBoard = null
                sentLog = f.have?.log ?: 0; sentHistory = f.have?.history ?: 0; sentRoll = f.have?.roll ?: 0
                catchUp = true
            }
            session.unwatch(this); session.watch(this)   // what it was shown before it went is not waited for
            if (session.prompt !== Prompt.Starting) asked()
            offered?.let { send(HostFrame.Rematch(it)) }
        }
        onBack?.invoke()
    }

    /** The client is not there: nothing is sent or waited for until it comes back. */
    private fun lost() {
        synchronized(lock) { if (gone || awaySince != null) return; awaySince = clock() }
        session.unwatch(this)
        onAway?.invoke()
    }
    /** Keeps the line alive and notices when the client has gone silent. */
    fun tick() {
        val now = clock()
        val silent = synchronized(lock) {
            if (gone) return
            if (now - sentAt >= PING_MS) raw(if (awaySince == null) HostFrame.Ping else HostFrame.Back(papers.matchId))
            awaySince == null && now - heardAt >= SILENT_MS
        }
        if (silent) lost()
    }
    /** The client has been away so long that the other player may [claim] the win, or go on waiting. */
    val claimable: Boolean get() = awaySince?.let { clock() - it >= claimMs } == true && session.prompt !is Prompt.GameOver && session.prompt !is Prompt.Failed
    /** Ends the match, won by the other player, when [claimable]. */
    fun claim() { if (claimable) session.concede(seat, gone = true) }

    private fun end(): Boolean { synchronized(lock) { if (gone) return false; gone = true }; session.unwatch(this); return true }
    /** APP-211: the match cannot go on: tells the client [why], and nothing after it. */
    internal fun fail(why: String) { synchronized(lock) { if (!gone) raw(HostFrame.Error(why, fatal = true)) }; end() }
    /** APP-108: after the end: offers the client the same match again, or takes its offer. [commitment]: the seal of the new match's secret. */
    fun offerRematch(commitment: String) = synchronized(lock) { if (session.prompt is Prompt.GameOver) { offered = commitment; send(HostFrame.Rematch(commitment)) } }
    /** APP-108: the client's seat in [next], the new match both have agreed on, not started yet: on this seat's line, which this one stops serving. */
    fun rematch(next: InteractiveSession, papers: MatchPapers): HostSeat {
        end()
        next.options(seat).copySettings(session.options(seat))
        return HostSeat(next, seat, synchronized(lock) { line }, papers, here = !away, clock = clock, before = this.papers)
    }
    /** APP-117: stops serving the seat and leaves the line open, for the seat that follows this one. */
    internal fun leaveLine() { end() }
    /** Stops serving the seat and closes the line. */
    fun close() { end(); synchronized(lock) { line }.close() }

    private companion object { const val PIECE = 60 }
}
