package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import tc.engine.i18n.Tr
import tc.engine.platform.synchronized
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.SeatDriver
import tc.engine.play.net.ClientFrame
import tc.engine.play.net.DiceCheck
import tc.engine.play.net.FairDice
import tc.engine.play.net.HostFrame
import tc.engine.play.net.HostSeat
import tc.engine.play.net.JoinDesk
import tc.engine.play.net.MatchPapers
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.SeatTicket
import tc.engine.play.net.Transport
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import kotlin.concurrent.Volatile

/** APP-108: the room or match over the network this app is in, kept when Android makes the activity anew. */
internal object Online {
    var now by mutableStateOf<OnlinePlay?>(null)
        private set
    fun enter(p: OnlinePlay) { now?.leave(); now = p; p.begin() }
    /** Leaves for good: a match that is not over is lost. */
    fun leave() { now?.leave(); now = null }
    /** The app closes: the match stays, to be resumed. */
    fun suspend() { now?.suspend(); now = null }
}

/** The network match the screen shows, for what only such a match has or lacks; null in any other. */
internal val LocalOnline = staticCompositionLocalOf<OnlinePlay?> { null }

/** The network match to resume, one at a time: the room and this seat's token, and the host's record or the joiner's ticket. */
internal class SavedOnline(val hosting: Boolean, val code: String, val token: String, val opponent: String, val match: String)

internal object OnlineStore {
    private fun prefs(d: Device) = d.prefs("online")
    fun read(d: Device): SavedOnline? = prefs(d).run {
        SavedOnline(bool("hosting") ?: return null, string("code") ?: return null, string("token") ?: return null, string("opponent").orEmpty(), string("match") ?: return null)
    }
    fun write(d: Device, s: SavedOnline) = prefs(d).put(mapOf("hosting" to s.hosting, "code" to s.code, "token" to s.token, "opponent" to s.opponent, "match" to s.match))
    fun clear(d: Device) = prefs(d).put(mapOf("hosting" to null, "code" to null, "token" to null, "opponent" to null, "match" to null))
    /** The seat taken last in a room whose match had not begun, to have it again: the relay keeps it for its token. */
    fun seat(d: Device, code: String): String? = prefs(d).run { if (string("seatCode") == code) string("seatToken") else null }
    fun saveSeat(d: Device, code: String, token: String?) = prefs(d).put(mapOf("seatCode" to code, "seatToken" to token))
    /** The name the player is known by to others. */
    fun name(d: Device): String = prefs(d).string("name").orEmpty()
    fun saveName(d: Device, name: String) = prefs(d).put("name", name)
}

/**
 * APP-108: this player's side of a room and of the matches played in it, as the host ([OnlineHost]) or the one who joins ([OnlineGuest]). The states are for
 * the screen and change on its thread; the line's news comes on the socket's.
 */
internal abstract class OnlinePlay(protected val device: Device, protected val relay: Relay) : RelayLink.Events {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    protected val lock = Any()
    protected var link: RelayLink? = null
    @Volatile protected var ended = false

    var code by mutableStateOf<String?>(null)
        protected set
    /** This device has a line to the relay. */
    var up by mutableStateOf(false)
        protected set
    /** The other player has one too. */
    var peer by mutableStateOf(false)
        protected set
    /** Why this room or match cannot go on, in words. */
    var problem by mutableStateOf<String?>(null)
        protected set
    /** A saved match is being played again up to where it was. */
    var loading by mutableStateOf(false)
        protected set
    /** The match, once it has begun; another one after a rematch. */
    var driver by mutableStateOf<GameDriver?>(null)
        protected set
    /** The other player is not following the match now. */
    var away by mutableStateOf(false)
        private set
    private var late by mutableStateOf(false)
    /** The other player has been away so long that this one may claim the win; not while it is this device that has no line. */
    val claimable: Boolean get() = late && up
    var over by mutableStateOf(false)
        private set
    /** Who wants a rematch. */
    var wanted by mutableStateOf(false)
        protected set
    var offered by mutableStateOf(false)
        protected set
    /** What the check of the dice says after the end; only the joiner has one. */
    var dice by mutableStateOf<DiceCheck?>(null)
        protected set
    abstract val opponent: String

