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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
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
import tc.engine.play.net.PROTOCOL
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
    /** APP-247: whether the last room hosted was open to anyone; not until the player has once chosen it, since strangers then see their name. */
    fun anyone(d: Device): Boolean = prefs(d).bool("anyone") == true
    fun saveAnyone(d: Device, anyone: Boolean) = prefs(d).put("anyone", anyone)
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
        scope.launch { while (true) { relay.pause(1_000); tick(); look() } }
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
        problem = Tr.t(if (reason == "full") "ui.online.full" else if (reason == "removed") "ui.online.removed" else if (driver == null && !loading) "ui.online.noRoom" else "ui.online.closed")
        if (reason != "full") forget()
    }
    protected open fun forget() = OnlineStore.clear(device)
    fun leave() { if (ended) return; ended = true; if (driver != null || loading) OnlineStore.clear(device); quit() }
    fun suspend() { if (ended) return; ended = true; link?.close(); halt(); scope.cancel() }
    /** Stops what plays the match here, when something does. */
    protected open fun halt() {}
    protected fun save(match: String) {
        val l = link ?: return
        // a browser may refuse its storage: the match then goes on unsaved
        if (!ended) runCatching { OnlineStore.write(device, SavedOnline(this is OnlineHost, l.code, l.token ?: return, opponent, match)) }
    }
}

/** What a host has set up: its [name] and warband, what is played, the [side] it deploys on, and whether the room is [open] to anyone (APP-247) or only to who has the code. */
internal class HostPlan(val name: String, val roster: Roster, val scenario: Scenario, val table: String, val format: Format, val side: Int, val open: Boolean = false)

/**
 * APP-109: where a host's matches are played and the other player's seat in them is served: on this device's threads ([HereTable]), or in a Web Worker on the
 * web, whose page may not wait ([Device.hostTable]).
 */
internal interface HostTable {
    interface Events {
        /** The match as the host sees it, from its own seat: it watches while the other player is asked. */
        fun shown(d: GameDriver)
        /** [MatchRecord.encode], after each answer. */
        fun saved(record: String)
        /** The other player went or came back. */
        fun changed()
        /** The other player wants a rematch, or has agreed to one ([HostSeat.onRematch]). */
        fun rematch(nonce: String)
        /** The match cannot go on, in words. */
        fun failed(why: String)
    }
    val away: Boolean
    val claimable: Boolean
    /** Plays the new match [r] with the player who joined on [line]. */
    fun begin(r: MatchRecord, line: Transport, join: ClientFrame.Join)
    /** Plays [r] again up to where it was; the other player comes back on a line of [attach]. */
    fun load(r: MatchRecord)
    /** The other player's new line. */
    fun attach(line: Transport)
    fun offerRematch(commitment: String)
    /** The match [r] between the same two, after the one that is over. */
    fun next(r: MatchRecord)
    fun tick()
    fun claim()
    /** Leaves the match, and so loses it when it is not over; [done] once the other player has been told. */
    fun leave(done: () -> Unit)
    /** Stops at once; the match can be resumed from its record. */
    fun stop()
}

/** The host's matches on this device's own threads. */
internal class HereTable(private val scope: CoroutineScope, private val events: HostTable.Events) : HostTable {
    private val lock = Any()
    @Volatile private var line: Transport? = null
    @Volatile private var session: InteractiveSession? = null
    @Volatile private var seat: HostSeat? = null

    override fun begin(r: MatchRecord, line: Transport, join: ClientFrame.Join) {
        val s = session(r)
        synchronized(lock) { this.line = line; serve(s, r.papers, HostSeat(s, 1 - r.humanSide, line, r.papers, join)) }
        show(s)
    }
    private fun session(r: MatchRecord) = Settings.applyTo(r.session(Holder.data))
    /** The host looks at the game from its own seat. */
    private fun show(s: InteractiveSession) = events.shown(SeatDriver(s, s.humanSide, shared = false))
    private fun serve(s: InteractiveSession, m: MatchPapers, on: HostSeat) {
        session = s; seat = on
        s.onAnswered = { events.saved(MatchRecord(s, m).encode()) }
        on.onAway = { events.changed() }; on.onBack = { events.changed() }
        on.onRematch = { events.rematch(it) }
    }
    override fun load(r: MatchRecord) {
        scope.launch {
            val s = session(r)
            val ready = CompletableDeferred<Unit>()
            s.listener = { ready.complete(Unit) }
            session = s; s.start(); ready.await(); s.listener = null
            synchronized(lock) { serve(s, r.papers, HostSeat(s, 1 - r.humanSide, line ?: NoLine, r.papers)) }
            show(s)
        }
    }
    override fun attach(line: Transport) = synchronized(lock) { this.line = line; seat?.attach(line); Unit }

    override val away: Boolean get() = seat?.away == true
    override val claimable: Boolean get() = seat?.claimable == true
    override fun tick() { seat?.tick() }
    override fun claim() { seat?.claim() }
    override fun offerRematch(commitment: String) { seat?.offerRematch(commitment) }
    override fun next(r: MatchRecord) {
        val s = session(r)
        synchronized(lock) { serve(s, r.papers, (seat ?: return).rematch(s, r.papers)) }
        show(s)
    }
    override fun leave(done: () -> Unit) {
        val s = session
        val live = s != null && s.prompt !is Prompt.GameOver && s.prompt !is Prompt.Failed
        if (live) s!!.concede(s.humanSide, left = true)
        scope.launch {
            // the end goes over the line before it closes
            if (live) for (i in 1..30) { if (s!!.prompt is Prompt.GameOver) break; delay(100) }
            done(); seat?.close(); s?.stop()
        }
    }
    override fun stop() { session?.stop() }

