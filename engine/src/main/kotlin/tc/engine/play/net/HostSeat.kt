package tc.engine.play.net

import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.sim.Board
import tc.engine.sim.Warband

/**
 * APP-106: waits on [transport] for the client's [ClientFrame.Join] and calls [onJoin] once with it and its warband, when its protocol and rules are this
 * app's and [Rosters.validate] finds no error in its list. Anything else is refused in words. The host then makes the session and a [HostSeat] on the same transport.
 */
class JoinDesk(private val data: GameData, private val transport: Transport, private val onJoin: (ClientFrame.Join, Warband) -> Unit) {
    private val wire = Wire { null }
    private var joined = false
    init { transport.onMessage = { read(it) } }

    private fun read(b: ByteArray) {
        val j = wire.client(b) as? ClientFrame.Join ?: return
        if (joined) return
        val bad = Tr.readAs(j.lang) {
            if (j.version != PROTOCOL) Tr.t("net.other_version")
            else if (j.rules != data.rulesVersion) Tr.t("net.other_rules", "host" to data.rulesVersion, "guest" to j.rules)
            else runCatching { Rosters.validate(data, j.roster).firstOrNull { it.severity == Severity.ERROR }?.text }.getOrElse { Tr.t("net.unreadable_list") }
                ?.let { Tr.t("net.list_refused", "problem" to it) }
        }
        if (bad != null) { transport.send(wire.encode(HostMessage(0, HostFrame.Error(bad, fatal = true)))); return }
        joined = true
        onJoin(j, Rosters.warband(data, j.roster, j.name.take(40)))
    }
}

/**
 * APP-106: serves [seat] of [session] to the client at the other end of [transport]: sends what that seat sees (its views, prompts, animations and notes) and
 * gives the session its answers. The session stays the only judge of an answer; one for a prompt that has closed is dropped. Make it before the session
 * starts or while it waits at a prompt; [join] is the client's, for its name and language.
 */
class HostSeat(val session: InteractiveSession, override val seat: Int, private val transport: Transport, val matchId: String, join: ClientFrame.Join) : InteractiveSession.Watcher {
    val name: String = join.name
    /** The client left, or the line closed; called once, on the transport's thread. The session goes on: the host decides what follows. */
    @Volatile var onGone: ((left: Boolean) -> Unit)? = null
    /** The last message the client says has arrived. */
    @Volatile var acked = 0; private set
    private val wire = Wire { id -> session.state.models.firstOrNull { it.id == id } }
    private val lock = Any()
    private var seq = 0
    private var sentBoard: Board? = null
    private var sentLog = 0; private var sentHistory = 0; private var sentRoll = 0
    private var gone = false

    init {
        session.options(seat).lang = join.lang
        synchronized(lock) {
            val b = session.state.board
            send(HostFrame.Hello(PROTOCOL, session.data.rulesVersion, matchId, seat, session.seats, session.warbands, ScenarioDto(session.scenario), BoardDto.of(b), session.state.leftSide))
            sentBoard = b
            session.watch(this)
            if (session.prompt !== Prompt.Starting) asked()
        }
        transport.onClose = { leave(false) }
        transport.onMessage = { b -> wire.client(b)?.let { read(it) } }
    }

    private fun send(f: HostFrame) { synchronized(lock) { if (!gone) transport.send(wire.encode(HostMessage(++seq, f))) } }

    private fun sendView() {
        val v = session.viewFor(seat); val g = session.state
        val lastRoll = v.rolls.lastOrNull()?.id ?: sentRoll
        val news = News(
            v.log.drop(maxOf(0, sentLog - v.logFrom)), v.history.drop(sentHistory),
            if (lastRoll > sentRoll) session.rollHistory().filter { it.id in (sentRoll + 1)..lastRoll } else emptyList())
        sentLog = maxOf(sentLog, v.logFrom + v.log.size); sentHistory = maxOf(sentHistory, v.history.size); sentRoll = maxOf(sentRoll, lastRoll)
        val b = g.board.takeIf { it !== sentBoard }
        if (b != null) sentBoard = b
        send(HostFrame.View(v.copy(log = emptyList(), history = emptyList(), rolls = emptyList()), news, g.deeds.map { it.toMap() }, b?.let { BoardDto.of(it) }))
    }
    private val watching: Boolean get() = session.promptFor(seat) === Prompt.Watching

    override fun asked() {
        synchronized(lock) {
            sendView()
            val o = session.options(seat)
            send(HostFrame.Asked(session.promptId, session.promptFor(seat), o.blessNext, o.blackHeartNext))
        }
    }
    override fun fx(fx: Fx) { synchronized(lock) { sendView(); send(HostFrame.FxEvent(fx, watching)) } }
    override fun ended(note: EndNote) { synchronized(lock) { sendView(); send(HostFrame.EndNoteEvent(note, watching)) } }
    override fun dice() { synchronized(lock) { sendView(); send(HostFrame.DiceEvent) } }

    private fun read(f: ClientFrame) {
        when (f) {
            is ClientFrame.Answer -> session.fromStep(f.answer.toStep())?.let { session.answerTo(f.promptId, it, seat) }
            is ClientFrame.Options -> f.options.applyTo(session.options(seat))
            // read on this thread while the seat's own prompt is open: the game waits for an answer, which comes on this thread too
            is ClientFrame.Ask -> send(HostFrame.QueryReply(f.id, if (session.promptSeat == seat) runCatching { session.reply(f.query, seat) }.getOrNull() else null))
            is ClientFrame.FxDone -> session.fxDone(f.fxId, seat)
            is ClientFrame.NoteDone -> session.pauseDone(f.noteId, seat)
            ClientFrame.DiceDone -> session.diceDone(seat)
            is ClientFrame.Pause -> if (session.seats.size == 1) session.paused = f.on
            is ClientFrame.Ack -> acked = maxOf(acked, minOf(f.seq, synchronized(lock) { seq }))
            ClientFrame.Leave -> leave(true)
            is ClientFrame.Join -> {}
        }
    }

    private fun leave(left: Boolean) {
        synchronized(lock) { if (gone) return; gone = true }
        session.unwatch(this)
        onGone?.invoke(left)
    }
    /** Stops serving the seat and closes the line. */
    fun close() { synchronized(lock) { gone = true }; session.unwatch(this); transport.close() }
}