    abstract fun begin()
    abstract fun claim()
    /** Offers the same match again, or takes the other's offer. */
    abstract fun rematch()
    protected abstract fun quit()
    protected abstract fun tick()
    protected abstract val gone: Boolean
    protected abstract val overdue: Boolean

    protected fun enter(code: String, token: String?) {
        val l = RelayLink(relay, code, token, scope, this)
        synchronized(lock) { if (ended) return; link = l }
        postToUi { this.code = code }
        l.start()
        scope.launch { while (true) { delay(1_000); tick(); look() } }
    }
    /** Shows how the match stands. */
    protected fun look() = postToUi {
        val d = driver ?: return@postToUi
        away = gone; late = overdue
        val now = d.prompt.let { it is Prompt.GameOver || it is Prompt.Failed }
        if (now && !over && !ended) { OnlineStore.clear(device); finished() }
        over = now
    }
    protected open fun finished() {}
    protected fun play(d: GameDriver) { driver = d; over = false; wanted = false; offered = false; dice = null; look() }

    override fun down() = postToUi { up = false; peer = false }
    override fun refused(reason: String) = postToUi {
        up = false
        problem = Tr.t(if (reason == "full") "ui.online.full" else if (driver == null && !loading) "ui.online.noRoom" else "ui.online.closed")
        if (reason != "full") forget()
    }
    protected open fun forget() = OnlineStore.clear(device)
    fun leave() { if (ended) return; ended = true; if (driver != null || loading) OnlineStore.clear(device); quit() }
    fun suspend() { if (ended) return; ended = true; link?.close(); driver?.local?.stop(); scope.cancel() }
    protected fun save(match: String) {
        val l = link ?: return
        if (!ended) OnlineStore.write(device, SavedOnline(this is OnlineHost, l.code, l.token ?: return, opponent, match))
    }
}

/** What a host has set up: its [name] and warband, what is played, and the [side] it deploys on. */
internal class HostPlan(val name: String, val roster: Roster, val scenario: Scenario, val table: String, val format: Format, val side: Int)

/** The host: this device plays the match, with its own screen on one side and a [HostSeat] for the other player. */
internal class OnlineHost private constructor(device: Device, relay: Relay, val plan: HostPlan?, private val saved: Pair<SavedOnline, MatchRecord>?) : OnlinePlay(device, relay) {
    constructor(device: Device, relay: Relay, plan: HostPlan) : this(device, relay, plan, null)
    constructor(device: Device, relay: Relay, saved: SavedOnline, record: MatchRecord) : this(device, relay, null, saved to record)

    /** The other player in the lobby, with a list that may play this match. */
    class Guest(val join: ClientFrame.Join, val warband: Warband, val line: Transport)
    var guest by mutableStateOf<Guest?>(null)
        private set

    private val secret = FairDice.secret()
    private var nextSecret: String? = null
    @Volatile private var line: RelayLine? = null
    @Volatile private var session: InteractiveSession? = null
    @Volatile private var seat: HostSeat? = null
    private var papers: MatchPapers? = null
    private val side: Int get() = plan?.side ?: saved!!.second.humanSide
    override val opponent: String get() = papers?.names?.get(1 - side) ?: saved?.first?.opponent ?: guest?.join?.name.orEmpty()

    override fun begin() {
        if (saved != null) { loading = true; enter(saved.first.code, saved.first.token); scope.launch { load(saved.second) } }
        else relay.newRoom { c -> if (c != null) enter(c, null) else postToUi { problem = Tr.t("ui.online.noRelay") } }
    }

