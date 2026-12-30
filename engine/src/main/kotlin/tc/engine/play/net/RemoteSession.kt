package tc.engine.play.net

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.play.Ask
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.play.GameDriver
import tc.engine.play.HistoryEntry
import tc.engine.play.RollLook
import tc.engine.play.Prompt
import tc.engine.play.Query
import tc.engine.play.Reply
import tc.engine.play.SeatOptions
import tc.engine.play.ViewState
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.OddsCache
import tc.engine.sim.Pt
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.Warband
import kotlin.reflect.KClass
import tc.engine.platform.nanoTime
import tc.engine.platform.synchronized
import tc.engine.platform.Math
import kotlin.concurrent.Volatile

/**
 * APP-107: what a player needs to take their seat back after their app was closed: the app may keep it in a file ([RemoteSession.rejoin]). [nonce] and
 * [commitment]: this player's half of the seed and the seal on the host's ([FairDice]).
 */
@Serializable data class SeatTicket(val matchId: String, val key: String, val name: String, val roster: Roster, val nonce: String, val commitment: String)

/** APP-107: whether the dice of a finished match were the ones agreed on, with the sentence to show. */
class DiceCheck(val ok: Boolean, val text: String)

/**
 * APP-106: one seat of a match that another device plays, behind the same [GameDriver] a screen uses for a game on this one: the views, prompts and
 * animations of the host come in, the answers go out. It plays no game of its own: [state] is a copy of the table for drawing, with only what the views say.
 * Made by [join]; every listener is called on the transport's thread.
 *
 * APP-107: when the line breaks or goes silent ([onLost]) the match is still on: [reconnect] with a new line, and the host sends everything as it is now
 * ([onBack]). [tick] must be called about once a second. At the end [checkDice] plays the match again from the host's proof.
 */