    /** Before the first line is open. */
    private object NoLine : Transport {
        override var onMessage: ((ByteArray) -> Unit)? = null
        override var onClose: (() -> Unit)? = null
        override fun send(bytes: ByteArray) {}
        override fun close() {}
    }
}

/** The host: this device plays the match ([HostTable]), with its own screen on one side and the other player on the line. */
internal class OnlineHost private constructor(device: Device, relay: Relay, val plan: HostPlan?, private val saved: Pair<SavedOnline, MatchRecord>?) : OnlinePlay(device, relay), HostTable.Events {
    constructor(device: Device, relay: Relay, plan: HostPlan) : this(device, relay, plan, null)
    constructor(device: Device, relay: Relay, saved: SavedOnline, record: MatchRecord) : this(device, relay, null, saved to record)

    /** The other player in the lobby, with a list that may play this match. */
    class Guest(val join: ClientFrame.Join, val warband: Warband, val line: Transport)
    var guest by mutableStateOf<Guest?>(null)
        private set

    /** APP-247: anyone may join, and the room is in the list of open rooms while it waits for a player. */
    var open by mutableStateOf(plan?.open == true)
        private set
    /** [open], for the line's threads. */
    @Volatile private var listed = plan?.open == true
    private var ticks = 0

    private val secret = FairDice.secret()
    private var nextSecret: String? = null
    private val table = device.hostTable(scope, this)
    @Volatile private var line: RelayLine? = null
    /** The match on the table, as it was before its first answer; the saved one with its answers. */
    @Volatile private var match: MatchRecord? = saved?.second
    private val side: Int get() = plan?.side ?: saved!!.second.humanSide
    override val opponent: String get() = match?.papers?.names?.get(1 - side) ?: guest?.join?.name.orEmpty()

    override fun begin() {
        if (saved != null) { loading = true; table.load(saved.second); enter(saved.first.code, saved.first.token) }
        else relay.newRoom { c -> if (c != null) enter(c, null) else postToUi { problem = Tr.t("ui.online.noRelay") } }
    }

    override fun line(line: RelayLine, peer: Boolean) {
        synchronized(lock) {
            this.line = line
            tellRelay()
            if (match != null) table.attach(line)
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

    /** Opens the room to anyone, or only to who has the code; until the match starts. */
    fun admit(anyone: Boolean) {
        open = anyone
        synchronized(lock) { listed = anyone; if (match == null) tellRelay() }
    }
    /** Sends the other player away, who can come back while the room is open or with the code. */
    fun remove() { guest = null; synchronized(lock) { if (match == null) line?.say("""{"type":"free"}""") } }
    /**
     * Who may join, for the relay: on every new line, on a change, and once a minute to stay in the list. Once a match is on, a room is closed: in an open one
     * the seat of a player whose line breaks is given away.
     */
    private fun tellRelay() {
        val p = plan
        line?.say(if (match != null || !listed || p == null) """{"type":"close"}""" else buildJsonObject {
            put("type", "open")
            putJsonObject("card") {
                put("name", p.name); put("scenario", p.scenario.id); put("table", p.table); put("format", p.format.key); put("protocol", PROTOCOL); put("rules", Holder.data.rulesVersion)
            }
        }.toString())
    }

    /** Starts the match with the player in the lobby. */
    fun start() {
        val g = guest ?: return; val p = plan ?: return
        synchronized(lock) {
            if (match != null || line !== g.line) return
            val m = MatchPapers.of(FairDice.secret(), secret, mapOf(1 - side to g.join), p.name)
            // two players of one name would read as the same in the log
            val me = if (p.name == g.warband.name) "${p.name} (1)" else p.name
            val s = Settings.applyTo(InteractiveSession(Holder.data, Rosters.warband(Holder.data, p.roster, me), g.warband, p.scenario, m.seed, side, blessingPrompts = true, seats = setOf(0, 1)))
            val r = MatchRecord(s, m)
            match = r
            tellRelay()   // before the first frame of the match
            table.begin(r, g.line, g.join)
        }
    }

    override fun shown(d: GameDriver) = postToUi { loading = false; if (!ended) play(d) }
    override fun saved(record: String) = save(record)
    override fun changed() = look()
    override fun failed(why: String) = postToUi { loading = false; problem = why }
    override fun rematch(nonce: String) { if (nonce.isEmpty()) postToUi { offered = true } else again(nonce) }

    override val gone: Boolean get() = table.away
    override val overdue: Boolean get() = table.claimable
    override fun tick() {
        if (++ticks % RENEW == 0) synchronized(lock) { if (match == null && listed) tellRelay() }
        table.tick()
    }
    override fun claim() = table.claim()

    override fun rematch() {
        val s = nextSecret ?: FairDice.secret().also { nextSecret = it }
        wanted = true
        table.offerRematch(FairDice.commitment(s))
    }
    /** Both have agreed; on the line's thread. */
    private fun again(nonce: String): Unit = synchronized(lock) {
        val old = match; val s = nextSecret
        if (old == null || s == null || ended) return
        nextSecret = null
        match = old.again(old.papers.next(s, mapOf(1 - side to nonce))).also { table.next(it) }
    }

    override fun quit() = table.leave { link?.close(); scope.cancel() }
    override fun halt() = table.stop()

    companion object {
        /** Seconds between two renewals of an open room; the relay drops it from the list after 150. */
        const val RENEW = 60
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
    /** The seat kept for this room is no good any more: the next try is as a new player. */
    override fun forget() { super.forget(); OnlineStore.saveSeat(device, room, null) }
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
    override fun finished() { val s = remote ?: return; scope.launch { device.checkDice(s) { c -> postToUi { if (driver === s) dice = c } } } }
    override fun quit() { remote?.stop(); link?.close(); scope.cancel() }
}