    override fun line(line: RelayLine, peer: Boolean) {
        synchronized(lock) {
            this.line = line
            val s = seat
            if (s != null) s.attach(line)
            else if (plan != null) {
                val lobby = HostFrame.Lobby(plan.name, plan.roster, plan.scenario.id, plan.table, plan.format.label)
                JoinDesk(Holder.data, line, FairDice.commitment(secret), lobby, check = { legality(Holder.data, it, plan.format).first.firstOrNull() }) { j, w ->
                    postToUi { if (this.line === line && driver == null) guest = Guest(j, w, line) }
                }
            }
        }
        postToUi { up = true; this.peer = peer; if (driver == null) guest = null }
        look()
    }
    override fun peer(line: RelayLine, here: Boolean) { postToUi { peer = here; if (!here && driver == null) guest = null }; look() }

    /** Starts the match with the player in the lobby. */
    fun start() {
        val g = guest ?: return; val p = plan ?: return
        val s = synchronized(lock) {
            if (seat != null || line !== g.line) return
            val m = MatchPapers.of(FairDice.secret(), secret, mapOf(1 - side to g.join), p.name)
            // two players of one name would read as the same in the log
            val me = if (p.name == g.warband.name) "${p.name} (1)" else p.name
            val s = session(Rosters.warband(Holder.data, p.roster, me), g.warband, p.scenario, m)
            serve(s, m, HostSeat(s, 1 - side, g.line, m, g.join)); s
        }
        show(s)
    }
    /** The host looks at the game from its own seat: it watches while the other player is asked. */
    private fun show(s: InteractiveSession) = play(SeatDriver(s, side, shared = false))
    private fun session(mine: Warband, theirs: Warband, scenario: Scenario, m: MatchPapers) =
        Settings.applyTo(InteractiveSession(Holder.data, mine, theirs, scenario, m.seed, side, blessingPrompts = true, seats = setOf(0, 1)))
    private fun serve(s: InteractiveSession, m: MatchPapers, on: HostSeat) {
        session = s; papers = m; seat = on
        s.onAnswered = { save(MatchRecord(s, m).encode()) }
        on.onAway = { look() }; on.onBack = { look() }
        on.onRematch = { nonce -> if (nonce.isEmpty()) postToUi { offered = true } else again(on, nonce) }
    }

    /** Plays the saved match again up to where it was; until then the other player sees that this one is coming back. */
    private suspend fun load(r: MatchRecord) {
        val s = Settings.applyTo(r.session(Holder.data))
        val ready = CompletableDeferred<Unit>()
        s.listener = { ready.complete(Unit) }
        session = s; s.start(); ready.await(); s.listener = null
        synchronized(lock) { serve(s, r.papers, HostSeat(s, 1 - side, line ?: NoLine, r.papers)) }
        postToUi { loading = false; if (!ended) show(s) }
    }

    override val gone: Boolean get() = seat?.away == true
    override val overdue: Boolean get() = seat?.claimable == true
    override fun tick() { seat?.tick() }
    override fun claim() { seat?.claim() }

    override fun rematch() {
        val s = nextSecret ?: FairDice.secret().also { nextSecret = it }
        wanted = true
        seat?.offerRematch(FairDice.commitment(s))
    }
    /** Both have agreed; on the line's thread. */
    private fun again(on: HostSeat, nonce: String) {
        val s = synchronized(lock) {
            val old = session; val secret = nextSecret
            if (seat !== on || old == null || secret == null || ended) return
            nextSecret = null
            val m = papers!!.next(secret, mapOf(1 - side to nonce))
            val s = session(old.warbands[side], old.warbands[1 - side], old.scenario, m)
            serve(s, m, on.rematch(s, m)); s
        }
        postToUi { show(s) }
    }

    override fun quit() {
        val s = session
        val live = driver != null && s != null && s.prompt !is Prompt.GameOver && s.prompt !is Prompt.Failed
        if (live) s!!.concede(side, left = true)
        scope.launch {
            // the end goes over the line before it closes
            if (live) for (i in 1..30) { if (s!!.prompt is Prompt.GameOver) break; delay(100) }
            link?.close(); seat?.close(); s?.stop()
            scope.cancel()
        }
    }

