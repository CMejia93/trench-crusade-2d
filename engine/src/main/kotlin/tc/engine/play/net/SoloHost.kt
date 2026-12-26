package tc.engine.play.net

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/**
 * APP-117: what the host of a match against the AI must know before the player joins: the AI's list and style, the table, and the player's side. [record]: a
 * match to go on with instead ([MatchRecord]). [secret]: the host's half of the seed; only a test that must play the same match each time gives one.
 */
@Serializable data class SoloSetup(
    val opponent: Warband, val scenario: ScenarioDto, val board: BoardDto, val humanSide: Int = 0, val ai: String = Personality.BALANCED.name, val manualDeploy: Boolean = true,
    val prompts: Boolean = true, val lang: Lang = Lang.EN, val record: String? = null, val secret: String? = null,
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Wire { null }.json
        fun decode(text: String): SoloSetup = json.decodeFromString(serializer(), text)
        fun of(opponent: Warband, scenario: Scenario, humanSide: Int = 0, ai: Personality = Personality.BALANCED, manualDeploy: Boolean = true, prompts: Boolean = true, secret: String? = null) =
            SoloSetup(opponent, ScenarioDto(scenario), BoardDto.of(scenario.board()), humanSide, ai.name, manualDeploy, prompts, Tr.lang, null, secret)
        /** To go on with [record]. */
        fun of(record: MatchRecord) = SoloSetup(record.warbands[1 - record.humanSide], record.scenario, record.board, record.humanSide, record.played.ai, record.played.manualDeploy, record.played.prompts, Tr.lang, record.encode())
    }
}

/**
 * APP-117: the host of a match between one player and the AI on the same device, on a line of its own: in a browser the engine plays it in a Web Worker and
 * the page is its client, a [RemoteSession], as an online player would be. Undo and a new start, which no online match has, put another [InteractiveSession]
 * and [HostSeat] on the same line.
 *
 * [save] gets the match as text ([MatchRecord]) whenever the player has answered, and null when it is over. [launch] starts a session; a Worker, whose one
 * thread plays the game, does so only when the session before it has ended, since an Undo is read in the middle of that one.
 */
class SoloHost(private val data: GameData, private val line: Transport, private val setup: SoloSetup, private val save: (String?) -> Unit, private val launch: (InteractiveSession) -> Unit = { it.start() }) {
    var session: InteractiveSession? = null
        private set
    private lateinit var papers: MatchPapers
    private var seat: HostSeat? = null

    init {
        val r = setup.record
        if (r == null) {
            val secret = setup.secret ?: FairDice.secret()
            JoinDesk(data, line, FairDice.commitment(secret)) { join, warband ->
                papers = MatchPapers.of(FairDice.secret(), secret, mapOf(setup.humanSide to join), setup.opponent.name)
                val scenario = setup.board.board().let { setup.scenario.scenario(it) }
                val s = InteractiveSession(data, warband, setup.opponent, scenario, papers.seed, setup.humanSide, Personality.byName(setup.ai), setup.manualDeploy, setup.prompts)
                serve(s, HostSeat(s, setup.humanSide, line, papers, join))
            }
        } else {
            val match = requireNotNull(MatchRecord.decode(r, data)) { "a saved match of another version" }
            papers = match.papers
            val s = match.session(data)
            serve(s, HostSeat(s, match.humanSide, line, papers))
        }
    }

    private fun take(on: HostSeat) {
        seat = on
        on.onUndo = { swap { it.undone() ?: it } }
        on.onRestart = { papers = papers.copy(secret = FairDice.secret(), ownSeed = null); swap { it.restarted(papers.seed) } }
    }
    private fun serve(s: InteractiveSession, on: HostSeat) {
        session = s; take(on)
        val p = papers
        fun record() { if (session === s) save(MatchRecord(s, p).encode()) }
        s.onAnswered = { record() }
        var shown = false
        s.listener = {
            if (!s.agrees) { on.fail(Tr.readAs(s.options(s.humanSide).lang) { Tr.t("net.saved_differs") }); s.stop() }   // APP-211
            else if (it is Prompt.GameOver || it is Prompt.Failed) { if (session === s) save(null) }
            else if (!shown) { shown = true; record() }   // a match just begun or, after an Undo, the one to go back to
        }
        launch(s)
    }
    private fun swap(next: (InteractiveSession) -> InteractiveSession) {
        val old = session ?: return
        seat?.leaveLine()
        val s = next(old)
        val on = HostSeat(s, s.humanSide, line, papers, here = true)
        if (s !== old) serve(s, on) else take(on)   // nothing to take back: the same match, told again
    }
}