class RemoteSession private constructor(
    override val data: GameData, transport: Transport, private val hello: HostFrame.Hello, roster: Roster, name: String, nonce: String, commitment: String,
    private val clock: () -> Long, private val onError: (String) -> Unit,
    /** APP-117: the session this one follows on the same line, and what it asks the host for when it starts ([ClientFrame.Undo] or [ClientFrame.Restart]). */
    before: RemoteSession? = null, private val request: ClientFrame? = null,
) : GameDriver {
    val matchId: String = hello.matchId
    override val humanSide: Int = hello.seat
    override val warbands: List<Warband> get() = hello.warbands
    /** The sides people play. */
    val people: Set<Int> = hello.people
    override val scenario: Scenario = hello.scenario.scenario(hello.board.board())
    override val state: GameState = Simulator.newGameUndeployed(data, OddsCache(data), hello.warbands[0], hello.warbands[1], aOnLeft = hello.leftSide == 0, scenario = scenario)
    private val wire = Wire { id -> state.models.firstOrNull { it.id == id } }
    val ticket = SeatTicket(matchId, hello.key, name, roster, nonce, commitment)

    @Volatile private var line = transport
    /** Messages are read one at a time, whichever line they come on. */
    private val reading = Any()
    @Volatile private var lastSeq = 0
    @Volatile private var sentAt = clock()
    @Volatile private var heardAt = clock()
    @Volatile private var lostSince: Long? = null
    /** The host is there. */
    val connected: Boolean get() = open && lostSince == null
    /** The line broke or went silent without [stop], and the host is there again; on the thread that noticed. */
    @Volatile var onLost: (() -> Unit)? = null
    @Volatile var onBack: (() -> Unit)? = null
    /** How long the host may be away before [claim] is offered. */
    @Volatile var claimMs = CLAIM_MS

    @Volatile override var prompt: Prompt = Prompt.Starting
        private set
    @Volatile override var view: ViewState = ViewState.EMPTY
        private set
    @Volatile private var promptId = 0
    @Volatile override var listener: ((Prompt) -> Unit)? = null
    @Volatile override var fxListener: ((Fx, Prompt, ViewState) -> Unit)? = null
    @Volatile override var endListener: ((EndNote, Prompt, ViewState) -> Unit)? = null
    @Volatile override var diceListener: ((ViewState) -> Unit)? = null
    @Volatile override var lookListener: ((RollLook) -> Unit)? = null

    private var logTo = 0
    private val log = ArrayList<String>()
    private val history = ArrayList<HistoryEntry>()
    private val rolls = ArrayList<RollEvent>()
    /** APP-209: what the last view shows of the attack being made. */
    @Volatile private var soFar: List<RollEvent> = emptyList()
    override fun rollHistory(): List<RollEvent> = synchronized(rolls) { rolls.toList() } + soFar

    // ---------- to the host ----------
    private fun send(f: ClientFrame) { sentAt = clock(); line.send(wire.encode(f)) }
    override fun answer(a: Any, seat: Int) { if (seat == humanSide && open && prompt !== Prompt.Starting) send(ClientFrame.Answer(promptId, AnswerDto.of(a))) }

    @Volatile private var quiet = false
    /** This seat's options; a change goes to the host at once. */
    val options = SeatOptions().also { o -> o.onChange = { if (!quiet) send(ClientFrame.Options(OptionsDto(o))) } }
    override var chargeWrapMode by options::chargeWrapMode
    override var askBloodOnTests by options::askBloodOnTests
    override var askEvade by options::askEvade
    override var askBloodFrenzy by options::askBloodFrenzy
    override var sufferingMode by options::sufferingMode
    override var perversionMode by options::perversionMode
    override var askBlessing by options::askBlessing
    override var blessNext by options::blessNext
    override var blackHeartNext by options::blackHeartNext
    override var silverNext by options::silverNext
    override var autoSuccess by options::autoSuccess
    override var pickDice by options::pickDice

    /** A question to the host, waiting to be sent or answered. */
    private class Asking(val query: Query, val read: (Reply) -> Unit)
    private val queries = LinkedHashMap<KClass<out Query>, Asking>()
    private var queryId = 0
    private var asking: Asking? = null
    /** One question at a time is on its way (APP-107); of those waiting, a later one takes the place of an earlier one of the same kind, whose answer nobody needs any more. */
    override fun <R> query(ask: Ask<R>, done: (R) -> Unit) {
        synchronized(queries) { queries[ask.query::class] = Asking(ask.query) { r -> done(ask.read(r)) } }
        askNext()
    }
    private fun askNext() {
        val f = synchronized(queries) {
            if (asking != null) return
            val k = queries.keys.firstOrNull() ?: return
            val q = queries.remove(k)!!; asking = q
            ClientFrame.Ask(++queryId, q.query)
        }
        send(f)
    }
    private fun answered(f: HostFrame.QueryReply) {
        val q = synchronized(queries) { if (f.id != queryId) return; asking.also { asking = null } }
        f.reply?.let { q?.read?.invoke(it) }
        askNext()
    }

    @Volatile private var noteId: Int? = null
    @Volatile private var noteUntil = 0L
    /** The host is waiting after an Activation ended. */
    override val pausing: Boolean get() = noteId != null && nanoTime() < noteUntil
    override fun skipFx(fxId: Int) { if (fxId == playing) playUntil = minOf(playUntil, clock()); send(ClientFrame.FxDone(fxId)) }
    /** [extraMs] is all it is held, so a later call adds only what is new (APP-288). */
    override fun holdFx(fxId: Int, extraMs: Int) {
        val ms = extraMs.coerceIn(0, HOLD_MAX_MS)
        if (fxId == playing && ms > heldMs) { playUntil += ms - heldMs; heldMs = ms }
        send(ClientFrame.FxHold(fxId, extraMs))
    }
    /** How long the animation [playing] has been held on top of its own time. */
    @Volatile private var heldMs = 0
    override fun skipPause() { noteId?.let { send(ClientFrame.NoteDone(it)) } }
    @Volatile private var playing = 0
    /** When the animations handed to the screen so far will have been played. */
    @Volatile private var playUntil = 0L
    /** APP-107: the screen has more than [BEHIND_MS] still to play (the phone was asleep, the line held messages back): it goes straight to the latest table. */
    private val behind: Boolean get() = playUntil - clock() > BEHIND_MS
    override fun skipDice() = send(ClientFrame.DiceDone)
    /** Only a match against the AI stops for the pause screen. */
    @Volatile override var paused: Boolean = false
        set(v) { field = v; send(ClientFrame.Pause(v)) }

    @Volatile private var open = true
    /** APP-117: [start] has sent the [request]; the host has answered it with a Hello. */
    @Volatile private var started = request == null
    @Volatile private var accepted = request == null
    override val running: Boolean get() = open && started && prompt !is Prompt.GameOver && prompt !is Prompt.Failed
    /** The host starts the match; after [undone] or [restarted] this asks it to. */
    override fun start() { if (!started) { started = true; heardAt = clock(); listen(line); send(request!!) } }
    /** The host ends the match, and its end comes like any other prompt. */
    override fun concede() { if (running) send(ClientFrame.Concede) }
    /** APP-117: called when the player leaves the match for good ([stop]). */
    @Volatile var onLeft: (() -> Unit)? = null
    /** Leaves the match, and so loses it when it is not over. To go away for a while, close the transport instead. */
    override fun stop() { if (!open) return; open = false; send(ClientFrame.Leave); line.close(); onLeft?.invoke() }
    @Volatile private var undoable = false
    /** Only against the AI, when the host offers it (APP-117). */
    override val canUndo: Boolean get() = open && undoable
    /**
     * APP-117: the same match before the player's last model action: a new session over the same line, which asks the host for it when it starts. Until the
     * host has played the match again up to there ([busy]) it shows the table as it was and takes no answer. This session is over.
     */
    override fun undone(): RemoteSession? = if (canUndo) follow(ClientFrame.Undo) else null
    override fun restarted(): RemoteSession? = if (open && offersUndo) follow(ClientFrame.Restart) else null
    /** The host of a match against the AI on this device ([SoloHost]). */
    private val offersUndo: Boolean get() = people.size == 1 && line.local
    private fun follow(f: ClientFrame): RemoteSession {
        open = false
        return RemoteSession(data, line, hello, ticket.roster, ticket.name, ticket.nonce, ticket.commitment, clock, onError, this, f).also { it.onLeft = onLeft }
    }
    override val busy: String? get() = if (request == ClientFrame.Undo && prompt === Prompt.Starting) Tr.t("net.undoing") else null
    /** APP-117: how long animations and pauses last; only a match against the AI on this device takes it. */
    fun setPace(pace: Double, endPauseMs: Int, diceAnimation: Boolean, leadMs: Int = 0) = send(ClientFrame.Pace(pace, endPauseMs, diceAnimation, leadMs))

    // ---------- the line (APP-107) ----------
    private fun listen(t: Transport) {
        t.onClose = { if (line === t) lost() }
        t.onMessage = { b -> synchronized(reading) { if (line === t && open) wire.host(b)?.let { read(it) } } }
    }
    private fun lost() {
        synchronized(queries) { queries.clear(); asking = null }
        if (!open || lostSince != null) return
        lostSince = clock()
        resumedAt = null   // the host's next Back is answered at once
        onLost?.invoke()
    }
    /** Goes on over a new line to the same host; everything comes as it is now ([onBack]). The old line is closed. */
    fun reconnect(transport: Transport) {
        if (!open) return
        val old = line
        line = transport
        old.onClose = null; old.close()
        lost()
        heardAt = clock()
        listen(transport)
        comeBack()
    }
    private fun comeBack() = synchronized(reading) { resumedAt = clock(); resume() }   // not while a message is still being read
    @Volatile private var resumedAt: Long? = null
    private fun resume() = send(ClientFrame.Resume(PROTOCOL, data.rulesVersion, matchId, ticket.key, lastSeq, Have(logTo, history.size, synchronized(rolls) { rolls.lastOrNull()?.id ?: 0 }), OptionsDto(options), Tr.lang))
    /** Keeps the line alive and notices when the host has gone silent. */
    fun tick() {
        if (!open || line.local) return
        val now = clock()
        if (lostSince == null && now - sentAt >= PING_MS) send(ClientFrame.Ping)
        if (lostSince == null && now - heardAt >= SILENT_MS) lost()
    }
    /** The host has been away so long that this player may [claim] the win, or go on waiting. */
    val claimable: Boolean get() = running && lostSince?.let { clock() - it >= claimMs } == true
    /** Ends the match here, won by this player, when [claimable]. */
    fun claim() {
        if (!claimable) return
        val p = Prompt.GameOver(Tr.t("prompt.you_win") + " (" + Tr.t("net.was_away") + ")\n" + Tr.t(if (view.valueWins) "prompt.value_you_opponent" else "prompt.victory_points_you_opponent", "v" to view.vpMine, "v2" to view.vpTheirs))
        prompt = p; open = false
        line.close()
        listener?.invoke(p)
    }

    // ---------- another match (APP-108) ----------
    /** The host offers the same match again, or has taken this player's offer; on the transport's thread. */
    @Volatile var onRematch: (() -> Unit)? = null
    /** Both have agreed: the new match, on the same line; this session is over. Set its listeners here, as in [join]. */
    @Volatile var onNext: ((RemoteSession) -> Unit)? = null
    /** The seal of the new match's secret, once the host has offered one. */
    @Volatile private var offer: String? = null
    @Volatile private var wanted = false
    private var half = ""
    /** After the end: offers the same match again, or takes the host's offer. */
    fun rematch() { if (open && prompt is Prompt.GameOver) { wanted = true; synchronized(reading) { agree() } } }
    /** The half of the new seed is made up only when the host's is sealed. */
    private fun agree() {
        if (offer != null && half.isEmpty()) half = FairDice.secret()
        send(ClientFrame.Rematch(half))
    }

    // ---------- the dice (APP-107) ----------
    @Volatile private var proof: HostFrame.Proof? = null
    /**
     * Plays the finished match again from what the host has shown at its end and compares it with what this player saw: the seed agreed on, every dice and
     * the last table. It takes some seconds: not on the screen's thread. Null while there is nothing to check (the match is not over, or ended without its host).
     */
    fun checkDice(): DiceCheck? { var c: DiceCheck? = null; checkDice({ r, tell -> tell(r.outcome(data)) }) { c = it }; return c }
    /** APP-109: [checkDice] where the match cannot be played again on this thread (a web page): [replay] gives the [MatchRecord.outcome] of a record, when it has it. */
    fun checkDice(replay: (MatchRecord, (String?) -> Unit) -> Unit, done: (DiceCheck?) -> Unit) {
        val p = proof ?: return done(null)
        fun tell(ok: Boolean) = done(DiceCheck(ok, Tr.t(if (ok) "net.dice_verified" else "net.dice_not_verified")))
        val r = runCatching { agreed(p) }.getOrNull() ?: return tell(false)
        runCatching { replay(r) { seen -> tell(seen != null && seen == MatchRecord.outcomeOf(this)) } }.onFailure { tell(false) }
    }
    /** The match as [p] says it was played; null when it is not the one agreed on: another seed or another list. */
    private fun agreed(p: HostFrame.Proof): MatchRecord? {
        if (FairDice.commitment(p.secret) != ticket.commitment || p.nonces[humanSide] != ticket.nonce) return null
        // a match saved before APP-255 has no faction nor variant in its warbands
        fun list(w: Warband) = w.copy(faction = null, variant = null)
        if (list(hello.warbands[humanSide]) != list(Rosters.warband(data, ticket.roster, ticket.name.take(40)))) return null
        // APP-281: dice a developer set would pass the check of the dice
        if ((p.played.options + p.played.steps.flatMap { it.options.values }).any { it.autoSuccess || it.pickDice }) return null
        return MatchRecord(PROTOCOL, data.rulesVersion, MatchPapers(matchId, p.secret, p.nonces, emptyMap(), emptyList()), humanSide, people, hello.warbands, hello.scenario, hello.board, p.played.copy(picks = null))
    }

    // ---------- from the host ----------
    private fun read(m: HostMessage) {
        heardAt = clock()
        val f = m.frame
        if (!accepted) {   // what the host sent before it had read the request is about the session before this one
            if (f is HostFrame.Hello) { accepted = true; lastSeq = m.seq; startTable = f.board.board() } else if (f is HostFrame.Error) onError(f.message)
            return
        }
        if (f is HostFrame.Back) {   // sent again until the host has heard; one answer to each is enough
            if (f.matchId == matchId && resumedAt.let { it == null || clock() - it >= PING_MS / 2 }) comeBack()
            return
        }
        if (f is HostFrame.Error) { onError(f.message); return }
        val back = lostSince != null
        lostSince = null
        lastSeq = maxOf(lastSeq, m.seq)
        if (back) { onBack?.invoke(); if (wanted) agree() }
        when (f) {
            is HostFrame.View -> show(f)
            is HostFrame.Asked -> {
                quiet = true
                options.blessNext = f.blessNext; options.blackHeartNext = f.blackHeartNext; options.silverNext = f.silverNext; options.autoSuccess = f.autoSuccess; options.pickDice = f.pickDice
                quiet = false
                promptId = f.promptId; prompt = f.prompt; undoable = f.canUndo
                send(ClientFrame.Ack(m.seq))
                listener?.invoke(f.prompt)
            }
            is HostFrame.FxEvent -> {
                if (f.watching) prompt = Prompt.Watching
                val l = fxListener
                if (l == null) skipFx(f.fx.id)
                else if (behind) { skipFx(f.fx.id); listener?.invoke(prompt) }
                else { playing = f.fx.id; heldMs = 0; playUntil = maxOf(playUntil, clock()) + f.fx.ms; l(f.fx, prompt, view) }
            }
            is HostFrame.EndNoteEvent -> {
                if (f.watching) prompt = Prompt.Watching
                noteId = f.note.id; noteUntil = nanoTime() + f.note.pauseMs * 1_000_000L
                val l = endListener
                if (l == null) skipPause()
                else if (behind) { skipPause(); listener?.invoke(prompt) }
                else l(f.note, prompt, view)
            }
            is HostFrame.LookEvent -> { val l = lookListener; if (l != null && !behind) l(f.look) else skipDice() }
            HostFrame.DiceEvent -> { val l = diceListener; if (l != null) l(view) else skipDice() }
            is HostFrame.QueryReply -> answered(f)
            is HostFrame.Past -> add(f.news)
            is HostFrame.Proof -> proof = f
            is HostFrame.Rematch -> {
                if (f.commitment != offer) { offer = f.commitment; half = "" }
                if (wanted) agree() else onRematch?.invoke()
            }
            is HostFrame.Hello -> if (half.isNotEmpty()) {
                open = false
                val next = RemoteSession(data, line, f, ticket.roster, ticket.name, half, offer!!, clock, onError)
                next.quiet = true; next.options.copySettings(options); next.quiet = false
                onNext?.invoke(next)
                next.listen(line)
            }
            HostFrame.Ping, is HostFrame.Lobby, is HostFrame.Offer, is HostFrame.Back, is HostFrame.Error -> {}
        }
    }

    private fun add(n: News) {
        if (n.restart) { log.clear(); logTo = 0; history.clear(); synchronized(rolls) { rolls.clear() } }
        log += n.log.takeLast(maxOf(0, n.logTo - logTo)); logTo = maxOf(logTo, n.logTo)
        history += n.history.takeLast(maxOf(0, n.historyTo - history.size))
        synchronized(rolls) { val last = rolls.lastOrNull()?.id ?: 0; rolls += n.rolls.filter { it.id > last } }
    }
    /** APP-117: the table at the start of the match, until the first view after a Hello has come. */
    private var startTable: Board? = null
    private fun show(f: HostFrame.View) {
        noteId = null
        add(f.news); soFar = f.news.open
        val v = f.view.copy(log = log.takeLast(200), history = history.toList(), rolls = rolls.takeLast(30) + soFar)
        (f.board?.board() ?: startTable)?.let { state.board = it }
        startTable = null
        draw(v, f.deeds)
    }
    /** Puts the copy of the table as [v] shows it. */
    private fun draw(v: ViewState, deeds: List<Map<String, Int>>) {
        val seen = v.models.associateBy { it.id }
        for (m in state.models) {
            val s = seen[m.id]
            if (m.id in v.leftOut) { tc.engine.sim.leaveOut(m); continue }   // SCENARIOS-24
            m.inside = s == null   // a devoured model is in no view
            if (s == null) continue
            m.at = Pt(Math.round(s.atX * 100), Math.round(s.atY * 100), s.pos.up)
            m.status = s.status; m.blood = s.blood; m.infection = s.infection; m.sin = s.sin; m.blessing = s.blessing
            // SCENARIOS-23: a reinforcement still to come; SCENARIOS-26: the Dragon before it arrives
            m.awaiting = m.alive && s.pos.x < 0 && (m === state.dragon || v.turn > 0 && state.scenario.rules.deployCap > 0)
            m.escaped = m.alive && s.pos.x < 0 && v.turn > 0 && state.scenario.rules.crates != null      // SCENARIOS-25
            m.activated = s.activated; m.toughUsed = s.toughUsed
        }
        state.turn = v.turn
        if (v !== ViewState.EMPTY && v.maxTurns > 0) { state.maxTurns = v.maxTurns; state.leftSide = v.leftSide }
        state.active = v.activeId?.let { id -> state.models.firstOrNull { it.id == id } }
        state.vp[humanSide] = v.vpMine; state.vp[1 - humanSide] = v.vpTheirs
        deeds.forEachIndexed { side, d -> state.deeds[side].clear(); state.deeds[side].putAll(d) }
        view = v
    }
    init {
        if (before != null) {
            quiet = true; options.copySettings(before.options); quiet = false
            // until the host has answered, an Undo shows the table it starts from
            if (request == ClientFrame.Undo) { state.board = before.state.board; draw(before.view, before.state.deeds.map { it.toMap() }) }
        }
    }

    companion object {
        /** How far the animations may lag behind the table before some are left out ([behind]). */
        const val BEHIND_MS = 6_000L

        /**
         * Asks the host at the other end of [transport] for a seat, with [roster]. [onStart] gets the session when the host has made the match (set its listeners
         * there: nothing more is read before it returns); [onError] a refusal, or an error later on, in words. [onLobby] (APP-108): the host has taken the list, and starts when it likes.
         * [half] makes this player's half of the seed, given the seal on the host's: a player who joins again may send the same half only under the same seal.
         */
        fun join(data: GameData, transport: Transport, name: String, roster: Roster, onError: (String) -> Unit = {}, clock: () -> Long = ::now, half: (String) -> String = { FairDice.secret() }, onLobby: (HostFrame.Lobby) -> Unit = {}, onStart: (RemoteSession) -> Unit) {
            var commitment = ""; var nonce = ""
            greet(data, transport, onError, ClientFrame.Hi(PROTOCOL, data.rulesVersion, Tr.lang), onStart,
                onOffer = { o -> commitment = o.commitment; nonce = half(o.commitment); ClientFrame.Join(PROTOCOL, data.rulesVersion, name, roster, Tr.lang, nonce) }, onLobby = onLobby) { h ->
                RemoteSession(data, transport, h, roster, name, nonce, commitment, clock, onError)
            }
        }
        /** APP-107: takes back the seat of [ticket] after this app was closed; as [join], with the match where it is now. */
        fun rejoin(data: GameData, transport: Transport, ticket: SeatTicket, onError: (String) -> Unit = {}, clock: () -> Long = ::now, onStart: (RemoteSession) -> Unit) {
            val back = ClientFrame.Resume(PROTOCOL, data.rulesVersion, ticket.matchId, ticket.key, 0, null, null, Tr.lang)
            greet(data, transport, onError, back, onStart, onOffer = { null }) { h -> RemoteSession(data, transport, h, ticket.roster, ticket.name, ticket.nonce, ticket.commitment, clock, onError) }
        }
        private fun now() = nanoTime() / 1_000_000

        private fun greet(data: GameData, transport: Transport, onError: (String) -> Unit, first: ClientFrame, onStart: (RemoteSession) -> Unit, onOffer: (HostFrame.Offer) -> ClientFrame?, onLobby: (HostFrame.Lobby) -> Unit = {}, make: (HostFrame.Hello) -> RemoteSession) {
            val wire = Wire { null }
            fun otherApp(version: Int, rules: String) = (version != PROTOCOL || rules != data.rulesVersion).also { if (it) { onError(Tr.t("net.other_version")); transport.close() } }
            transport.onMessage = { b ->
                when (val f = wire.host(b)?.frame) {
                    is HostFrame.Offer -> if (!otherApp(f.version, f.rules)) onOffer(f)?.let { transport.send(wire.encode(it)) }
                    is HostFrame.Hello -> if (!otherApp(f.version, f.rules)) {
                        val s = make(f)
                        onStart(s)
                        s.listen(transport)
                    }
                    is HostFrame.Lobby -> onLobby(f)
                    is HostFrame.Error -> onError(f.message)
                    else -> {}
                }
            }
            transport.send(wire.encode(first))
        }
    }
}