    /** Before the first line is open. */
    private object NoLine : Transport {
        override var onMessage: ((ByteArray) -> Unit)? = null
        override var onClose: (() -> Unit)? = null
        override fun send(bytes: ByteArray) {}
        override fun close() {}
    }
}

/** The one who joins: the match is played on the host's device and followed here ([RemoteSession]). */
internal class OnlineGuest private constructor(device: Device, relay: Relay, private val room: String, private val token: String?, private val name: String, roster: Roster, private var ticket: SeatTicket?, private val saved: String) : OnlinePlay(device, relay) {
    constructor(device: Device, relay: Relay, code: String, name: String, roster: Roster) : this(device, relay, code, null, name, roster, null, "")
    constructor(device: Device, relay: Relay, saved: SavedOnline, ticket: SeatTicket) : this(device, relay, saved.code, saved.token, ticket.name, ticket.roster, ticket, saved.opponent)

    var roster by mutableStateOf(roster)
        private set
    /** Whom this player will play and what, once the host has taken the list. */
    var lobby by mutableStateOf<HostFrame.Lobby?>(null)
        private set
    /** Why the host has not. */
    var refusal by mutableStateOf<String?>(null)
        private set

    @Volatile private var line: RelayLine? = null
    /** The open line is one the match does not use yet: it waits for the host. */
    private var waiting = false
    @Volatile private var remote: RemoteSession? = null
    @Volatile private var host = ""
    /** This player's half of the seed, by the seal it was made up under: it joins again with the same one. */
    private val halves = HashMap<String, String>()
    override val opponent: String get() = host.ifEmpty { saved }

    override fun begin() { loading = ticket != null; enter(room, token ?: OnlineStore.seat(device, room)) }

    override fun line(line: RelayLine, peer: Boolean) {
        OnlineStore.saveSeat(device, room, link?.token)
        synchronized(lock) { this.line = line; waiting = true; if (peer) meet() }
        postToUi { up = true; this.peer = peer }
    }
    override fun peer(line: RelayLine, here: Boolean) {
        synchronized(lock) { if (here && (waiting || remote == null)) meet() }
        postToUi { peer = here; if (!here) lobby = null }
        look()
    }
    /** The host is on the other end of [line]: joins, or goes on with the match. */
    private fun meet() {
        val l = line ?: return
        waiting = false
        val r = remote; val t = ticket
        val error: (String) -> Unit = { why -> postToUi { if (remote == null && ticket == null) refusal = why else problem = why } }
        if (r != null) r.reconnect(l)
        else if (t != null) RemoteSession.rejoin(Holder.data, l, t, onError = error) { follow(it) }
        else RemoteSession.join(Holder.data, l, name, roster, onError = error, half = { seal -> halves.getOrPut(seal) { FairDice.secret() } }, onLobby = { b -> host = b.name; postToUi { lobby = b; refusal = null } }) { follow(it) }
    }
    /** Joins again with another list. */
    fun change(r: Roster) { roster = r; refusal = null; lobby = null; synchronized(lock) { if (remote == null && line != null) meet() } }

    private fun follow(s: RemoteSession) {
        remote = s; ticket = s.ticket
        Settings.applyPrompts(s)
        s.onLost = { look() }; s.onBack = { look() }
        s.onRematch = { postToUi { offered = true } }
        s.onNext = { follow(it) }
        save(Json.encodeToString(SeatTicket.serializer(), s.ticket))
        postToUi { loading = false; play(s) }
    }

    override val gone: Boolean get() = remote?.connected == false
    override val overdue: Boolean get() = remote?.claimable == true
    override fun tick() { remote?.tick() }
    override fun claim() { remote?.claim(); if (remote?.running == false) link?.close(); look() }
    override fun rematch() { wanted = true; remote?.rematch() }
    override fun finished() { val s = remote ?: return; scope.launch { val c = s.checkDice(); postToUi { if (driver === s) dice = c } } }
    override fun quit() { remote?.stop(); link?.close(); scope.cancel() }
}
