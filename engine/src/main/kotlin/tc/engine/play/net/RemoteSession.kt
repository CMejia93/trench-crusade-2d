package tc.engine.play.net

import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.play.Ask
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.play.GameDriver
import tc.engine.play.HistoryEntry
import tc.engine.play.Prompt
import tc.engine.play.Reply
import tc.engine.play.SeatOptions
import tc.engine.play.ViewState
import tc.engine.roster.Roster
import tc.engine.sim.GameState
import tc.engine.sim.OddsCache
import tc.engine.sim.Pt
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator

/**
 * APP-106: one seat of a match that another device plays, behind the same [GameDriver] a screen uses for a game on this one: the views, prompts and
 * animations of the host come in, the answers go out. It plays no game of its own: [state] is a copy of the table for drawing, with only what the views say.
 * Made by [join]; every listener is called on the transport's thread.
 */
class RemoteSession private constructor(override val data: GameData, private val transport: Transport, hello: HostFrame.Hello, private val onError: (String) -> Unit) : GameDriver {
    val matchId: String = hello.matchId
    override val humanSide: Int = hello.seat
    /** The sides people play. */
    val people: Set<Int> = hello.people
    override val scenario: Scenario = hello.scenario.scenario(hello.board.board())
    override val state: GameState = Simulator.newGameUndeployed(data, OddsCache(data), hello.warbands[0], hello.warbands[1], aOnLeft = hello.leftSide == 0, scenario = scenario)
    private val wire = Wire { id -> state.models.firstOrNull { it.id == id } }

    @Volatile override var prompt: Prompt = Prompt.Starting
        private set
    @Volatile override var view: ViewState = ViewState.EMPTY
        private set
    @Volatile private var promptId = 0
    @Volatile override var listener: ((Prompt) -> Unit)? = null
    @Volatile override var fxListener: ((Fx, Prompt, ViewState) -> Unit)? = null
    @Volatile override var endListener: ((EndNote, Prompt, ViewState) -> Unit)? = null
    @Volatile override var diceListener: ((ViewState) -> Unit)? = null
    /** The line to the host closed without [stop]; called on the transport's thread. */
    @Volatile var onLost: (() -> Unit)? = null

    private val log = ArrayList<String>()
    private val history = ArrayList<HistoryEntry>()
    private val rolls = ArrayList<RollEvent>()
    override fun rollHistory(): List<RollEvent> = synchronized(rolls) { rolls.toList() }

    // ---------- to the host ----------
    private fun send(f: ClientFrame) = transport.send(wire.encode(f))
    override fun answer(a: Any, seat: Int) { if (seat == humanSide) send(ClientFrame.Answer(promptId, AnswerDto.of(a))) }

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

    private val queries = HashMap<Int, (Reply) -> Unit>()
    private var queryId = 0
    override fun <R> query(ask: Ask<R>, done: (R) -> Unit) {
        val id = synchronized(queries) { (++queryId).also { queries[it] = { r -> done(ask.read(r)) } } }
        send(ClientFrame.Ask(id, ask.query))
    }

    @Volatile private var noteId: Int? = null
    @Volatile private var noteUntil = 0L
    /** The host is waiting after an Activation ended. */
    override val pausing: Boolean get() = noteId != null && System.nanoTime() < noteUntil
    override fun skipFx(fxId: Int) = send(ClientFrame.FxDone(fxId))
    override fun skipPause() { noteId?.let { send(ClientFrame.NoteDone(it)) } }
    override fun skipDice() = send(ClientFrame.DiceDone)
    /** Only a match against the AI stops for the pause screen. */
    @Volatile override var paused: Boolean = false
        set(v) { field = v; send(ClientFrame.Pause(v)) }

    @Volatile private var open = true
    override val running: Boolean get() = open && prompt !is Prompt.GameOver && prompt !is Prompt.Failed
    /** The host starts the match. */
    override fun start() {}
    /** Leaves the match. */
    override fun stop() { if (!open) return; open = false; send(ClientFrame.Leave); transport.close() }
    override val canUndo: Boolean get() = false
    override fun undone(): GameDriver? = null
    override fun restarted(): GameDriver? = null

