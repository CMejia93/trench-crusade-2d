package tc.engine.play.net

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.platform.synchronized
import tc.engine.play.InteractiveSession
import tc.engine.roster.Roster

/**
 * APP-109: a match to play on the [RoomHost]: a new one ([record] holds no answers yet) with the player whose [join] it was, or, with no [join], one to go on
 * with. [pace], [endPauseMs], [diceAnimation], [leadMs]: as [InteractiveSession]'s; [lang]: the host's.
 */
@Serializable data class RoomGame(val record: String, val join: ClientFrame.Join? = null, val lang: Lang = Lang.EN, val pace: Double = 1.0, val endPauseMs: Int = 1000, val diceAnimation: Boolean = true, val leadMs: Int = 0) {
    fun encode(): String = json.encodeToString(serializer(), this)
    companion object {
        private val json = Wire { null }.json
        fun decode(text: String): RoomGame = json.decodeFromString(serializer(), text)
    }
}

/**
 * APP-109: the host of a match over the network whose own player is not on its thread: in a browser it runs in a Web Worker and the page is its client on the
 * line [own], as [SoloHost]'s is ([ticket] opens the seat), while the other player's frames come on the lines the page passes on ([attach]).
 *
 * [launch] starts a session, as [SoloHost]'s.
 */
class RoomHost(private val data: GameData, private val own: Transport, private val tell: Events, private val launch: (InteractiveSession) -> Unit = { it.start() }) {
    interface Events {
        /** The match after an answer, as [MatchRecord.encode] gives it. */
        fun saved(record: String)
        /** The other player went or came back. */
        fun changed()
        /** [HostSeat.onRematch]. */
        fun rematch(nonce: String)
    }
    private val lock = Any()
    private var line: Transport? = null
    var session: InteractiveSession? = null
        private set
    private var guest: HostSeat? = null
    val away: Boolean get() = guest?.away == true
    val claimable: Boolean get() = guest?.claimable == true

    /** Plays [g]; [line]: the one its player has joined on. The game starts once the host's own player has sat down. */
    fun play(g: RoomGame, line: Transport?) {
        val (s, m) = make(g)
        if (g.join != null) {
            synchronized(lock) { this.line = line }
            serve(s, m, HostSeat(s, 1 - s.humanSide, requireNotNull(line), m, g.join))
            sit(s, m) { launch(s) }
        } else {
            // nobody is served until the answers have been played again
            s.listener = { synchronized(lock) { serve(s, m, HostSeat(s, 1 - s.humanSide, this.line ?: NoLine, m)) }; sit(s, m) {} }
            launch(s)
        }
    }
    /** Another match between the same two, on the line of the one that is over. */
    fun next(g: RoomGame) {
        val old = guest ?: return
        val (s, m) = make(g)
        serve(s, m, old.rematch(s, m))
        sit(s, m) { launch(s) }
    }
    private fun make(g: RoomGame): Pair<InteractiveSession, MatchPapers> {
        val r = requireNotNull(MatchRecord.decode(g.record, data)) { "a match of another version" }
        return r.session(data).also { it.pace = g.pace; it.endPauseMs = g.endPauseMs; it.diceAnimation = g.diceAnimation; it.leadMs = g.leadMs } to r.papers
    }
    private fun serve(s: InteractiveSession, m: MatchPapers, on: HostSeat) {
        session = s; guest = on
        s.onAnswered = { tell.saved(MatchRecord(s, m).encode()) }
        s.listener = null
        on.onAway = { tell.changed() }; on.onBack = { tell.changed() }
        on.onRematch = { tell.rematch(it) }
    }
    /** The host's own seat, which its player takes with the [ticket]; then [ready]. */
    private fun sit(s: InteractiveSession, m: MatchPapers, ready: () -> Unit) {
        val seat = HostSeat(s, s.humanSide, own, m.copy(keys = m.keys + (s.humanSide to OWN)))
        seat.onBack = { seat.onBack = null; ready() }
    }

    /** The other player's new line. */
    fun attach(line: Transport) { synchronized(lock) { this.line = line; guest }?.attach(line) }
    fun offerRematch(commitment: String) { guest?.offerRematch(commitment) }
    fun claim() { guest?.claim() }
    /** About once a second, as [HostSeat.tick]. */
    fun tick() { guest?.tick() }
    /** The host leaves the match, and so loses it when it is not over. */
    fun leave() { session?.let { it.concede(it.humanSide, left = true) } }

    /** Before the first line is open. */
    private object NoLine : Transport {
        override var onMessage: ((ByteArray) -> Unit)? = null
        override var onClose: (() -> Unit)? = null
        override fun send(bytes: ByteArray) {}
        override fun close() {}
    }
    companion object {
        /** The key of the host's own seat: it opens only the line [own], which nobody else is on. */
        private const val OWN = "own"
        /** What the host's own player rejoins with ([RemoteSession.rejoin]) at the start of each match. */
        fun ticket(m: MatchPapers, name: String, roster: Roster) = SeatTicket(m.matchId, OWN, name, roster, "", "")
    }
}