    // ---------- from the host ----------
    private fun read(m: HostMessage) {
        when (val f = m.frame) {
            is HostFrame.View -> show(f)
            is HostFrame.Asked -> {
                quiet = true
                options.blessNext = f.blessNext; options.blackHeartNext = f.blackHeartNext
                quiet = false
                promptId = f.promptId; prompt = f.prompt
                send(ClientFrame.Ack(m.seq))
                listener?.invoke(f.prompt)
            }
            is HostFrame.FxEvent -> {
                if (f.watching) prompt = Prompt.Watching
                val l = fxListener
                if (l != null) l(f.fx, prompt, view) else skipFx(f.fx.id)
            }
            is HostFrame.EndNoteEvent -> {
                if (f.watching) prompt = Prompt.Watching
                noteId = f.note.id; noteUntil = System.nanoTime() + f.note.pauseMs * 1_000_000L
                val l = endListener
                if (l != null) l(f.note, prompt, view) else skipPause()
            }
            HostFrame.DiceEvent -> { val l = diceListener; if (l != null) l(view) else skipDice() }
            is HostFrame.QueryReply -> synchronized(queries) { queries.remove(f.id) }?.let { done -> f.reply?.let(done) }
            is HostFrame.Error -> onError(f.message)
            is HostFrame.Hello -> {}
        }
    }

    private fun show(f: HostFrame.View) {
        noteId = null
        log += f.news.log; history += f.news.history
        synchronized(rolls) { rolls += f.news.rolls }
        val v = f.view.copy(log = log.takeLast(200), history = history.toList(), rolls = rolls.takeLast(30))
        f.board?.let { state.board = it.board() }
        val seen = v.models.associateBy { it.id }
        for (m in state.models) {
            val s = seen[m.id]
            m.inside = s == null   // a devoured model is in no view
            if (s == null) continue
            m.at = Pt(Math.round(s.atX * 100), Math.round(s.atY * 100))
            m.status = s.status; m.blood = s.blood; m.infection = s.infection; m.sin = s.sin; m.blessing = s.blessing
            m.activated = s.activated; m.toughUsed = s.toughUsed
        }
        state.turn = v.turn
        state.active = v.activeId?.let { id -> state.models.firstOrNull { it.id == id } }
        state.vp[humanSide] = v.vpMine; state.vp[1 - humanSide] = v.vpTheirs
        f.deeds.forEachIndexed { side, d -> state.deeds[side].clear(); state.deeds[side].putAll(d) }
        view = v
    }

    companion object {
        /**
         * Asks the host at the other end of [transport] for a seat, with [roster]. [onStart] gets the session when the host has made the match (set its listeners
         * there: nothing more is read before it returns); [onError] a refusal, or an error later on, in words.
         */
        fun join(data: GameData, transport: Transport, name: String, roster: Roster, onError: (String) -> Unit = {}, onStart: (RemoteSession) -> Unit) {
            val wire = Wire { null }
            fun greet(b: ByteArray) {
                when (val f = wire.host(b)?.frame) {
                    is HostFrame.Hello -> {
                        if (f.version != PROTOCOL || f.rules != data.rulesVersion) { onError(Tr.t("net.other_version")); transport.close(); return }
                        val s = RemoteSession(data, transport, f, onError)
                        transport.onClose = { if (s.open) { s.open = false; s.onLost?.invoke() } }
                        transport.onMessage = { m -> s.wire.host(m)?.let { s.read(it) } }
                        onStart(s)
                    }
                    is HostFrame.Error -> onError(f.message)
                    else -> {}
                }
            }
            transport.onMessage = ::greet
            transport.send(wire.encode(ClientFrame.Join(PROTOCOL, data.rulesVersion, name, roster, Tr.lang)))
        }
    }
}
